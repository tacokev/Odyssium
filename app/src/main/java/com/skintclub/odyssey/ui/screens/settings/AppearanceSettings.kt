package com.skintclub.odyssey.ui.screens.settings

import com.skintclub.odyssey.ui.component.rememberLargeTopBarScrollBehavior
import com.skintclub.odyssey.ui.component.LargeTopBarExtraHeight
import com.skintclub.odyssey.ui.component.ExpressiveLargeTopAppBar
import androidx.compose.foundation.layout.height
import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.skintclub.odyssey.ui.component.PreferenceGroup
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.*
import com.skintclub.odyssey.constants.AlternateHomeKey
import com.skintclub.odyssey.constants.ThemeColorSourceKey
import com.skintclub.odyssey.ui.component.EnumListPreference
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.component.ListPreference
import com.skintclub.odyssey.ui.component.PreferenceEntry
import com.skintclub.odyssey.ui.component.PreferenceGroupTitle
import com.skintclub.odyssey.ui.component.SwitchPreference
import com.skintclub.odyssey.ui.theme.DefaultThemeColor
import com.skintclub.odyssey.utils.rememberEnumPreference
import com.skintclub.odyssey.utils.rememberPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val largeTopBar = rememberLargeTopBarScrollBehavior()
    val (themeMode, onThemeModeChange) = rememberThemeMode()
    var materialYou by rememberMaterialYou()
    var artworkTheme by rememberArtworkTheme()
    var themeSeedColor by rememberThemeSeedColor()
    var themePaletteStyle by rememberThemePaletteStyle()
    val playerStyle by rememberEnumPreference(PlayerStyleKey, defaultValue = PlayerStyle.MODERN)
    val playerBackground by rememberEnumPreference(PlayerBackgroundStyleKey, defaultValue = PlayerBackgroundStyle.SOLID)
    val (miniPlayerStyle, onMiniPlayerStyleChange) =
        rememberEnumPreference(MiniPlayerStyleKey, defaultValue = MiniPlayerStyle.EXPRESSIVE)
    val (miniPlayerBackground, onMiniPlayerBackgroundChange) =
        rememberEnumPreference(MiniPlayerBackgroundStyleKey, defaultValue = MiniPlayerBackgroundStyle.DEFAULT)
    var pureBlackMiniPlayer by rememberPreference(PureBlackMiniPlayerKey, defaultValue = false)
    var compactNavigationBar by rememberPreference(CompactNavigationBarKey, defaultValue = false)
    var floatingNavigationBar by rememberPreference(FloatingNavBarKey, defaultValue = false)
    var floatingTopBar by rememberPreference(FloatingTopBarKey, defaultValue = false)
    var alternateHome by rememberPreference(AlternateHomeKey, defaultValue = false)
    var expressiveNavAnimations by rememberPreference(ExpressiveNavAnimationsKey, defaultValue = true)

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .nestedScroll(largeTopBar.nestedScrollConnection)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)))
        Spacer(Modifier.height(LargeTopBarExtraHeight))
        PreferenceGroup(title = stringResource(R.string.theme)) {
            ListPreference(
                title = { Text("Theme mode") },
                icon = { Icon(painterResource(R.drawable.dark_mode), null) },
                selectedValue = themeMode,
                values = ThemeMode.entries,
                valueText = { it.label },
                valueLeading = { ThemeModePreview(it) },
                onValueSelected = onThemeModeChange,
            )
            SwitchPreference(
                title = { Text("Material You") },
                description = "Use a generated Material color scheme",
                icon = { Icon(painterResource(R.drawable.palette), null) },
                checked = materialYou,
                onCheckedChange = { materialYou = it },
            )
            AnimatedVisibility(visible = !materialYou) {
                ThemeSeedColorSetting(
                    selectedColor = Color(themeSeedColor),
                    paletteStyle = themePaletteStyle,
                    onColorSelected = { themeSeedColor = it.toArgb() },
                )
            }
            SwitchPreference(
                title = { Text("Colors from episode artwork") },
                description = "Override app colors with the playing episode's artwork when available",
                icon = { Icon(painterResource(R.drawable.album), null) },
                checked = artworkTheme,
                onCheckedChange = { artworkTheme = it },
                isEnabled = materialYou,
            )
            ListPreference(
                title = { Text("Palette style") },
                icon = { Icon(painterResource(R.drawable.gradient), null) },
                selectedValue = themePaletteStyle,
                values = ThemePaletteStyle.entries,
                valueText = { it.label },
                onValueSelected = { themePaletteStyle = it },
            )
        }
        PreferenceGroup(title = "Layout") {
            SwitchPreference(
                title = { Text(stringResource(R.string.compact_navigation_bar)) },
                icon = { Icon(painterResource(R.drawable.expand_less), null) },
                checked = compactNavigationBar,
                onCheckedChange = { compactNavigationBar = it },
                // The floating bar has its own fixed size.
                isEnabled = !floatingNavigationBar,
            )
            SwitchPreference(
                title = { Text(stringResource(R.string.floating_navigation_bar)) },
                description = stringResource(R.string.floating_navigation_bar_description),
                icon = { Icon(painterResource(R.drawable.expand_less), null) },
                checked = floatingNavigationBar,
                onCheckedChange = { floatingNavigationBar = it },
            )
            SwitchPreference(
                title = { Text(stringResource(R.string.floating_top_bar)) },
                description = stringResource(R.string.floating_top_bar_description),
                icon = { Icon(painterResource(R.drawable.expand_more), null) },
                checked = floatingTopBar,
                onCheckedChange = { floatingTopBar = it },
            )
            SwitchPreference(
                title = { Text("Alternate home page") },
                description = "Show the club's banners and its newest episodes, podcasts, videos and comics on Home, above smaller category tiles.",
                icon = { Icon(painterResource(R.drawable.home), null) },
                checked = alternateHome,
                onCheckedChange = { alternateHome = it },
            )
            SwitchPreference(
                title = { Text(stringResource(R.string.expressive_animations)) },
                description = stringResource(
                    if (expressiveNavAnimations) R.string.expressive_animations_on else R.string.expressive_animations_off,
                ),
                icon = { Icon(painterResource(R.drawable.swipe), null) },
                checked = expressiveNavAnimations,
                onCheckedChange = { expressiveNavAnimations = it },
            )
        }
        PreferenceGroup(title = stringResource(R.string.player)) {
            PreferenceEntry(
                title = { Text("Player style") },
                description = "${playerStyleLabel(playerStyle)} · ${playerBackgroundLabel(playerBackground)}",
                icon = { Icon(painterResource(R.drawable.play), null) },
                onClick = { navController.navigate(PLAYER_STYLE_SETTINGS_ROUTE) },
            )
        }
        PreferenceGroup {
            EnumListPreference(
                title = { Text(stringResource(R.string.mini_player_style)) },
                icon = { Icon(painterResource(R.drawable.queue_music), null) },
                selectedValue = miniPlayerStyle,
                onValueSelected = onMiniPlayerStyleChange,
                valueText = {
                    when (it) {
                        MiniPlayerStyle.EXPRESSIVE -> stringResource(R.string.expressive)
                        MiniPlayerStyle.DEFAULT -> stringResource(R.string.classic)
                        MiniPlayerStyle.MODERN -> stringResource(R.string.modern)
                    }
                },
            )

            // The expressive card is always a tonal surface, so only the pure-black toggle applies to it.
            if (miniPlayerStyle == MiniPlayerStyle.MODERN) {
                ListPreference(
                    title = { Text(stringResource(R.string.mini_player_background_style)) },
                    icon = { Icon(painterResource(R.drawable.gradient), null) },
                    selectedValue = miniPlayerBackground,
                    values = MiniPlayerBackgroundStyle.entries,
                    onValueSelected = onMiniPlayerBackgroundChange,
                    valueText = {
                        when (it) {
                            MiniPlayerBackgroundStyle.DEFAULT -> stringResource(R.string.default_)
                            MiniPlayerBackgroundStyle.GRADIENT -> stringResource(R.string.gradient)
                            MiniPlayerBackgroundStyle.BLUR -> stringResource(R.string.blur)
                        }
                    },
                )
            }
            if (miniPlayerStyle != MiniPlayerStyle.DEFAULT) {
                SwitchPreference(
                    title = { Text(stringResource(R.string.pure_black_mini_player)) },
                    icon = { Icon(painterResource(R.drawable.dark_mode), null) },
                    checked = pureBlackMiniPlayer,
                    onCheckedChange = { pureBlackMiniPlayer = it },
                )
            }
        }
    }

    ExpressiveLargeTopAppBar(
        title = stringResource(R.string.appearance),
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

/** Where the app's accent colors come from: the wallpaper, the playing episode, or one fixed
 * [seed] color the whole palette is built from. Entries are stored by name, so new ones go
 * anywhere but existing names must stay. */
enum class ThemeColorSource(val label: String, val seed: Color? = null) {
    /** The system's Material You palette, from the wallpaper (Android 12+). */
    WALLPAPER("Wallpaper"),

    /** Extracted from the playing episode's cover; wallpaper colors when nothing's playing. */
    ARTWORK("Playing episode"),

    /** The app's own fixed blue. */
    DEFAULT("Default", DefaultThemeColor),

    RUKU_RED("Ruku Red", Color(0xFFD32F2F)),
    GREEN_RING("Green Ring", Color(0xFF2E7D32)),
    IMAGINATION_PURPLE("Imagination Purple", Color(0xFF7E57C2)),
    LAGOON_TEAL("Lagoon Teal", Color(0xFF00897B)),
}

/** [ThemeColorSourceKey], defaulting to whatever the old on/off dynamic theme switch was set to
 * (on -> [ThemeColorSource.ARTWORK], off -> [ThemeColorSource.WALLPAPER]) so upgrading keeps
 * the same look. */
@Composable
fun rememberThemeColorSource(): MutableState<ThemeColorSource> {
    val legacyDynamicTheme by rememberPreference(DynamicThemeKey, defaultValue = true)
    return rememberEnumPreference(
        ThemeColorSourceKey,
        defaultValue = if (legacyDynamicTheme) ThemeColorSource.ARTWORK else ThemeColorSource.WALLPAPER,
    )
}

enum class DarkMode {
    AUTO,
    ON,
    OFF,
}

enum class NavigationTab {
    HOME,
    EXPLORE,
    LIBRARY,
}

enum class PlayerTextAlignment {
    SIDED,
    CENTER,
}

enum class LyricsPosition {
    CENTER,
    LEFT,
    RIGHT,
}
