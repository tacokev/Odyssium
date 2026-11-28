/*
 * Material 3 Expressive shape scale. Corner sizes follow Metrolist's expressive design
 * (https://github.com/metrolistgroup/metrolist, GPL-3.0).
 */
package com.skintclub.odyssey.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Expressive radii are a step rounder than baseline M3 (4/8/12/16/28). */
val OdysseyShapes =
    Shapes(
        extraSmall = RoundedCornerShape(16.dp),
        small = RoundedCornerShape(20.dp),
        medium = RoundedCornerShape(24.dp),
        large = RoundedCornerShape(28.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )

/** Shapes for specific surfaces, so a screen picks a role rather than a raw radius. */
object ComponentShapes {
    val Card = RoundedCornerShape(20.dp)
    val BottomSheet = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    val SmallThumbnail = RoundedCornerShape(8.dp)
    val Thumbnail = RoundedCornerShape(12.dp)
    val AlbumArt = RoundedCornerShape(32.dp)
    val MiniPlayer = RoundedCornerShape(28.dp)
    val MenuExterior = RoundedCornerShape(28.dp)
    val MenuGroup = RoundedCornerShape(20.dp)
    val MenuItem = RoundedCornerShape(8.dp)
}
