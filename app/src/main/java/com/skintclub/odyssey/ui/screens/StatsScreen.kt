package com.skintclub.odyssey.ui.screens

import com.skintclub.odyssey.ui.component.rememberLargeTopBarScrollBehavior
import com.skintclub.odyssey.ui.component.LargeTopBarExtraHeight
import com.skintclub.odyssey.ui.component.ExpressiveLargeTopAppBar
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.LocalPlayerConnection
import com.skintclub.odyssey.R
import com.skintclub.odyssey.extensions.togglePlayPause
import com.skintclub.odyssey.ui.component.EmptyPlaceholder
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.component.LocalMenuState
import com.skintclub.odyssey.ui.component.SongListItem
import com.skintclub.odyssey.ui.menu.SongMenu
import com.skintclub.odyssey.ui.utils.backToMain
import com.skintclub.odyssey.viewmodels.ListeningStats
import com.skintclub.odyssey.viewmodels.OdysseyViewModel
import com.skintclub.odyssey.viewmodels.StatsViewModel
import com.skintclub.odyssey.viewmodels.totalListeningMs
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StatsScreen(
    navController: NavController,
    odysseyViewModel: OdysseyViewModel,
    viewModel: StatsViewModel = hiltViewModel(),
) {
    val largeTopBar = rememberLargeTopBarScrollBehavior()
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val stats by viewModel.stats.collectAsState()
    val clubHistory by odysseyViewModel.clubHistory.collectAsState()
    // From the club's progress when the selected profile has any, else what this app recorded.
    val clubTotalMs = clubHistory.totalListeningMs.takeIf { clubHistory.progress.isNotEmpty() }

    LazyColumn(
        contentPadding =
            LocalPlayerAwareWindowInsets.current
                .only(
                    WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                ).add(WindowInsets(top = LargeTopBarExtraHeight))
                .asPaddingValues(),
        modifier =
            Modifier
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top))
                .nestedScroll(largeTopBar.nestedScrollConnection),
    ) {
        val s = stats ?: return@LazyColumn
        if (s.totalPlays == 0 && clubTotalMs == null) {
            item {
                EmptyPlaceholder(
                    icon = R.drawable.trending_up,
                    text = stringResource(R.string.stats_empty),
                )
            }
            return@LazyColumn
        }

        item(key = "overview") {
            OverviewCard(s, clubTotalMs)
        }

        item(key = "listening") {
            StatsSectionTitle(stringResource(R.string.stats_habits))
            ListeningGroup(s)
        }

        if (s.topEpisodes.isNotEmpty()) {
            item(key = "topTitle") {
                StatsSectionTitle(
                    title = stringResource(R.string.stats_top_episodes),
                    subtitle = stringResource(R.string.stats_top_episodes_hint),
                )
            }
        }

        itemsIndexed(
            items = s.topEpisodes,
            key = { _, episode -> episode.song.id },
        ) { _, episode ->
            SongListItem(
                song = episode.song,
                isActive = episode.song.id == mediaMetadata?.id,
                isPlaying = isPlaying,
                trailingContent = {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatListenTime(episode.timeMs),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = pluralStringResource(R.plurals.n_time, episode.plays, episode.plays),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = {
                                if (episode.song.id == mediaMetadata?.id) {
                                    playerConnection.player.togglePlayPause()
                                }
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                menuState.show {
                                    SongMenu(
                                        originalSong = episode.song,
                                        navController = navController,
                                        onDismiss = menuState::dismiss,
                                    )
                                }
                            },
                        ).animateItem(),
            )
        }
    }

    ExpressiveLargeTopAppBar(
        title = stringResource(R.string.stats),
        scrollBehavior = largeTopBar,
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain,
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null,
                )
            }
        },
    )
}

/** A section heading, with an optional one-line explanation under it. */
@Composable
private fun StatsSectionTitle(
    title: String,
    subtitle: String? = null,
) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The headline total, where it comes from, and the last 7 days under it, as one card. */
@Composable
private fun OverviewCard(
    s: ListeningStats,
    clubTotalMs: Long?,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.stats_listened_for),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = formatListenTime(clubTotalMs ?: s.totalTimeMs),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
            )
            val detail =
                if (clubTotalMs != null) {
                    stringResource(R.string.stats_total_from_club)
                } else {
                    s.firstListen?.let { stringResource(R.string.stats_since, it.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))) }
                }
            detail?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall)
            }
            if (clubTotalMs != null && s.totalTimeMs > 0) {
                Text(
                    text = stringResource(R.string.stats_in_this_app_detail, formatListenTime(s.totalTimeMs)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.stats_last_seven_days),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.stats_week_month_summary, formatListenTime(s.thisWeekMs), formatListenTime(s.thisMonthMs)),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Spacer(Modifier.height(12.dp))
            WeekChart(s.lastSevenDays)
        }
    }
}

