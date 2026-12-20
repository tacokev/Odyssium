package com.skintclub.odyssey.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import com.skintclub.odyssey.utils.UpdateInstaller
import kotlinx.coroutines.Job
import java.io.File
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.skintclub.odyssey.BuildConfig
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.AutoUpdateCheckKey
import com.skintclub.odyssey.constants.LastUpdateCheckKey
import com.skintclub.odyssey.ui.component.ExpressiveLargeTopAppBar
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.component.LargeTopBarExtraHeight
import com.skintclub.odyssey.ui.component.PreferenceEntry
import com.skintclub.odyssey.ui.component.PreferenceGroup
import com.skintclub.odyssey.ui.component.SwitchPreference
import com.skintclub.odyssey.ui.component.rememberLargeTopBarScrollBehavior
import com.skintclub.odyssey.ui.utils.backToMain
import com.skintclub.odyssey.utils.AppRelease
import com.skintclub.odyssey.utils.UpdateChecker
import com.skintclub.odyssey.utils.rememberPreference
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data object UpToDate : UpdateCheckState
    data class Available(val release: AppRelease) : UpdateCheckState
    data object Failed : UpdateCheckState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSettings(
    navController: NavController,
    @Suppress("UNUSED_PARAMETER") scrollBehavior: TopAppBarScrollBehavior,
) {
    val largeTopBar = rememberLargeTopBarScrollBehavior()
    val coroutineScope = rememberCoroutineScope()
    var autoCheck by rememberPreference(AutoUpdateCheckKey, defaultValue = true)
    var lastCheck by rememberPreference(LastUpdateCheckKey, defaultValue = 0L)
    var state by remember { mutableStateOf<UpdateCheckState>(UpdateCheckState.Idle) }
    var showDialog by remember { mutableStateOf(false) }

    val checkNow: () -> Unit = {
        state = UpdateCheckState.Checking
        coroutineScope.launch {
            state = try {
                val release = UpdateChecker.latestRelease()
                lastCheck = System.currentTimeMillis()
                if (UpdateChecker.isNewer(release)) {
                    showDialog = true
                    UpdateCheckState.Available(release)
                } else {
                    UpdateCheckState.UpToDate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                UpdateCheckState.Failed
            }
        }
    }

    (state as? UpdateCheckState.Available)?.release?.takeIf { showDialog }?.let { release ->
        UpdateDialog(release = release, onDismiss = { showDialog = false })
    }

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
                title = { Text("Check for updates automatically") },
                description = "Look for a new release on GitHub once a day when the app opens",
                icon = { Icon(painterResource(R.drawable.sync), null) },
                checked = autoCheck,
                onCheckedChange = { autoCheck = it },
            )
            PreferenceEntry(
                title = { Text("Check now") },
                description = when (val current = state) {
                    UpdateCheckState.Idle -> "Current version ${BuildConfig.VERSION_NAME}"
                    UpdateCheckState.Checking -> "Checking…"
                    UpdateCheckState.UpToDate -> "Up to date (${BuildConfig.VERSION_NAME})"
                    is UpdateCheckState.Available -> "${current.release.name} is available"
                    UpdateCheckState.Failed -> "Couldn't reach GitHub"
                },
                icon = { Icon(painterResource(R.drawable.update), null) },
                trailingContent = if (state == UpdateCheckState.Checking) {
                    { CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp)) }
                } else {
                    null
                },
                onClick = {
                    when (state) {
                        UpdateCheckState.Checking -> Unit
                        is UpdateCheckState.Available -> showDialog = true
                        else -> checkNow()
                    }
                },
            )
        }
    }

    ExpressiveLargeTopAppBar(
        title = "Updates",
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

private sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    /** [progress] is 0 to 1, or null while the size isn't known. */
    data class Downloading(val progress: Float?) : UpdateDownloadState
    /** Downloaded, waiting for the user to allow this app to install others. */
    data class NeedsPermission(val apk: File) : UpdateDownloadState
    /** Handed to the system installer; kept so Install can reopen it if the user backed out. */
    data class Downloaded(val apk: File) : UpdateDownloadState
    data class Failed(val message: String) : UpdateDownloadState
}

