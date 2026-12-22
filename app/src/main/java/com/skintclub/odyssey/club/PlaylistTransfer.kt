package com.skintclub.odyssey.club

import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Playlist files and lists in the formats of the AiO Playlist Import & Exporter browser
 * extension (github.com/CATEIN/aio-playlist-import-exporter), so playlists move between the
 * app, the extension and the club website.
 *
 * - **File** (`.aiopl`, `.json` or `.txt`): the club's own `contentgrouping` JSON, cut down to
 *   `{"metadata":{},"errors":[],"contentGroupings":[{"name","imageURL","contentList":[{"id"}]}]}`.
 * - **List**: episode links or bare ids separated by spaces, commas or new lines, optionally
 *   with `name: "..."` and `imageURL: "..."` anywhere in it.
 */
data class TransferPlaylist(
    val name: String,
    val imageUrl: String?,
    val contentIds: List<String>,
)

/** How an import went: the playlists made, in order, and how many of their episodes the club
 * doesn't list (left out when they play, until it does). */
data class PlaylistImportResult(
    val playlistIds: List<String>,
    val names: List<String>,
    val episodeCount: Int,
    val unknownCount: Int,
)

object PlaylistTransfer {
    const val DEFAULT_NAME = "Imported Playlist"
    private const val CONTENT_LINK_PREFIX = "https://$CLUB_WEB_HOST/content/"

    private val nameRegex = Regex("""name:\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
    private val imageRegex = Regex("""imageURL:\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
    private val contentPathRegex = Regex("""/content/([^/?#\s]+)""")
    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

    /** Reads a playlist file. Like the extension it's JSON whatever the extension, but a file
     * that isn't JSON is read as a list, so a `.txt` of links works too. Empty when it holds
     * no playlist with episodes. */
    fun parseFile(text: String): List<TransferPlaylist> {
        val json = runCatching { JsonParser.parseString(text) }.getOrNull()
        if (json == null || !(json.isJsonObject || json.isJsonArray)) {
            return listOfNotNull(parseList(text))
        }
        val groupings = when {
            json.isJsonArray -> json.asJsonArray
            json.asJsonObject.has("contentGroupings") -> json.asJsonObject.get("contentGroupings").takeIf { it.isJsonArray }?.asJsonArray
            else -> null
        }?.mapNotNull { it.takeIf(JsonElement::isJsonObject)?.asJsonObject }
            // A single grouping on its own, as the club's API returns it.
            ?: listOf(json.asJsonObject)
        return groupings.mapNotNull(::playlistOf)
    }

    private fun playlistOf(grouping: JsonObject): TransferPlaylist? {
        val ids = grouping.get("contentList")?.takeIf { it.isJsonArray }?.asJsonArray
            ?.mapNotNull { item ->
                when {
                    item.isJsonObject -> item.asJsonObject.get("id")?.takeIf { it.isJsonPrimitive }?.asString
                    item.isJsonPrimitive -> item.asString
                    else -> null
                }
            }
            ?.mapNotNull(::contentIdOf)
            ?.distinct()
            .orEmpty()
        if (ids.isEmpty()) return null
        return TransferPlaylist(
            name = grouping.get("name")?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.ifBlank { null } ?: DEFAULT_NAME,
            imageUrl = grouping.get("imageURL")?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.ifBlank { null },
            contentIds = ids,
        )
    }

    /** Reads a pasted list, as the extension's "Import List" does. Null when it has no episodes. */
    fun parseList(text: String): TransferPlaylist? {
        var rest = text
        val name = nameRegex.find(rest)?.also { rest = rest.replace(it.value, " ") }?.groupValues?.get(1)?.trim()
        val image = imageRegex.find(rest)?.also { rest = rest.replace(it.value, " ") }?.groupValues?.get(1)?.trim()
        val ids = rest.replace(',', ' ')
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }
            // name: or imageURL: without quotes is ignored, as in the extension.
            .filterNot { it.startsWith("name:", ignoreCase = true) || it.startsWith("imageurl:", ignoreCase = true) }
            .mapNotNull(::contentIdOf)
            .distinct()
        if (ids.isEmpty()) return null
        return TransferPlaylist(name?.ifBlank { null } ?: DEFAULT_NAME, image?.ifBlank { null }, ids)
    }

    /** The content id in a club link (`.../content/<id>`, with or without the host) or a bare
     * id; null for anything else, such as a link to another page. */
    private fun contentIdOf(token: String): String? {
        val trimmed = token.trim().trim('"', '\'', '[', ']', '(', ')', '<', '>')
        if (trimmed.isEmpty()) return null
        contentPathRegex.find(trimmed)?.let { return it.groupValues[1] }
        if (trimmed.contains('/') || trimmed.contains(':')) return null
        // Club ids are 15 or 18 letters and digits.
        return trimmed.takeIf { it.length in 15..18 && it.all(Char::isLetterOrDigit) }
    }

    /** [playlist] as a `.json` file the extension and the website import. */
    fun toFile(playlist: TransferPlaylist): String = gson.toJson(
        mapOf(
            "metadata" to emptyMap<String, Any>(),
            "errors" to emptyList<Any>(),
            "contentGroupings" to listOf(
                mapOf(
                    "name" to playlist.name,
                    "imageURL" to (playlist.imageUrl ?: ""),
                    "contentList" to playlist.contentIds.map { mapOf("id" to it) },
                ),
            ),
        ),
    )

    /** [playlist] as the extension's "Export List" text, with its name and cover included. */
    fun toList(playlist: TransferPlaylist): String = buildString {
        append("name: \"").append(playlist.name.replace("\"", "'")).append("\"\n")
        if (!playlist.imageUrl.isNullOrBlank()) append("imageURL: \"").append(playlist.imageUrl).append("\"\n")
        append(playlist.contentIds.joinToString(" ") { CONTENT_LINK_PREFIX + it })
    }

    /** A file name for [name]: the extension names files after the playlist. */
    fun fileName(name: String): String =
        name.replace(Regex("""[\\/:*?"<>|\u0000-\u001f]"""), "_").trim().ifBlank { "playlist" } + ".json"
}
