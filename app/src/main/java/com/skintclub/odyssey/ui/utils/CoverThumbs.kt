package com.skintclub.odyssey.ui.utils

/**
 * Coil memory-cache key for a grid tile's small cover. The page a tile opens uses it as its
 * placeholder, so its cover is there from the first frame while the full-size one loads.
 */
fun coverThumbCacheKey(url: String) = "cover-thumb/$url"
