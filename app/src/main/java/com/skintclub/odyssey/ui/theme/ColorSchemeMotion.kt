package com.skintclub.odyssey.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext

/**
 * Crossfades between colour schemes (e.g. when the artwork seed colour or dark mode changes)
 * instead of snapping, using the theme's effects spring. Skipped when the system has
 * animations turned off.
 */
@Composable
fun animateColorScheme(
    target: ColorScheme,
    motionScheme: MotionScheme,
): ColorScheme {
    val context = LocalContext.current
    val animationsOn =
        remember(context) {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        }
    if (!animationsOn) return target

    val progress = remember { Animatable(1f) }
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val shown = if (from === to) to else from.blendTo(to, progress.value)
    val latestShown by rememberUpdatedState(shown)

    LaunchedEffect(target) {
        if (target === to) return@LaunchedEffect
        // Start from whatever is on screen right now, so an interrupted fade doesn't jump.
        from = latestShown
        to = target
        progress.snapTo(0f)
        progress.animateTo(1f, motionScheme.slowEffectsSpec())
        from = target
    }
    return shown
}

private fun ColorScheme.blendTo(
    other: ColorScheme,
    t: Float,
): ColorScheme {
    fun mix(
        a: Color,
        b: Color,
    ) = lerp(a, b, t)
    return copy(
        primary = mix(primary, other.primary),
        onPrimary = mix(onPrimary, other.onPrimary),
        primaryContainer = mix(primaryContainer, other.primaryContainer),
        onPrimaryContainer = mix(onPrimaryContainer, other.onPrimaryContainer),
        inversePrimary = mix(inversePrimary, other.inversePrimary),
        secondary = mix(secondary, other.secondary),
        onSecondary = mix(onSecondary, other.onSecondary),
        secondaryContainer = mix(secondaryContainer, other.secondaryContainer),
        onSecondaryContainer = mix(onSecondaryContainer, other.onSecondaryContainer),
        tertiary = mix(tertiary, other.tertiary),
        onTertiary = mix(onTertiary, other.onTertiary),
        tertiaryContainer = mix(tertiaryContainer, other.tertiaryContainer),
        onTertiaryContainer = mix(onTertiaryContainer, other.onTertiaryContainer),
        background = mix(background, other.background),
        onBackground = mix(onBackground, other.onBackground),
        surface = mix(surface, other.surface),
        onSurface = mix(onSurface, other.onSurface),
        surfaceVariant = mix(surfaceVariant, other.surfaceVariant),
        onSurfaceVariant = mix(onSurfaceVariant, other.onSurfaceVariant),
        surfaceTint = mix(surfaceTint, other.surfaceTint),
        inverseSurface = mix(inverseSurface, other.inverseSurface),
        inverseOnSurface = mix(inverseOnSurface, other.inverseOnSurface),
        error = mix(error, other.error),
        onError = mix(onError, other.onError),
        errorContainer = mix(errorContainer, other.errorContainer),
        onErrorContainer = mix(onErrorContainer, other.onErrorContainer),
        outline = mix(outline, other.outline),
        outlineVariant = mix(outlineVariant, other.outlineVariant),
        scrim = mix(scrim, other.scrim),
        surfaceBright = mix(surfaceBright, other.surfaceBright),
        surfaceDim = mix(surfaceDim, other.surfaceDim),
        surfaceContainer = mix(surfaceContainer, other.surfaceContainer),
        surfaceContainerHigh = mix(surfaceContainerHigh, other.surfaceContainerHigh),
        surfaceContainerHighest = mix(surfaceContainerHighest, other.surfaceContainerHighest),
        surfaceContainerLow = mix(surfaceContainerLow, other.surfaceContainerLow),
        surfaceContainerLowest = mix(surfaceContainerLowest, other.surfaceContainerLowest),
    )
}
