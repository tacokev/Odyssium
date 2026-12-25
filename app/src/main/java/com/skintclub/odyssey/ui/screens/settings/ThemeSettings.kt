package com.skintclub.odyssey.ui.screens.settings

import android.annotation.SuppressLint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.ArtworkThemeKey
import com.skintclub.odyssey.constants.DarkModeKey
import com.skintclub.odyssey.constants.MaterialYouKey
import com.skintclub.odyssey.constants.PureBlackKey
import com.skintclub.odyssey.constants.ThemePaletteStyleKey
import com.skintclub.odyssey.constants.ThemeSeedColorKey
import com.skintclub.odyssey.ui.theme.DefaultThemeColor
import com.skintclub.odyssey.ui.theme.themeColorScheme
import com.skintclub.odyssey.utils.rememberEnumPreference
import com.skintclub.odyssey.utils.rememberPreference

// The theme settings, after Metrolist's (GPL-3.0, github.com/metrolistgroup/metrolist): a theme
// mode, Material You (wallpaper, or the playing episode's artwork) or a chosen seed color, and how
// the palette is built from that seed.

enum class ThemeMode(val label: String) {
    AUTO("Auto"),
    LIGHT("Light"),
    DARK("Dark"),
    PURE_BLACK("Pure black"),
}

enum class ThemePaletteStyle(val label: String) {
    /** Tonal spot, except for artwork colors, which pick neutral, tonal spot or vibrant by how
     * colorful the cover is. */
    DYNAMIC("Dynamic"),
    TONAL_SPOT("Tonal spot"),
    VIBRANT("Vibrant"),
    EXPRESSIVE("Expressive"),
    RAINBOW("Rainbow"),
    FRUIT_SALAD("Fruit salad"),
    MONOCHROME("Monochrome"),
    NEUTRAL("Neutral"),
    CONTENT("Content"),
}

/** The theme mode, kept in the older [DarkModeKey] and [PureBlackKey] that the player screens
 * read too. Pure black always means dark. */
// Only passes on to those two, which are remembered; it has no state of its own to lose.
@SuppressLint("UnrememberedMutableState")
@Composable
fun rememberThemeMode(): MutableState<ThemeMode> {
    var darkMode by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
    var pureBlack by rememberPreference(PureBlackKey, defaultValue = false)
    val mode = when {
        pureBlack -> ThemeMode.PURE_BLACK
        darkMode == DarkMode.ON -> ThemeMode.DARK
        darkMode == DarkMode.OFF -> ThemeMode.LIGHT
        else -> ThemeMode.AUTO
    }
    return object : MutableState<ThemeMode> {
        override var value: ThemeMode
            get() = mode
            set(newMode) {
                pureBlack = newMode == ThemeMode.PURE_BLACK
                darkMode = when (newMode) {
                    ThemeMode.AUTO -> DarkMode.AUTO
                    ThemeMode.LIGHT -> DarkMode.OFF
                    ThemeMode.DARK, ThemeMode.PURE_BLACK -> DarkMode.ON
                }
            }

        override fun component1() = value

        override fun component2(): (ThemeMode) -> Unit = { value = it }
    }
}

// The rest default to whatever the older single "Theme colors" choice was, so upgrading keeps
// the same look: wallpaper or artwork means Material You on, a fixed color means it's the seed.

@Composable
fun rememberMaterialYou(): MutableState<Boolean> {
    val legacy by rememberThemeColorSource()
    return rememberPreference(MaterialYouKey, legacy == ThemeColorSource.WALLPAPER || legacy == ThemeColorSource.ARTWORK)
}

@Composable
fun rememberArtworkTheme(): MutableState<Boolean> {
    val legacy by rememberThemeColorSource()
    return rememberPreference(ArtworkThemeKey, legacy == ThemeColorSource.ARTWORK)
}

@Composable
fun rememberThemeSeedColor(): MutableState<Int> {
    val legacy by rememberThemeColorSource()
    return rememberPreference(ThemeSeedColorKey, (legacy.seed ?: DefaultThemeColor).toArgb())
}

