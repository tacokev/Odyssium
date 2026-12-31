package com.skintclub.odyssey.ui.player

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.google.material.color.hct.Hct

/** Where the ads that will be skipped are on the seek bar, as fractions of it, and their colors. */
class AdMarkers(
    val ads: List<ClosedFloatingPointRange<Float>>,
    val color: Color,
    val outline: Color,
)

/**
 * Colors for [ads] that show up on a bar in [barColor], on a background that [contentColor] (the
 * player's text) can be read on. They follow the theme: its tertiary color, or its error color if
 * a muted or monochrome palette makes that look like the bar.
 */
fun ColorScheme.adMarkers(
    ads: List<ClosedFloatingPointRange<Float>>,
    barColor: Color,
    contentColor: Color,
): AdMarkers {
    // Not always the theme's own light or dark: text over artwork is white in both.
    val onDark = contentColor.luminance() > 0.5f
    val candidates = listOf(tertiary, error).map { it.withTone(if (onDark) 80.0 else 40.0) }
    return AdMarkers(
        ads = ads,
        color = candidates.firstOrNull { it.distanceTo(barColor) >= MIN_COLOR_DISTANCE }
            ?: candidates.maxBy { it.distanceTo(barColor) },
        outline = if (onDark) Color.Black.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.85f),
    )
}

private fun Color.withTone(tone: Double): Color {
    val hct = Hct.fromInt(toArgb())
    return Color(Hct.from(hct.hue, hct.chroma, tone).toInt())
}

private fun Color.distanceTo(other: Color): Double {
    fun lab(color: Color) = DoubleArray(3).also { ColorUtils.colorToLAB(color.copy(alpha = 1f).toArgb(), it) }
    return ColorUtils.distanceEuclidean(lab(this), lab(other))
}

/** In CIELAB, where about 2 is just noticeable side by side. */
private const val MIN_COLOR_DISTANCE = 25.0

/**
 * Draws [markers] over a seek bar whose track is [inset] from its sides. The bar's handle, within
 * [handleRadius] of [position], stays on top.
 */
fun Modifier.adMarkers(
    markers: AdMarkers,
    height: Dp,
    inset: Dp,
    handleRadius: Dp,
    position: () -> Float,
): Modifier = drawWithContent {
    drawContent()
    val left = inset.toPx()
    val width = size.width - 2 * left
    val handle = left + width * position()
    val outline = 1.5.dp.toPx()
    scale(scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, scaleY = 1f) {
        clipRect(left = handle - handleRadius.toPx(), right = handle + handleRadius.toPx(), clipOp = ClipOp.Difference) {
            markers.ads.forEach { ad ->
                // A 15-second ad would only be about 3 dp wide.
                val adWidth = (width * (ad.endInclusive - ad.start)).coerceAtLeast(4.dp.toPx())
                val start = (left + width * ad.start).coerceAtMost(size.width - left - adWidth)
                fun bar(color: Color, grow: Float) = drawRoundRect(
                    color = color,
                    topLeft = Offset(start - grow, center.y - height.toPx() / 2 - grow),
                    size = Size(adWidth + 2 * grow, height.toPx() + 2 * grow),
                    cornerRadius = CornerRadius(2.dp.toPx() + grow),
                )
                bar(markers.outline, outline)
                bar(markers.color, 0f)
            }
        }
    }
}
