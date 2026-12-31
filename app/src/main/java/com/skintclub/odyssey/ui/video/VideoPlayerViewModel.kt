package com.skintclub.odyssey.ui.video

import android.app.Application
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.google.gson.annotations.SerializedName
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.club.ClubContent
import com.skintclub.odyssey.club.ClubPlaylistOption
import com.skintclub.odyssey.club.ClubVideoSource
import com.skintclub.odyssey.club.LocalPlaylistStore
import com.skintclub.odyssey.club.OdysseyLiveLibrary
import com.skintclub.odyssey.club.OdysseyLiveLibrary.LikeChange
import com.skintclub.odyssey.club.OdysseyLiveLibrary.PlaylistAddition
import com.skintclub.odyssey.club.videoThumbnailUrl
import com.skintclub.odyssey.club.withLocalPlaylists
import com.skintclub.odyssey.constants.ClubViewerIdKey
import com.skintclub.odyssey.playback.DownloadUtil
import com.skintclub.odyssey.playback.ODYSSEY_MEDIA_HOST
import com.skintclub.odyssey.playback.ODYSSEY_VIDEO_URI_SCHEME
import com.skintclub.odyssey.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import timber.log.Timber

/** One video in the player's list - what [VideoPlayerActivity] is handed, so it doesn't need
 * the view model (or the grouping cache) of the activity that launched it. */
data class VideoItem(
    @SerializedName("id") val id: String,
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String?,
    @SerializedName("thumbnailUrl") val thumbnailUrl: String?,
    @SerializedName("lengthMs") val lengthMs: Long,
    @SerializedName("isLiked") val isLiked: Boolean = false,
) {
    companion object {
        fun from(content: ClubContent) = VideoItem(
            id = content.id,
            title = content.name.ifBlank { content.shortName.orEmpty() },
            description = content.description?.takeIf { it.isNotBlank() },
            thumbnailUrl = videoThumbnailUrl(content),
            lengthMs = content.mediaLength,
            isLiked = content.isBookmarked,
        )
    }
}

sealed interface VideoLoadState {
    data object Loading : VideoLoadState
    data object Ready : VideoLoadState
    data class Failed(val message: String) : VideoLoadState
}

