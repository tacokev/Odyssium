package com.skintclub.odyssey.party

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** What an invite says: a room code, and the server it's on unless it's just the code. */
data class PartyInvite(val code: String, val server: String? = null)

/** Server addresses and invites, by the same rules as the web extension's `lib/server.js`. */
object PartyServer {
    /** Home network and Tailscale addresses, which are reached without encryption. */
    private val LOCAL = Regex(
        """^(localhost|127\.|10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|100\.(6[4-9]|[7-9]\d|1[01]\d|12[0-7])\.|\[)""",
    )
    private val SCHEME = Regex("^(?:http|ws)(s?)://", RegexOption.IGNORE_CASE)
    private val CODE = Regex("^[a-z0-9]{8}$", RegexOption.IGNORE_CASE)

    /** The WebSocket address of a server typed as just a host, or as any http(s)/ws(s) URL.
     * Null if it isn't valid. */
    fun url(input: String): String? {
        val typed = input.trim()
        if (typed.isEmpty() || typed.any { it.isWhitespace() }) return null
        val scheme = SCHEME.find(typed)
        val secure = if (scheme != null) scheme.groupValues[1].isNotEmpty() else !LOCAL.containsMatchIn(typed)
        val rest = scheme?.let { typed.substring(it.range.last + 1) } ?: typed
        val url = parse(secure, rest) ?: return null
        return format(secure, url, if (url.encodedPath == "/") "/ws" else url.encodedPath)
    }

    /** "server/CODE", the form an invite is shared in. [server] is an address from [url]. */
    fun invite(server: String, code: String): String {
        val secure = server.startsWith("wss://")
        val url = parse(secure, server.substringAfter("://")) ?: return code
        val host = authority(url)
        val assumed = url(host)?.startsWith("wss://")
        val scheme = if (assumed == secure) "" else if (secure) "wss://" else "ws://"
        return "$scheme$host${if (url.encodedPath == "/ws") "" else url.encodedPath}/$code"
    }

    /** Null if [input] is neither an invite nor a bare code. */
    fun parseInvite(input: String): PartyInvite? {
        val typed = input.trim()
        if (CODE.matches(typed)) return PartyInvite(typed.uppercase())
        val slash = typed.lastIndexOf('/')
        val code = typed.substring(slash + 1)
        if (slash <= 0 || !CODE.matches(code)) return null
        return url(typed.substring(0, slash))?.let { PartyInvite(code.uppercase(), it) }
    }

    // HttpUrl only knows http and https, which have the same default ports as ws and wss.
    private fun parse(secure: Boolean, rest: String): HttpUrl? = "${if (secure) "https" else "http"}://$rest".toHttpUrlOrNull()

    private fun format(secure: Boolean, url: HttpUrl, path: String) = "${if (secure) "wss" else "ws"}://${authority(url)}$path"

    private fun authority(url: HttpUrl): String {
        val host = if (':' in url.host) "[${url.host}]" else url.host
        return if (url.port == HttpUrl.defaultPort(url.scheme)) host else "$host:${url.port}"
    }
}
