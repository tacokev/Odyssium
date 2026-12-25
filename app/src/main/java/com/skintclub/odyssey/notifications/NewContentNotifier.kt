package com.skintclub.odyssey.notifications

import android.annotation.SuppressLint
import android.Manifest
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
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.datastore.preferences.core.edit
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.skintclub.odyssey.MainActivity
import com.skintclub.odyssey.R
import com.skintclub.odyssey.club.CLUB_WEB_HOST
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.club.ClubContent
import com.skintclub.odyssey.club.ComicSeriesSnapshot
import com.skintclub.odyssey.constants.NewContentCheckHoursKey
import com.skintclub.odyssey.constants.NewContentLastCheckKey
import com.skintclub.odyssey.constants.NewContentNotificationsKey
import com.skintclub.odyssey.constants.NewContentSeenIdsKey
import com.skintclub.odyssey.constants.NotifyNewComicsKey
import com.skintclub.odyssey.constants.NotifyNewEpisodesKey
import com.skintclub.odyssey.constants.NotifyNewPodcastsKey
import com.skintclub.odyssey.utils.dataStore
import com.skintclub.odyssey.viewmodels.HOME_NEW_CONTENT_FETCH_COUNT
import com.skintclub.odyssey.viewmodels.NewContentKind
import com.skintclub.odyssey.viewmodels.newContentKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How often new content can be checked for, in hours. */
val NEW_CONTENT_CHECK_HOURS = listOf(1, 3, 6, 12, 24)
const val DEFAULT_NEW_CONTENT_CHECK_HOURS = 6

/** The outcome of one check, for Settings > Notifications to show. */
sealed interface NewContentCheckResult {
    /** [notified] items were new; on the very first check nothing counts as new. */
    data class Checked(val notified: Int, val firstCheck: Boolean) : NewContentCheckResult
    data object NotLoggedIn : NewContentCheckResult
    data object Failed : NewContentCheckResult
}

/**
 * Notifies about new episodes, comics and podcasts on the club, checking every few hours in
 * the background with the same request the Home page's new content shelf uses
 * ([ClubClient.fetchNewContent]), and sorting it the same way ([newContentKind]).
 *
 * Runs on the system's JobScheduler, so there's no extra library and nothing running between
 * checks; the system picks the moment within each period, once there's a network, and keeps
 * the schedule over a reboot.
 */
object NewContentNotifier {
    private const val JOB_ID = 0x0D55E7
    private const val CHANNEL_ID = "new_content"
    private const val GROUP_KEY = "com.skintclub.odyssey.NEW_CONTENT"
    private const val SUMMARY_ID = 0x0D55E8

    /** Enough to cover the ids the request returns, with room for some to drop off and back. */
    private const val MAX_SEEN_IDS = 300

    /** Starts, changes or stops the background check to match the settings. Safe to call
     * often: an unchanged schedule is left alone, so its timing doesn't restart. */
    suspend fun schedule(context: Context) {
        val prefs = context.dataStore.data.first()
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        val enabled = prefs[NewContentNotificationsKey] ?: true
        if (!enabled) {
            scheduler.cancel(JOB_ID)
            return
        }
        val hours = prefs[NewContentCheckHoursKey] ?: DEFAULT_NEW_CONTENT_CHECK_HOURS
        val intervalMs = hours * 60L * 60L * 1000L
        val pending = scheduler.allPendingJobs.firstOrNull { it.id == JOB_ID }
        if (pending != null && pending.intervalMillis == intervalMs) return
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, NewContentJobService::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(intervalMs, intervalMs / 4)
            .setPersisted(true)
            .build()
        runCatching { scheduler.schedule(job) }.onFailure { it.printStackTrace() }
    }

    /** Fetches the newest content and notifies about what wasn't there last time. */
    suspend fun check(context: Context): NewContentCheckResult {
        val clubClient = ClubClient(context)
        if (!clubClient.isLoggedIn()) return NewContentCheckResult.NotLoggedIn
        val content = try {
            clubClient.fetchNewContent(HOME_NEW_CONTENT_FETCH_COUNT)
        } catch (e: Exception) {
            e.printStackTrace()
            return NewContentCheckResult.Failed
        }
        if (content.isEmpty()) return NewContentCheckResult.Failed

        val prefs = context.dataStore.data.first()
        val seen = prefs[NewContentSeenIdsKey]
        val wanted = buildSet {
            if (prefs[NotifyNewEpisodesKey] ?: true) add(NewContentKind.Episode)
            if (prefs[NotifyNewComicsKey] ?: true) add(NewContentKind.Comic)
            if (prefs[NotifyNewPodcastsKey] ?: true) add(NewContentKind.Podcast)
        }
        val comicIds = ComicSeriesSnapshot.load(context).flatMapTo(HashSet()) { series -> series.contentList.map { it.id } }
        // The first check only learns what's already there, rather than announcing all of it.
        val fresh = if (seen == null) {
            emptyList()
        } else {
            content
                .filter { it.id.isNotBlank() && it.id !in seen }
                .mapNotNull { item -> newContentKind(item, comicIds)?.takeIf { it in wanted }?.let { item to it } }
        }

        context.dataStore.edit {
            it[NewContentSeenIdsKey] = (content.map { item -> item.id } + seen.orEmpty()).distinct().take(MAX_SEEN_IDS).toSet()
            it[NewContentLastCheckKey] = System.currentTimeMillis()
        }
        // Oldest first, so the newest ends up on top.
        fresh.asReversed().forEach { (item, kind) -> notify(context, item, kind) }
        if (fresh.size > 1) notifySummary(context, fresh.size)
        return NewContentCheckResult.Checked(fresh.size, firstCheck = seen == null)
    }

    fun canNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "New on the club", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "New episodes, comics and podcasts"
            },
        )
    }

    // canNotify checks the permission, which lint can't see.
    @SuppressLint("MissingPermission")
    private suspend fun notify(context: Context, item: ClubContent, kind: NewContentKind) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val title = when (kind) {
            NewContentKind.Episode -> "New episode"
            NewContentKind.Comic -> "New comic"
            NewContentKind.Podcast -> "New podcast"
            else -> "New on the club"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.small_icon)
            .setContentTitle(title)
            .setContentText(item.name)
            .setLargeIcon(thumbnail(context, item.thumbnailMedium ?: item.thumbnailSmall))
            .setContentIntent(openIntent(context, item.id))
            .setAutoCancel(true)
            .setGroup(GROUP_KEY)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(item.id.hashCode(), notification) }
    }

    /** Bundles several at once under one heading. */
    // canNotify checks the permission, which lint can't see.
    @SuppressLint("MissingPermission")
    private fun notifySummary(context: Context, count: Int) {
        if (!canNotify(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.small_icon)
            .setContentTitle("$count new on the club")
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(SUMMARY_ID, notification) }
    }

    /** Opens the item in the app, through the same handling as a club link. */
    private fun openIntent(context: Context, contentId: String): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://$CLUB_WEB_HOST/content/$contentId"))
            .setClass(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            contentId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private suspend fun thumbnail(context: Context, url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        val size = context.resources.getDimensionPixelSize(android.R.dimen.notification_large_icon_width)
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(size)
            .allowHardware(false)
            .build()
        val result = withTimeoutOrNull(15_000) { context.imageLoader.execute(request) }
        return (result as? SuccessResult)?.drawable?.toBitmap()
    }
}

/** Runs [NewContentNotifier.check] when the system says it's time. */
class NewContentJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        running = scope.launch {
            runCatching { NewContentNotifier.check(applicationContext) }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return true
    }
}
