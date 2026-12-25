package com.skintclub.odyssey.notifications

import android.os.Build
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.skintclub.odyssey.MainActivity
import com.skintclub.odyssey.R
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.constants.CommentReviewNotifyKey
import com.skintclub.odyssey.utils.dataStore
import com.skintclub.odyssey.utils.get
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File
import java.util.concurrent.TimeUnit

/** A comment this phone posted that's waiting for the club's review, and whether to say when
 * it's been reviewed. */
data class PendingCommentReview(
    val id: String,
    val relatedToId: String,
    val message: String,
    val postedAt: Long,
    /** Set once a check has found it waiting, so that it later going missing means it was
     * turned down rather than that the club never showed it to us. */
    val seenPending: Boolean = false,
    /** The screen the notification opens (the comment board), or null to just open the app. */
    val openRoute: String? = null,
)

/**
 * Watches comments posted from the app until the club approves or turns them down, then posts
 * a notification saying which. A periodic [JobScheduler] job does the checking, scheduled only
 * while something is waiting. Settings > Notifications > Comment approvals turns it off.
 */
object CommentReviewNotifier {
    const val CHANNEL_ID = "comment_reviews"
    private const val JOB_ID = 0x0C0E_17
    private const val FILE_NAME = "comment_reviews.json"
    /** After this long without a decision, stop checking. */
    private val GIVE_UP_AFTER_MS = TimeUnit.DAYS.toMillis(7)
    private val gson = Gson()
    private val lock = Any()

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    fun load(context: Context): List<PendingCommentReview> = synchronized(lock) {
        runCatching {
            val text = file(context).takeIf { it.exists() }?.readText() ?: return@runCatching emptyList()
            gson.fromJson<List<PendingCommentReview>>(text, object : TypeToken<List<PendingCommentReview>>() {}.type)
        }.getOrNull().orEmpty()
    }

    private fun save(context: Context, reviews: List<PendingCommentReview>) = synchronized(lock) {
        val f = file(context)
        if (reviews.isEmpty()) f.delete() else f.writeText(gson.toJson(reviews))
    }

    /** Whether to notify about posted comments at all. */
    fun isEnabled(context: Context): Boolean = context.dataStore[CommentReviewNotifyKey] ?: true

    /** Starts watching a just-posted comment. */
    fun watch(context: Context, review: PendingCommentReview) {
        if (!isEnabled(context)) return
        save(context, load(context).filterNot { it.id == review.id } + review)
        schedule(context)
    }

    /** Makes sure the check is scheduled while something is waiting: called when the app
     * starts, so a job lost or left over from an older build gets replaced. */
    fun ensureScheduled(context: Context) {
        if (load(context).isNotEmpty() && isEnabled(context)) schedule(context)
    }

    private fun schedule(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        // Left alone if already scheduled - unless it was scheduled for a different service, as
        // a job from an older build can be.
        if (scheduler.getPendingJob(JOB_ID)?.service?.className == CommentReviewJob::class.java.name) return
        scheduler.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(context, CommentReviewJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                // The shortest period Android allows.
                .setPeriodic(TimeUnit.MINUTES.toMillis(15))
                .setPersisted(true)
                .build(),
        )
    }

    private fun cancel(context: Context) {
        context.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID)
    }

    /** Checks every waiting comment once, notifying about the ones that have been decided.
     * Returns how many were. */
    suspend fun checkAll(context: Context): Int {
        if (!isEnabled(context)) {
            save(context, emptyList())
            cancel(context)
            return 0
        }
        var decided = 0
        val clubClient = ClubClient(context)
        val now = System.currentTimeMillis()
        val remaining = load(context).mapNotNull { review ->
            val outcome = try {
                outcomeOf(review, clubClient.fetchComment(review.id))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Timber.w(e, "Couldn't check comment ${review.id}")
                return@mapNotNull review
            }
            when (outcome) {
                Outcome.WAITING -> review.copy(seenPending = true).takeIf { now - review.postedAt < GIVE_UP_AFTER_MS }
                Outcome.UNKNOWN -> review.takeIf { now - review.postedAt < GIVE_UP_AFTER_MS }
                Outcome.APPROVED, Outcome.TURNED_DOWN -> {
                    notify(context, review, approved = outcome == Outcome.APPROVED)
                    decided++
                    null
                }
            }
        }
        // Keep anything posted while this check ran.
        val checkedIds = load(context).map { it.id }.toSet()
        synchronized(lock) {
            val added = load(context).filter { it.id !in checkedIds }
            save(context, remaining + added)
        }
        if (load(context).isEmpty()) cancel(context)
        return decided
    }

    private enum class Outcome { WAITING, APPROVED, TURNED_DOWN, UNKNOWN }

    private fun outcomeOf(review: PendingCommentReview, json: String): Outcome {
        val root = runCatching { JsonParser.parseString(json) }.getOrNull() ?: return Outcome.UNKNOWN
        val obj = root.takeIf { it.isJsonObject }?.asJsonObject ?: return Outcome.UNKNOWN
        val list = obj.get("comments")?.takeIf { it.isJsonArray }?.asJsonArray ?: return Outcome.UNKNOWN
        val comment = list.mapNotNull { it.takeIf { e -> e.isJsonObject }?.asJsonObject }
            .firstOrNull { it.get("id")?.takeIf { e -> e.isJsonPrimitive }?.asString == review.id }
        if (comment == null) {
            // Gone once we'd seen it waiting: removed, so turned down.
            return if (review.seenPending) Outcome.TURNED_DOWN else Outcome.UNKNOWN
        }
        val status = comment.get("status")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
        val pending = comment.get("isPending")?.takeIf { it.isJsonPrimitive }?.asBoolean
        return when {
            status.equals("Approved", ignoreCase = true) -> Outcome.APPROVED
            Regex("(?i)reject|declin|denied|removed|deleted").containsMatchIn(status) -> Outcome.TURNED_DOWN
            pending == true || status.isBlank() || Regex("(?i)pending|review|submitted|new").containsMatchIn(status) -> Outcome.WAITING
            else -> Outcome.TURNED_DOWN
        }
    }

    // canNotify checks the permission, which lint can't see.
    @SuppressLint("MissingPermission")
    private fun notify(context: Context, review: PendingCommentReview, approved: Boolean) {
        if (!NewContentNotifier.canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        // Android 7 has no channels.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Comment reviews", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "When the club approves or turns down a comment you posted"
                },
            )
        }
        val open = PendingIntent.getActivity(
            context,
            review.id.hashCode(),
            Intent(context, MainActivity::class.java)
                .apply { review.openRoute?.let { putExtra(MainActivity.EXTRA_OPEN_ROUTE, it) } }
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.small_icon)
            .setContentTitle(if (approved) "Your comment was approved" else "Your comment wasn't approved")
            .setContentText(review.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(review.message))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(review.id.hashCode(), notification)
    }
}

/** The periodic check behind [CommentReviewNotifier]. */
class CommentReviewJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        running = scope.launch {
            try {
                CommentReviewNotifier.checkAll(applicationContext)
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return true
    }
}
