package com.skintclub.odyssey.playback

import kotlin.math.log10

/*
 * Moves the edges of an ad into the silence around it. A player reacts a little late, so a skip
 * placed right before an ad lets a burst of it out. The same as radio_edges.py, which does this for
 * the saved timestamps.
 */

const val LEVEL_STEP_MS = 5
private const val QUIET_DB = -50f
private const val MIN_GAP_MS = 40

/** How long before the ad's first sound to skip, and how long after the story's last. */
private const val LEAD_MS = 350
private const val PAD_MS = 100

/** How far before an edge that isn't in silence to look for some. */
private const val BACK_MS = 400

/** The level in dB of every [LEVEL_STEP_MS] of [mono] audio (-1 to 1). */
fun audioLevels(mono: FloatArray, sampleRate: Int): FloatArray {
    val step = sampleRate * LEVEL_STEP_MS / 1000
    return FloatArray(mono.size / step) { i ->
        var sum = 0.0
        for (j in i * step until (i + 1) * step) sum += mono[j].toDouble() * mono[j]
        (10 * log10(sum / step + 1e-10)).toFloat()
    }
}

/** The silence that [edge] is in, or else the last that ended shortly before it. */
private fun silenceAt(levels: FloatArray, edge: Int): IntRange? {
    fun quiet(i: Int) = levels[i] < QUIET_DB
    var end = minOf(edge, levels.size - 1) + 1
    while (end > 0 && edge - end <= BACK_MS / LEVEL_STEP_MS) {
        if (!quiet(end - 1)) {
            end--
            continue
        }
        var from = end
        var to = end
        while (from > 0 && quiet(from - 1)) from--
        while (to < levels.size && quiet(to)) to++
        if ((to - from) * LEVEL_STEP_MS >= MIN_GAP_MS) return from until to
        end = from
    }
    return null
}

/** How many ms to add to an ad's start (0 or less). [edge] is where it is in [levels]. */
fun adStartShift(levels: FloatArray, edge: Int): Int {
    val silence = silenceAt(levels, edge) ?: return 0
    val sound = silence.last + 1
    val storyEnd = if (silence.first == 0) 0 else minOf(silence.first + PAD_MS / LEVEL_STEP_MS, sound - 1)
    return minOf(0, (maxOf(sound - LEAD_MS / LEVEL_STEP_MS, storyEnd) - edge) * LEVEL_STEP_MS)
}

/** How many ms to add to an ad's end (0 or less), for when the story had already started by then. */
fun adEndShift(levels: FloatArray, edge: Int): Int {
    val silence = silenceAt(levels, edge) ?: return 0
    val sound = silence.last + 1
    return if (sound > edge) 0 else (maxOf(sound - 4, silence.first) - edge) * LEVEL_STEP_MS
}
