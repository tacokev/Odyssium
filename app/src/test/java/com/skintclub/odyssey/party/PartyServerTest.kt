package com.skintclub.odyssey.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PartyServerTest {
    @Test
    fun `server addresses`() {
        assertEquals("wss://party.example.com/ws", PartyServer.url("party.example.com"))
        assertEquals("wss://party.example.com/ws", PartyServer.url("https://party.example.com/"))
        assertEquals("ws://100.101.102.103:8080/ws", PartyServer.url("100.101.102.103:8080"))
        assertEquals("ws://[::1]:8080/ws", PartyServer.url("[::1]:8080"))
        assertNull(PartyServer.url("not a host"))
        assertNull(PartyServer.url(" "))
    }

    @Test
    fun invites() {
        val servers = listOf(
            "wss://party.example.com/ws", "ws://localhost:8080/ws", "ws://party.example.com/ws", "wss://x.com/odyssey/ws",
            "wss://192.168.1.5/ws",
        )
        for (server in servers) {
            assertEquals(PartyInvite("ABCD1234", server), PartyServer.parseInvite(PartyServer.invite(server, "ABCD1234")))
        }
        assertEquals("party.example.com/ABCD1234", PartyServer.invite("wss://party.example.com/ws", "ABCD1234"))
        assertEquals(PartyInvite("ABCD1234"), PartyServer.parseInvite(" abcd1234 "))
        assertNull(PartyServer.parseInvite("party.example.com"))
    }
}
