package com.skintclub.odyssey.club

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** The Corner Booth: the club's comment board. An Article, since the club sometimes puts news
 * on it, with comments under it. */
const val CORNER_BOOTH_ID = "a35Up000000Qn9xIAC"

const val ODYSSEY_COMMENT_BOARD_ROUTE = "odyssey_comment_board"

/** The club's posting guidelines for comments: an article. */
const val COMMENT_GUIDELINES_ID = "a354W0000046ne5QAA"

/** The club's limit on a comment's length. */
const val COMMENT_MAX_LENGTH = 255

/** One comment from the club's `comment/search`, with its replies. */
data class ClubComment(
    val id: String,
    val userName: String,
    /** The commenter's chosen badge or character picture. */
    val userPicture: String?,
    val message: String,
    /** New comments wait for the club's approval before others see them. */
    val isPending: Boolean,
    val createdAt: Instant?,
    /** What it was posted on: a page's id and name, and its kind ("Content", "Content Grouping",
     * or "Comment" for a reply). */
    val relatedToId: String?,
    val relatedToName: String?,
    val relatedToObject: String?,
    val replies: List<ClubComment>,
) {
    /** [relatedToObject] without spaces, underscores or a Salesforce "__c", lowercased:
     * "content", "contentgrouping" or "comment". */
    val relatedKind: String?
        get() = relatedToObject?.lowercase()?.removeSuffix("__c")?.filter { it.isLetter() }
}

data class ClubCommentsPage(
    val comments: List<ClubComment>,
    /** Null when the response doesn't say; then more is assumed while a page comes back full. */
    val totalPages: Int?,
)

/** Reads [ClubClient.fetchComments]' JSON. It's read loosely, by the field names
 * adventuresinodyssey-py documents, so a field the club renames or leaves out is just missing
 * rather than failing the whole page. */
fun parseCommentsPage(json: String): ClubCommentsPage {
    val root = JsonParser.parseString(json)
    val obj = root.takeIf { it.isJsonObject }?.asJsonObject
    val list = when {
        obj != null -> obj.get("comments")
        root.isJsonArray -> root
        else -> null
    }
    val totalPages = obj?.getAsJsonObject("metadata")?.int("totalPageCount")
    return ClubCommentsPage(comments = commentsOf(list), totalPages = totalPages)
}

/** The comment the club sent back for a post, if it sent one: the comment itself, wrapped as
 * "comment", or a one-comment list. */
fun parsePostedComment(json: String): ClubComment? {
    val root = runCatching { JsonParser.parseString(json) }.getOrNull() ?: return null
    val obj = root.takeIf { it.isJsonObject }?.asJsonObject
    val candidate = when {
        obj == null -> root.takeIf { it.isJsonArray }?.asJsonArray?.firstOrNull()
        obj.has("id") -> obj
        obj.get("comment")?.isJsonObject == true -> obj.get("comment")
        else -> obj.get("comments")?.takeIf { it.isJsonArray }?.asJsonArray?.firstOrNull()
    }
    return candidate?.takeIf { it.isJsonObject }?.asJsonObject?.let(::commentOf)
}

private fun commentsOf(list: JsonElement?): List<ClubComment> =
    list?.takeIf { it.isJsonArray }?.asJsonArray
        ?.mapNotNull { it.takeIf(JsonElement::isJsonObject)?.asJsonObject?.let(::commentOf) }
        .orEmpty()

private fun commentOf(obj: JsonObject): ClubComment? {
    val id = obj.string("id") ?: return null
    return ClubComment(
        id = id,
        userName = obj.string("userName") ?: obj.string("user_name") ?: "Someone",
        userPicture = obj.string("userProfilePicture"),
        message = obj.string("message").orEmpty(),
        isPending = obj.get("isPending")?.takeIf { it.isJsonPrimitive }?.asBoolean
            ?: obj.string("status")?.let { !it.equals("Approved", ignoreCase = true) }
            ?: false,
        createdAt = obj.entrySet()
            .firstOrNull { (key, value) -> key.contains("created", ignoreCase = true) && value.isJsonPrimitive }
            ?.value?.asString?.let(::parseClubTime),
        relatedToId = obj.string("relatedToId"),
        relatedToName = obj.string("relatedToName"),
        relatedToObject = obj.string("relatedToObject"),
        replies = commentsOf(obj.get("comments")).sortedBy { it.createdAt },
    )
}

private fun JsonObject.string(key: String): String? =
    get(key)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }

private fun JsonObject.int(key: String): Int? =
    get(key)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asInt }.getOrNull() }

/** "2026-12-21T05:03:00.000Z", "2026-12-21T05:03:00.000+0000", or a bare date. */
private fun parseClubTime(text: String): Instant? =
    runCatching { Instant.parse(text) }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(text.replace(Regex("""([+-]\d{2})(\d{2})$"""), "$1:$2")).toInstant() }.getOrNull()
        ?: runCatching { LocalDateTime.parse(text.removeSuffix("Z")).toInstant(ZoneOffset.UTC) }.getOrNull()
        ?: runCatching { LocalDate.parse(text.take(10)).atStartOfDay().toInstant(ZoneOffset.UTC) }.getOrNull()
