package com.skintclub.odyssey.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import com.skintclub.odyssey.viewmodels.OdysseyViewModel
import kotlinx.coroutines.launch

/** How long a new pick takes to slide in. */
private const val PICK_SLIDE_MS = 300

/**
 * The randomizer's episode page: every pick so far side by side, the current one showing.
 * Swiping follows the finger to the previous (left to right) or next pick, and the page it
 * settles on becomes the current one. A new pick from the dice button slides in from the
 * right. Pressing again mid-slide doesn't wait for it: the pager snaps to the page before
 * the newest pick and slides that one in instead, so the button can be pressed as fast as
 * you like. Horizontally scrolling rows on a page (characters, recommendations) scroll first.
 */
@Composable
fun RandomizerPager(
    navController: NavController,
    viewModel: OdysseyViewModel,
) {
    val history by viewModel.randomizerHistory.collectAsState()
    val picks = history.picks
    if (picks.isEmpty()) return
    val pagerState = rememberPagerState(initialPage = history.position.coerceAtLeast(0)) { picks.size }
    // The page a new pick is sliding to, or -1. While it's set, the pages the slide settles on
    // along the way aren't reported back as the current pick - otherwise a quick second press
    // could be undone by the first slide landing just after it.
    val slideTarget = remember { intArrayOf(-1) }

    LaunchedEffect(pagerState) {
        // Grabbing the pager takes over from a slide, so wherever it settles counts again.
        launch {
            pagerState.interactionSource.interactions.collect {
                if (it is DragInteraction.Start) slideTarget[0] = -1
            }
        }
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (slideTarget[0] == -1 || page == slideTarget[0]) {
                slideTarget[0] = -1
                viewModel.setRandomizerPosition(page)
            }
        }
    }
    // Only a fresh pick slides, or a move by the player's next and previous buttons. Swipes move
    // the history's position too, and while one is still settling the pager is moving, which would
    // look just like a pick in need of a slide.
    LaunchedEffect(history.pickCount) {
        val target = history.position
        if (target < 0 || target == pagerState.settledPage && !pagerState.isScrollInProgress) return@LaunchedEffect
        slideTarget[0] = target
        // Going back slides the other way.
        val from = if (target < pagerState.currentPage) target + 1 else target - 1
        // Mid-slide (or further away), start from the page just before it, so the new pick
        // always slides one full page in straight away.
        if (from in picks.indices && (pagerState.isScrollInProgress || pagerState.currentPage != from)) {
            pagerState.scrollToPage(from)
        }
        pagerState.animateScrollToPage(
            target,
            animationSpec = tween(PICK_SLIDE_MS, easing = FastOutSlowInEasing),
        )
    }

    HorizontalPager(
        state = pagerState,
        key = { page -> "$page/${picks.getOrNull(page)}" },
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        val (albumName, episodeIndex) = picks.getOrNull(page) ?: return@HorizontalPager
        OdysseyEpisodeDetailsScreen(
            navController = navController,
            viewModel = viewModel,
            albumName = albumName,
            episodeIndex = episodeIndex,
        )
    }
}
