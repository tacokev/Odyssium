package com.skintclub.odyssey.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Fingerprints of what's said, which come out nearly the same however the audio was encoded. The
 * bundled ones are made by radio_fingerprints.py; everything here has to match its recipe.
 */

const val FINGERPRINT_RATE = 8000
private const val FFT_SIZE = 2048
private const val HALF = FFT_SIZE / 2
private const val HOP = 256
private const val BANDS = 33
const val FINGERPRINT_FRAME_MS = HOP * 1000.0 / FINGERPRINT_RATE

/** Turns mono audio at [FINGERPRINT_RATE] into one 32-bit frame per [FINGERPRINT_FRAME_MS]. */
class StoryFingerprinter {
    private val window = DoubleArray(FFT_SIZE) { 0.5 - 0.5 * cos(2 * PI * it / (FFT_SIZE - 1)) }
    private val twiddleCos = DoubleArray(HALF) { cos(2 * PI * it / FFT_SIZE) }
    private val twiddleSin = DoubleArray(HALF) { -sin(2 * PI * it / FFT_SIZE) }

    /** The first FFT bin of each band, and the one after the last band. */
    private val bandStart = IntArray(BANDS + 1) { edge ->
        val frequency = 300.0 * 10.0.pow(edge.toDouble() / BANDS)
        (0..FFT_SIZE / 2).first { it * FINGERPRINT_RATE.toDouble() / FFT_SIZE >= frequency }
    }

    private val audio = FloatArray(FFT_SIZE)
    private var filled = 0
    private val packed = DoubleArray(FFT_SIZE)
    private val re = DoubleArray(HALF)
    private val im = DoubleArray(HALF)
    private val power = DoubleArray(HALF)
    private val reversed = IntArray(HALF) { Integer.reverse(it) ushr (Integer.numberOfLeadingZeros(HALF) + 1) }
    private var previous: DoubleArray? = null

    private var bits = IntArray(4096)
    private var size = 0

    val frames: IntArray get() = bits.copyOf(size)

    fun add(sample: Float) {
        audio[filled++] = sample
        if (filled < FFT_SIZE) return
        addFrame()
        audio.copyInto(audio, 0, HOP, FFT_SIZE)
        filled = FFT_SIZE - HOP
    }

    private fun addFrame() {
        for (i in 0 until FFT_SIZE) packed[i] = audio[i] * window[i]
        transform()
        val energy = DoubleArray(BANDS) { band ->
            var sum = 0.0
            for (bin in bandStart[band] until bandStart[band + 1]) sum += power[bin]
            sum
        }
        val slope = DoubleArray(BANDS - 1) { energy[it] - energy[it + 1] }
        previous?.let { before ->
            var frame = 0
            for (k in slope.indices) frame = (frame shl 1) or (if (slope[k] - before[k] > 0) 1 else 0)
            if (size == bits.size) bits = bits.copyOf(size * 2)
            bits[size++] = frame
        }
        previous = slope
    }

    /** Transforms the [FFT_SIZE] real values in [packed] (two to each complex one, so it's half
     * the work) into the power at each frequency. */
    private fun transform() {
        for (i in 0 until HALF) {
            val from = reversed[i]
            re[i] = packed[2 * from]
            im[i] = packed[2 * from + 1]
        }
        var half = 1
        while (half < HALF) {
            val step = HALF / half
            for (k in 0 until half) {
                val c = twiddleCos[k * step]
                val s = twiddleSin[k * step]
                var a = k
                while (a < HALF) {
                    val b = a + half
                    val x = re[b] * c - im[b] * s
                    val y = re[b] * s + im[b] * c
                    re[b] = re[a] - x
                    im[b] = im[a] - y
                    re[a] += x
                    im[a] += y
                    a += 2 * half
                }
            }
            half *= 2
        }
        for (bin in bandStart[0] until bandStart[BANDS]) {
            val mirror = HALF - bin
            val evenRe = (re[bin] + re[mirror]) / 2
            val evenIm = (im[bin] - im[mirror]) / 2
            val oddRe = (im[bin] + im[mirror]) / 2
            val oddIm = (re[mirror] - re[bin]) / 2
            val c = twiddleCos[bin]
            val s = twiddleSin[bin]
            val x = evenRe + oddRe * c - oddIm * s
            val y = evenIm + oddRe * s + oddIm * c
            power[bin] = x * x + y * y
        }
    }
}

