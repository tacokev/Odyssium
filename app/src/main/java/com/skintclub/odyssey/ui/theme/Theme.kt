package com.skintclub.odyssey.ui.theme

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.palette.graphics.Palette
import com.google.material.color.dynamiccolor.DynamicScheme
import com.google.material.color.hct.Hct
import com.google.material.color.scheme.SchemeContent
import com.google.material.color.scheme.SchemeExpressive
import com.google.material.color.scheme.SchemeFruitSalad
import com.google.material.color.scheme.SchemeMonochrome
import com.google.material.color.scheme.SchemeNeutral
import com.google.material.color.scheme.SchemeRainbow
import com.google.material.color.scheme.SchemeTonalSpot
import com.google.material.color.scheme.SchemeVibrant
import com.skintclub.odyssey.ui.screens.settings.ThemePaletteStyle
import com.google.material.color.score.Score

val DefaultThemeColor = Color(0xFF4285F4)

@Composable
fun InnerTuneTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    themeColor: Color = DefaultThemeColor,
    /** Whether [themeColor] came from the playing episode's artwork, for [ThemePaletteStyle.DYNAMIC]. */
    themeColorFromArtwork: Boolean = false,
    /** Whether to use the wallpaper's Material You colors (Android 12+) instead of [themeColor]. */
    useWallpaperColors: Boolean = true,
    paletteStyle: ThemePaletteStyle = ThemePaletteStyle.DYNAMIC,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useWallpaper = useWallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val wallpaperSeed =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) colorResource(android.R.color.system_accent1_500) else DefaultThemeColor
    val colorScheme =
        remember(darkTheme, pureBlack, themeColor, themeColorFromArtwork, useWallpaper, wallpaperSeed, paletteStyle) {
            when {
                // The system's own scheme is tonal spot; any other style is generated from the
                // wallpaper's accent instead.
                useWallpaper && resolvePaletteStyle(paletteStyle, wallpaperSeed, false) == ThemePaletteStyle.TONAL_SPOT ->
                    if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                useWallpaper -> themeColorScheme(wallpaperSeed, darkTheme, paletteStyle)
                else -> themeColorScheme(themeColor, darkTheme, paletteStyle, themeColorFromArtwork)
            }.pureBlack(darkTheme && pureBlack)
        }

    val motionScheme = remember { MotionScheme.expressive() }
    MaterialExpressiveTheme(
        colorScheme = animateColorScheme(colorScheme, motionScheme),
        typography = MaterialTheme.typography,
        shapes = OdysseyShapes,
        motionScheme = motionScheme,
        content = content,
    )
}

/** A color scheme built from [seedColor] in [paletteStyle], after Metrolist's. */
fun themeColorScheme(
    seedColor: Color,
    isDark: Boolean,
    paletteStyle: ThemePaletteStyle,
    seedFromArtwork: Boolean = false,
): ColorScheme {
    val hct = Hct.fromInt(seedColor.toArgb())
    val scheme = when (resolvePaletteStyle(paletteStyle, seedColor, seedFromArtwork)) {
        ThemePaletteStyle.VIBRANT -> SchemeVibrant(hct, isDark, 0.0)
        ThemePaletteStyle.EXPRESSIVE -> SchemeExpressive(hct, isDark, 0.0)
        ThemePaletteStyle.RAINBOW -> SchemeRainbow(hct, isDark, 0.0)
        ThemePaletteStyle.FRUIT_SALAD -> SchemeFruitSalad(hct, isDark, 0.0)
        ThemePaletteStyle.MONOCHROME -> SchemeMonochrome(hct, isDark, 0.0)
        ThemePaletteStyle.NEUTRAL -> SchemeNeutral(hct, isDark, 0.0)
        ThemePaletteStyle.CONTENT -> SchemeContent(hct, isDark, 0.0)
        else -> SchemeTonalSpot(hct, isDark, 0.0)
    }
    return scheme.toColorScheme()
}

