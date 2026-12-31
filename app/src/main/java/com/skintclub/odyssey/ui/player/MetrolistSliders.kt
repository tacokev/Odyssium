@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

/*
 * Metrolist's progress sliders (GPL-3.0; the wavy and squiggly drawing are adapted from AOSP's
 * Apache-2.0 Material 3 and mpvEx code, as credited in Metrolist).
 */

package com.skintclub.odyssey.ui.player

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.flowOf
import com.skintclub.odyssey.constants.SliderStyle

// ---- WaveGeometry.kt ----
internal inline fun distanceAtX(
    x: Float,
    length: Float,
    positionX: (Float) -> Float,
): Float {
    var before = 0f
    var after = length
    repeat(24) {
        val middle = (before + after) / 2f
        if (positionX(middle) < x) before = middle else after = middle
    }
    return after
}

internal fun waveAmplitude(
    containerHeight: Float,
    strokeWidth: Float,
    thumbRadius: Float,
): Float {
    val available = (containerHeight - strokeWidth).coerceAtLeast(0f)
    return if (thumbRadius > 0f) minOf(available, (2f * thumbRadius - strokeWidth).coerceAtLeast(0f)) else available
}

// ---- WavyProgress.kt ----
private val WaveFrameInterval = 1.seconds / 30

internal val MaterialWavyStrokeWidth = 4.dp

@Composable
fun rememberWavePhase(
    running: Boolean,
    cycleMillis: Long,
): State<Float> {
    val phase = remember { mutableFloatStateOf(0f) }
    val visibility = remember { flowOf(true) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(running, cycleMillis, visibility, lifecycle) {
        if (!running) return@LaunchedEffect
        // Visible unfocused desktop windows stay STARTED.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            animateWavePhase(visibility, cycleMillis) { delta ->
                phase.floatValue = (phase.floatValue + delta) % 1f
            }
        }
    }
    return phase
}