/**
 * Owns the video [ExoPlayer] (so it survives the activity being recreated) and the list it
 * steps through. Each video's source is fetched only when it's about to play - its signed
 * cookie doesn't last long enough to fetch a whole list's up front - so the player only ever
 * holds the current one, and [player] (a [ForwardingPlayer]) makes the controller's
 * next/previous buttons step through the list instead.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@HiltViewModel
class VideoPlayerViewModel @Inject constructor(
    application: Application,
    private val downloadUtil: DownloadUtil,
) : AndroidViewModel(application) {
    private val clubClient = ClubClient(application)
    private val localPlaylistStore = LocalPlaylistStore(application)

    /** The playlists as the app shows them, or from the cache if the app itself isn't open. */
    private val groupings = combine(OdysseyLiveLibrary.groupings, localPlaylistStore.playlists) { live, local ->
        live ?: withLocalPlaylists(clubClient.getCachedGroupings(), local, viewerId())
    }

    val playlists = groupings
        .map { clubClient.playlistsFrom(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloads = downloadUtil.downloads.asStateFlow()

    /** Whether each video is liked, where that's newer than what the player was opened with. */
    private val _likes = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val likes = _likes.asStateFlow()

    /** What came of something the user did with a video, to tell them. */
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    private suspend fun viewerId() = getApplication<Application>().dataStore.data.first()[ClubViewerIdKey]

    private val _videos = MutableStateFlow<List<VideoItem>>(emptyList())
    val videos = _videos.asStateFlow()

    private val _currentIndex = MutableStateFlow(0)
    val currentIndex = _currentIndex.asStateFlow()

    private val _loadState = MutableStateFlow<VideoLoadState>(VideoLoadState.Loading)
    val loadState = _loadState.asStateFlow()

    private val _shelfTitle = MutableStateFlow("")
    val shelfTitle = _shelfTitle.asStateFlow()

    /** Read on ExoPlayer's loader threads to authorize each request. */
    @Volatile
    private var source: ClubVideoSource? = null

    /** Whether the current video is playing its [ClubVideoSource.streamUrl] (vs. download_url). */
    private var playingStream = false

    /** Whether the current video is playing from its download. */
    private var playingDownload = false

    /** Whether the current video has already spent its one fresh-source retry after a 403. */
    private var retriedAfterForbidden = false

    private var loadJob: Job? = null

    private val exoPlayer: ExoPlayer = ExoPlayer.Builder(application)
        .setMediaSourceFactory(DefaultMediaSourceFactory(createDataSourceFactory()))
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            // Taking audio focus is what pauses an episode playing in the music player.
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .setSeekBackIncrementMs(10_000)
        .setSeekForwardIncrementMs(10_000)
        .build()

    val player: Player = object : ForwardingPlayer(exoPlayer) {
        private fun hasNextVideo() = _currentIndex.value < _videos.value.lastIndex

        override fun isCommandAvailable(command: Int): Boolean = when (command) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> hasNextVideo()
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> true
            else -> super.isCommandAvailable(command)
        }

        override fun getAvailableCommands(): Player.Commands =
            super.getAvailableCommands().buildUpon()
                .addIf(Player.COMMAND_SEEK_TO_NEXT, hasNextVideo())
                .addIf(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, hasNextVideo())
                .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .build()

        override fun hasNextMediaItem() = hasNextVideo()

        override fun seekToNext() = next()

        override fun seekToNextMediaItem() = next()

        override fun seekToPrevious() = previous()

        override fun seekToPreviousMediaItem() = previous()
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> {
                    _loadState.value = VideoLoadState.Ready
                    retriedAfterForbidden = false
                }
                Player.STATE_ENDED -> next()
                else -> {}
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) pausedIndex = -1
        }

        override fun onPlayerError(error: PlaybackException) {
            recover(error)
        }
    }

    init {
        exoPlayer.addListener(listener)
    }

    /** The video that's to wait, paused, until it's played by hand (see [start]), or -1. */
    private var pausedIndex = -1

    /** Starts [videos] at [startIndex], [startPositionMs] into it - once; later calls (the activity being recreated) are
     * ignored so playback carries on where it was. */
    fun start(
        shelfTitle: String,
        videos: List<VideoItem>,
        startIndex: Int,
        startPositionMs: Long = 0L,
        playWhenReady: Boolean = true,
    ) {
        if (_videos.value.isNotEmpty() || videos.isEmpty()) return
        _shelfTitle.value = shelfTitle
        _videos.value = videos
        val index = startIndex.coerceIn(videos.indices)
        if (!playWhenReady) pausedIndex = index
        play(index, startPositionMs)
    }

    fun play(index: Int, startPositionMs: Long = 0L, preferStream: Boolean = true, useDownload: Boolean = true) {
        val video = _videos.value.getOrNull(index) ?: return
        _currentIndex.value = index
        _loadState.value = VideoLoadState.Loading
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            exoPlayer.stop()
            playingDownload = useDownload && downloads.value[video.id]?.state == Download.STATE_COMPLETED
            if (playingDownload) {
                val item = mediaItem(video, "$ODYSSEY_VIDEO_URI_SCHEME://${video.id}").setCustomCacheKey(video.id).build()
                exoPlayer.setMediaSource(downloadedSourceFactory.createMediaSource(item), startPositionMs)
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
                return@launch
            }
            val fetched = try {
                clubClient.fetchVideoSource(video.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Couldn't fetch video source for ${video.id}")
                _loadState.value = VideoLoadState.Failed("Couldn't load this video. Check your connection and try again.")
                return@launch
            }
            if (fetched == null) {
                _loadState.value = VideoLoadState.Failed("This video isn't available to play.")
                return@launch
            }
            source = fetched
            fetched.isBookmarked?.let { liked -> _likes.update { if (video.id in it) it else it + (video.id to liked) } }
            val useStream = preferStream && fetched.streamUrl != null
            playingStream = useStream
            val url = (if (useStream) fetched.streamUrl else fetched.downloadUrl ?: fetched.streamUrl)!!
            val item = mediaItem(video, url)
                .apply { if (url.toUri().path.orEmpty().endsWith(".m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
                .build()
            exoPlayer.setMediaItem(item, startPositionMs)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
        // Before anything has loaded, so none of it is heard.
        loadJob?.invokeOnCompletion { if (it == null && index == pausedIndex) exoPlayer.playWhenReady = false }
    }

    private fun mediaItem(video: VideoItem, url: String) = MediaItem.Builder()
        .setMediaId(video.id)
        .setUri(url.toUri())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(video.title)
                .setArtworkUri(video.thumbnailUrl?.toUri())
                .build(),
        )

    fun setLiked(video: VideoItem, liked: Boolean) {
        val before = _likes.value[video.id] ?: video.isLiked
        _likes.update { it + (video.id to liked) }
        viewModelScope.launch {
            try {
                clubClient.setLiked(video.id, liked)
                OdysseyLiveLibrary.likeChanges.emit(LikeChange(video.id, liked))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Couldn't ${if (liked) "like" else "unlike"} video ${video.id}")
                _likes.update { it + (video.id to before) }
                _messages.emit("Couldn't save your like")
            }
        }
    }

    fun download(video: VideoItem) = downloadUtil.downloadVideo(video.id, video.title)

    fun removeDownload(video: VideoItem) = downloadUtil.removeDownload(video.id)

    /** Makes a playlist named [name] in the app, with [video] in it. */
    fun createPlaylist(name: String, video: VideoItem) {
        viewModelScope.launch {
            localPlaylistStore.create(name, viewerId(), listOf(video.id), imageUrl = null)
            _messages.emit("Added to $name")
        }
    }

    fun addToPlaylist(playlist: ClubPlaylistOption, video: VideoItem) {
        viewModelScope.launch {
            val current = groupings.first()
            val alreadyIn = if (playlist.isLocal) {
                localPlaylistStore.playlists.first().any { it.id == playlist.id && video.id in it.contentIds }
            } else {
                current.any { it.id == playlist.id && it.contentList.any { content -> content.id == video.id } }
            }
            if (alreadyIn) {
                _messages.emit("Already in ${playlist.name}")
                return@launch
            }
            val added = try {
                if (playlist.isLocal) {
                    localPlaylistStore.add(playlist.id, listOf(video.id))
                    true
                } else {
                    clubClient.addContentToPlaylist(playlist.id, listOf(video.id), current).also { added ->
                        if (added) OdysseyLiveLibrary.playlistAdditions.emit(PlaylistAddition(playlist.id, listOf(video.id)))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Couldn't add video ${video.id} to playlist ${playlist.id}")
                false
            }
            _messages.emit(if (added) "Added to ${playlist.name}" else "Couldn't add this to ${playlist.name}")
        }
    }

    fun next() {
        val index = _currentIndex.value
        if (index < _videos.value.lastIndex) play(index + 1)
    }

    /** Back to the start of this video if it's a few seconds in, else the one before it. */
    fun previous() {
        val index = _currentIndex.value
        if (exoPlayer.currentPosition > RESTART_THRESHOLD_MS || index == 0) {
            exoPlayer.seekTo(0)
        } else {
            play(index - 1)
        }
    }

    fun retry() {
        retriedAfterForbidden = false
        play(_currentIndex.value, exoPlayer.currentPosition.coerceAtLeast(0))
    }

    /** A 403 once means the signed cookie ran out mid-video: fetch a fresh one and carry on
     * from the same spot. Failing that, an HLS stream that won't play falls back to the
     * single-file download_url before giving up. */
    private fun recover(error: PlaybackException) {
        val position = exoPlayer.currentPosition.coerceAtLeast(0)
        val responseCode = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
        Timber.w(error, "Video playback error (HTTP $responseCode)")
        when {
            // Deleted while it played, most likely: carries on online.
            playingDownload -> play(_currentIndex.value, position, useDownload = false)
            responseCode == 403 && !retriedAfterForbidden -> {
                retriedAfterForbidden = true
                play(_currentIndex.value, position, preferStream = playingStream, useDownload = false)
            }
            playingStream && source?.downloadUrl != null -> play(_currentIndex.value, position, preferStream = false, useDownload = false)
            else -> _loadState.value = VideoLoadState.Failed("This video couldn't be played.")
        }
    }

    /** Reads a downloaded video, and nothing else: no network, and no writing to the downloads. */
    private val downloadedSourceFactory = ProgressiveMediaSource.Factory(
        CacheDataSource.Factory()
            .setCache(downloadUtil.downloadCache)
            .setCacheWriteDataSinkFactory(null),
    )

    /** Every request to the club's media hosts carries the current video's CloudFront cookies,
     * the way the club site's player sends them - including each segment of an HLS stream. */
    private fun createDataSourceFactory(): ResolvingDataSource.Factory {
        val upstream = DefaultDataSource.Factory(
            getApplication(),
            OkHttpDataSource.Factory(OkHttpClient.Builder().build()).setUserAgent(USER_AGENT),
        )
        return ResolvingDataSource.Factory(upstream) { spec ->
            val host = spec.uri.host.orEmpty()
            if (!host.endsWith(CLUB_DOMAIN, ignoreCase = true)) return@Factory spec
            val headers = buildMap {
                source?.cookieHeader?.let { put("Cookie", it) }
                put("Sec-Fetch-Dest", "video")
                // The media CDN rejects requests without a Range header (see
                // resolveOdysseyDataSpec); only forced when ExoPlayer isn't sending its own.
                if (host == ODYSSEY_MEDIA_HOST && spec.position == 0L && spec.length == C.LENGTH_UNSET.toLong()) {
                    put("Range", "bytes=0-")
                }
            }
            spec.withAdditionalHeaders(headers)
        }
    }

    override fun onCleared() {
        exoPlayer.removeListener(listener)
        exoPlayer.release()
    }

    private companion object {
        const val RESTART_THRESHOLD_MS = 3_000L
        const val CLUB_DOMAIN = "adventuresinodyssey.com"
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
    }
}