/** A bar per day, today's highlighted, each labelled with its time. */
@Composable
private fun WeekChart(days: List<Pair<java.time.LocalDate, Long>>) {
    val max = days.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1L
    val barColor = MaterialTheme.colorScheme.primary
    val emptyColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.fillMaxWidth(),
    ) {
        days.forEachIndexed { index, (date, ms) ->
            val isToday = index == days.lastIndex
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = if (ms > 0) formatShortListenTime(ms) else "",
                    softWrap = false,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WeekChartHeight * (ms.toFloat() / max).coerceAtLeast(0.05f))
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                ms == 0L -> emptyColor
                                isToday -> barColor
                                else -> barColor.copy(alpha = 0.5f)
                            },
                        ),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = date.dayOfWeek.getDisplayName(TextStyle.SHORT, LocalConfiguration.current.locales[0]),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

/**
 * Streaks, habits and all-time counts as one segmented group: a streak tile on top, a row per
 * habit, and the three all-time numbers side by side at the bottom.
 */
@Composable
private fun ListeningGroup(s: ListeningStats) {
    val listenedToday = s.lastSevenDays.lastOrNull()?.second?.let { it > 0 } == true
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(24.dp)),
    ) {
        Segment {
            Row(Modifier.fillMaxWidth()) {
                SegmentNumber(
                    label = stringResource(R.string.stats_current_streak),
                    value = pluralStringResource(R.plurals.n_day, s.currentStreak, s.currentStreak),
                    modifier = Modifier.weight(1f),
                )
                SegmentNumber(
                    label = stringResource(R.string.stats_longest_streak),
                    value = pluralStringResource(R.plurals.n_day, s.longestStreak, s.longestStreak),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (listenedToday) stringResource(R.string.stats_streak_alive) else stringResource(R.string.stats_streak_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        HabitRow(R.drawable.history, stringResource(R.string.stats_favorite_day), stringResource(R.string.stats_favorite_day_hint),
            s.favoriteWeekday?.getDisplayName(TextStyle.FULL, LocalConfiguration.current.locales[0]) ?: "-")
        HabitRow(R.drawable.update, stringResource(R.string.stats_favorite_time), stringResource(R.string.stats_favorite_time_hint),
            s.favoriteHour?.let { LocalTime.of(it, 0).format(DateTimeFormatter.ofPattern("h a")) } ?: "-")
        HabitRow(R.drawable.equalizer, stringResource(R.string.stats_daily_average), stringResource(R.string.stats_daily_average_hint),
            formatListenTime(s.averagePerDayMs))
        HabitRow(R.drawable.headphones, stringResource(R.string.stats_longest_session), stringResource(R.string.stats_longest_session_hint),
            formatListenTime(s.longestSessionMs))

        Segment {
            Row(Modifier.fillMaxWidth()) {
                SegmentNumber(stringResource(R.string.stats_episodes_played), s.episodesPlayed.toString(), Modifier.weight(1f))
                SegmentNumber(stringResource(R.string.stats_total_plays), s.totalPlays.toString(), Modifier.weight(1f))
                SegmentNumber(stringResource(R.string.stats_days_listened), s.daysListened.toString(), Modifier.weight(1f))
            }
        }
    }
}

/** One tile of [ListeningGroup]. */
@Composable
private fun Segment(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        content()
    }
}

@Composable
private fun SegmentNumber(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun HabitRow(
    icon: Int,
    label: String,
    hint: String,
    value: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

private val WeekChartHeight = 96.dp

/** Fits under a narrow bar: "45m", "1.5h", "<1m". */
private fun formatShortListenTime(ms: Long): String {
    val minutes = ms / 60_000
    return when {
        minutes >= 60 -> "%.1fh".format(minutes / 60.0).replace(".0h", "h")
        minutes > 0 -> "${minutes}m"
        else -> "<1m"
    }
}

private fun formatListenTime(ms: Long): String {
    val totalMinutes = ms / 60_000
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 -> "${hours}h ${minutes}m"
        totalMinutes > 0 -> "${minutes}m"
        ms > 0 -> "<1m"
        else -> "0m"
    }
}

enum class OptionStats {
    WEEKS,
    MONTHS,
    YEARS,
    CONTINUOUS,
}
