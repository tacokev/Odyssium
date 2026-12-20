package com.skintclub.odyssey.audiotrivia

import kotlin.math.max

/** An episode's name as an Audiotrivia answer: [base] is the name without its part ("The
 * Long End"), [part] the part number of a multi-part episode. */
class AudiotriviaAnswer(val base: String, val part: Int?) {
    /** "The Long End, Part 2". */
    val full: String get() = if (part != null) "$base, Part $part" else base
}

enum class AudiotriviaVerdict { RIGHT, WRONG_PART, CLOSE, WRONG }

private val leadingNumberRegex = Regex("""^#\s*\d+\s*[:.\-]?\s*""")
private const val PART_WORD = """(\d+|one|two|three|four|five|six|i{1,3}|iv|v|vi)"""

/** ", Part 2", " (Part Two)", " Part 2 of 3" at the end of a title. */
private val partSuffixRegex = Regex("""[\s,:\-(]*\bpart\s+$PART_WORD(\s+of\s+\w+)?\)?\s*$""", RegexOption.IGNORE_CASE)

/** The same in a typed guess, where "pt 2", "pt. 2" and a bare trailing "2" count too. */
private val guessPartRegex = Regex("""[\s,:\-(]*(?:\b(?:part|pt\.?)\s*)?\b$PART_WORD\)?\s*$""", RegexOption.IGNORE_CASE)
private val shortNamePartRegex = Regex("""\bpart\s+(\d+)\s+of\s+\d+""", RegexOption.IGNORE_CASE)

private fun partNumber(word: String): Int? =
    word.lowercase().let { w ->
        w.toIntOrNull() ?: when (w) {
            "one", "i" -> 1
            "two", "ii" -> 2
            "three", "iii" -> 3
            "four", "iv" -> 4
            "five", "v" -> 5
            "six", "vi" -> 6
            else -> null
        }
    }

/** The answer for an episode map (see ClubClient.albumEpisodesFrom): its name without the
 * "#123:" in front, split from its part, which comes from the name or, failing that, the
 * "Part 2 of 3" in its short name. */
fun audiotriviaAnswerOf(episode: Map<String, Any>): AudiotriviaAnswer {
    val name = (episode["name"] as? String).orEmpty().replace(leadingNumberRegex, "").trim()
    val nameMatch = partSuffixRegex.find(name)
    val base = if (nameMatch != null) name.removeRange(nameMatch.range).trim() else name
    val part = nameMatch?.groupValues?.get(1)?.let(::partNumber)
        ?: (episode["short_name"] as? String)?.let { shortNamePartRegex.find(it) }?.groupValues?.get(1)?.toIntOrNull()
    return AudiotriviaAnswer(base, part)
}

/** Lowercase letters and digits only, with a leading article dropped - so punctuation,
 * spacing and "The" never cost anyone a point. */
private fun normalize(text: String, dropArticle: Boolean = true): String =
    text.lowercase()
        .replace("&", " and ")
        .replace(Regex("['’`]"), "")
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
        .let { if (dropArticle) it.removePrefix("the ").removePrefix("an ").removePrefix("a ") else it }
        .replace(" ", "")

private fun nameVerdict(guess: String, answer: String): AudiotriviaVerdict {
    val g = normalize(guess)
    val t = normalize(answer)
    if (g.isEmpty() || t.isEmpty()) return AudiotriviaVerdict.WRONG
    if (g == t) return AudiotriviaVerdict.RIGHT
    val distance = levenshtein(g, t)
    // A typo or two, with more slack for longer names.
    val allowed = when {
        t.length <= 4 -> 0
        t.length <= 10 -> 1
        else -> t.length / 7
    }
    return when {
        distance <= allowed -> AudiotriviaVerdict.RIGHT
        distance <= allowed + max(2, t.length / 5) -> AudiotriviaVerdict.CLOSE
        else -> AudiotriviaVerdict.WRONG
    }
}

/**
 * Whether [guess] names [answer]. With [requirePart], a multi-part episode's part has to be
 * typed too ("the long end part 2", "long end pt 2", "the long end 2"); the right name with no
 * part or the wrong one is [AudiotriviaVerdict.WRONG_PART]. Without it, any part typed is
 * ignored.
 */
fun judgeAudiotriviaGuess(guess: String, answer: AudiotriviaAnswer, requirePart: Boolean): AudiotriviaVerdict {
    // Strip a typed part off the guess - but only if the name alone doesn't already match,
    // so a title that really does end in a number isn't cut short.
    val whole = nameVerdict(guess, answer.base)
    val partMatch = guessPartRegex.find(guess)
    val guessBase = if (partMatch != null) guess.removeRange(partMatch.range) else guess
    val guessPart = partMatch?.groupValues?.get(1)?.let(::partNumber)
    val stripped = if (partMatch != null) nameVerdict(guessBase, answer.base) else AudiotriviaVerdict.WRONG

    if (!requirePart || answer.part == null) {
        return if (whole == AudiotriviaVerdict.RIGHT || stripped == AudiotriviaVerdict.RIGHT) {
            AudiotriviaVerdict.RIGHT
        } else if (whole == AudiotriviaVerdict.CLOSE || stripped == AudiotriviaVerdict.CLOSE) {
            AudiotriviaVerdict.CLOSE
        } else {
            AudiotriviaVerdict.WRONG
        }
    }
    return when {
        stripped == AudiotriviaVerdict.RIGHT && guessPart == answer.part -> AudiotriviaVerdict.RIGHT
        stripped == AudiotriviaVerdict.RIGHT || whole == AudiotriviaVerdict.RIGHT -> AudiotriviaVerdict.WRONG_PART
        stripped == AudiotriviaVerdict.CLOSE || whole == AudiotriviaVerdict.CLOSE -> AudiotriviaVerdict.CLOSE
        else -> AudiotriviaVerdict.WRONG
    }
}

/** Up to [limit] of [names] that contain what's been typed so far (ignoring case, spacing
 * and punctuation), the ones that start with it first. */
fun audiotriviaSuggestions(typed: String, names: List<String>, limit: Int = 6): List<String> {
    // Articles count here: "the lo" should bring up "The Long End" before "A Look Back".
    val query = normalize(typed, dropArticle = false)
    if (query.length < 2) return emptyList()
    val bare = normalize(typed)
    return names
        .mapNotNull { name ->
            val full = normalize(name, dropArticle = false)
            when {
                full.startsWith(query) -> 0 to name
                bare.isNotEmpty() && normalize(name).startsWith(bare) -> 1 to name
                full.contains(query) -> 2 to name
                else -> null
            }
        }
        .sortedBy { it.first }
        .take(limit)
        .map { it.second }
}

private fun levenshtein(a: String, b: String): Int {
    var previous = IntArray(b.length + 1) { it }
    var row = IntArray(b.length + 1)
    for (i in 1..a.length) {
        row[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            row[j] = minOf(row[j - 1] + 1, previous[j] + 1, previous[j - 1] + cost)
        }
        val swap = previous
        previous = row
        row = swap
    }
    return previous[b.length]
}
