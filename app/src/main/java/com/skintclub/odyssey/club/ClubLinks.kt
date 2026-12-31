package com.skintclub.odyssey.club

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/*
 * Links into the club's web app (app.adventuresinodyssey.com), which the app opens itself -
 * from anywhere on the phone (see the manifest's intent filter) or pasted into the search bar.
 * The web app's routes: /content/{id}[/{scrollTo}], /contentGroup/{id},
 * /contentGroup/{groupingId}/content/{contentId} (a content item opened from its grouping), and
 * /video?id={id}. A content item's link can end in &t={milliseconds}, where to start playing it.
 * On /content links that "&t=" follows the id directly, with no "?".
 */

const val CLUB_WEB_HOST = "app.adventuresinodyssey.com"

sealed interface ClubLink {
    /** A content item - an episode, podcast, comic, article... - and, if the link came through
     * one, the grouping it was opened from. [startMs] is where to start playing it, if the
     * link says. */
    data class Content(val contentId: String, val groupingId: String? = null, val startMs: Long? = null) : ClubLink

    data class Grouping(val groupingId: String) : ClubLink
}

private val clubIdRegex = Regex("""^[A-Za-z0-9]{15,18}$""")
private val pathStartRegex = Regex("""&t=(\d+)""")

/** [input] as a club link, or null if it isn't one. Tolerates surrounding whitespace and a
 * missing scheme, since a link pasted into search may have either. */
fun parseClubLink(input: String): ClubLink? {
    val trimmed = input.trim()
    val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
    val url = withScheme.toHttpUrlOrNull() ?: return null
    if (!url.host.equals(CLUB_WEB_HOST, ignoreCase = true)) return null
    // What follows an "&" in the path is parameters, not part of the id.
    val segments = url.pathSegments.map { it.substringBefore('&') }.filter { it.isNotBlank() }
    val startMs = (url.queryParameter("t") ?: pathStartRegex.find(url.encodedPath)?.groupValues?.get(1))
        ?.takeWhile { it in '0'..'9' }
        ?.toLongOrNull()
    fun idAt(index: Int) = segments.getOrNull(index)?.takeIf { clubIdRegex.matches(it) }
    return when (segments.firstOrNull()?.lowercase()) {
        "content" -> idAt(1)?.let { ClubLink.Content(it, startMs = startMs) }
        "video" -> url.queryParameter("id")?.takeIf { clubIdRegex.matches(it) }?.let { ClubLink.Content(it, startMs = startMs) }
        "contentgroup" -> {
            val groupingId = idAt(1) ?: return null
            if (segments.getOrNull(2)?.lowercase() == "content") {
                idAt(3)?.let { ClubLink.Content(it, groupingId, startMs) }
            } else {
                ClubLink.Grouping(groupingId)
            }
        }
        else -> null
    }
}
