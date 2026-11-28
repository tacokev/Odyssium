package com.skintclub.odyssey.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.ImmersivePlayerKey
import com.skintclub.odyssey.constants.PlayerBackgroundStyle
import com.skintclub.odyssey.constants.PlayerBackgroundStyleKey
import com.skintclub.odyssey.constants.PlayerStyle
import com.skintclub.odyssey.constants.PlayerStyleKey
import com.skintclub.odyssey.constants.PlayerThumbnailStyle
import com.skintclub.odyssey.constants.PlayerThumbnailStyleKey
import com.skintclub.odyssey.constants.RoundedRectPlayButtonKey
import com.skintclub.odyssey.constants.PlayerEpisodeCoverKey
import com.skintclub.odyssey.constants.SeekIncrement
import com.skintclub.odyssey.constants.SeekIncrementKey
import com.skintclub.odyssey.constants.SliderStyle
import com.skintclub.odyssey.constants.SliderStyleKey
import com.skintclub.odyssey.constants.SliderTrackThicknessKey
import com.skintclub.odyssey.ui.component.EnumListPreference
import com.skintclub.odyssey.ui.component.ExpressiveLargeTopAppBar
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.component.LargeTopBarExtraHeight
import com.skintclub.odyssey.ui.component.PreferenceEntry
import com.skintclub.odyssey.ui.component.PreferenceGroup
import com.skintclub.odyssey.ui.component.SwitchPreference
import com.skintclub.odyssey.ui.component.rememberLargeTopBarScrollBehavior
import com.skintclub.odyssey.utils.rememberEnumPreference
import com.skintclub.odyssey.utils.rememberPreference
import kotlin.math.roundToInt

const val PLAYER_STYLE_SETTINGS_ROUTE = "settings/appearance/player_style"