@Composable
fun rememberThemePaletteStyle(): MutableState<ThemePaletteStyle> =
    rememberEnumPreference(ThemePaletteStyleKey, defaultValue = ThemePaletteStyle.DYNAMIC)

/** A small light/dark swatch for each theme mode. */
@Composable
fun ThemeModePreview(mode: ThemeMode) {
    val light = Color(0xFFF4F1EC)
    val dark = Color(0xFF292725)
    Row(
        Modifier
            .width(48.dp)
            .height(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp)),
    ) {
        when (mode) {
            ThemeMode.AUTO -> {
                Box(Modifier.weight(1f).fillMaxHeight().background(light))
                Box(Modifier.weight(1f).fillMaxHeight().background(dark))
            }
            ThemeMode.LIGHT -> Box(Modifier.fillMaxSize().background(light))
            ThemeMode.DARK -> Box(Modifier.fillMaxSize().background(dark))
            ThemeMode.PURE_BLACK -> Box(Modifier.fillMaxSize().background(Color.Black))
        }
    }
}

private val ThemeColorPresets = listOf(
    Color(0xFF6750A4) to "Purple",
    Color(0xFF006A6A) to "Teal",
    Color(0xFF386A20) to "Green",
    Color(0xFF8C4A60) to "Rose",
    Color(0xFF9C4146) to "Red",
    Color(0xFF765A00) to "Gold",
)

/** The seed color: presets, each drawn as the palette it would make, and a hex field for any
 * other color. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeSeedColorSetting(
    selectedColor: Color,
    paletteStyle: ThemePaletteStyle,
    onColorSelected: (Color) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var hex by remember { mutableStateOf(selectedColor.toHexRgb()) }
    LaunchedEffect(selectedColor) {
        if (hex != selectedColor.toHexRgb()) hex = selectedColor.toHexRgb()
    }
    val applyHex: () -> Unit = {
        hex.toLongOrNull(16)?.takeIf { hex.length == 6 }?.let { onColorSelected(Color(0xFF000000L or it)) }
        focusManager.clearFocus()
        keyboardController?.hide()
        Unit
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Theme color", style = MaterialTheme.typography.titleMedium)
        Text(
            "Choose the color used to generate the app palette",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ThemeColorPresets.forEach { (color, label) ->
                val isSelected = color.toHexRgb() == selectedColor.toHexRgb()
                val scheme = remember(color, isDark, paletteStyle) { themeColorScheme(color, isDark, paletteStyle) }
                Surface(
                    modifier = Modifier
                        .size(48.dp)
                        .semantics {
                            contentDescription = label
                            selected = isSelected
                        }.border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        ),
                    shape = CircleShape,
                    color = scheme.surfaceContainerHighest,
                    onClick = {
                        hex = color.toHexRgb()
                        onColorSelected(color)
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    },
                ) {
                    Canvas(Modifier.fillMaxSize().padding(if (isSelected) 6.dp else 4.dp)) {
                        drawArc(scheme.primary, 180f, 180f, useCenter = true)
                        drawArc(scheme.secondary, 90f, 90f, useCenter = true)
                        drawArc(scheme.tertiary, 0f, 90f, useCenter = true)
                    }
                }
            }
        }
        OutlinedTextField(
            value = hex,
            onValueChange = { proposed ->
                hex = proposed.filter { it in '0'..'9' || it.lowercaseChar() in 'a'..'f' }.take(6).uppercase()
                // A full color applies as soon as it's typed.
                hex.toLongOrNull(16)?.takeIf { hex.length == 6 }?.let {
                    val color = Color(0xFF000000L or it)
                    if (color.toHexRgb() != selectedColor.toHexRgb()) onColorSelected(color)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Hex color") },
            prefix = { Text("#") },
            trailingIcon = if (hex.length == 6) {
                {
                    IconButton(onClick = applyHex) {
                        Icon(painterResource(R.drawable.done), contentDescription = "Done", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { applyHex() }),
        )
    }
}

private fun Color.toHexRgb(): String = "%06X".format(toArgb() and 0xFFFFFF)
