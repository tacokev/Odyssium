/*
 * The player's secondary actions as a Material 3 Expressive connected button group, in the
 * style of Metrolist's player controls (https://github.com/metrolistgroup/metrolist, GPL-3.0).
 */
package com.skintclub.odyssey.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ButtonGroupScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.skintclub.odyssey.R
import com.skintclub.odyssey.utils.makeTimeString

private val GroupHeight = 48.dp
private val ButtonWidth = 64.dp
private val PressGrowth = 12.dp

@Composable
fun PlayerActionGroup(
    isLiked: Boolean,
    onLikeChange: (Boolean) -> Unit,
    sleepTimerEnabled: Boolean,
    sleepTimerTimeLeft: Long,
    onSleepTimerClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val likeLabel = stringResource(R.string.like)
    val sleepLabel = stringResource(R.string.sleep_timer)
    val moreLabel = stringResource(R.string.more_options)

    ButtonGroup(
        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.height(GroupHeight),
    ) {
        groupToggle(
            checked = isLiked,
            onCheckedChange = onLikeChange,
            label = likeLabel,
            position = GroupPosition.Leading,
        ) {
            Icon(
                painter = painterResource(if (isLiked) R.drawable.favorite else R.drawable.favorite_border),
                contentDescription = null,
            )
        }

        // While a sleep timer runs the button turns "on", widens, and shows the time left;
        // tapping it then cancels the timer (handled by the caller).
        groupToggle(
            checked = sleepTimerEnabled,
            onCheckedChange = { onSleepTimerClick() },
            label = sleepLabel,
            position = GroupPosition.Middle,
            width = if (sleepTimerEnabled) 96.dp else ButtonWidth,
        ) {
            AnimatedContent(
                targetState = sleepTimerEnabled,
                transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.8f)) togetherWith fadeOut() },
                label = "sleepTimerContent",
            ) { enabled ->
                if (enabled) {
                    Text(
                        text = makeTimeString(sleepTimerTimeLeft),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(),
                    )
                } else {
                    Icon(painter = painterResource(R.drawable.bedtime), contentDescription = null)
                }
            }
        }

        groupToggle(
            checked = false,
            onCheckedChange = { onMoreClick() },
            label = moreLabel,
            position = GroupPosition.Trailing,
        ) {
            Icon(painter = painterResource(R.drawable.more_horiz), contentDescription = null)
        }
    }
}

private enum class GroupPosition { Leading, Middle, Trailing }

private fun ButtonGroupScope.groupToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    position: GroupPosition,
    width: androidx.compose.ui.unit.Dp = ButtonWidth,
    content: @Composable () -> Unit,
) {
    customItem(
        buttonGroupContent = {
            val interactionSource = remember { MutableInteractionSource() }
            ToggleButton(
                checked = checked,
                onCheckedChange = onCheckedChange,
                shapes =
                    when (position) {
                        GroupPosition.Leading -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        GroupPosition.Middle -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        GroupPosition.Trailing -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    },
                colors =
                    ToggleButtonDefaults.toggleButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                contentPadding = PaddingValues(horizontal = 8.dp),
                interactionSource = interactionSource,
                modifier =
                    Modifier
                        .size(width = width, height = GroupHeight)
                        .animateWidth(interactionSource, PressGrowth)
                        .semantics { contentDescription = label },
            ) {
                content()
            }
        },
        menuContent = { },
    )
}