/** Metrolist's "Player style" page: layout, background and progress bar for the expanded player. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerStyleSettings(
    navController: NavController,
    @Suppress("UNUSED_PARAMETER") scrollBehavior: TopAppBarScrollBehavior,
) {
    val largeTopBar = rememberLargeTopBarScrollBehavior()
    val (playerStyle, onPlayerStyleChange) = rememberEnumPreference(PlayerStyleKey, defaultValue = PlayerStyle.MODERN)
    val (thumbnailStyle, onThumbnailStyleChange) =
        rememberEnumPreference(PlayerThumbnailStyleKey, defaultValue = PlayerThumbnailStyle.COMPACT)
    var immersivePlayer by rememberPreference(ImmersivePlayerKey, defaultValue = false)
    var roundedRectPlayButton by rememberPreference(RoundedRectPlayButtonKey, defaultValue = false)
    var episodeCover by rememberPreference(PlayerEpisodeCoverKey, defaultValue = false)
    val (seekIncrement, onSeekIncrementChange) = rememberEnumPreference(SeekIncrementKey, defaultValue = SeekIncrement.OFF)
    val (playerBackground, onPlayerBackgroundChange) =
        rememberEnumPreference(PlayerBackgroundStyleKey, defaultValue = PlayerBackgroundStyle.SOLID)
    val (sliderStyle, onSliderStyleChange) = rememberEnumPreference(SliderStyleKey, defaultValue = SliderStyle.DEFAULT)
    var sliderThickness by rememberPreference(SliderTrackThicknessKey, defaultValue = 5f)

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .nestedScroll(largeTopBar.nestedScrollConnection)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)))
        Spacer(Modifier.height(LargeTopBarExtraHeight))

        PreferenceGroup(title = "Layout") {
            EnumListPreference(
                title = { Text("Player type") },
                icon = { Icon(painterResource(R.drawable.play), null) },
                selectedValue = playerStyle,
                onValueSelected = onPlayerStyleChange,
                valueText = { playerStyleLabel(it) },
            )
            EnumListPreference(
                title = { Text("Thumbnail") },
                icon = { Icon(painterResource(R.drawable.palette), null) },
                selectedValue = thumbnailStyle,
                onValueSelected = onThumbnailStyleChange,
                valueText = {
                    when (it) {
                        PlayerThumbnailStyle.COMPACT -> "Compact rounded"
                        PlayerThumbnailStyle.FULLSCREEN -> "Full screen"
                    }
                },
            )
            SwitchPreference(
                title = { Text("Episode cover") },
                description = "Show each episode's own cover instead of its album's",
                icon = { Icon(painterResource(R.drawable.album), null) },
                checked = episodeCover,
                onCheckedChange = { episodeCover = it },
            )
            SwitchPreference(
                title = { Text("Immersive player") },
                description = "Hide system bars while the player is expanded",
                icon = { Icon(painterResource(R.drawable.tune), null) },
                checked = immersivePlayer,
                onCheckedChange = { immersivePlayer = it },
            )
            SwitchPreference(
                title = { Text("Rounded rectangle play button") },
                icon = { Icon(painterResource(R.drawable.play), null) },
                checked = roundedRectPlayButton,
                onCheckedChange = { roundedRectPlayButton = it },
            )
            EnumListPreference(
                title = { Text(stringResource(R.string.seek_buttons)) },
                icon = { Icon(painterResource(R.drawable.forward_10), null) },
                selectedValue = seekIncrement,
                onValueSelected = onSeekIncrementChange,
                valueText = {
                    when (it) {
                        SeekIncrement.OFF -> stringResource(R.string.seek_off)
                        SeekIncrement.TEN -> stringResource(R.string.seek_ten)
                        SeekIncrement.THIRTY -> stringResource(R.string.seek_thirty)
                        SeekIncrement.BACK_TEN_FORWARD_THIRTY -> stringResource(R.string.seek_back_ten_forward_thirty)
                    }
                },
            )
        }

        PreferenceGroup(title = "Background") {
            EnumListPreference(
                title = { Text(stringResource(R.string.player_background_style)) },
                icon = { Icon(painterResource(R.drawable.gradient), null) },
                selectedValue = playerBackground,
                onValueSelected = onPlayerBackgroundChange,
                valueText = { playerBackgroundLabel(it) },
            )
        }

        PreferenceGroup(title = "Progress bar") {
            EnumListPreference(
                title = { Text(stringResource(R.string.slider_style)) },
                icon = { Icon(painterResource(R.drawable.sliders), null) },
                selectedValue = sliderStyle,
                onValueSelected = onSliderStyleChange,
                valueText = {
                    when (it) {
                        SliderStyle.DEFAULT -> stringResource(R.string.default_)
                        SliderStyle.WAVY -> "Wavy"
                        SliderStyle.SLIM -> "Slim"
                        SliderStyle.SQUIGGLY -> "Squiggly"
                    }
                },
            )
            // As in Metrolist, thickness applies to every style but the default Material slider.
            val thicknessApplies = sliderStyle != SliderStyle.DEFAULT
            PreferenceEntry(
                title = { Text("Slider thickness") },
                description = "${sliderThickness.roundToInt()} dp",
                icon = { Icon(painterResource(R.drawable.sliders), null) },
                isEnabled = thicknessApplies,
                content = {
                    Slider(
                        value = sliderThickness.coerceIn(2f, 10f),
                        onValueChange = { sliderThickness = it.roundToInt().toFloat() },
                        valueRange = 2f..10f,
                        steps = 7,
                        enabled = thicknessApplies,
                    )
                },
            )
        }
    }

    ExpressiveLargeTopAppBar(
        title = "Player style",
        scrollBehavior = largeTopBar,
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = { },
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null,
                )
            }
        },
    )
}

@Composable
fun playerStyleLabel(style: PlayerStyle): String =
    when (style) {
        PlayerStyle.MODERN -> "Modern"
        PlayerStyle.VINTAGE -> "Vintage"
        PlayerStyle.CLASSIC -> "Classic"
    }

@Composable
fun playerBackgroundLabel(style: PlayerBackgroundStyle): String =
    when (style) {
        PlayerBackgroundStyle.BLURRED_ARTWORK -> "Blurred artwork"
        PlayerBackgroundStyle.SOLID -> "Solid"
        PlayerBackgroundStyle.GRADIENT -> "Gradient"
        PlayerBackgroundStyle.ANIMATED_GRADIENT -> "Animated gradient"
        PlayerBackgroundStyle.LIQUID -> "Liquid"
    }
