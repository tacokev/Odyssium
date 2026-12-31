package com.skintclub.odyssey.ui.screens.settings

import com.skintclub.odyssey.ui.component.PreferenceEntry
import kotlin.math.roundToInt
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.material3.Slider
import androidx.annotation.DrawableRes
import com.skintclub.odyssey.constants.ClubAudioLoadMode
import com.skintclub.odyssey.constants.ClubAudioLoadModeKey
import com.skintclub.odyssey.constants.ShowEpisodeNumberKey
import com.skintclub.odyssey.ui.component.rememberLargeTopBarScrollBehavior
import com.skintclub.odyssey.ui.component.LargeTopBarExtraHeight
import com.skintclub.odyssey.ui.component.ExpressiveLargeTopAppBar
import androidx.compose.foundation.layout.height
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import com.skintclub.odyssey.ui.component.PreferenceGroup
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.AudioNormalizationKey
import com.skintclub.odyssey.constants.AudioQuality
import com.skintclub.odyssey.constants.AudioQualityKey
import com.skintclub.odyssey.constants.BLUETOOTH_SEEK_DEFAULT_SECONDS
import com.skintclub.odyssey.constants.BLUETOOTH_SEEK_MAX_SECONDS
import com.skintclub.odyssey.constants.BLUETOOTH_SEEK_MIN_SECONDS
import com.skintclub.odyssey.constants.BluetoothFastForwardSecondsKey
import com.skintclub.odyssey.constants.BluetoothRewindSecondsKey
import com.skintclub.odyssey.constants.BluetoothSeekButtonsKey
import com.skintclub.odyssey.constants.AutoSkipNextOnErrorKey
import com.skintclub.odyssey.constants.PlayLinksKey
import com.skintclub.odyssey.constants.PersistentQueueKey
import com.skintclub.odyssey.constants.RadioModeKey
import com.skintclub.odyssey.constants.RandomizerButtonsKey
import com.skintclub.odyssey.constants.SkipAdsKey
import com.skintclub.odyssey.constants.SkipSilenceKey
import com.skintclub.odyssey.constants.StopMusicOnTaskClearKey
import com.skintclub.odyssey.ui.component.EnumListPreference
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.component.SwitchPreference
import com.skintclub.odyssey.ui.utils.backToMain
import com.skintclub.odyssey.utils.rememberEnumPreference
import com.skintclub.odyssey.utils.rememberPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val largeTopBar = rememberLargeTopBarScrollBehavior()
    val (audioQuality, onAudioQualityChange) = rememberEnumPreference(AudioQualityKey, defaultValue = AudioQuality.AUTO)
    val (audioLoadMode, onAudioLoadModeChange) = rememberEnumPreference(ClubAudioLoadModeKey, defaultValue = ClubAudioLoadMode.SIGNED_COOKIE)
    val (showEpisodeNumber, onShowEpisodeNumberChange) = rememberPreference(ShowEpisodeNumberKey, defaultValue = false)
    val (playLinks, onPlayLinksChange) = rememberPreference(PlayLinksKey, defaultValue = true)
    val (persistentQueue, onPersistentQueueChange) = rememberPreference(PersistentQueueKey, defaultValue = true)
    val (skipSilence, onSkipSilenceChange) = rememberPreference(SkipSilenceKey, defaultValue = false)
    val (skipAds, onSkipAdsChange) = rememberPreference(SkipAdsKey, defaultValue = true)
    val (radioMode, onRadioModeChange) = rememberPreference(RadioModeKey, defaultValue = false)
    val (audioNormalization, onAudioNormalizationChange) = rememberPreference(AudioNormalizationKey, defaultValue = true)
    val (autoSkipNextOnError, onAutoSkipNextOnErrorChange) = rememberPreference(AutoSkipNextOnErrorKey, defaultValue = false)
    val (randomizerButtons, onRandomizerButtonsChange) = rememberPreference(RandomizerButtonsKey, defaultValue = false)
    val (bluetoothSeek, onBluetoothSeekChange) = rememberPreference(BluetoothSeekButtonsKey, defaultValue = false)
    var rewindSeconds by rememberPreference(BluetoothRewindSecondsKey, defaultValue = BLUETOOTH_SEEK_DEFAULT_SECONDS)
    var fastForwardSeconds by rememberPreference(BluetoothFastForwardSecondsKey, defaultValue = BLUETOOTH_SEEK_DEFAULT_SECONDS)
    val (stopMusicOnTaskClear, onStopMusicOnTaskClearChange) = rememberPreference(StopMusicOnTaskClearKey, defaultValue = false)

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .nestedScroll(largeTopBar.nestedScrollConnection)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)))
        Spacer(Modifier.height(LargeTopBarExtraHeight))
        PreferenceGroup {
            EnumListPreference(
                title = { Text(stringResource(R.string.audio_quality)) },
                icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                selectedValue = audioQuality,
                onValueSelected = onAudioQualityChange,
                valueText = {
                    when (it) {
                        AudioQuality.AUTO -> stringResource(R.string.audio_quality_auto)
                        AudioQuality.HIGH -> stringResource(R.string.audio_quality_high)
                        AudioQuality.LOW -> stringResource(R.string.audio_quality_low)
                    }
                },
            )
            EnumListPreference(
                title = { Text("Load audio from:") },
                icon = { Icon(painterResource(R.drawable.play), null) },
                selectedValue = audioLoadMode,
                valueText = {
                    when (it) {
                        ClubAudioLoadMode.SIGNED_COOKIE -> "Signed cookie - Fast but unstable"
                        ClubAudioLoadMode.CONTENT_REQUEST -> "Content request - Slow but stable"
                    }
                },
                onValueSelected = onAudioLoadModeChange,
            )
            SwitchPreference(
                title = { Text("Show episode number") },
                icon = { Icon(painterResource(R.drawable.list), null) },
                description = "Use the episode's numbered short title (e.g. \"#571: For Better or for Worse\") instead of its plain name, everywhere an episode title is shown - including the randomizer.",
                checked = showEpisodeNumber,
                onCheckedChange = onShowEpisodeNumberChange,
            )
            SwitchPreference(
                title = { Text(stringResource(R.string.play_links)) },
                description = stringResource(R.string.play_links_desc),
                icon = { Icon(painterResource(R.drawable.add_link), null) },
                checked = playLinks,
                onCheckedChange = onPlayLinksChange,
            )
            SwitchPreference(
                title = { Text(stringResource(R.string.persistent_queue)) },
                description = stringResource(R.string.persistent_queue_desc),
                icon = { Icon(painterResource(R.drawable.queue_music), null) },
                checked = persistentQueue,
                onCheckedChange = onPersistentQueueChange,
            )
            SwitchPreference(
                title = { Text(stringResource(R.string.skip_silence)) },
                icon = { Icon(painterResource(R.drawable.fast_forward), null) },
                checked = skipSilence,
                onCheckedChange = onSkipSilenceChange,
            )
            SwitchPreference(
                title = { Text(stringResource(R.string.skip_ads)) },
                description = stringResource(R.string.skip_ads_desc),
                icon = { Icon(painterResource(R.drawable.skip_next), null) },
                checked = skipAds,
                onCheckedChange = onSkipAdsChange,
            )
            SwitchPreference(
                title = { Text(stringResource(R.string.radio_mode)) },
                description = stringResource(R.string.radio_mode_desc),
                icon = { Icon(painterResource(R.drawable.radio), null) },
                checked = radioMode,
                onCheckedChange = onRadioModeChange,
            )
            SwitchPreference(
                title = { Text(stringResource(R.string.audio_normalization)) },
                icon = { Icon(painterResource(R.drawable.volume_up), null) },
                checked = audioNormalization,
                onCheckedChange = onAudioNormalizationChange,
            )
            SwitchPreference(
                title = { Text(stringResource(R.string.auto_skip_next_on_error)) },
                description = stringResource(R.string.auto_skip_next_on_error_desc),
                icon = { Icon(painterResource(R.drawable.skip_next), null) },
                checked = autoSkipNextOnError,
                onCheckedChange = onAutoSkipNextOnErrorChange,
            )
            SwitchPreference(
                title = { Text(stringResource(R.string.randomizer_buttons)) },
                description = stringResource(R.string.randomizer_buttons_desc),
                icon = { Icon(painterResource(R.drawable.shuffle), null) },
                checked = randomizerButtons,
                onCheckedChange = onRandomizerButtonsChange,
            )
            SwitchPreference(
                title = { Text(stringResource(R.string.bluetooth_seek_buttons)) },
                description = stringResource(R.string.bluetooth_seek_buttons_desc),
                icon = { Icon(painterResource(R.drawable.headphones), null) },
                checked = bluetoothSeek,
                onCheckedChange = onBluetoothSeekChange,
            )
            BluetoothSeekSlider(
                title = stringResource(R.string.bluetooth_rewind),
                icon = R.drawable.replay,
                seconds = rewindSeconds,
                onSecondsChange = { rewindSeconds = it },
                enabled = bluetoothSeek,
            )
            BluetoothSeekSlider(
                title = stringResource(R.string.bluetooth_fast_forward),
                icon = R.drawable.fast_forward,
                seconds = fastForwardSeconds,
                onSecondsChange = { fastForwardSeconds = it },
                enabled = bluetoothSeek,
            )
            SwitchPreference(
                title = { Text(stringResource(R.string.stop_music_on_task_clear)) },
                icon = { Icon(painterResource(R.drawable.clear_all), null) },
                checked = stopMusicOnTaskClear,
                onCheckedChange = onStopMusicOnTaskClearChange,
            )
        }
    }

    ExpressiveLargeTopAppBar(
        title = stringResource(R.string.player_and_audio),
        scrollBehavior = largeTopBar,
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain,
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null,
                )
            }
        },
    )
}

/** A 5-45 second slider, in 5 second steps, for one of the Bluetooth seek buttons. */
@Composable
private fun BluetoothSeekSlider(
    title: String,
    @DrawableRes icon: Int,
    seconds: Int,
    onSecondsChange: (Int) -> Unit,
    enabled: Boolean,
) {
    val value = seconds.coerceIn(BLUETOOTH_SEEK_MIN_SECONDS, BLUETOOTH_SEEK_MAX_SECONDS)
    PreferenceEntry(
        title = { Text(title) },
        description = pluralStringResource(R.plurals.n_seconds, value, value),
        icon = { Icon(painterResource(icon), null) },
        isEnabled = enabled,
        content = {
            Slider(
                value = value.toFloat(),
                onValueChange = { onSecondsChange((it / 5f).roundToInt() * 5) },
                valueRange = BLUETOOTH_SEEK_MIN_SECONDS.toFloat()..BLUETOOTH_SEEK_MAX_SECONDS.toFloat(),
                steps = (BLUETOOTH_SEEK_MAX_SECONDS - BLUETOOTH_SEEK_MIN_SECONDS) / 5 - 1,
                enabled = enabled,
            )
        },
    )
}
