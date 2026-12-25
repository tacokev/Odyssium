/*
 * Content-shaped loading placeholders in the Material 3 Expressive style: rounded tonal blocks
 * laid out like the screen that's coming, with a shimmer that pauses off-screen and a spring
 * crossfade into the real content. Approach follows Metrolist's loading placeholders
 * (https://github.com/metrolistgroup/metrolist, GPL-3.0).
 */
package com.skintclub.odyssey.ui.component.shimmer

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.skintclub.odyssey.constants.ListThumbnailSize
import com.skintclub.odyssey.constants.ThumbnailCornerRadius

/** A single tonal placeholder block. The shimmer from [ShimmerHost] sweeps across it. */
@Composable
fun PlaceholderBlock(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest, shape))
}

/** A line of text that hasn't loaded: a rounded pill [widthFraction] of the available width. */
@Composable
fun LinePlaceholder(
    widthFraction: Float,
    modifier: Modifier = Modifier,
    height: Dp = 14.dp,
) {
    PlaceholderBlock(modifier.fillMaxWidth(widthFraction).height(height), CircleShape)
}

/** Stands in for a list row: square thumbnail, title, and a shorter subtitle. */
@Composable
fun ListItemPlaceholder(
    modifier: Modifier = Modifier,
    titleFraction: Float = 0.7f,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        PlaceholderBlock(Modifier.size(ListThumbnailSize), RoundedCornerShape(ThumbnailCornerRadius))
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            LinePlaceholder(titleFraction, height = 16.dp)
            LinePlaceholder(titleFraction * 0.55f, height = 12.dp)
        }
    }
}

/** A column of [count] list-row placeholders, fading out toward the bottom. */
@Composable
fun ListPlaceholder(
    modifier: Modifier = Modifier,
    count: Int = 8,
    contentPadding: PaddingValues = PaddingValues(),
) {
    // Varied title lengths read as real content rather than a stamped pattern.
    val widths = listOf(0.72f, 0.55f, 0.8f, 0.62f, 0.5f, 0.76f, 0.6f, 0.68f)
    ShimmerHost(modifier.padding(contentPadding)) {
        repeat(count) { ListItemPlaceholder(titleFraction = widths[it % widths.size]) }
    }
}

/** A cover grid (albums, playlists) while it loads: square covers with a title and subtitle. */
@Composable
fun CoverGridPlaceholder(
    columns: Int,
    modifier: Modifier = Modifier,
    rows: Int = 4,
    contentPadding: PaddingValues = PaddingValues(),
) {
    ShimmerHost(modifier.padding(contentPadding)) {
        repeat(rows) {
            Row(Modifier.fillMaxWidth()) {
                repeat(columns) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f).padding(8.dp),
                    ) {
                        PlaceholderBlock(
                            Modifier.fillMaxWidth().aspectRatio(1f),
                            RoundedCornerShape(ThumbnailCornerRadius),
                        )
                        LinePlaceholder(0.75f)
                        LinePlaceholder(0.4f, height = 12.dp)
                    }
                }
            }
        }
    }
}

/** Home's category tiles while the club library loads. */
@Composable
fun CategoryTilesPlaceholder(
    modifier: Modifier = Modifier,
    count: Int = 4,
    contentPadding: PaddingValues = PaddingValues(),
) {
    ShimmerHost(modifier.padding(contentPadding).padding(vertical = 8.dp)) {
        repeat(count) {
            PlaceholderBlock(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .aspectRatio(2f),
                RoundedCornerShape(16.dp),
            )
        }
    }
}

/** The alternate Home page while the club library loads: a poster, shortcuts and a row. */
@Composable
fun AlternateHomePlaceholder(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    ShimmerHost(modifier.padding(contentPadding)) {
        PlaceholderBlock(
            Modifier.padding(horizontal = 24.dp, vertical = 12.dp).widthIn(max = 400.dp).fillMaxWidth().aspectRatio(1f),
            RoundedCornerShape(32.dp),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            repeat(3) { PlaceholderBlock(Modifier.weight(1f).height(40.dp), CircleShape) }
        }
        LinePlaceholder(0.45f, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), height = 20.dp)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            repeat(2) { PlaceholderBlock(Modifier.size(148.dp), RoundedCornerShape(8.dp)) }
        }
    }
}

/** Video shelves while they load: a title and a row of 16:9 cards, a few times over. */
@Composable
fun VideoShelvesPlaceholder(
    modifier: Modifier = Modifier,
    shelves: Int = 3,
    cardWidth: Dp = 240.dp,
    contentPadding: PaddingValues = PaddingValues(),
) {
    ShimmerHost(modifier.padding(contentPadding)) {
        repeat(shelves) {
            Column(Modifier.padding(bottom = 12.dp)) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                ) {
                    LinePlaceholder(0.45f, height = 20.dp)
                    LinePlaceholder(0.2f, height = 12.dp)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 12.dp),
                ) {
                    repeat(2) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.width(cardWidth)) {
                            PlaceholderBlock(Modifier.fillMaxWidth().aspectRatio(16f / 9f), RoundedCornerShape(16.dp))
                            LinePlaceholder(0.8f)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shows [placeholder] while [loading], then crossfades to [content] on the theme's effects
 * spring once it arrives, so loading hands off smoothly instead of popping.
 */
@Composable
fun LoadingCrossfade(
    loading: Boolean,
    placeholder: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Crossfade(
        targetState = loading,
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        modifier = modifier,
        label = "loadingCrossfade",
    ) { isLoading ->
        Box(Modifier.fillMaxSize()) {
            if (isLoading) placeholder() else content()
        }
    }
}
