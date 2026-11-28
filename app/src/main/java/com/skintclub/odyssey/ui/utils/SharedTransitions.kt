package com.skintclub.odyssey.ui.utils

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/** The SharedTransitionLayout wrapping the NavHost (null outside it, e.g. in previews). */
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/** The current navigation destination's enter/exit animation scope. */
val LocalNavAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Shared-element key for a collection's cover art, matched between a grid tile and its page. */
fun coverArtKey(name: String) = "cover-art/$name"

/**
 * Coil memory-cache key for a grid tile's small cover. The page a tile opens uses it as its
 * placeholder, so the flying cover already shows the tile's bitmap while the full-size one
 * loads - otherwise the first flight into a page draws an empty (black) box until it arrives.
 */
fun coverThumbCacheKey(url: String) = "cover-thumb/$url"

/**
 * The one grid tile whose cover may fly: the last one touched. Only that tile takes part in
 * shared-element transitions. When every tile did, opening and leaving albums quickly could leave
 * an earlier tile stuck "mid-transition" in Compose's shared-element overlay - drawn above the
 * grid whenever any other cover flew, covering the album being returned to.
 */
private var activeTileKey by mutableStateOf<String?>(null)

/**
 * Bumped on every touch of a tile, and added to the flight's key. Compose keeps a cover's
 * flight state by key, so after a flight was cut short by switching fast, reusing the same key
 * could start the next flight from wherever the old one stopped, sliding the cover across the
 * screen. A fresh key per touch starts every flight clean.
 */
private var flightGeneration by mutableIntStateOf(0)

/** The key a cover's flight actually uses: [key] plus the current generation while it's the
 * active tile's, so both ends of one flight match and each new flight is fresh. */
private fun flightKey(key: String): String = if (key == activeTileKey) "$key#$flightGeneration" else key

/**
 * Lets this artwork fly between screens: a cover tapped in a grid grows into the header of the
 * page it opens, and shrinks back on return. Put it first in the chain so the clip and size
 * that follow stay part of the moving element. A no-op without a key or outside the NavHost.
 * For the page end of the flight; grid tiles use [sharedTileArtwork].
 */
@Composable
fun Modifier.sharedArtwork(key: String?): Modifier {
    val sharedScope = LocalSharedTransitionScope.current
    val visibilityScope = LocalNavAnimatedVisibilityScope.current
    if (key == null || sharedScope == null || visibilityScope == null) return this
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
    return with(sharedScope) {
        this@sharedArtwork.sharedElement(
            sharedContentState = rememberSharedContentState(flightKey(key)),
            animatedVisibilityScope = visibilityScope,
            boundsTransform = { _, _ -> spatial },
        )
    }
}

/** [sharedArtwork] for a grid tile's cover: it only flies when its tile was the last one touched
 * (see [activeTileKey] and [claimsSharedArtwork]). */
@Composable
fun Modifier.sharedTileArtwork(key: String?): Modifier =
    if (key != null && key == activeTileKey) sharedArtwork(key) else this

/** Put on a whole grid tile: touching it makes its cover the one that flies, at the moment the
 * finger lands, so it's ready before the tap opens the page. */
fun Modifier.claimsSharedArtwork(key: String?): Modifier =
    if (key == null) {
        this
    } else {
        pointerInput(key) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                flightGeneration++
                activeTileKey = key
            }
        }
    }
