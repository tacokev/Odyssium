package com.skintclub.odyssey.playback

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.database.SQLException
import android.media.audiofx.AudioEffect
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Binder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.core.content.getSystemService
import androidx.datastore.preferences.core.edit
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Player.EVENT_POSITION_DISCONTINUITY
import androidx.media3.common.Player.EVENT_TIMELINE_CHANGED
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ONE
import androidx.media3.common.Player.STATE_IDLE
import androidx.media3.common.Timeline
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionToken
import com.skintclub.odyssey.MainActivity
import com.skintclub.odyssey.R
import com.skintclub.odyssey.club.AIOClient
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.constants.BluetoothSeekButtonsKey
import com.skintclub.odyssey.constants.RandomizerButtonsKey
import com.skintclub.odyssey.constants.*
import android.net.Uri
import com.skintclub.odyssey.playback.queues.chosenArtwork
import com.skintclub.odyssey.playback.queues.ODYSSEY_RADIO_MODE_URI_SCHEME
import com.skintclub.odyssey.playback.queues.EXTRA_EPISODE_ARTWORK
import com.skintclub.odyssey.playback.queues.EXTRA_ALBUM_ARTWORK
import com.skintclub.odyssey.constants.MediaSessionConstants.CommandSeekBack
import com.skintclub.odyssey.constants.MediaSessionConstants.CommandSeekForward
import com.skintclub.odyssey.constants.MediaSessionConstants.CommandToggleLike
import com.skintclub.odyssey.constants.MediaSessionConstants.CommandToggleRepeatMode
import com.skintclub.odyssey.constants.MediaSessionConstants.CommandToggleShuffle
import com.skintclub.odyssey.club.isSecretEpisodeId
import com.skintclub.odyssey.db.MusicDatabase
import com.skintclub.odyssey.discord.DiscordRpc
import com.skintclub.odyssey.discord.DiscordStatus
import com.skintclub.odyssey.db.entities.Event
import com.skintclub.odyssey.di.DownloadCache
import com.skintclub.odyssey.di.PlayerCache
import com.skintclub.odyssey.extensions.SilentHandler
import com.skintclub.odyssey.extensions.collect
import com.skintclub.odyssey.extensions.collectLatest
import com.skintclub.odyssey.extensions.currentMetadata
import com.skintclub.odyssey.extensions.mediaItems
import com.skintclub.odyssey.extensions.metadata
import com.skintclub.odyssey.extensions.toMediaItem
import com.skintclub.odyssey.models.PersistQueue
import com.skintclub.odyssey.party.PartyClient
import com.skintclub.odyssey.party.PartyFollower
import com.skintclub.odyssey.party.PartyMessage
import com.skintclub.odyssey.party.PartyPlayback
import com.skintclub.odyssey.party.PartyPlayer
import com.skintclub.odyssey.party.PartyTrack
import com.skintclub.odyssey.party.PartyVideos
import com.skintclub.odyssey.party.isPartyItem
import com.skintclub.odyssey.party.isPartyVideo
import com.skintclub.odyssey.party.PartySessionStore
import com.skintclub.odyssey.party.PartyStatus
import com.skintclub.odyssey.party.partyMediaItem
import com.skintclub.odyssey.party.partyTrack
import com.skintclub.odyssey.playback.queues.EmptyQueue
import com.skintclub.odyssey.playback.queues.ListQueue
import com.skintclub.odyssey.playback.queues.ODYSSEY_RADIO_URI_SCHEME
import com.skintclub.odyssey.playback.queues.Queue
import com.skintclub.odyssey.utils.CoilBitmapLoader
import com.skintclub.odyssey.utils.dataStore
import com.skintclub.odyssey.utils.get
import com.skintclub.odyssey.utils.reportException
import com.google.common.util.concurrent.MoreExecutors
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.IOException
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import timber.log.Timber
import javax.inject.Inject
import kotlin.math.min
import kotlin.math.pow
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@AndroidEntryPoint
class MusicService :
    MediaLibraryService(),
    Player.Listener,
    PlaybackStatsListener.Callback {
    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var mediaLibrarySessionCallback: MediaLibrarySessionCallback

    private var scope = CoroutineScope(Dispatchers.Main) + Job()
    private val binder = MusicBinder()
    private val clubClient by lazy { ClubClient(this) }

    private lateinit var connectivityManager: ConnectivityManager

    lateinit var randomizerButtons: RandomizerButtons
        private set

    private var currentQueue: Queue = EmptyQueue
    var queueTitle: String? = null

    val currentMediaMetadata = MutableStateFlow<com.skintclub.odyssey.models.MediaMetadata?>(null)

    // The item that already has a history entry for its current play-through.
    private var historyRecordedFor: String? = null

    private var discordEnabled = false
    private val discordHandler = Handler(Looper.getMainLooper())

    // Paused for a while: close the Discord connection rather than hold it open for nothing.
    private val discordIdle = Runnable { DiscordRpc.disconnect() }
    private val currentSong =
        currentMediaMetadata
            .flatMapLatest { mediaMetadata ->
                database.song(mediaMetadata?.id)
            }.stateIn(scope, SharingStarted.Lazily, null)
    private val currentFormat =
        currentMediaMetadata.flatMapLatest { mediaMetadata ->
            database.format(mediaMetadata?.id)
        }

    private val normalizeFactor = MutableStateFlow(1f)
    // Lazy: the settings can't be read while the service is being constructed, before it has a
    // context. That only worked when the app had opened them first; Android can start this
    // service on its own (media resumption, a Bluetooth play button...), and then it crashed.
    val playerVolume by lazy { MutableStateFlow(dataStore.get(PlayerVolumeKey, 1f).coerceIn(0f, 1f)) }

    lateinit var sleepTimer: SleepTimer

    private lateinit var episodeProgressSync: EpisodeProgressSync

    private val radioAdsStore by lazy { RadioAdsStore(this) }
    private lateinit var adSkipper: AdSkipper

    /** The ads in the playing episode that will be skipped. */
    val currentAds: StateFlow<List<RadioAds.Ad>> get() = adSkipper.currentAds

    @Inject
    @PlayerCache
    lateinit var playerCache: SimpleCache

    @Inject
    @DownloadCache
    lateinit var downloadCache: SimpleCache

    lateinit var player: ExoPlayer
    private lateinit var mediaSession: MediaLibrarySession

    private var isAudioEffectSessionOpened = false

    // Listening parties are followed from here, since playback outlives the activity.
    private val partyScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val partySessions by lazy { PartySessionStore(this) }
    // A free server that's asleep takes about a minute to wake up and answer.
    private val partySockets = OkHttpClient.Builder()
        .connectTimeout(90, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()
    val party = PartyClient(partyScope, partySockets, SystemClock::elapsedRealtime) { partySessions.save(it) }
    lateinit var partyFollower: PartyFollower
        private set

    /** [player] for anything a person presses: during a party, that goes to the party. */
    lateinit var controls: PartyPlayer
        private set

    /** Whether a party has the player, rather than this person's own queue. */
    private val _partyActive = MutableStateFlow(false)
    val partyActive: StateFlow<Boolean> = _partyActive.asStateFlow()

    private lateinit var partyVideos: PartyVideos

    /** Whether the player is on a party's video, so there's something to watch. */
    private val _partyVideo = MutableStateFlow(false)
    val partyVideo: StateFlow<Boolean> = _partyVideo.asStateFlow()
    private var ownPlayback: OwnPlayback? = null

    val automixItems = MutableStateFlow<List<MediaItem>>(emptyList())

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(this, { NOTIFICATION_ID }, CHANNEL_ID, R.string.music_player)
                .apply {
                    setSmallIcon(R.drawable.small_icon)
                },
        )
        player =
            ExoPlayer
                .Builder(this)
                .setMediaSourceFactory(createMediaSourceFactory())
                .setRenderersFactory(createRenderersFactory())
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setAudioAttributes(
                    AudioAttributes
                        .Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true,
                ).setSeekBackIncrementMs(10000)
                .setSeekForwardIncrementMs(10000)
                .build()
                .apply {
                    // The club's video content ("Play videos as audio") has its video track
                    // skipped entirely rather than decoded to nowhere. Only a party's videos
                    // are watched on this player (see setVideoEnabled).
                    trackSelectionParameters = trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                        .build()
                    addListener(this@MusicService)
                    sleepTimer = SleepTimer(scope, this) {
                        // A guest's only pauses this phone; the host's pauses the party, which
                        // would otherwise wait at the end for someone who's asleep.
                        controls.pause()
                    }
                    addListener(sleepTimer)
                    adSkipper = AdSkipper(this, downloadCache, playerCache, createDataSourceFactory(), radioAdsStore)
                    addListener(adSkipper)
                    addAnalyticsListener(PlaybackStatsListener(false, this@MusicService))
                }
        episodeProgressSync = EpisodeProgressSync(this, player, clubClient, ::keepsHistory) { scope }
        partyFollower = PartyFollower(player, party, partyScope, SystemClock::elapsedRealtime, partyPlayback)
        controls = PartyPlayer(player, party, partyFollower, partyActive, partyScope)
        party.notices.collect(partyScope, ::partyNotice)
        // Signing in is what it takes to hear an episode that couldn't be played.
        clubClient.isLoggedInFlow().distinctUntilChanged().collect(partyScope) { signedIn ->
            if (signedIn && partyFollower.error.value != null) partyFollower.retry()
        }
        // The host may be anywhere in the app when someone asks.
        party.state.map { it.joinRequests }.distinctUntilChanged().collect(partyScope, ::announceJoinRequests)
        mediaLibrarySessionCallback.apply {
            toggleLike = ::toggleLike
            toggleLibrary = ::toggleLibrary
        }
        randomizerButtons = RandomizerButtons(controls, OdysseyAutoLibrary(this, mediaLibrarySessionCallback.downloadUtil), { scope }, { _partyActive.value }, ::playQueue)
        mediaSession =
            MediaLibrarySession
                .Builder(
                    this,
                    HeadsetSeekButtons.wrap(this, randomizerButtons.sessionPlayer) { if (::mediaSession.isInitialized) mediaSession else null },
                    mediaLibrarySessionCallback,
                )
                .setSessionActivity(
                    PendingIntent.getActivity(
                        this,
                        0,
                        Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                ).setBitmapLoader(CoilBitmapLoader(this, scope))
                .build()
        player.repeatMode = dataStore.get(RepeatModeKey, REPEAT_MODE_OFF)

        // Keep a connected controller so that notification works
        val sessionToken = SessionToken(this, ComponentName(this, MusicService::class.java))
        val controllerFuture = MediaController.Builder(this, sessionToken).buildAsync()
        controllerFuture.addListener({ controllerFuture.get() }, MoreExecutors.directExecutor())

        connectivityManager = getSystemService()!!

        combine(playerVolume, normalizeFactor) { playerVolume, normalizeFactor ->
            playerVolume * normalizeFactor
        }.collectLatest(scope) {
            player.volume = it
        }

        playerVolume.debounce(1000).collect(scope) { volume ->
            dataStore.edit { settings ->
                settings[PlayerVolumeKey] = volume
            }
        }

        currentMediaMetadata.debounce(1000).collect(scope) {
            updateNotification()
        }

        // The notification's artwork follows "Episode cover": flipping it swaps the artwork on
        // everything already queued (only the metadata changes, so playback carries on).
        dataStore.data
            .map { it[PlayerEpisodeCoverKey] ?: false }
            .distinctUntilChanged()
            .collect(scope) { applyEpisodeCoverArtwork(it) }

        dataStore.data
            .map { it[BluetoothSeekButtonsKey] ?: false }
            .distinctUntilChanged()
            .collect(scope) {
                mediaLibrarySessionCallback.refreshNotificationCommands(mediaSession)
                updateNotification()
            }

        dataStore.data
            .map { it[RandomizerButtonsKey] ?: false }
            .distinctUntilChanged()
            .collect(scope) { randomizerButtons.setEnabled(it) }

        // Never during a party: it would run ahead of everyone.
        combine(dataStore.data.map { it[SkipSilenceKey] ?: false }, _partyActive) { skip, inParty -> skip && !inParty }
            .distinctUntilChanged()
            .collectLatest(scope) {
                player.skipSilenceEnabled = it
            }

        // Never during a party: each phone skipping by itself would put it out of step.
        combine(dataStore.data.map { it[SkipAdsKey] ?: true }, _partyActive) { skip, inParty -> skip && !inParty }
            .distinctUntilChanged()
            .collect(scope) { adSkipper.enabled = it }

        dataStore.data
            .map { it[SkipAdsKey] ?: true }
            .distinctUntilChanged()
            .collectLatest(scope) { enabled ->
                if (!enabled) return@collectLatest
                try {
                    adSkipper.radioAds = radioAdsStore.radioAds()
                    if (radioAdsStore.update()) adSkipper.radioAds = radioAdsStore.radioAds()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Couldn't update the radio ad timestamps")
                }
            }

        DiscordRpc.init(this)
        combine(
            dataStore.data.map { it[DiscordPresenceKey] ?: false }.distinctUntilChanged(),
            DiscordRpc.signedIn,
        ) { enabled, signedIn -> enabled && signedIn }
            .distinctUntilChanged()
            .collectLatest(scope) { enabled ->
                discordEnabled = enabled
                if (enabled) {
                    updateDiscordStatus()
                } else {
                    discordHandler.removeCallbacks(discordIdle)
                    DiscordRpc.disconnect()
                }
            }

        combine(
            currentFormat,
            dataStore.data
                .map { it[AudioNormalizationKey] ?: true }
                .distinctUntilChanged(),
        ) { format, normalizeAudio ->
            format to normalizeAudio
        }.collectLatest(scope) { (format, normalizeAudio) ->
            normalizeFactor.value =
                if (normalizeAudio && format?.loudnessDb != null) {
                    min(10f.pow(-format.loudnessDb.toFloat() / 20), 1f)
                } else {
                    1f
                }
        }

        if (dataStore.get(PersistentQueueKey, true)) {
            runCatching {
                filesDir.resolve(PERSISTENT_QUEUE_FILE).inputStream().use { fis ->
                    ObjectInputStream(fis).use { oos ->
                        oos.readObject() as PersistQueue
                    }
                }
            }.onSuccess { queue ->
                playQueue(
                    queue =
                        ListQueue(
                            title = queue.title,
                            items = queue.items.map { it.toMediaItem().followingRadioMode(this) },
                            startIndex = queue.mediaItemIndex,
                            position = queue.position,
                        ),
                    playWhenReady = false,
                )
            }
            runCatching {
                filesDir.resolve(PERSISTENT_AUTOMIX_FILE).inputStream().use { fis ->
                    ObjectInputStream(fis).use { oos ->
                        oos.readObject() as PersistQueue
                    }
                }
            }.onSuccess { queue ->
                automixItems.value = queue.items.map { it.toMediaItem() }
            }
        }

        // Save queue periodically to prevent queue loss from crash or force kill
        scope.launch {
            while (isActive) {
                delay(30.seconds)
                if (dataStore.get(PersistentQueueKey, true)) {
                    saveQueueToDisk()
                }
            }
        }
    }

    private fun updateNotification() {
        // With "Bluetooth buttons seek" on, the lock screen has no skip buttons (see
        // HeadsetSeekButtons.notificationPlayerCommands), so rewind / fast forward lead instead.
        val seekButtons =
            if (HeadsetSeekButtons.enabled(this)) {
                listOf(
                    CommandButton
                        .Builder()
                        .setDisplayName(getString(R.string.bluetooth_rewind))
                        .setIconResId(R.drawable.replay)
                        .setSessionCommand(CommandSeekBack)
                        .build(),
                    CommandButton
                        .Builder()
                        .setDisplayName(getString(R.string.bluetooth_fast_forward))
                        .setIconResId(R.drawable.fast_forward)
                        .setSessionCommand(CommandSeekForward)
                        .build(),
                )
            } else {
                emptyList()
            }
        mediaSession.setCustomLayout(
            seekButtons + listOf(
                CommandButton
                    .Builder()
                    .setDisplayName(
                        getString(
                            if (currentSong.value?.song?.liked ==
                                true
                            ) {
                                R.string.action_remove_like
                            } else {
                                R.string.action_like
                            },
                        ),
                    ).setIconResId(if (currentSong.value?.song?.liked == true) R.drawable.favorite else R.drawable.favorite_border)
                    .setSessionCommand(CommandToggleLike)
                    .setEnabled(currentSong.value != null)
                    .build(),
                CommandButton
                    .Builder()
                    .setDisplayName(
                        getString(
                            when (player.repeatMode) {
                                REPEAT_MODE_OFF -> R.string.repeat_mode_off
                                REPEAT_MODE_ONE -> R.string.repeat_mode_one
                                REPEAT_MODE_ALL -> R.string.repeat_mode_all
                                else -> throw IllegalStateException()
                            },
                        ),
                    ).setIconResId(
                        when (player.repeatMode) {
                            REPEAT_MODE_OFF -> R.drawable.repeat
                            REPEAT_MODE_ONE -> R.drawable.repeat_one_on
                            REPEAT_MODE_ALL -> R.drawable.repeat_on
                            else -> throw IllegalStateException()
                        },
                    ).setSessionCommand(CommandToggleRepeatMode)
                    .build(),
                CommandButton
                    .Builder()
                    .setDisplayName(getString(if (player.shuffleModeEnabled) R.string.action_shuffle_off else R.string.action_shuffle_on))
                    .setIconResId(if (player.shuffleModeEnabled) R.drawable.shuffle_on else R.drawable.shuffle)
                    .setSessionCommand(CommandToggleShuffle)
                    .build(),
            ),
        )
    }

    fun playQueue(
        queue: Queue,
        playWhenReady: Boolean = true,
    ): Job {
        if (!scope.isActive) scope = CoroutineScope(Dispatchers.Main) + Job()
        currentQueue = queue
        queueTitle = null
        player.shuffleModeEnabled = false
        if (queue.preloadItem != null) {
            player.setMediaItem(queue.preloadItem!!.toMediaItem().followingRadioMode(this))
            player.prepare()
            player.playWhenReady = playWhenReady
        }
        return scope.launch(SilentHandler) {
            val initialStatus =
                withContext(Dispatchers.IO) {
                    queue.getInitialStatus()
                }
            if (queue.preloadItem != null && player.playbackState == STATE_IDLE) return@launch
            if (initialStatus.title != null) {
                queueTitle = initialStatus.title
            }
            if (initialStatus.items.isEmpty()) return@launch
            if (queue.preloadItem != null) {
                player.addMediaItems(0, initialStatus.items.subList(0, initialStatus.mediaItemIndex))
                player.addMediaItems(initialStatus.items.subList(initialStatus.mediaItemIndex + 1, initialStatus.items.size))
            } else {
                player.setMediaItems(
                    initialStatus.items,
                    if (initialStatus.mediaItemIndex >
                        0
                    ) {
                        initialStatus.mediaItemIndex
                    } else {
                        0
                    },
                    initialStatus.position,
                )
                player.prepare()
                player.playWhenReady = playWhenReady
            }
        }
    }

    /** What was on the player before a party, to put back afterwards. */
    private class OwnPlayback(
        var items: List<MediaItem>,
        val index: Int,
        val position: Long,
        val queue: Queue,
        val title: String?,
        val shuffle: Boolean,
        val parameters: PlaybackParameters,
    )

    private val partyPlayback = object : PartyPlayback {
        override suspend fun itemFor(track: PartyTrack): MediaItem {
            val item = partyMediaItem(clubClient, partyVideos, track)
            setVideoEnabled(item.isPartyVideo)
            if (item.isPartyVideo) return item
            // A finished download is what plays, and Radio Mode's isn't timed like the club version.
            if (item.localConfiguration?.uri?.scheme != ODYSSEY_RADIO_URI_SCHEME &&
                isFullyCached(track.id, downloadCache) &&
                playingSourceFile(track.id, downloadCache, playerCache)?.let(::isRadioFile) == true
            ) {
                throw IOException("You downloaded the radio version of this episode. Delete the download to hear it with the party.")
            }
            return item
        }

        override fun takeOver() {
            if (dataStore.get(PersistentQueueKey, true)) saveQueueToDisk()
            ownPlayback = OwnPlayback(
                items = player.mediaItems.toList(), // A copy: it is a view of the player.
                index = player.currentMediaItemIndex,
                position = player.currentPosition,
                queue = currentQueue,
                title = queueTitle,
                shuffle = player.shuffleModeEnabled,
                parameters = player.playbackParameters,
            )
            _partyActive.value = true
            // Nothing of the old queue's may be added after the party's episode, and what
            // follows it is up to the host, whatever the repeat mode.
            currentQueue = EmptyQueue
            queueTitle = null
            player.shuffleModeEnabled = false
            player.pauseAtEndOfMediaItems = true
        }

        override fun release(replaced: Boolean) {
            player.pauseAtEndOfMediaItems = false
            setVideoEnabled(false)
            _partyActive.value = false
            val own = ownPlayback ?: return
            ownPlayback = null
            player.playbackParameters = own.parameters
            if (replaced) return
            if (own.items.isEmpty()) {
                player.stop()
                player.clearMediaItems()
                return
            }
            currentQueue = own.queue
            queueTitle = own.title
            // Straight over the party's episode: clearing that first, all in one go, crashes
            // ExoPlayer's PlaybackStatsListener.
            player.setMediaItems(own.items, own.index, own.position)
            player.shuffleModeEnabled = own.shuffle
            player.prepare()
        }

        override fun stopsAtEnd() = sleepTimer.pauseWhenSongEnd

        override fun discard(id: String) {
            partyScope.launch(Dispatchers.IO) { runCatching { playerCache.removeResource(id) }.onFailure { Timber.w(it) } }
        }
    }

    private fun setVideoEnabled(enabled: Boolean) {
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
            .build()
    }

    /** Whether [item] goes in the listen history, and has its progress kept. A party's video
     * doesn't, as videos don't outside one either. */
    private fun keepsHistory(item: MediaItem): Boolean =
        !item.isPartyItem || (!item.isPartyVideo && dataStore.get(PartyHistoryKey, true))

    fun clearAutomix() {
        filesDir.resolve(PERSISTENT_QUEUE_FILE).delete()
        automixItems.value = emptyList()
    }

    fun partyNotice(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private var announcedRequests = emptySet<String>()

    private fun announceJoinRequests(requests: List<PartyMessage.JoinRequest>) {
        requests.filter { it.userId !in announcedRequests }.forEach { partyNotice("${it.username} wants to join the party.") }
        announcedRequests = requests.mapTo(mutableSetOf()) { it.userId }
    }

    /** Goes back to the party the app was closed during, if there was one. Only when the app is
     * opened: this service can also be started by a car or a watch just looking around. */
    fun resumeParty() {
        if (party.state.value.status == PartyStatus.IDLE) partySessions.load()?.let(party::resume)
    }

    /** Adds the episode or video [id] to the party, or for a guest, suggests it to the host. */
    fun addToParty(id: String) {
        partyScope.launch {
            val track = try {
                partyTrack(clubClient, id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Couldn't look up $id for the party")
                partyNotice("Couldn't find that episode.")
                return@launch
            }
            val state = party.state.value
            val room = state.room ?: return@launch
            if (track.id == room.currentTrack?.id || room.queue.any { it.id == track.id }) {
                partyNotice("That episode is already playing or queued.")
                return@launch
            }
            party.add(track)
            partyNotice(if (state.isHost) "Added “${track.title}” to the party." else "Sent “${track.title}” to the host.")
        }
    }

    /** During a party, "Play next" and "Add to queue" are for this person's own queue, which
     * comes back afterwards. */
    private fun addToOwnQueue(items: List<MediaItem>, next: Boolean): Boolean {
        val own = ownPlayback ?: return false
        val at = if (next && own.items.isNotEmpty()) own.index + 1 else own.items.size
        own.items = own.items.take(at) + items.map { it.followingRadioMode(this) } + own.items.drop(at)
        Toast.makeText(this, "Added to your own queue, for after the party", Toast.LENGTH_SHORT).show()
        return true
    }

    fun playNext(items: List<MediaItem>) {
        if (addToOwnQueue(items, next = true)) return
        player.addMediaItems(if (player.mediaItemCount == 0) 0 else player.currentMediaItemIndex + 1, items.map { it.followingRadioMode(this) })
        player.prepare()
    }

    fun addToQueue(items: List<MediaItem>) {
        if (addToOwnQueue(items, next = false)) return
        player.addMediaItems(items.map { it.followingRadioMode(this) })
        player.prepare()
    }

    private fun toggleLibrary() {
        database.query {
            currentSong.value?.let {
                update(it.song.toggleLibrary())
            }
        }
    }

    fun toggleLike() {
        database.query {
            currentSong.value?.let {
                update(it.song.toggleLike())
            }
        }
    }

    private fun openAudioEffectSession() {
        if (isAudioEffectSessionOpened) return
        isAudioEffectSessionOpened = true
        sendBroadcast(
            Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            },
        )
    }

    private fun closeAudioEffectSession() {
        if (!isAudioEffectSessionOpened) return
        isAudioEffectSessionOpened = false
        sendBroadcast(
            Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            },
        )
    }

    private fun applyEpisodeCoverArtwork(useEpisodeCover: Boolean) {
        for (index in 0 until player.mediaItemCount) {
            val item = player.getMediaItemAt(index)
            val extras = item.mediaMetadata.extras ?: continue
            if (!extras.containsKey(EXTRA_ALBUM_ARTWORK)) continue
            val wanted = chosenArtwork(extras.getString(EXTRA_ALBUM_ARTWORK), extras.getString(EXTRA_EPISODE_ARTWORK), useEpisodeCover)
            if (wanted == item.mediaMetadata.artworkUri?.toString()) continue
            player.replaceMediaItem(
                index,
                item.buildUpon()
                    .setMediaMetadata(item.mediaMetadata.buildUpon().setArtworkUri(wanted?.let(Uri::parse)).build())
                    .build(),
            )
        }
    }

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        // Auto load more songs
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT &&
            player.playbackState != STATE_IDLE &&
            player.mediaItemCount - player.currentMediaItemIndex <= 5 &&
            currentQueue.hasNextPage()
        ) {
            scope.launch(SilentHandler) {
                val mediaItems = currentQueue.nextPage()
                if (player.playbackState != STATE_IDLE) {
                    player.addMediaItems(mediaItems)
                }
            }
        }
    }

    override fun onPlaybackStateChanged(
        @Player.State playbackState: Int,
    ) {
        if (playbackState == Player.STATE_READY) streamRetry = null
        if (playbackState == STATE_IDLE) {
            currentQueue = EmptyQueue
            player.shuffleModeEnabled = false
            queueTitle = null
        }
    }

    override fun onEvents(
        player: Player,
        events: Player.Events,
    ) {
        if (events.containsAny(Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED)) {
            val isBufferingOrReady = player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
            if (isBufferingOrReady && player.playWhenReady) {
                openAudioEffectSession()
            } else {
                closeAudioEffectSession()
            }
        }
        if (events.containsAny(EVENT_TIMELINE_CHANGED, EVENT_POSITION_DISCONTINUITY)) {
            currentMediaMetadata.value = player.currentMetadata
        }
        if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) historyRecordedFor = null
        _partyVideo.value = player.currentMediaItem?.isPartyVideo == true
        if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION) && player.isPlaying) {
            recordHistory()
        }
        if (events.containsAny(
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                EVENT_POSITION_DISCONTINUITY,
                EVENT_TIMELINE_CHANGED,
            )
        ) {
            updateDiscordStatus()
        }
    }

    /** Shows the current episode as the Discord status while listening (playing, or buffering on
     * the way to it), and clears it when paused or stopped. */
    private fun updateDiscordStatus() {
        if (!discordEnabled) return
        val metadata = player.currentMetadata
        val listening = metadata != null && player.playWhenReady &&
            (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING)
        if (!listening) {
            DiscordRpc.show(null)
            discordHandler.removeCallbacks(discordIdle)
            discordHandler.postDelayed(discordIdle, DISCORD_IDLE_MS)
            return
        }
        discordHandler.removeCallbacks(discordIdle)
        DiscordRpc.start()
        // A secret episode stays secret: no title, album or artwork of its own.
        val secret = isSecretEpisodeId(metadata!!.id)
        val start = System.currentTimeMillis() - player.currentPosition
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
        DiscordRpc.show(
            DiscordStatus(
                title = if (secret) "Secret Episode" else metadata.title,
                subtitle = "Adventures in Odyssey",
                imageUrl = metadata.thumbnailUrl?.takeIf { !secret && it.startsWith("https://") },
                imageText = if (secret) null else metadata.album?.title ?: metadata.artists.firstOrNull()?.name,
                startMs = start,
                endMs = duration?.let { start + it },
            ),
        )
    }

    /** Adds the current item to listen history as soon as it starts playing. */
    private fun recordHistory() {
        val metadata = player.currentMetadata ?: return
        if (historyRecordedFor == metadata.id || player.currentMediaItem?.let(::keepsHistory) == false) return
        historyRecordedFor = metadata.id
        if (dataStore.get(PauseListenHistoryKey, false)) return
        val viewerId = dataStore[ClubViewerIdKey]
        database.query {
            // Events reference the song table, so the item has to exist there first.
            insert(metadata)
            try {
                insert(
                    Event(
                        songId = metadata.id,
                        timestamp = LocalDateTime.now(),
                        playTime = 0,
                        viewerId = viewerId,
                    ),
                )
            } catch (_: SQLException) {
            }
        }
    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        updateNotification()
        if (shuffleModeEnabled) {
            // Always put current playing item at first
            val shuffledIndices = IntArray(player.mediaItemCount) { it }
            shuffledIndices.shuffle()
            shuffledIndices[shuffledIndices.indexOf(player.currentMediaItemIndex)] = shuffledIndices[0]
            shuffledIndices[0] = player.currentMediaItemIndex
            player.setShuffleOrder(DefaultShuffleOrder(shuffledIndices, System.currentTimeMillis()))
        }
    }

    override fun onRepeatModeChanged(repeatMode: Int) {
        updateNotification()
        scope.launch {
            dataStore.edit { settings ->
                settings[RepeatModeKey] = repeatMode
            }
        }
    }

    /** The media item that's been retried after failing to load, and how many times, so a
     * genuinely broken episode falls through to normal error handling instead of retrying
     * forever. Cleared once anything plays, so a cookie that expires again much later still
     * gets its retries. */
    private var streamRetry: Pair<String, Int>? = null
    private var streamRetryJob: Job? = null

    /**
     * Reloads the current episode with fresh stream URLs when it failed to load for a reason a
     * retry can fix, up to [MAX_STREAM_RETRIES] times: once right away, then once more after
     * [STREAM_RETRY_DELAY_MS]. Re-preparing sends the request back through
     * [resolveOdysseyDataSpec], which fetches a new signed cookie or content-request URL.
     *
     * Retried: the CDN's 403 (an expired or revoked cookie, or none at all because fetching one
     * failed - see withSignedCookie), a 401, a failure to resolve a content-request URL, and
     * connection failures or timeouts.
     */
    private fun retryStream(error: PlaybackException): Boolean {
        if (!isRetryableStreamError(error)) return false
        val mediaId = player.currentMediaItem?.mediaId ?: return false
        val attempts = streamRetry?.takeIf { it.first == mediaId }?.second ?: 0
        if (attempts >= MAX_STREAM_RETRIES) {
            Timber.w("MusicService: giving up on $mediaId after $attempts retries")
            return false
        }
        streamRetry = mediaId to attempts + 1
        ClubClient.invalidateSignedUrls()
        val delayMs = if (attempts == 0) 0L else STREAM_RETRY_DELAY_MS
        Timber.i("MusicService: retrying $mediaId (attempt ${attempts + 1}) in ${delayMs}ms with fresh stream URLs")
        streamRetryJob?.cancel()
        streamRetryJob = scope.launch {
            delay(delayMs)
            // Unless the user has moved on or restarted it themselves in the meantime.
            if (player.currentMediaItem?.mediaId == mediaId && player.playbackState == STATE_IDLE) {
                player.prepare()
            }
        }
        return true
    }

    private fun isRetryableStreamError(error: PlaybackException): Boolean {
        val httpError = error.causes().filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        if (httpError != null) {
            return httpError.responseCode in setOf(401, 403) && httpError.dataSpec.uri.host == ODYSSEY_MEDIA_HOST
        }
        return error.errorCode in setOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            // What resolveOdysseyDataSpec's own IOException (e.g. "Couldn't resolve a download
            // URL") becomes.
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        )
    }

    /** Logs why playback failed, with the HTTP status and the URL (minus the signed cookie's
     * query, which is a credential) when there is one, so a "won't load" report comes with
     * something to go on. */
    private fun logPlaybackError(error: PlaybackException) {
        val httpError = error.causes().filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        val detail = if (httpError != null) {
            val uri = httpError.dataSpec.uri
            " - HTTP ${httpError.responseCode} from ${uri.host}${uri.path}"
        } else {
            ""
        }
        Timber.e(
            "MusicService: playback error ${error.errorCodeName} for ${player.currentMediaItem?.mediaId}$detail; " +
                "causes: ${error.causes().drop(1).joinToString(" <- ") { it.javaClass.simpleName + ": " + it.message?.substringBefore('?') }}",
        )
    }

    /** This exception and everything it was caused by, outermost first. */
    private fun Throwable.causes(): List<Throwable> = generateSequence(this) { it.cause }.take(10).toList()

    private var refetchJob: Job? = null

    /** Fetches the current episode again, for when it stalls or won't load, or Radio Mode or the
     * login has changed: as the version it would be if it was queued now ([asQueuedNow]), from a
     * fresh URL, and without what was streamed of it before. A finished download is still what
     * plays. Carries on at the same position with the same play/pause state. */
    fun refetchCurrent() {
        val index = player.currentMediaItemIndex
        val old = player.currentMediaItem ?: return
        val item = old.asQueuedNow(this)
        // A promo is only a clip, so a position in it means nothing in the episode, or the reverse.
        val position = if (item != old && (item.isPromoItem() || old.isPromoItem())) 0 else player.currentPosition
        streamRetry = null
        streamRetryJob?.cancel()
        refetchJob?.cancel()
        ClubClient.invalidateSignedUrls()
        AIOClient.invalidateSignedUrls()
        if (_partyActive.value) {
            partyFollower.retry()
            return
        }

        // Stopping clears these, as it's also how the player is closed.
        val queue = currentQueue
        val title = queueTitle
        val shuffle = player.shuffleModeEnabled
        player.stop()
        currentQueue = queue
        queueTitle = title
        player.shuffleModeEnabled = shuffle

        if (item != old) player.replaceMediaItem(index, item)
        player.seekTo(index, position)
        refetchJob = scope.launch {
            // Offline, what was streamed before is all there is to play.
            if (isOnline()) {
                // Lets the stopped player finish with the cache first.
                delay(REFETCH_CACHE_DELAY_MS)
                withContext(Dispatchers.IO) {
                    runCatching { playerCache.removeResource(item.localConfiguration?.customCacheKey ?: item.mediaId) }
                        .onFailure { Timber.w(it, "Couldn't drop the streamed audio of ${item.mediaId}") }
                }
            }
            // Unless the user has moved on in the meantime.
            if (player.currentMediaItem?.mediaId == item.mediaId && player.playbackState == STATE_IDLE) player.prepare()
        }
    }

    private fun isOnline(): Boolean {
        val connectivity = getSystemService<ConnectivityManager>() ?: return false
        return connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    override fun onPlayerError(error: PlaybackException) {
        logPlaybackError(error)
        val item = player.currentMediaItem
        if (item?.isPartyVideo == true) {
            // Its address doesn't last, so preparing it again as it is would fail again.
            if (partyVideos.shouldRetry(item.mediaId)) partyFollower.retry() else partyFollower.playbackFailed()
            return
        }
        if (retryStream(error)) return
        if (_partyActive.value) {
            // What plays next is up to the host.
            partyFollower.playbackFailed()
            return
        }
        if (dataStore.get(AutoSkipNextOnErrorKey, false) && player.hasNextMediaItem()) {
            player.seekToNext()
            player.prepare()
            player.playWhenReady = true
        }
    }

    private fun createCacheDataSource(): CacheDataSource.Factory =
        CacheDataSource
            .Factory()
            .setCache(downloadCache)
            .setUpstreamDataSourceFactory(
                CacheDataSource
                    .Factory()
                    .setCache(playerCache)
                    .setUpstreamDataSourceFactory(
                        recordingSourceFile(
                            playerCache,
                            odysseyNetworkDataSource(
                                DefaultDataSource.Factory(
                                    this,
                                    OkHttpDataSource.Factory(
                                        OkHttpClient
                                            .Builder()
                                            .build(),
                                    ).setUserAgent("Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"),
                                ),
                            ),
                        ),
                    ),
            ).setCacheWriteDataSinkFactory(null)
            .setFlags(FLAG_IGNORE_CACHE_ON_ERROR)

    private fun createDataSourceFactory(): DataSource.Factory {
        return ResolvingDataSource.Factory(createCacheDataSource()) { spec ->
            val keyed = withPlayingCacheKey(spec, downloadCache)
            // A radio version that's all here needs no URL, so it also plays offline.
            if (keyed.uri.scheme == ODYSSEY_RADIO_MODE_URI_SCHEME && isFullyCached(keyed.key!!, downloadCache, playerCache)) {
                return@Factory keyed
            }
            val dataSpec = resolveOdysseyDataSpec(clubClient, keyed)
            Timber.d("MusicService: DataSpec URI: ${dataSpec.uri}")
            dataSpec
        }
    }

    private fun createMediaSourceFactory() =
        PartyVideos(
            this,
            clubClient,
            downloadCache,
            episodes = DefaultMediaSourceFactory(
                createDataSourceFactory(),
                DefaultExtractorsFactory(),
            ),
        ).also { partyVideos = it }

    private fun createRenderersFactory() =
        object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ) = DefaultAudioSink
                .Builder(this@MusicService)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessorChain(OdysseyAudioProcessorChain())
                .build()
        }

    override fun onPlaybackStatsReady(
        eventTime: AnalyticsListener.EventTime,
        playbackStats: PlaybackStats,
    ) {
        val mediaItem = eventTime.timeline.getWindow(eventTime.windowIndex, Timeline.Window()).mediaItem

        if (playbackStats.totalPlayTimeMs > 0 && keepsHistory(mediaItem) && !dataStore.get(PauseListenHistoryKey, false)) {
            database.query {
                incrementTotalPlayTime(mediaItem.mediaId, playbackStats.totalPlayTimeMs)
                updateLatestEventPlayTime(mediaItem.mediaId, playbackStats.totalPlayTimeMs)
            }
        }
    }

    private fun saveQueueToDisk() {
        // The party's episode isn't this person's queue, which was saved when the party began.
        if (_partyActive.value) return
        if (player.playbackState == STATE_IDLE) {
            filesDir.resolve(PERSISTENT_AUTOMIX_FILE).delete()
            filesDir.resolve(PERSISTENT_QUEUE_FILE).delete()
            return
        }
        val persistQueue =
            PersistQueue(
                title = queueTitle,
                items = player.mediaItems.mapNotNull { it.metadata },
                mediaItemIndex = player.currentMediaItemIndex,
                position = player.currentPosition,
            )
        val persistAutomix =
            PersistQueue(
                title = "automix",
                items = automixItems.value.mapNotNull { it.metadata },
                mediaItemIndex = 0,
                position = 0,
            )
        runCatching {
            filesDir.resolve(PERSISTENT_QUEUE_FILE).outputStream().use { fos ->
                ObjectOutputStream(fos).use { oos ->
                    oos.writeObject(persistQueue)
                }
            }
        }.onFailure {
            reportException(it)
        }
        runCatching {
            filesDir.resolve(PERSISTENT_AUTOMIX_FILE).outputStream().use { fos ->
                ObjectOutputStream(fos).use { oos ->
                    oos.writeObject(persistAutomix)
                }
            }
        }.onFailure {
            reportException(it)
        }
    }

    override fun onDestroy() {
        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk()
        }
        discordHandler.removeCallbacks(discordIdle)
        DiscordRpc.disconnect()
        party.leave()
        partyScope.cancel()
        mediaSession.release()
        player.removeListener(this)
        player.removeListener(sleepTimer)
        adSkipper.release()
        player.removeListener(partyFollower)
        player.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = super.onBind(intent) ?: binder

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        stopSelf()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = mediaSession

    inner class MusicBinder : Binder() {
        val service: MusicService
            get() = this@MusicService
    }

    companion object {
        /** See [retryStream]. */
        private const val MAX_STREAM_RETRIES = 2
        private const val STREAM_RETRY_DELAY_MS = 2_000L

        /** See [refetchCurrent]. */
        private const val REFETCH_CACHE_DELAY_MS = 200L

        /** How long paused before the Discord connection is closed. */
        private const val DISCORD_IDLE_MS = 5 * 60_000L

        const val ROOT = "root"
        const val SONG = "song"
        const val ARTIST = "artist"
        const val ALBUM = "album"
        const val PLAYLIST = "playlist"

        const val CHANNEL_ID = "music_channel_01"
        const val NOTIFICATION_ID = 888
        const val PERSISTENT_QUEUE_FILE = "persistent_queue.data"
        const val PERSISTENT_AUTOMIX_FILE = "persistent_automix.data"
    }
}
