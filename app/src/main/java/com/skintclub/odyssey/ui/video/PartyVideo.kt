package com.skintclub.odyssey.ui.video

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.skintclub.odyssey.playback.MusicService
import com.skintclub.odyssey.playback.MusicService.MusicBinder
import com.skintclub.odyssey.ui.theme.InnerTuneTheme

/** The video a party is watching. [player] is the audio player's controls, so they go through
 * the party: a guest's only pause this phone. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PartyVideo(
    player: Player,
    title: String?,
    isFullscreen: Boolean,
    onFullscreenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = remember {
        PlayerView(context).apply {
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            setShutterBackgroundColor(android.graphics.Color.BLACK)
        }
    }
    // The player only draws in one place, so going to fullscreen and back hands it over.
    LifecycleStartEffect(player) {
        view.player = player
        onStopOrDispose { view.player = null }
    }
    DisposableEffect(player) {
        view.keepScreenOn = player.isPlaying
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                view.keepScreenOn = isPlaying
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    Box(modifier.background(Color.Black)) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        VideoControls(
            player = player,
            title = title,
            isLoading = false,
            isFullscreen = isFullscreen,
            onFullscreenChange = onFullscreenChange,
            onClose = null,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** A party's video, fullscreen. Closes itself when the party moves on to something else. */
class PartyVideoActivity : ComponentActivity() {
    private var service by mutableStateOf<MusicService?>(null)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as? MusicBinder)?.service
        }

        override fun onServiceDisconnected(name: ComponentName?) = finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).run {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent {
            InnerTuneTheme(darkTheme = true, pureBlack = true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    service?.let { Fullscreen(it) }
                }
            }
        }
    }

    @Composable
    private fun Fullscreen(service: MusicService) {
        val watching by service.partyVideo.collectAsState()
        val error by service.partyFollower.error.collectAsState()
        val state by service.party.state.collectAsState()
        // The party's own page says what went wrong.
        LaunchedEffect(watching, error) { if (!watching || error != null) finish() }
        PartyVideo(
            player = service.controls,
            title = state.room?.currentTrack?.title,
            isFullscreen = true,
            onFullscreenChange = { finish() },
            modifier = Modifier.fillMaxSize(),
        )
    }

    override fun onStart() {
        super.onStart()
        bindService(Intent(this, MusicService::class.java), connection, Context.BIND_AUTO_CREATE)
    }

    override fun onStop() {
        unbindService(connection)
        super.onStop()
    }
}
