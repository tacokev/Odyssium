package com.skintclub.odyssey.playback

import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import com.skintclub.odyssey.constants.BLUETOOTH_SEEK_DEFAULT_SECONDS
import com.skintclub.odyssey.constants.BLUETOOTH_SEEK_MAX_SECONDS
import com.skintclub.odyssey.constants.BLUETOOTH_SEEK_MIN_SECONDS
import com.skintclub.odyssey.constants.BluetoothFastForwardSecondsKey
import com.skintclub.odyssey.constants.BluetoothRewindSecondsKey
import com.skintclub.odyssey.constants.BluetoothSeekButtonsKey
import com.skintclub.odyssey.utils.dataStore
import com.skintclub.odyssey.utils.get

/**
 * AntennaPod's "hardware buttons seek" option: the next / previous buttons on Bluetooth (and
 * wired) headphones, speakers, car stereos and smartwatches jump forward or back within the
 * episode instead of skipping it. The app itself, its notification and lock screen controls,
 * Android Auto and the voice assistant still skip.
 *
 * Headphones send media key presses, which arrive through [handle]. Watch companion apps (the
 * Pebble app, for one) call the session's skip commands directly instead, which [wrap] catches.
 */
object HeadsetSeekButtons {
    /** Controllers whose skip commands keep skipping: they are on-screen buttons, not devices. */
    private val SKIPPING_PACKAGES = setOf(
        "com.android.systemui",
        "com.google.android.googlequicksearchbox",
        "com.google.android.projection.gearhead",
    )

    /** Returns true when the button press was handled here as a seek. */
    @OptIn(UnstableApi::class)
    fun handle(
        context: Context,
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        intent: Intent,
    ): Boolean {
        if (intent.action != Intent.ACTION_MEDIA_BUTTON) return false
        if (session.isMediaNotificationController(controller)) return false
        val event = keyEventOf(intent) ?: return false
        val forward = when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_NEXT -> true
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> false
            else -> return false
        }
        if (!enabled(context)) return false
        // Consume the release too, so the default handling never sees half a press.
        if (event.action == KeyEvent.ACTION_DOWN) seek(context, session.player, forward)
        return true
    }

    /**
     * The session's player, with next / previous from outside devices turned into seeks while
     * the setting is on. [session] is read per call, as the session is built around this player.
     */
    @OptIn(UnstableApi::class)
    fun wrap(
        context: Context,
        player: Player,
        session: () -> MediaSession?,
    ): Player = object : ForwardingPlayer(player) {
        private fun seeksInstead(): Boolean {
            val current = session() ?: return false
            val controller = current.controllerForCurrentRequest ?: return false
            if (controller.packageName == context.packageName) return false
            if (controller.packageName in SKIPPING_PACKAGES) return false
            if (current.isMediaNotificationController(controller)) return false
            if (current.isAutomotiveController(controller) || current.isAutoCompanionController(controller)) return false
            return enabled(context)
        }

        override fun seekToNext() = if (seeksInstead()) seek(context, this, forward = true) else super.seekToNext()

        override fun seekToNextMediaItem() =
            if (seeksInstead()) seek(context, this, forward = true) else super.seekToNextMediaItem()

        override fun seekToPrevious() = if (seeksInstead()) seek(context, this, forward = false) else super.seekToPrevious()

        override fun seekToPreviousMediaItem() =
            if (seeksInstead()) seek(context, this, forward = false) else super.seekToPreviousMediaItem()

        // Rewind / fast forward from anything but the app itself (the lock screen, a watch, a
        // car) use the slider times; the app's own seek buttons keep their own setting.
        private fun fromOutside(): Boolean {
            val controller = session()?.controllerForCurrentRequest ?: return false
            return controller.packageName != context.packageName
        }

        override fun seekForward() = if (fromOutside()) seek(context, this, forward = true) else super.seekForward()

        override fun seekBack() = if (fromOutside()) seek(context, this, forward = false) else super.seekBack()
    }

    /**
     * The player commands the media notification controller gets. Its commands are also what
     * the platform session advertises to the lock screen, cars and watches, so while seeking is
     * on, skip is swapped for rewind / fast forward there: watches like the Pebble then show
     * seek icons, as they do for AntennaPod. The app's own player keeps its skip buttons.
     */
    fun notificationPlayerCommands(
        context: Context,
        base: Player.Commands,
    ): Player.Commands =
        if (!enabled(context)) {
            base
        } else {
            base
                .buildUpon()
                .removeAll(
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                ).addAll(Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD)
                .build()
        }

    fun enabled(context: Context): Boolean = context.dataStore.get(BluetoothSeekButtonsKey, false)

    fun seek(
        context: Context,
        player: Player,
        forward: Boolean,
    ) {
        val seconds = context.dataStore
            .get(if (forward) BluetoothFastForwardSecondsKey else BluetoothRewindSecondsKey, BLUETOOTH_SEEK_DEFAULT_SECONDS)
            .coerceIn(BLUETOOTH_SEEK_MIN_SECONDS, BLUETOOTH_SEEK_MAX_SECONDS)
        val target = player.currentPosition + (if (forward) 1 else -1) * seconds * 1000L
        val duration = player.duration
        player.seekTo(if (duration == C.TIME_UNSET) target.coerceAtLeast(0L) else target.coerceIn(0L, duration))
    }

    private fun keyEventOf(intent: Intent): KeyEvent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }
}
