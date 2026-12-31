package com.skintclub.odyssey.party

import android.content.Context
import androidx.core.content.edit

/** Keeps what it takes to get back into a party if the app is closed during it. */
class PartySessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("party_session", Context.MODE_PRIVATE)

    fun save(session: PartySession?) = prefs.edit {
        clear()
        if (session == null) return@edit
        putString("server", session.server)
        putString("token", session.token)
        putString("addPolicy", session.addPolicy.name)
        putStringSet("trusted", session.trusted)
        putBoolean("autoAcceptJoins", session.autoAcceptJoins)
    }

    fun load(): PartySession? {
        val server = prefs.getString("server", null) ?: return null
        val token = prefs.getString("token", null) ?: return null
        return PartySession(
            server = server,
            token = token,
            addPolicy = AddPolicy.entries.find { it.name == prefs.getString("addPolicy", null) } ?: AddPolicy.ASK,
            trusted = prefs.getStringSet("trusted", null).orEmpty().toSet(),
            autoAcceptJoins = prefs.getBoolean("autoAcceptJoins", false),
        )
    }
}
