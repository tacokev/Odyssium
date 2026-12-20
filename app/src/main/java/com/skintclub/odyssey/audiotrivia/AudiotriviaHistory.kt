package com.skintclub.odyssey.audiotrivia

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/** One finished Audiotrivia session, with every round in it - kept in full (not just the
 * score) so the app can do more with a player's history later: which episodes they always
 * miss, how fast they've got, and so on. Serialized names are pinned so a minified build, or
 * a later version, can still read sessions saved by an earlier one. */
data class AudiotriviaSession(
    @SerializedName("startedAt") val startedAt: Long,
    @SerializedName("endedAt") val endedAt: Long,
    @SerializedName("clipSeconds") val clipSeconds: Int,
    @SerializedName("requirePartName") val requirePartName: Boolean,
    @SerializedName("autocomplete") val autocomplete: Boolean,
    @SerializedName("score") val score: Int,
    @SerializedName("bestStreak") val bestStreak: Int,
    @SerializedName("rounds") val rounds: List<AudiotriviaRound>,
) {
    val correctCount: Int get() = rounds.count { it.correct }
}

data class AudiotriviaRound(
    @SerializedName("episodeId") val episodeId: String,
    /** The answer as it was shown, e.g. "The Long End, Part 2". */
    @SerializedName("title") val title: String,
    @SerializedName("imageUrl") val imageUrl: String?,
    /** Where in the episode the clip started. */
    @SerializedName("clipStartMs") val clipStartMs: Long,
    @SerializedName("correct") val correct: Boolean,
    /** Gave up with Skip, rather than letting the clip run out. */
    @SerializedName("skipped") val skipped: Boolean,
    /** How far into the clip the right answer came in; null if it didn't. */
    @SerializedName("answerMs") val answerMs: Long?,
    @SerializedName("points") val points: Int,
    /** Every wrong guess, in order. */
    @SerializedName("wrongGuesses") val wrongGuesses: List<String>,
)

private data class AudiotriviaHistoryFile(
    @SerializedName("version") val version: Int,
    @SerializedName("sessions") val sessions: List<AudiotriviaSession>,
)

/** Every saved session, newest first, in a small JSON file of its own. */
object AudiotriviaHistory {
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val _sessions = MutableStateFlow<List<AudiotriviaSession>?>(null)

    /** Null until [load] has read the file. */
    val sessions: StateFlow<List<AudiotriviaSession>?> = _sessions.asStateFlow()

    private fun file(context: Context) = File(context.filesDir, "audiotrivia_sessions.json")

    fun load(context: Context) {
        if (_sessions.value != null) return
        val appContext = context.applicationContext
        scope.launch {
            mutex.withLock {
                if (_sessions.value != null) return@withLock
                _sessions.value = read(appContext)
            }
        }
    }

    fun add(context: Context, session: AudiotriviaSession) {
        val appContext = context.applicationContext
        scope.launch {
            mutex.withLock {
                val updated = listOf(session) + (_sessions.value ?: read(appContext))
                _sessions.value = updated
                runCatching {
                    file(appContext).writeText(gson.toJson(AudiotriviaHistoryFile(version = 1, sessions = updated)))
                }
            }
        }
    }

    private fun read(context: Context): List<AudiotriviaSession> =
        runCatching {
            gson.fromJson(file(context).readText(), AudiotriviaHistoryFile::class.java)?.sessions
        }.getOrNull()
            .orEmpty()
            // Gson skips Kotlin's null checks, so drop anything a damaged file left half-filled.
            .filter {
                @Suppress("SENSELESS_COMPARISON")
                it != null && it.rounds != null && it.rounds.all { round -> round != null && round.title != null && round.wrongGuesses != null }
            }
}