/** A stored fingerprint's frames: 4 bytes each, most significant bit first. */
fun unpackFingerprint(bytes: ByteArray): IntArray =
    IntArray(bytes.size / 4) { frame ->
        (0 until 4).fold(0) { value, i -> (value shl 8) or (bytes[frame * 4 + i].toInt() and 0xff) }
    }

/**
 * The frame of [this] where [fingerprint] fits, if it does: true matches differ in up to 17% of
 * the bits (up to a third in poor recordings), and nearly anything else in at least 41%. Music
 * that's repeated in an episode can fit too, so of several it's the one nearest to frame [near],
 * or none if two are about as near. [fingerprint] has every [step]th frame of what it covers.
 */
fun IntArray.findFingerprint(fingerprint: IntArray, step: Int, near: Int): Int? {
    if (fingerprint.isEmpty()) return null
    val maxErrors = (MAX_BIT_ERROR_RATE * fingerprint.size * 32).toInt()
    // The frames next to a match nearly fit as well, so only the best of each group counts.
    val matches = mutableListOf<Int>()
    var lastFit = 0
    var bestErrors = 0
    for (start in 0..size - ((fingerprint.size - 1) * step + 1)) {
        var errors = 0
        var i = 0
        while (i < fingerprint.size && errors < maxErrors) {
            errors += Integer.bitCount(this[start + i * step] xor fingerprint[i])
            i++
        }
        if (errors >= maxErrors) continue
        if (matches.isEmpty() || start - lastFit > SAME_MATCH_FRAMES) {
            matches += start
            bestErrors = errors
        } else if (errors < bestErrors) {
            matches[matches.lastIndex] = start
            bestErrors = errors
        }
        lastFit = start
    }
    val nearest = matches.sortedBy { abs(it - near) }
    if (nearest.size > 1 && abs(nearest[1] - near) - abs(nearest[0] - near) < SAME_MATCH_FRAMES) return null
    return nearest.firstOrNull()
}

/** About a second. */
private const val SAME_MATCH_FRAMES = 31

private const val MAX_BIT_ERROR_RATE = 0.33

/** Converts mono audio from [inputRate] to [FINGERPRINT_RATE] for [output], low-passed first. */
class Resampler(inputRate: Int, private val output: StoryFingerprinter) {
    private val divisor = gcd(inputRate, FINGERPRINT_RATE)
    private val up = FINGERPRINT_RATE / divisor
    private val down = inputRate / divisor
    private val halfWidth = (ZERO_CROSSINGS * inputRate / FINGERPRINT_RATE.toDouble()).roundToInt().coerceAtLeast(ZERO_CROSSINGS)

    /** For each fraction of an input sample an output one can fall on, the filter around it. */
    private val filters = Array(up) { phase ->
        val cutoff = 2 * CUTOFF_HZ / inputRate
        val filter = DoubleArray(2 * halfWidth) { tap ->
            val x = tap - (halfWidth - 1) - phase.toDouble() / up
            val sinc = if (x == 0.0) 1.0 else sin(PI * cutoff * x) / (PI * cutoff * x)
            sinc * (0.5 + 0.5 * cos(PI * x / (halfWidth + 1)))
        }
        val sum = filter.sum()
        FloatArray(filter.size) { (filter[it] / sum).toFloat() }
    }

    // Starts with silence, so the first output sample is centred on the first input one.
    private var pending = FloatArray(halfWidth - 1)

    /** Which input sample [pending] starts at. */
    private var pendingStart = -(halfWidth - 1L)
    private var produced = 0L

    fun add(samples: FloatArray) {
        val input = pending + samples
        while (true) {
            val first = (produced * down / up - (halfWidth - 1) - pendingStart).toInt()
            if (first + 2 * halfWidth > input.size) {
                val keepFrom = first.coerceAtMost(input.size)
                pending = input.copyOfRange(keepFrom, input.size)
                pendingStart += keepFrom
                return
            }
            val filter = filters[(produced * down % up).toInt()]
            var sum = 0f
            for (tap in filter.indices) sum += filter[tap] * input[first + tap]
            output.add(sum)
            produced++
        }
    }

    private companion object {
        const val ZERO_CROSSINGS = 8
        const val CUTOFF_HZ = 3600.0

        tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
    }
}
