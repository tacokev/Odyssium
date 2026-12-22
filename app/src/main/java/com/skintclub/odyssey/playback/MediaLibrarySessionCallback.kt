package com.skintclub.odyssey.playback

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.offline.Download
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.MediaSessionConstants
import com.skintclub.odyssey.extensions.toggleRepeatMode
import com.skintclub.odyssey.playback.queues.OdysseyQueue
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.plus
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/**
 * The media session's library: what Android Auto (and other media browsers) can browse,
 * search and play, and what a voice request ("play The Vault on Odyssium") plays.
 *
 * Browse tree:
 * - Library: Random episode, Liked, Downloaded, then every playlist (the club's and this
 *   device's).
 * - Albums: newest first, each opening to its episodes.
 *
 * An episode plays with the rest of the list it was picked from queued after it, like
 * tapping one in the app.
 */
class MediaLibrarySessionCallback
    @Inject
    constructor(
        @ApplicationContext val context: Context,
        val downloadUtil: DownloadUtil,
    ) : MediaLibrarySession.Callback {
        private val scope = CoroutineScope(Dispatchers.Main) + Job()
        private val library = OdysseyAutoLibrary(context, downloadUtil)
        var toggleLike: () -> Unit = {}
        var toggleLibrary: () -> Unit = {}

        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean =
            HeadsetSeekButtons.handle(context, session, controllerInfo, intent) ||
                super.onMediaButtonEvent(session, controllerInfo, intent)

        /** Each search's results, kept between [onSearch] and [onGetSearchResult]. */
        private val searchResults = ConcurrentHashMap<String, List<MediaItem>>()

        // Media3 1.11's deprecated onConnect default grants no commands at all, which left the
        // notification controller unable to see the queue: no notification, no lock screen
        // controls, and no foreground service to keep playback alive in the background.
        // Media3 also gives controllers that aren't system apps (smartwatch companions like the
        // Pebble app, which drive the session through the platform's transport controls) only a
        // handful of read-only commands, so their play, pause and skip were silently ignored.
        // Every controller gets the full default set.
        @OptIn(UnstableApi::class)
        override fun onConnectAsync(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.ConnectionResult> {
            val (sessionCommands, playerCommands) = commandsFor(session, controller)
            return Futures.immediateFuture(MediaSession.ConnectionResult.accept(sessionCommands, playerCommands))
        }

        /** Re-applies the notification controller's commands, after the seek setting changes. */
        @OptIn(UnstableApi::class)
        fun refreshNotificationCommands(session: MediaSession) {
            val controller = session.mediaNotificationControllerInfo ?: return
            val (sessionCommands, playerCommands) = commandsFor(session, controller)
            session.setAvailableCommands(controller, sessionCommands, playerCommands)
        }

        @OptIn(UnstableApi::class)
        private fun commandsFor(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): Pair<SessionCommands, Player.Commands> {
            val connectionResult = MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller).build()
            val sessionCommands = connectionResult.availableSessionCommands
                .buildUpon()
                .add(MediaSessionConstants.CommandToggleLibrary)
                .add(MediaSessionConstants.CommandToggleLike)
                .add(MediaSessionConstants.CommandToggleShuffle)
                .add(MediaSessionConstants.CommandToggleRepeatMode)
                .add(MediaSessionConstants.CommandSeekBack)
                .add(MediaSessionConstants.CommandSeekForward)
                .build()
            val playerCommands = connectionResult.availablePlayerCommands
                .buildUpon()
                .addAll(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
                .build()
            return sessionCommands to
                if (session.isMediaNotificationController(controller)) {
                    HeadsetSeekButtons.notificationPlayerCommands(context, playerCommands)
                } else {
                    playerCommands
                }
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                MediaSessionConstants.ACTION_TOGGLE_LIKE -> toggleLike()
                MediaSessionConstants.ACTION_TOGGLE_LIBRARY -> toggleLibrary()
                MediaSessionConstants.ACTION_TOGGLE_SHUFFLE -> session.player.shuffleModeEnabled = !session.player.shuffleModeEnabled
                MediaSessionConstants.ACTION_TOGGLE_REPEAT_MODE -> session.player.toggleRepeatMode()
                MediaSessionConstants.ACTION_SEEK_BACK -> HeadsetSeekButtons.seek(context, session.player, forward = false)
                MediaSessionConstants.ACTION_SEEK_FORWARD -> HeadsetSeekButtons.seek(context, session.player, forward = true)
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            // Turns on Android Auto's search, and lists episodes as rows, albums as a grid.
            val extras = Bundle().apply {
                putBoolean(EXTRA_SEARCH_SUPPORTED, true)
                putInt(EXTRA_STYLE_BROWSABLE, STYLE_LIST)
                putInt(EXTRA_STYLE_PLAYABLE, STYLE_LIST)
            }
            return Futures.immediateFuture(
                LibraryResult.ofItem(
                    MediaItem.Builder()
                        .setMediaId(ROOT)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setIsPlayable(false)
                                .setIsBrowsable(false)
                                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                                .build(),
                        ).build(),
                    MediaLibraryService.LibraryParams.Builder().setExtras(extras).build(),
                ),
            )
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            scope.future(Dispatchers.IO) {
                val children = runCatching { childrenOf(parentId) }.getOrDefault(emptyList())
                LibraryResult.ofItemList(paged(children, page, pageSize), params)
            }

        private suspend fun childrenOf(parentId: String): List<MediaItem> =
            when {
                parentId == ROOT -> listOf(
                    folder(LIBRARY, "Library", drawableUri(R.drawable.library_music), MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                    folder(ALBUMS, "Albums", drawableUri(R.drawable.album), MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS, childStyle = STYLE_GRID),
                )

                parentId == LIBRARY -> buildList {
                    add(
                        MediaItem.Builder()
                            .setMediaId(RANDOM)
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle("Random episode")
                                    .setArtworkUri(drawableUri(R.drawable.casino))
                                    .setIsPlayable(true)
                                    .setIsBrowsable(false)
                                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                                    .build(),
                            ).build(),
                    )
                    val liked = library.liked()
                    if (liked.isNotEmpty()) add(folder(LIKED, "Liked", drawableUri(R.drawable.favorite), MediaMetadata.MEDIA_TYPE_PLAYLIST, "${liked.size} episodes"))
                    val downloaded = library.downloaded()
                    if (downloaded.isNotEmpty()) {
                        add(folder(DOWNLOADED, "Downloaded", drawableUri(R.drawable.download), MediaMetadata.MEDIA_TYPE_PLAYLIST, "${downloaded.size} episodes"))
                    }
                    library.playlists().forEach { playlist ->
                        add(
                            folder(
                                "$PLAYLIST_PREFIX${playlist.id}",
                                playlist.name,
                                AutoArtworkProvider.artworkUri(context, playlist.imageUrl) ?: drawableUri(R.drawable.queue_music),
                                MediaMetadata.MEDIA_TYPE_PLAYLIST,
                                "${playlist.episodeCount} episodes",
                            ),
                        )
                    }
                }

                parentId == ALBUMS -> library.albums().map { album ->
                    folder(
                        "$ALBUM_PREFIX${Uri.encode(album.name)}",
                        album.name,
                        AutoArtworkProvider.artworkUri(context, album.imageUrl) ?: drawableUri(R.drawable.album),
                        MediaMetadata.MEDIA_TYPE_ALBUM,
                        "${album.episodes.size} episodes",
                    )
                }

                else -> episodesOf(parentId).map { episodeItem(parentId, it) }
            }

        /** The episodes a browsable folder lists, which are also what's queued when one of
         * them is played. */
        private suspend fun episodesOf(parentId: String): List<Map<String, Any>> =
            when {
                parentId == LIKED -> library.liked()
                parentId == DOWNLOADED -> library.downloaded()
                parentId.startsWith(PLAYLIST_PREFIX) -> library.playlistEpisodes(parentId.removePrefix(PLAYLIST_PREFIX))
                parentId.startsWith(ALBUM_PREFIX) -> {
                    val name = Uri.decode(parentId.removePrefix(ALBUM_PREFIX))
                    library.albums().firstOrNull { it.name == name }?.episodes.orEmpty()
                }
                else -> emptyList()
            }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            scope.future(Dispatchers.IO) {
                val parsed = parseEpisodeId(mediaId)
                val episode = parsed?.let { (parent, id) -> episodesOf(parent).firstOrNull { it["id"] == id } }
                if (parsed != null && episode != null) {
                    LibraryResult.ofItem(episodeItem(parsed.first, episode), null)
                } else {
                    LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                }
            }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> =
            scope.future(Dispatchers.IO) {
                val (episodes, albums) = runCatching { library.search(query) }.getOrDefault(emptyList<Pair<AutoAlbum, Int>>() to emptyList())
                val episodeParams = Bundle().apply { putString(EXTRA_GROUP_TITLE, "Episodes") }
                val albumParams = Bundle().apply { putString(EXTRA_GROUP_TITLE, "Albums") }
                val results =
                    episodes.map { (album, index) ->
                        episodeItem("$ALBUM_PREFIX${Uri.encode(album.name)}", album.episodes[index], episodeParams)
                    } + albums.map { album ->
                        folder(
                            "$ALBUM_PREFIX${Uri.encode(album.name)}",
                            album.name,
                            AutoArtworkProvider.artworkUri(context, album.imageUrl) ?: drawableUri(R.drawable.album),
                            MediaMetadata.MEDIA_TYPE_ALBUM,
                            "${album.episodes.size} episodes",
                            extras = albumParams,
                        )
                    }
                searchResults[query] = results
                session.notifySearchResultChanged(browser, query, results.size, params)
                LibraryResult.ofVoid()
            }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: MediaLibraryService.LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            Futures.immediateFuture(LibraryResult.ofItemList(paged(searchResults[query].orEmpty(), page, pageSize), params))

        /**
         * Playing something: an episode or Random episode picked in Android Auto, or a voice
         * request, which arrives as an item with only a search query ("play The Vault on
         * Odyssium", or no query at all for "play Odyssium"). Either way the whole list is
         * queued, starting at the one asked for.
         */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            scope.future(Dispatchers.IO) {
                val nothing = MediaSession.MediaItemsWithStartPosition(emptyList(), 0, C.TIME_UNSET)
                val first = mediaItems.firstOrNull() ?: return@future nothing
                val playable = runCatching { resolve(first) }.getOrNull()
                if (playable == null) {
                    // Already playable items (e.g. the app's own queue handed back) pass through.
                    return@future if (mediaItems.all { it.localConfiguration != null }) {
                        MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs)
                    } else {
                        nothing
                    }
                }
                val status = OdysseyQueue(context, playable.episodes, playable.index).getInitialStatus()
                MediaSession.MediaItemsWithStartPosition(status.items, status.mediaItemIndex, C.TIME_UNSET)
            }

        /** Play pressed with nothing queued (and no saved queue to restore), e.g. "play
         * Odyssium" or Android Auto's play button on a fresh start: a random episode. */
        @OptIn(UnstableApi::class)
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            scope.future(Dispatchers.IO) {
                val playable = runCatching { library.random() }.getOrNull()
                    ?: throw UnsupportedOperationException("Nothing to play yet")
                val status = OdysseyQueue(context, playable.episodes, playable.index).getInitialStatus()
                MediaSession.MediaItemsWithStartPosition(status.items, status.mediaItemIndex, C.TIME_UNSET)
            }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            scope.future(Dispatchers.IO) {
                mediaItems.flatMap { item ->
                    if (item.localConfiguration != null) return@flatMap listOf(item)
                    val playable = runCatching { resolve(item) }.getOrNull() ?: return@flatMap emptyList()
                    // Adding (rather than playing) adds just the one asked for.
                    val episode = playable.episodes.getOrNull(playable.index) ?: return@flatMap emptyList()
                    OdysseyQueue(context, listOf(episode), 0).getInitialStatus().items
                }.toMutableList()
            }

        /** What [item] asks to play: a voice search, Random episode, or an episode in a list. */
        private suspend fun resolve(item: MediaItem): AutoPlayable? {
            val searchQuery = item.requestMetadata.searchQuery
            if (searchQuery != null || item.mediaId.isEmpty()) return library.resolveVoiceQuery(searchQuery.orEmpty())
            if (item.mediaId == RANDOM) return library.random()
            parseEpisodeId(item.mediaId)?.let { (parent, id) ->
                val episodes = episodesOf(parent)
                val index = episodes.indexOfFirst { it["id"] == id }
                if (index >= 0) return AutoPlayable(parent, episodes, index)
            }
            // A bare content id (an earlier session's queue, a "recent" tile): its album.
            library.albums().forEach { album ->
                val index = album.episodes.indexOfFirst { it["id"] == item.mediaId }
                if (index >= 0) return AutoPlayable(album.name, album.episodes, index)
            }
            return null
        }

        private fun episodeItem(parentId: String, episode: Map<String, Any>, extras: Bundle? = null): MediaItem {
            val id = episode["id"] as? String ?: ""
            val art = (episode["image_medium"] as? String)?.takeIf { it.isNotBlank() }
                ?: (episode["image_large"] as? String)
            return MediaItem.Builder()
                .setMediaId("$EPISODE_PREFIX$parentId$SEPARATOR$id")
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(episode["name"] as? String)
                        .setSubtitle(episode["album_name"] as? String)
                        .setArtist(episode["album_name"] as? String)
                        .setArtworkUri(AutoArtworkProvider.artworkUri(context, art))
                        .setIsPlayable(true)
                        .setIsBrowsable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                        .apply { if (extras != null) setExtras(extras) }
                        .build(),
                ).build()
        }

        private fun parseEpisodeId(mediaId: String): Pair<String, String>? {
            if (!mediaId.startsWith(EPISODE_PREFIX)) return null
            val rest = mediaId.removePrefix(EPISODE_PREFIX)
            val split = rest.lastIndexOf(SEPARATOR)
            if (split < 0) return null
            return rest.substring(0, split) to rest.substring(split + SEPARATOR.length)
        }

        private fun folder(
            id: String,
            title: String,
            iconUri: Uri?,
            mediaType: Int,
            subtitle: String? = null,
            childStyle: Int? = null,
            extras: Bundle? = null,
        ) = MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setArtworkUri(iconUri)
                    .setIsPlayable(false)
                    .setIsBrowsable(true)
                    .setMediaType(mediaType)
                    .setExtras(
                        (extras ?: Bundle()).apply {
                            if (childStyle != null) putInt(EXTRA_STYLE_BROWSABLE, childStyle)
                        },
                    )
                    .build(),
            ).build()

        private fun drawableUri(
            @DrawableRes id: Int,
        ) = Uri.Builder()
            .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
            .authority(context.resources.getResourcePackageName(id))
            .appendPath(context.resources.getResourceTypeName(id))
            .appendPath(context.resources.getResourceEntryName(id))
            .build()

        private fun <T : Any> paged(items: List<T>, page: Int, pageSize: Int): ImmutableList<T> {
            if (pageSize <= 0 || pageSize == Int.MAX_VALUE) return ImmutableList.copyOf(items)
            val from = (page.toLong() * pageSize).coerceAtMost(items.size.toLong()).toInt()
            val to = (from + pageSize).coerceAtMost(items.size)
            return ImmutableList.copyOf(items.subList(from, to))
        }

        private companion object {
            const val ROOT = "root"
            const val LIBRARY = "library"
            const val ALBUMS = "albums"
            const val RANDOM = "random"
            const val LIKED = "liked"
            const val DOWNLOADED = "downloaded"
            const val PLAYLIST_PREFIX = "playlist/"
            const val ALBUM_PREFIX = "album/"
            const val EPISODE_PREFIX = "episode|"
            const val SEPARATOR = "|"

            // Android Auto's browse hints (androidx.media.utils.MediaConstants).
            const val EXTRA_SEARCH_SUPPORTED = "android.media.browse.SEARCH_SUPPORTED"
            const val EXTRA_STYLE_BROWSABLE = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
            const val EXTRA_STYLE_PLAYABLE = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
            const val EXTRA_GROUP_TITLE = "android.media.browse.CONTENT_STYLE_GROUP_TITLE_HINT"
            const val STYLE_LIST = 1
            const val STYLE_GRID = 2
        }
    }
