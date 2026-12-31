package com.skintclub.odyssey.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartySyncTest {
    @Test
    fun `clock and timeline`() {
        var now = 1000L
        val clock = ServerClock { now }
        assertNull(clock.now())
        now = 1100 // 100 ms there and back, on a server whose clock reads 50000 at the halfway point
        clock.addSample(PartyMessage.Pong(clientTime = 1000, serverReceiveTime = 50_000, serverSendTime = 50_000))
        assertEquals(50_050L, clock.now())
        val room = PartyRoom(isPlaying = true, position = 5000, lastUpdate = 50_000)
        assertEquals(5050L, room.positionAt(50_050))
        assertEquals(5000L, room.copy(isPlaying = false).positionAt(50_050))
        assertEquals(Correction(seek = false, rate = 1f), correction(20))
        assertEquals(Correction(seek = false, rate = 1.02f), correction(100))
        assertEquals(0.97f, correction(-900).rate)
        assertTrue(correction(4000).seek)
    }

    @Test
    fun `a slow round trip doesn't move the clock`() {
        var now = 100L
        val clock = ServerClock { now }
        clock.addSample(PartyMessage.Pong(0, 50_050, 50_050))
        assertEquals(50_100L, clock.now())
        now = 1100
        clock.addSample(PartyMessage.Pong(100, 51_000, 51_000))
        assertEquals(51_100L, clock.now())
        // One that took its time reaching the main thread is dated by when it arrived.
        now = 5000
        clock.addSample(PartyMessage.Pong(4000, 54_010, 54_010), received = 4020)
        assertEquals(55_000L, clock.now())
    }
}
