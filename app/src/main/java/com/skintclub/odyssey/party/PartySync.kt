package com.skintclub.odyssey.party

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Estimates the server's clock from ping round trips, trusting the quickest recent one.
 * [localNow] is a clock that never jumps, in milliseconds.
 */
class ServerClock(private val localNow: () -> Long) {
    private class Sample(val roundTrip: Long, val offset: Double)

    private val samples = ArrayDeque<Sample>()

    val ready: Boolean get() = samples.isNotEmpty()

    /** Takes a reply to a ping. [received] is the local time it arrived, before any wait for
     * the main thread. */
    fun addSample(pong: PartyMessage.Pong, received: Long = localNow()) {
        val roundTrip = received - pong.clientTime - (pong.serverSendTime - pong.serverReceiveTime)
        if (pong.serverSendTime == 0L || roundTrip !in 0..MAX_ROUND_TRIP_MS) return
        samples += Sample(roundTrip, pong.serverSendTime + roundTrip / 2.0 - received)
        if (samples.size > MAX_SAMPLES) samples.removeFirst()
    }

    /** The time on the server, or null until a ping has been answered. */
    fun now(): Long? {
        val best = samples.minByOrNull { it.roundTrip } ?: return null
        return (localNow() + best.offset).roundToLong()
    }

    private companion object {
        const val MAX_SAMPLES = 10
        const val MAX_ROUND_TRIP_MS = 3000L
    }
}

/** Where the room is at server time [now]. */
fun PartyRoom.positionAt(now: Long?): Long =
    if (!isPlaying || lastUpdate == 0L || now == null) position else position + (now - lastUpdate).coerceAtLeast(0)

data class Correction(val seek: Boolean, val rate: Float)

private const val IN_SYNC_MS = 40L
private const val SEEK_MS = 1000L
private const val MAX_RATE_CHANGE = 0.03f

/** How to bring a player [driftMs] behind (or, if negative, ahead of) the room back in line: a
 * speed change too small to notice, or a seek when that would take too long. */
fun correction(driftMs: Long): Correction = when {
    abs(driftMs) > SEEK_MS -> Correction(seek = true, rate = 1f)
    abs(driftMs) < IN_SYNC_MS -> Correction(seek = false, rate = 1f)
    else -> Correction(seek = false, rate = 1f + (driftMs / 5000f).coerceIn(-MAX_RATE_CHANGE, MAX_RATE_CHANGE))
}