internal suspend fun animateWavePhase(
    visibility: Flow<Boolean>,
    cycleMillis: Long,
    timeSource: TimeSource = TimeSource.Monotonic,
    onAdvance: (Float) -> Unit,
) {
    visibility.collectLatest { shown ->
        if (!shown) return@collectLatest
        val origin = timeSource.markNow()
        var previous = Duration.ZERO
        var next = WaveFrameInterval
        while (currentCoroutineContext().isActive) {
            // A phase write requests its own draw; awaiting a frame first also renders the old phase.
            delay(next - origin.elapsedNow())
            val elapsed = origin.elapsedNow()
            onAdvance(((elapsed - previous).inWholeNanoseconds.toDouble() / 1_000_000 / cycleMillis).toFloat())
            previous = elapsed
            next = WaveFrameInterval * (elapsed.inWholeNanoseconds / WaveFrameInterval.inWholeNanoseconds + 1).toDouble()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WavyProgress(
    progress: () -> Float,
    amplitude: Float,
    color: Color,
    trackColor: Color,
    stroke: Stroke,
    gapSize: Dp,
    moving: Boolean,
    thumbRadius: Dp = 0.dp,
    bufferedFraction: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val strokeDp = with(LocalDensity.current) { stroke.width.toDp() }
    val scale = strokeDp / MaterialWavyStrokeWidth
    val wavelength = WavyProgressIndicatorDefaults.LinearDeterminateWavelength * scale
    val containerHeight = WavyProgressIndicatorDefaults.LinearContainerHeight * scale
    val phase by rememberWavePhase(moving, cycleMillis = 1_000L)
    val fullPath = remember { Path() }
    val progressPath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }
    Spacer(
        modifier.fillMaxWidth().height(containerHeight).drawWithCache {
            val width = size.width
            val centerY = size.height / 2f
            val wavelengthPx = wavelength.toPx()
            val waveAmplitude = waveAmplitude(size.height, stroke.width, thumbRadius.toPx()) * amplitude.coerceIn(0f, 1f)
            fullPath.rewind()
            fullPath.moveTo(0f, centerY)
            if (waveAmplitude == 0f) {
                fullPath.lineTo(width, centerY)
            } else {
                val halfWavelength = wavelengthPx / 2f
                var anchorX = halfWavelength
                var controlY = waveAmplitude
                while (anchorX <= width + wavelengthPx * 2) {
                    fullPath.quadraticTo(anchorX - halfWavelength / 2f, centerY + controlY, anchorX, centerY)
                    anchorX += halfWavelength
                    controlY = -controlY
                }
            }
            pathMeasure.setPath(fullPath, false)

            onDrawBehind {
                val width = size.width
                val centerY = size.height / 2f
                val wavelengthPx = wavelength.toPx()
                val capWidth = stroke.width / 2f
                val played = progress().coerceIn(0f, 1f)
                val head = played * width
                val headX = head.coerceIn(capWidth, width - capWidth)
                val activeVisible = head >= capWidth
                val gap = if (activeVisible) min(head - capWidth, gapSize.toPx()) else 0f

                scale(scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, scaleY = 1f) {
                    if (played > 0f) {
                        val shift = if (waveAmplitude > 0f) phase * wavelengthPx else 0f
                        progressPath.rewind()
                        pathMeasure.getSegment(
                            distanceAtX(capWidth + shift, pathMeasure.length) { pathMeasure.getPosition(it).x },
                            distanceAtX(headX + shift, pathMeasure.length) { pathMeasure.getPosition(it).x },
                            progressPath,
                            true,
                        )
                        translate(left = -shift) { drawPath(progressPath, color, style = stroke) }
                    }

                    val trackStart = max(capWidth, headX + if (activeVisible) gap + capWidth * 2 else gap)
                    if (width - capWidth > trackStart) {
                        drawLine(trackColor, Offset(trackStart, centerY), Offset(width - capWidth, centerY), stroke.width, StrokeCap.Round)
                        val bufferedX = if (bufferedFraction.isFinite()) bufferedFraction.coerceIn(played, 1f) * width else head
                        if (bufferedX > head) {
                            clipRect(left = head, right = bufferedX) {
                                drawLine(
                                    color.copy(alpha = color.alpha * 0.38f),
                                    Offset(trackStart, centerY),
                                    Offset(width - capWidth, centerY),
                                    stroke.width,
                                    StrokeCap.Round,
                                )
                            }
                        }
                    }

                    var stopSize = min(stroke.width, WavyProgressIndicatorDefaults.LinearTrackStopIndicatorSize.toPx())
                    var stopX = width - stopSize - if (stopSize == stroke.width) 0f else stroke.width / 4f
                    val progressX = head + capWidth
                    if (stopX <= progressX) {
                        stopSize = max(0f, stopSize - (progressX - stopX))
                        stopX = progressX
                    }
                    if (stopSize > 0f) drawCircle(color, stopSize / 2f, Offset(stopX + stopSize / 2f, centerY))
                }
            }
        },
    )
}

// ---- SquigglyProgress.kt ----
private const val WAVELENGTH_PER_STROKE = 10f
private const val AMPLITUDE_PER_STROKE = 0.75f
private const val PHASE_SPEED_PER_STROKE = 4f
private val ThumbWidth = 4.dp
private val ThumbHeight = 16.dp
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val StandardDecelerate = CubicBezierEasing(0f, 0f, 0f, 1f)

@Composable
internal fun SquigglyProgress(
    progress: () -> Float,
    bufferedFraction: Float,
    color: Color,
    isPlaying: Boolean,
    isDragging: Boolean,
    animate: Boolean,
    thickness: Dp,
    showThumb: Boolean,
) {
    val flatten = !isPlaying || isDragging
    val heightFraction by animateFloatAsState(
        targetValue = if (flatten) 0f else 1f,
        animationSpec =
            if (!animate) {
                snap()
            } else if (flatten) {
                tween(durationMillis = 550, easing = StandardDecelerate)
            } else {
                tween(durationMillis = 800, delayMillis = 60, easing = EmphasizedDecelerate)
            },
        label = "heightFraction",
    )
    val path = remember { Path() }
    val visiblePath = remember { Path() }
    val pathMeasure = remember { PathMeasure() }
    val transitionEnabled = !showThumb
    val phaseFraction by rememberWavePhase(
        isPlaying && animate && !isDragging,
        cycleMillis = (WAVELENGTH_PER_STROKE / PHASE_SPEED_PER_STROKE * 1_000f).toLong(),
    )
    Canvas(Modifier.fillMaxWidth().height(48.dp)) {
        val strokeWidth = thickness.toPx()
        val wavelength = strokeWidth * WAVELENGTH_PER_STROKE
        val lineAmplitude = minOf(strokeWidth * AMPLITUDE_PER_STROKE, (size.height - strokeWidth).coerceAtLeast(0f) / 2f)
        val inset = minOf(strokeWidth / 2f, size.width / 2f)
        val trackWidth = (size.width - inset * 2f).coerceAtLeast(0f)
        val transitionLength = 1.5f * wavelength
        val played = progress().coerceIn(0f, 1f)
        val playedX = inset + trackWidth * played
        val bufferedX = inset + trackWidth * (bufferedFraction.takeIf { it.isFinite() } ?: played).coerceIn(played, 1f)
        val waveStart = -phaseFraction * wavelength - wavelength / 2f
        val waveEnd = if (transitionEnabled) size.width - inset else playedX
        val inactiveColor = color.copy(alpha = color.alpha * (77f / 255f))
        val clipHeight = lineAmplitude + strokeWidth

        fun amplitudeAt(x: Float): Float {
            val coefficient = if (transitionEnabled) ((playedX + transitionLength / 2f - x) / transitionLength).coerceIn(0f, 1f) else 1f
            return heightFraction * lineAmplitude * coefficient
        }

        path.rewind()
        path.moveTo(waveStart, center.y)
        var x = waveStart
        var sign = 1f
        var currentAmplitude = amplitudeAt(x)
        while (x < waveEnd) {
            sign = -sign
            val nextX = x + wavelength / 2f
            val midX = x + wavelength / 4f
            val nextAmplitude = sign * amplitudeAt(nextX)
            path.cubicTo(midX, center.y + currentAmplitude, midX, center.y + nextAmplitude, nextX, center.y + nextAmplitude)
            currentAmplitude = nextAmplitude
            x = nextX
        }

        // Inset the measured start so its round cap stays inside the track at every phase and thickness.
        pathMeasure.setPath(path, false)
        val length = pathMeasure.length
        visiblePath.rewind()
        val startDistance = distanceAtX(inset, length) { pathMeasure.getPosition(it).x }
        pathMeasure.getSegment(startDistance, length, visiblePath, true)

        scale(scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, scaleY = 1f) {
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)

            fun drawWave(
                start: Float,
                end: Float,
                segmentColor: Color,
            ) {
                if (end <= start) return
                val left = if (start <= inset) 0f else start
                clipRect(left = left, top = center.y - clipHeight, right = end, bottom = center.y + clipHeight) {
                    drawPath(visiblePath, segmentColor, style = stroke)
                }
            }

            fun drawFlat(
                start: Float,
                end: Float,
                segmentColor: Color,
            ) {
                if (end > start) drawLine(segmentColor, Offset(start, center.y), Offset(end, center.y), strokeWidth, StrokeCap.Round)
            }
            drawWave(inset, playedX, color)
            if (transitionEnabled) {
                drawWave(playedX, size.width, inactiveColor)
                if (bufferedX > playedX) drawWave(playedX, bufferedX, color.copy(alpha = color.alpha * 0.38f))
            } else {
                drawFlat(playedX, size.width - inset, inactiveColor)
                if (bufferedX > playedX) drawFlat(playedX, bufferedX, color.copy(alpha = color.alpha * 0.38f))
            }
            if (showThumb) {
                val thumbWidth = max(ThumbWidth.toPx(), strokeWidth)
                val thumbHeight = max(ThumbHeight.toPx(), 2f * (lineAmplitude + strokeWidth))
                drawRoundRect(
                    color = color,
                    topLeft = Offset(playedX - thumbWidth / 2f, center.y - thumbHeight / 2f),
                    size = Size(thumbWidth, thumbHeight),
                    cornerRadius = CornerRadius(thumbWidth / 2f),
                )
            }
        }
    }
}

// ---- PlaybackProgressSlider.kt ----
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlaybackProgressSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showThumb: Boolean = true,
    style: SliderStyle,
    colors: SliderColors = SliderDefaults.colors(),
    bufferedFraction: Float = 0f,
    animate: Boolean = true,
    trackThicknessDp: Float = 5f,
    valueProvider: () -> Float = { value },
    adMarkers: AdMarkers? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }

    val latestValueProvider by rememberUpdatedState(valueProvider)
    val sliderState =
        rememberSliderState(
            value =
                value
                    .takeIf {
                        it.isFinite()
                    }?.coerceIn(0f, 1f) ?: 0f,
        )
    LaunchedEffect(sliderState) {
        snapshotFlow { latestValueProvider() }.collect { position ->
            sliderState.value = position.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        }
    }
    LaunchedEffect(value) {
        sliderState.value = value.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    }
    // This Material 3 version takes the callbacks on the state rather than on Slider itself.
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    sliderState.onValueChange = { latestOnValueChange(it) }
    sliderState.onValueChangeFinished = { latestOnValueChangeFinished() }

    val trackThickness = trackThicknessDp.coerceIn(2f, 10f).dp
    val markedModifier =
        if (adMarkers == null || adMarkers.ads.isEmpty()) {
            modifier
        } else {
            val isDefault = style == SliderStyle.DEFAULT
            modifier.fillMaxWidth().adMarkers(
                markers = adMarkers,
                height = if (isDefault) 10.dp else trackThickness + 4.dp,
                // Only Material's own slider ends its track half a handle from its sides.
                inset = if (isDefault && showThumb) 2.dp else 0.dp,
                handleRadius = when {
                    !showThumb -> 0.dp
                    isDefault -> 8.dp
                    style == SliderStyle.WAVY -> maxOf(8.dp, trackThickness)
                    style == SliderStyle.SQUIGGLY -> maxOf(ThumbWidth, trackThickness) / 2
                    else -> 0.dp
                },
                position = { sliderState.value },
            )
        }

    val focused by interactionSource.collectIsFocusedAsState()
    val isTv = false
    val focusColor = MaterialTheme.colorScheme.primary
    if (style == SliderStyle.DEFAULT) {
        if (!showThumb) {
            Slider(
                state = sliderState,
                modifier =
                    markedModifier
                        .fillMaxWidth()
                        .then(if (isTv && focused) Modifier.border(3.dp, focusColor, RoundedCornerShape(8.dp)) else Modifier),
                enabled = enabled,
                colors = colors,
                interactionSource = interactionSource,
                thumb = { Spacer(Modifier.size(0.dp)) },
            )
        } else {
            Slider(
                state = sliderState,
                modifier =
                    markedModifier
                        .fillMaxWidth()
                        .then(if (isTv && focused) Modifier.border(3.dp, focusColor, RoundedCornerShape(8.dp)) else Modifier),
                enabled = enabled,
                colors = colors,
                interactionSource = interactionSource,
            )
        }
        return
    }

    val dragging by interactionSource.collectIsDraggedAsState()
    val activeColor = if (enabled) colors.activeTrackColor else colors.disabledActiveTrackColor
    val inactiveColor = activeColor.copy(alpha = activeColor.alpha * (77f / 255f))
    val motionScale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    val motionEnabled = animate && motionScale > 0f

    Slider(
        state = sliderState,
        modifier =
            markedModifier
                .fillMaxWidth()
                .height(48.dp)
                .then(if (focused && !isTv) Modifier.border(1.dp, activeColor) else Modifier)
                .drawWithContent {
                    drawContent()
                    if (isTv && focused) {
                        val fraction = if (layoutDirection == LayoutDirection.Rtl) 1f - sliderState.value else sliderState.value
                        drawCircle(
                            color = focusColor,
                            radius = 12.dp.toPx(),
                            center = Offset(size.width * fraction, center.y),
                            style = Stroke(3.dp.toPx()),
                        )
                    }
                },
        enabled = enabled,
        colors = colors,
        interactionSource = interactionSource,
        thumb = { Spacer(Modifier.size(0.dp)) },
        track = { state ->
            when (style) {
                SliderStyle.SQUIGGLY -> {
                    SquigglyProgress(
                        progress = { state.value },
                        bufferedFraction = bufferedFraction,
                        color = activeColor,
                        isPlaying = isPlaying,
                        isDragging = dragging,
                        animate = motionEnabled,
                        thickness = trackThickness,
                        showThumb = showThumb,
                    )
                }

                SliderStyle.WAVY -> {
                    // Ported from Metrolist's WavySlider: spring amplitude and 8dp round thumb.
                    val amplitude by animateFloatAsState(
                        targetValue = if (isPlaying) 1f else 0f,
                        animationSpec = if (animate) ProgressIndicatorDefaults.ProgressAnimationSpec else snap(),
                        label = "amplitude",
                    )
                    val stroke = with(LocalDensity.current) { Stroke(width = trackThickness.toPx(), cap = StrokeCap.Round) }
                    val thumbRadius = maxOf(8.dp, trackThickness)
                    val waveHeight =
                        WavyProgressIndicatorDefaults.LinearContainerHeight *
                            (trackThickness / MaterialWavyStrokeWidth)
                    Box(
                        Modifier.fillMaxWidth().height(maxOf(waveHeight, thumbRadius * 2)),
                        contentAlignment = Alignment.Center,
                    ) {
                        WavyProgress(
                            progress = { state.value },
                            bufferedFraction = bufferedFraction,
                            amplitude = amplitude,
                            color = activeColor,
                            trackColor = inactiveColor,
                            stroke = stroke,
                            gapSize = WavyProgressIndicatorDefaults.LinearIndicatorTrackGapSize + if (showThumb) thumbRadius else 0.dp,
                            moving = motionEnabled && isPlaying && !dragging,
                            thumbRadius = if (showThumb) thumbRadius else 0.dp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (showThumb) {
                            Canvas(Modifier.fillMaxWidth().height(thumbRadius * 2)) {
                                val fraction = if (layoutDirection == LayoutDirection.Rtl) 1f - state.value else state.value
                                drawCircle(
                                    color = if (enabled) colors.thumbColor else colors.disabledThumbColor,
                                    radius = thumbRadius.toPx(),
                                    center = Offset(size.width * fraction, center.y),
                                )
                            }
                        }
                    }
                }

                else -> {
                    Canvas(Modifier.fillMaxWidth().height(trackThickness)) {
                        val playedX = size.width * state.value
                        val bufferedX = size.width * (bufferedFraction.takeIf { it.isFinite() } ?: state.value).coerceIn(state.value, 1f)
                        val strokeWidth = trackThickness.toPx()
                        scale(scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, scaleY = 1f) {
                            drawLine(inactiveColor, Offset(0f, center.y), Offset(size.width, center.y), strokeWidth, StrokeCap.Round)
                            if (bufferedX > playedX) {
                                drawLine(
                                    activeColor.copy(alpha = activeColor.alpha * 0.38f),
                                    Offset(0f, center.y),
                                    Offset(bufferedX, center.y),
                                    strokeWidth,
                                    StrokeCap.Round,
                                )
                            }
                            drawLine(activeColor, Offset(0f, center.y), Offset(playedX, center.y), strokeWidth, StrokeCap.Round)
                        }
                    }
                }
            }
        },
    )
}
