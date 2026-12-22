package com.skintclub.odyssey.ui.screens.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.CommentReviewNotifyKey
import com.skintclub.odyssey.constants.NewContentCheckHoursKey
import com.skintclub.odyssey.constants.NewContentLastCheckKey
import com.skintclub.odyssey.constants.NewContentNotificationsKey
import com.skintclub.odyssey.constants.NotifyNewComicsKey
import com.skintclub.odyssey.constants.NotifyNewEpisodesKey
import com.skintclub.odyssey.constants.NotifyNewPodcastsKey
import com.skintclub.odyssey.notifications.DEFAULT_NEW_CONTENT_CHECK_HOURS
import com.skintclub.odyssey.notifications.NEW_CONTENT_CHECK_HOURS
import com.skintclub.odyssey.notifications.CommentReviewNotifier
import com.skintclub.odyssey.notifications.NewContentCheckResult
import com.skintclub.odyssey.notifications.NewContentNotifier
import com.skintclub.odyssey.ui.component.ExpressiveLargeTopAppBar
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.component.LargeTopBarExtraHeight
import com.skintclub.odyssey.ui.component.ListPreference
import com.skintclub.odyssey.ui.component.PreferenceEntry
import com.skintclub.odyssey.ui.component.PreferenceGroup
import com.skintclub.odyssey.ui.component.PreferenceGroupTitle
import com.skintclub.odyssey.ui.component.SwitchPreference
import com.skintclub.odyssey.ui.component.rememberLargeTopBarScrollBehavior
import com.skintclub.odyssey.ui.utils.backToMain
import com.skintclub.odyssey.utils.rememberPreference
import kotlinx.coroutines.launch

/** Settings > Notifications: whether to be told about new content on the club, which kinds,
 * and how often to check (see [NewContentNotifier]). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettings(
    navController: NavController,
    @Suppress("UNUSED_PARAMETER") scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    val largeTopBar = rememberLargeTopBarScrollBehavior()
    val coroutineScope = rememberCoroutineScope()
    var enabled by rememberPreference(NewContentNotificationsKey, defaultValue = true)
    var episodes by rememberPreference(NotifyNewEpisodesKey, defaultValue = true)
    var comics by rememberPreference(NotifyNewComicsKey, defaultValue = true)
    var podcasts by rememberPreference(NotifyNewPodcastsKey, defaultValue = true)
    var hours by rememberPreference(NewContentCheckHoursKey, defaultValue = DEFAULT_NEW_CONTENT_CHECK_HOURS)
    val lastCheck by rememberPreference(NewContentLastCheckKey, defaultValue = 0L)
    var commentReviews by rememberPreference(CommentReviewNotifyKey, defaultValue = true)
    var checking by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf<NewContentCheckResult?>(null) }
    var commentsDecided by remember { mutableStateOf(0) }

    // Notifications can be turned off for the app outside it, so check again on coming back.
    var allowed by remember { mutableStateOf(NewContentNotifier.canNotify(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = NewContentNotifier.canNotify(context) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = NewContentNotifier.canNotify(context)
    }
    val askToAllow: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !allowed &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    // Keep the background check in step with the settings.
    LaunchedEffect(enabled, hours) { NewContentNotifier.schedule(context) }

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .nestedScroll(largeTopBar.nestedScrollConnection)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)))
        Spacer(Modifier.height(LargeTopBarExtraHeight))
        PreferenceGroup {
            SwitchPreference(
                title = { Text("New content notifications") },
                description = "Get a notification when something new is added to the club",
                icon = { Icon(painterResource(R.drawable.notification), null) },
                checked = enabled,
                onCheckedChange = {
                    enabled = it
                    if (it && !allowed) askToAllow()
                },
            )
            if (enabled && !allowed) {
                PreferenceEntry(
                    title = { Text("Notifications are turned off") },
                    description = "Tap to allow Odyssium to send notifications",
                    icon = { Icon(painterResource(R.drawable.error), null) },
                    onClick = askToAllow,
                )
            }
        }

        PreferenceGroupTitle(title = "Notify me about")
        PreferenceGroup {
            SwitchPreference(
                title = { Text("New episodes") },
                icon = { Icon(painterResource(R.drawable.headphones), null) },
                checked = episodes,
                onCheckedChange = { episodes = it },
                isEnabled = enabled,
            )
            SwitchPreference(
                title = { Text("New comics") },
                icon = { Icon(painterResource(R.drawable.grid_view), null) },
                checked = comics,
                onCheckedChange = { comics = it },
                isEnabled = enabled,
            )
            SwitchPreference(
                title = { Text("New podcasts") },
                icon = { Icon(painterResource(R.drawable.radio), null) },
                checked = podcasts,
                onCheckedChange = { podcasts = it },
                isEnabled = enabled,
            )
            SwitchPreference(
                title = { Text("Comment approvals") },
                description = "When the club approves or turns down a comment you posted",
                icon = { Icon(painterResource(R.drawable.notification), null) },
                checked = commentReviews,
                onCheckedChange = {
                    commentReviews = it
                    if (it && !allowed) askToAllow()
                },
            )
        }

        PreferenceGroupTitle(title = "Checking")
        PreferenceGroup {
            ListPreference(
                title = { Text("Check every") },
                icon = { Icon(painterResource(R.drawable.update), null) },
                selectedValue = hours,
                values = NEW_CONTENT_CHECK_HOURS,
                valueText = { if (it == 1) "Hour" else if (it == 24) "Day" else "$it hours" },
                onValueSelected = { hours = it },
                isEnabled = enabled,
            )
            PreferenceEntry(
                title = { Text("Check now") },
                description = (when (val result = checkResult) {
                    null -> if (lastCheck > 0) {
                        "Last checked " + DateUtils.getRelativeTimeSpanString(lastCheck, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
                    } else {
                        "Not checked yet"
                    }
                    is NewContentCheckResult.Checked -> when {
                        result.firstCheck -> "Up to date - you'll hear about anything added from now on"
                        result.notified == 0 -> "Nothing new"
                        result.notified == 1 -> "1 new item"
                        else -> "${result.notified} new items"
                    }
                    NewContentCheckResult.NotLoggedIn -> "Log in to the club first"
                    NewContentCheckResult.Failed -> "Couldn't reach the club"
                }) + when (commentsDecided) {
                    0 -> ""
                    1 -> " · 1 comment reviewed"
                    else -> " · $commentsDecided comments reviewed"
                },
                icon = { Icon(painterResource(R.drawable.sync), null) },
                trailingContent = if (checking) {
                    { CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp)) }
                } else {
                    null
                },
                onClick = {
                    if (!checking) {
                        checking = true
                        coroutineScope.launch {
                            if (enabled) checkResult = NewContentNotifier.check(context)
                            // Waiting comments too, so Check now covers everything.
                            commentsDecided = CommentReviewNotifier.checkAll(context)
                            checking = false
                        }
                    }
                },
                isEnabled = enabled || commentReviews,
            )
        }
    }

    ExpressiveLargeTopAppBar(
        title = "Notifications",
        scrollBehavior = largeTopBar,
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain,
            ) {
                Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
            }
        },
    )
}
