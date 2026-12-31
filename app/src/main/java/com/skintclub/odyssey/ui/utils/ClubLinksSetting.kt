package com.skintclub.odyssey.ui.utils

import android.content.Context
import android.content.Intent
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.skintclub.odyssey.club.CLUB_WEB_HOST

/*
 * From Android 12 on, a link to a domain the app can't verify (the club doesn't list this app)
 * opens in the browser until it's enabled by hand under the app's "Open by default" settings.
 * Earlier versions ask which app to use on the first tap, so there's nothing to set.
 */

/** Whether opening club links in the app is something to turn on. */
val canSetClubLinks = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Whether club links open in the app: "Open supported links" is on, and the club's is checked. */
fun clubLinksEnabled(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val manager = context.getSystemService(DomainVerificationManager::class.java) ?: return false
    val state = runCatching { manager.getDomainVerificationUserState(context.packageName) }.getOrNull() ?: return false
    return state.isLinkHandlingAllowed && state.hostToStateMap[CLUB_WEB_HOST] in setOf(
        DomainVerificationUserState.DOMAIN_STATE_SELECTED,
        DomainVerificationUserState.DOMAIN_STATE_VERIFIED,
    )
}

/** [clubLinksEnabled], checked again on coming back from the system settings page. */
@Composable
fun rememberClubLinksEnabled(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var enabled by remember { mutableStateOf(clubLinksEnabled(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) enabled = clubLinksEnabled(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return enabled
}

/** Opens the app's "Open by default" page in the system settings, or failing that its App info,
 * which leads there. */
fun openClubLinksSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val app = Uri.parse("package:${context.packageName}")
    runCatching { context.startActivity(Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, app)) }
        .recoverCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)) }
}