/** A new release: its notes, then Update, which downloads its APK here (with progress) and opens
 * the system installer. Later closes it, and when [onSkip] is given, Skip this version. A release
 * with no APK attached, or a failed download, can still be opened in the browser. */
@Composable
fun UpdateDialog(
    release: AppRelease,
    onDismiss: () -> Unit,
    onSkip: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()
    var state by remember(release) { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    val installOrAskPermission: (File) -> Unit = { apk ->
        if (UpdateInstaller.canInstall(context)) {
            UpdateInstaller.install(context, apk)
            state = UpdateDownloadState.Downloaded(apk)
        } else {
            state = UpdateDownloadState.NeedsPermission(apk)
            UpdateInstaller.openInstallPermissionSettings(context)
        }
    }
    val startDownload: () -> Unit = {
        state = UpdateDownloadState.Downloading(null)
        downloadJob = coroutineScope.launch {
            try {
                val apk = UpdateInstaller.download(context, release) { progress ->
                    coroutineScope.launch { state = UpdateDownloadState.Downloading(progress) }
                }
                installOrAskPermission(apk)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                state = UpdateDownloadState.Failed(e.message ?: "Download failed")
            }
        }
    }
    val dismiss: () -> Unit = {
        downloadJob?.cancel()
        onDismiss()
    }
    val openInBrowser: () -> Unit = {
        runCatching { uriHandler.openUri(release.apkUrl ?: release.pageUrl) }
        dismiss()
    }

    AlertDialog(
        // Not by tapping outside mid-download, which would quietly cancel it.
        onDismissRequest = { if (state !is UpdateDownloadState.Downloading) dismiss() },
        icon = { Icon(painterResource(R.drawable.update), null) },
        title = { Text("${release.name} is available") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                when (val current = state) {
                    is UpdateDownloadState.Downloading -> {
                        Text(
                            text = current.progress?.let { "Downloading… ${(it * 100).toInt()}%" } ?: "Downloading…",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(12.dp))
                        if (current.progress != null) {
                            LinearProgressIndicator(progress = { current.progress }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                    is UpdateDownloadState.NeedsPermission -> Text(
                        text = "Allow Odyssium to install apps in the settings that just opened, then come back and tap Install.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    is UpdateDownloadState.Downloaded -> Text(
                        text = "Downloaded. Confirm the install to update, or tap Install to open it again.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    is UpdateDownloadState.Failed -> Text(
                        text = "${current.message}. Try again, or download it in your browser.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    UpdateDownloadState.Idle -> {
                        Text(
                            text = "You have ${BuildConfig.VERSION_NAME}.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (release.notes.isNotBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(text = release.notes, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (val current = state) {
                UpdateDownloadState.Idle ->
                    if (release.apkUrl != null) {
                        TextButton(onClick = startDownload) { Text("Update") }
                    } else {
                        TextButton(onClick = openInBrowser) { Text("Open release") }
                    }
                is UpdateDownloadState.Downloading -> Unit
                is UpdateDownloadState.NeedsPermission ->
                    TextButton(onClick = { installOrAskPermission(current.apk) }) { Text("Install") }
                is UpdateDownloadState.Downloaded ->
                    TextButton(onClick = { installOrAskPermission(current.apk) }) { Text("Install") }
                is UpdateDownloadState.Failed ->
                    TextButton(onClick = startDownload) { Text("Try again") }
            }
        },
        dismissButton = {
            when (state) {
                UpdateDownloadState.Idle -> {
                    if (onSkip != null) {
                        TextButton(onClick = onSkip) { Text("Skip this version") }
                    }
                    TextButton(onClick = dismiss) { Text("Later") }
                }
                is UpdateDownloadState.Downloading -> TextButton(onClick = dismiss) { Text("Cancel") }
                is UpdateDownloadState.Failed -> {
                    TextButton(onClick = openInBrowser) { Text("Browser") }
                    TextButton(onClick = dismiss) { Text("Close") }
                }
                else -> TextButton(onClick = dismiss) { Text("Close") }
            }
        },
    )
}
