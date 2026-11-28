package com.skintclub.odyssey.ui.component

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.skintclub.odyssey.LocalTopBarColor
import com.skintclub.odyssey.constants.AppBarHeight
import com.skintclub.odyssey.ui.utils.appBarScrollBehavior

/** Height of [ExpressiveLargeTopAppBar] before it collapses down to [AppBarHeight]. */
val LargeTopBarExpandedHeight = 120.dp

/**
 * How much taller the large bar starts than the regular one. Screens using it add this above
 * their content (on top of the usual app-bar inset), so the first row starts below the big
 * title, then scrolls up as the bar collapses.
 */
val LargeTopBarExtraHeight = LargeTopBarExpandedHeight - AppBarHeight

/**
 * A per-screen behavior for [ExpressiveLargeTopAppBar]. It collapses the bar by exactly as much
 * as the content has scrolled (never consuming the scroll itself), which is what keeps the bar
 * and the content moving together, since screens draw the bar over their content rather than
 * in a Scaffold slot. Attach its nestedScrollConnection to the screen's scrolling container.
 */
@Composable
fun rememberLargeTopBarScrollBehavior(): TopAppBarScrollBehavior = appBarScrollBehavior()

/**
 * Material 3 Expressive large flexible top app bar: a big emphasized title that shrinks into a
 * regular bar as the page scrolls, filling in with a tonal surface once collapsed.
 */
@Composable
fun ExpressiveLargeTopAppBar(
    title: String,
    scrollBehavior: TopAppBarScrollBehavior,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    val topColor = LocalTopBarColor.current.takeOrElse { MaterialTheme.colorScheme.surface }
    LargeFlexibleTopAppBar(
        title = {
            Text(
                text = title,
                fontWeight = MaterialTheme.typography.titleLargeEmphasized.fontWeight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = navigationIcon,
        actions = actions,
        collapsedHeight = AppBarHeight,
        expandedHeight = LargeTopBarExpandedHeight,
        colors =
            TopAppBarDefaults.topAppBarColors(
                // Black in pure-black mode (matching the status bar strip), else the page surface.
                containerColor = topColor,
                scrolledContainerColor = if (topColor == Color.Black) Color.Black else MaterialTheme.colorScheme.surfaceContainer,
            ),
        scrollBehavior = scrollBehavior,
    )
}
