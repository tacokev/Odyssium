package com.skintclub.odyssey.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.skintclub.odyssey.constants.FloatingTopBarKey
import com.skintclub.odyssey.ui.utils.collapsingTopAppBarColors
import com.skintclub.odyssey.utils.rememberPreference

// The floating top and bottom bars, after Metrolist's (GPL-3.0, github.com/metrolistgroup/metrolist):
// rounded pills and circles that float over the content instead of bars attached to the edges.

private val FloatingNavPillHeight = 64.dp
private val FloatingNavItemHeight = 48.dp
private val FloatingNavShadow = 6.dp
private val FloatingTopElementSize = 48.dp
private val FloatingTopElementShadow = 4.dp

/** The floating bottom bar's full height, its pill plus the 8dp above and below it. Matches the
 * regular bottom bar, so the mini player and the lists' bottom padding sit in the same place. */
val FloatingNavigationBarHeight = FloatingNavPillHeight + 16.dp

/** Pure black (dark theme) blacks out the surface; the floating pills follow it. */
@Composable
private fun floatingContainerColor(default: Color): Color =
    if (MaterialTheme.colorScheme.surface == Color.Black) Color.Black else default

class FloatingNavItem(
    val label: String,
    @DrawableRes val icon: Int,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/** A pill of tabs, the selected one showing its icon beside its label, and [separate] (search)
 * in its own circle beside it. Centered in whatever width it's given. */
@Composable
fun FloatingNavigationBar(
    items: List<FloatingNavItem>,
    separate: FloatingNavItem?,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.height(FloatingNavPillHeight),
                shape = CircleShape,
                color = floatingContainerColor(MaterialTheme.colorScheme.surfaceContainer),
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = FloatingNavShadow,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEach { FloatingNavigationItem(it) }
                }
            }
            if (separate != null) {
                val container by animateColorAsState(
                    if (separate.selected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        floatingContainerColor(MaterialTheme.colorScheme.surfaceContainer)
                    },
                    label = "floatingSeparateContainer",
                )
                val content by animateColorAsState(
                    if (separate.selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                    label = "floatingSeparateContent",
                )
                Surface(
                    onClick = separate.onClick,
                    modifier = Modifier.size(FloatingNavPillHeight),
                    shape = CircleShape,
                    color = container,
                    contentColor = content,
                    shadowElevation = FloatingNavShadow,
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(painterResource(separate.icon), contentDescription = separate.label)
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingNavigationItem(item: FloatingNavItem) {
    val indicator by animateColorAsState(
        if (item.selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0f)
        },
        label = "floatingItemIndicator",
    )
    val contentColor by animateColorAsState(
        if (item.selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "floatingItemContent",
    )
    Row(
        modifier =
            Modifier
                .height(FloatingNavItemHeight)
                .clip(CircleShape)
                .background(indicator)
                .selectable(
                    selected = item.selected,
                    onClick = item.onClick,
                    role = Role.Tab,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(),
                ).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        AnimatedVisibility(
            visible = item.selected,
            enter = fadeIn() + expandHorizontally(spring(dampingRatio = 0.9f, stiffness = 700f)),
            exit = fadeOut() + shrinkHorizontally(spring(dampingRatio = 0.9f, stiffness = 700f)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(item.icon), contentDescription = null, tint = contentColor)
                Spacer(Modifier.width(8.dp))
            }
        }
        Text(
            text = item.label,
            color = contentColor,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A top-level tab's top bar: the regular collapsing bar, or with [FloatingTopBarKey] on a title
 * pill with each action in its own circle beside it. [actions] gets whether it's floating, to pass
 * on to [TopBarIconButton]. */
@Composable
fun TabTopAppBar(
    title: String,
    scrollBehavior: TopAppBarScrollBehavior,
    actions: @Composable RowScope.(floating: Boolean) -> Unit,
) {
    val floating by rememberPreference(FloatingTopBarKey, defaultValue = false)
    if (floating) {
        FloatingTopAppBar(title = title, actions = { actions(true) })
    } else {
        TopAppBar(
            title = { Text(title) },
            actions = { actions(false) },
            scrollBehavior = scrollBehavior,
            colors = collapsingTopAppBarColors(),
        )
    }
}

@Composable
private fun FloatingTopAppBar(
    title: String,
    actions: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.weight(1f).height(FloatingTopElementSize),
            shape = CircleShape,
            color = floatingContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = FloatingTopElementShadow,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
            actions()
        }
    }
}

/** A top bar action: a plain icon button in the regular bar, its own floating circle in the
 * floating one. */
@Composable
fun TopBarIconButton(
    onClick: () -> Unit,
    floating: Boolean,
    @DrawableRes icon: Int,
    contentDescription: String?,
) {
    if (floating) {
        FilledTonalIconButton(
            onClick = onClick,
            modifier =
                Modifier
                    .size(FloatingTopElementSize)
                    .shadow(FloatingTopElementShadow, CircleShape),
            shape = CircleShape,
            colors =
                IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = floatingContainerColor(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
        ) {
            Icon(painterResource(icon), contentDescription)
        }
    } else {
        IconButton(onClick = onClick) {
            Icon(painterResource(icon), contentDescription)
        }
    }
}