/** [ThemePaletteStyle.DYNAMIC] picks a real style: by how colorful artwork is, else tonal spot. */
private fun resolvePaletteStyle(
    paletteStyle: ThemePaletteStyle,
    seedColor: Color,
    seedFromArtwork: Boolean,
): ThemePaletteStyle {
    if (paletteStyle != ThemePaletteStyle.DYNAMIC) return paletteStyle
    if (!seedFromArtwork) return ThemePaletteStyle.TONAL_SPOT
    val chroma = Hct.fromInt(seedColor.toArgb()).chroma
    return when {
        chroma < 24.0 -> ThemePaletteStyle.NEUTRAL
        chroma < 48.0 -> ThemePaletteStyle.TONAL_SPOT
        else -> ThemePaletteStyle.VIBRANT
    }
}

fun Bitmap.extractThemeColor(): Color {
    val colorsToPopulation =
        Palette
            .from(this)
            .maximumColorCount(8)
            .generate()
            .swatches
            .associate { it.rgb to it.population }
    val rankedColors = Score.score(colorsToPopulation)
    return Color(rankedColors.first())
}

// from OuterTune
fun Bitmap.extractGradientColors(darkTheme: Boolean): List<Color> {
    val extractedColors =
        Palette
            .from(this)
            .maximumColorCount(16)
            .generate()
            .swatches
            .associate { it.rgb to it.population }

    val orderedColors =
        if (darkTheme) {
            Score
                .order(extractedColors)
                .sortedBy { Color(it).luminance() }
                .take(2)
                .reversed()
        } else {
            Score
                .order(extractedColors)
                .sortedByDescending { Color(it).luminance() }
                .take(2)
        }

    val res = mutableListOf<Color>()
    return if (orderedColors.size >= 2) {
        orderedColors.forEach {
            res.add(Color(it))
        }
        res
    } else {
        emptyList()
    }
}

fun DynamicScheme.toColorScheme() =
    ColorScheme(
        primary = Color(primary),
        onPrimary = Color(onPrimary),
        primaryContainer = Color(primaryContainer),
        onPrimaryContainer = Color(onPrimaryContainer),
        inversePrimary = Color(inversePrimary),
        secondary = Color(secondary),
        onSecondary = Color(onSecondary),
        secondaryContainer = Color(secondaryContainer),
        onSecondaryContainer = Color(onSecondaryContainer),
        tertiary = Color(tertiary),
        onTertiary = Color(onTertiary),
        tertiaryContainer = Color(tertiaryContainer),
        onTertiaryContainer = Color(onTertiaryContainer),
        background = Color(background),
        onBackground = Color(onBackground),
        surface = Color(surface),
        onSurface = Color(onSurface),
        surfaceVariant = Color(surfaceVariant),
        onSurfaceVariant = Color(onSurfaceVariant),
        surfaceTint = Color(primary),
        inverseSurface = Color(inverseSurface),
        inverseOnSurface = Color(inverseOnSurface),
        error = Color(error),
        onError = Color(onError),
        errorContainer = Color(errorContainer),
        onErrorContainer = Color(onErrorContainer),
        outline = Color(outline),
        outlineVariant = Color(outlineVariant),
        scrim = Color(scrim),
        surfaceBright = Color(surfaceBright),
        surfaceDim = Color(surfaceDim),
        surfaceContainer = Color(surfaceContainer),
        surfaceContainerHigh = Color(surfaceContainerHigh),
        surfaceContainerHighest = Color(surfaceContainerHighest),
        surfaceContainerLow = Color(surfaceContainerLow),
        surfaceContainerLowest = Color(surfaceContainerLowest),
    )

fun ColorScheme.pureBlack(apply: Boolean) =
    if (apply) {
        copy(
            surface = Color.Black,
            background = Color.Black,
        )
    } else {
        this
    }

val ColorSaver =
    object : Saver<Color, Int> {
        override fun restore(value: Int): Color = Color(value)

        override fun SaverScope.save(value: Color): Int = value.toArgb()
    }

/** Background for content "capsules" (Home's category tiles, an album's description). Pure black
 * only blacks out surface/background (see [pureBlack]), so there capsules drop to the darkest
 * container tone - just off black - rather than a grey panel. */
val ColorScheme.capsuleColor: Color
    get() = if (surface == Color.Black) surfaceContainerLowest else surfaceContainerHigh
