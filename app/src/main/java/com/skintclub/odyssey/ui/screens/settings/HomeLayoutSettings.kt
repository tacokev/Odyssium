package com.skintclub.odyssey.ui.screens.settings

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.HideBadgeBannersKey
import com.skintclub.odyssey.constants.HomeHiddenSectionsKey
import com.skintclub.odyssey.constants.HomeSectionOrderKey
import com.skintclub.odyssey.ui.component.ExpressiveLargeTopAppBar
import com.skintclub.odyssey.ui.component.ExpressiveSwitch
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.component.LargeTopBarExtraHeight
import com.skintclub.odyssey.ui.component.rememberLargeTopBarScrollBehavior
import com.skintclub.odyssey.ui.utils.backToMain
import com.skintclub.odyssey.utils.rememberPreference
import com.skintclub.odyssey.viewmodels.HomeSection
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

const val HOME_LAYOUT_SETTINGS_ROUTE = "settings/appearance/home"

/** Which parts the alternate Home page shows, and in what order. */
@Composable
fun HomeLayoutSettings(navController: NavController) {
    val largeTopBar = rememberLargeTopBarScrollBehavior()
    var savedOrder by rememberPreference(HomeSectionOrderKey, defaultValue = "")
    var hidden by rememberPreference(HomeHiddenSectionsKey, defaultValue = emptySet())
    var hideBadges by rememberPreference(HideBadgeBannersKey, defaultValue = true)
    // Dragged here, and only saved once dropped.
    var order by remember { mutableStateOf(HomeSection.ordered(savedOrder)) }

    fun save() {
        savedOrder = HomeSection.save(order)
    }

    fun move(from: Int, to: Int) {
        if (from !in order.indices || to !in order.indices) return
        order = order.toMutableList().apply { add(to, removeAt(from)) }
    }

    val listState = rememberLazyListState()
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        // By key, since the list also has a row above the sections.
        move(order.indexOfFirst { it.id == from.key }, order.indexOfFirst { it.id == to.key })
    }

    LazyColumn(
        state = listState,
        contentPadding = LocalPlayerAwareWindowInsets.current
            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            .add(WindowInsets(top = LargeTopBarExtraHeight, bottom = 16.dp))
            .asPaddingValues(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top))
            .nestedScroll(largeTopBar.nestedScrollConnection),
    ) {
        item(key = "hint") {
            Text(
                "Drag to reorder. Switch off what you don't want to see.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
        items(order, key = { it.id }) { section ->
            ReorderableItem(reorderableState, key = section.id) { isDragging ->
                val elevation by animateDpAsState(if (isDragging) 6.dp else 0.dp, label = "dragElevation")
                val index = order.indexOf(section)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isDragging) {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    shadowElevation = elevation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        // Dragging needs sight of the list, so a screen reader gets these instead.
                        .semantics {
                            customActions = listOfNotNull(
                                CustomAccessibilityAction("Move up") { move(index, index - 1); save(); true }
                                    .takeIf { index > 0 },
                                CustomAccessibilityAction("Move down") { move(index, index + 1); save(); true }
                                    .takeIf { index < order.lastIndex },
                            )
                        },
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 16.dp)) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.draggableHandle(onDragStopped = { save() }).padding(16.dp),
                            ) {
                                Icon(
                                    painterResource(R.drawable.drag_handle),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                                Text(section.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    section.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            ExpressiveSwitch(
                                checked = section.id !in hidden,
                                onCheckedChange = { shown -> hidden = if (shown) hidden - section.id else hidden + section.id },
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                        if (section == HomeSection.Banners && section.id !in hidden) {
                            HideBadgesRow(checked = hideBadges, onCheckedChange = { hideBadges = it })
                        }
                    }
                }
            }
        }
        item(key = "reset") {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                TextButton(
                    onClick = {
                        order = HomeSection.entries
                        save()
                        hidden = emptySet()
                        hideBadges = true
                    },
                    enabled = hidden.isNotEmpty() || !hideBadges || order != HomeSection.entries.toList(),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Reset to default")
                }
            }
        }
    }

    ExpressiveLargeTopAppBar(
        title = "Customize home",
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

/** The club banners' own setting, inside their card and lined up with its text. */
@Composable
private fun HideBadgesRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 56.dp, end = 16.dp, bottom = 12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Hide badges", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Leave out banners that link to a badge",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ExpressiveSwitch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.padding(start = 12.dp))
    }
}
