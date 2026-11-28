/*
 * Expressive seek bar: a Material 3 Slider whose track is drawn as a wavy progress indicator.
 * Look follows Metrolist's wavy playback slider (https://github.com/metrolistgroup/metrolist, GPL-3.0).
 */
package com.skintclub.odyssey.ui.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * Seek bar whose played portion ripples while [isPlaying]. The wave flattens when playback
 * pauses and while the user is dragging, so the exact position is easy to read and pick.
 */
@Composable
fun WavySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.secondaryContainer,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val dragged by interactionSource.collectIsDraggedAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val touching = dragged || pressed

    val amplitude by animateFloatAsState(
        if (isPlaying && !touching) 1f else 0f,
        MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "wavySliderAmplitude",
    )
    // The thumb stretches taller while held, the expressive slider's "grab" feedback.
    val thumbHeight by animateDpAsState(
        if (touching) 28.dp else 20.dp,
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "wavySliderThumb",
    )
    val strokeWidth = with(LocalDensity.current) { 4.dp.toPx() }
    val stroke = remember(strokeWidth) { Stroke(width = strokeWidth, cap = StrokeCap.Round) }

    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        interactionSource = interactionSource,
        modifier = modifier,
        thumb = {
            Box(
                Modifier
                    .size(width = 4.dp, height = thumbHeight)
                    .background(activeColor, CircleShape),
            )
        },
        track = { state ->
            LinearWavyProgressIndicator(
                progress = { state.coercedValueAsFraction },
                modifier = Modifier.fillMaxWidth().height(16.dp),
                color = activeColor,
                trackColor = inactiveColor,
                stroke = stroke,
                trackStroke = stroke,
                amplitude = { amplitude },
                wavelength = WavyProgressIndicatorDefaults.LinearDeterminateWavelength,
                waveSpeed = if (isPlaying) WavyProgressIndicatorDefaults.LinearDeterminateWavelength else 0.dp,
            )
        },
    )
}
