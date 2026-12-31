package com.skintclub.odyssey.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.core.graphics.drawable.toBitmap
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.skintclub.odyssey.LocalPlayerConnection
import com.skintclub.odyssey.club.ClubBanner
import com.skintclub.odyssey.club.ClubLink
import com.skintclub.odyssey.club.isBadge
import com.skintclub.odyssey.club.parseClubLink
import com.skintclub.odyssey.club.url
import com.skintclub.odyssey.constants.HideBadgeBannersKey
import com.skintclub.odyssey.constants.HomeHiddenSectionsKey
import com.skintclub.odyssey.constants.HomeSectionOrderKey
import com.skintclub.odyssey.extensions.togglePlayPause
import com.skintclub.odyssey.playback.queues.OdysseyQueue
import com.skintclub.odyssey.ui.screens.settings.HOME_LAYOUT_SETTINGS_ROUTE
import com.skintclub.odyssey.ui.screens.settings.ThemePaletteStyle
import com.skintclub.odyssey.ui.theme.capsuleColor
import com.skintclub.odyssey.ui.theme.extractThemeColor
import com.skintclub.odyssey.ui.theme.themeColorScheme
import com.skintclub.odyssey.viewmodels.EpisodeProgress
import com.skintclub.odyssey.viewmodels.FeaturedEpisode
import com.skintclub.odyssey.viewmodels.HomeCategory
import com.skintclub.odyssey.viewmodels.HomeFeed
import com.skintclub.odyssey.viewmodels.HomeSection
import com.skintclub.odyssey.viewmodels.HomeShelves
import com.skintclub.odyssey.viewmodels.OdysseySearchEpisode
import com.skintclub.odyssey.viewmodels.homeBannerRequest
import com.skintclub.odyssey.viewmodels.homePosterRequest
import com.skintclub.odyssey.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue

/** How long each banner shows before the next slides in. */
private const val BANNER_INTERVAL_MS = 5_000L

/** The club's banners are 960x400. */
private const val BANNER_ASPECT_RATIO = 2.4f

/** Posters and banners stop growing here, so a wide window shows several side by side. */
private val MaxPosterWidth = 400.dp
private val MaxBannerWidth = 480.dp

/**
 * "Alternate home page", laid out like a streaming app's: big square
 * posters of what's new with a glow of their own colors behind them, shortcuts to the categories, then rows to scroll through
 * (what you're partway into, the club's newest content and banners, the latest episodes and
 * albums for you), and the categories as smaller tiles, two to a row.
 * That's the default: each part can be moved or left out (see [HomeSection]).
 */
@Composable
fun AlternateHome(
    feed: HomeFeed,
    shelves: HomeShelves,
    categories: List<HomeCategory>,
    navController: NavController,
    onOpenLink: (ClubLink) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val sectionOrder by rememberPreference(HomeSectionOrderKey, defaultValue = "")
    val hiddenSections by rememberPreference(HomeHiddenSectionsKey, defaultValue = emptySet())
    val sections = remember(sectionOrder, hiddenSections) {
        HomeSection.ordered(sectionOrder).filter { it.id !in hiddenSections }
    }
    val hideBadgeBanners by rememberPreference(HideBadgeBannersKey, defaultValue = true)
    val banners = remember(feed.banners, hideBadgeBanners) {
        if (hideBadgeBanners) feed.banners.filterNot { it.isBadge } else feed.banners
    }
    val playerConnection = LocalPlayerConnection.current
    val playingId = playerConnection?.mediaMetadata?.collectAsState()?.value?.id
    val isPlaying = playerConnection?.isPlaying?.collectAsState()?.value == true

    /** Plays [episode] in its album from where it was left, or pauses it if it's the one on. */
    fun play(id: String, episode: OdysseySearchEpisode, progress: EpisodeProgress?) {
        val connection = playerConnection ?: return
        if (id == playingId) {
            connection.player.togglePlayPause()
        } else {
            connection.playQueue(
                OdysseyQueue(context, episode.queue, episode.queueIndex, startPositionMs = progress?.positionMs ?: 0L),
            )
        }
    }

    LazyColumn(contentPadding = contentPadding, modifier = modifier) {
        // Always there, so the list stays at the top as the rest loads in.
        item(key = "top") { Spacer(Modifier.height(1.dp)) }

        sections.forEach { section ->
            when (section) {
                HomeSection.Featured -> {
                    if (shelves.featured.isNotEmpty()) {
                        item(key = "featured") {
                            FeaturedPosters(
                                episodes = shelves.featured,
                                onOpen = { onOpenLink(ClubLink.Content(it.id)) },
                            )
                        }
                    }
                }

                HomeSection.Shortcuts -> {
                    item(key = "shortcuts") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 12.dp),
                        ) {
                            items(categories, key = { it.route }) { category ->
                                FilledTonalButton(
                                    onClick = { navController.navigate(category.route) },
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(category.title)
                                }
                            }
                        }
                    }
                }

                HomeSection.Continue -> {
                    if (shelves.continueListening.isNotEmpty()) {
                        item(key = "continue_title") {
                            ShelfTitle("Continue listening", onClick = { navController.navigate("history") })
                        }
                        item(key = "continue") {
                            ContinueShelf(
                                episodes = shelves.continueListening,
                                playingId = playingId,
                                isPlaying = isPlaying,
                                onPlay = { play(it.id, it.episode, it.progress) },
                                onOpen = { onOpenLink(ClubLink.Content(it.id)) },
                            )
                        }
                    }
                }

                HomeSection.New -> {
                    if (feed.newContent.isNotEmpty()) {
                        item(key = "new_title") { ShelfTitle("New on the Club") }
                        item(key = "new") {
                            NewContentCarousel(
                                contents = feed.newContent,
                                kinds = feed.kinds,
                                onOpen = { onOpenLink(ClubLink.Content(it.id)) },
                            )
                        }
                    }
                }

                HomeSection.Banners -> {
                    if (banners.isNotEmpty()) {
                        item(key = "banners") {
                            Banners(
                                banners = banners,
                                onClick = { banner -> openBanner(context, banner, onOpenLink) },
                                modifier = Modifier.padding(top = 28.dp),
                            )
                        }
                    }
                }

                HomeSection.Latest -> {
                    if (shelves.latest.isNotEmpty()) {
                        item(key = "latest_title") {
                            ShelfTitle("Latest episodes", onClick = { navController.navigate("odyssey_episodes") })
                        }
                        item(key = "latest") { EpisodeShelf(shelves.latest, navController) }
                    }
                }

                HomeSection.ForYou -> {
                    if (shelves.forYou.isNotEmpty()) {
                        item(key = "for_you_title") {
                            ShelfTitle("Albums for you", onClick = { navController.navigate("odyssey_albums") })
                        }
                        item(key = "for_you") { AlbumShelf(shelves.forYou, navController) }
                    }
                }

                HomeSection.Browse -> {
                    if (categories.isNotEmpty()) {
                        item(key = "browse_title") { ShelfTitle("Browse") }
                    }
                    items(categories.chunked(2), key = { row -> row.first().route }) { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            row.forEach { category ->
                                CategoryTile(
                                    category = category,
                                    onClick = { navController.navigate(category.route) },
                                    compact = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            // An odd one out keeps its half width.
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (sections.isEmpty()) {
            item(key = "empty") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                ) {
                    Text("Everything on this page is switched off", textAlign = TextAlign.Center)
                    FilledTonalButton(
                        onClick = { navController.navigate(HOME_LAYOUT_SETTINGS_ROUTE) },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text("Customize home")
                    }
                }
            }
        }
    }
}

/** The big posters, the next one peeking in, over a glow in the current one's colors.
 * Tapping one opens its page. */
@Composable
private fun FeaturedPosters(
    episodes: List<FeaturedEpisode>,
    onOpen: (FeaturedEpisode) -> Unit,
) {
    val pagerState = rememberPagerState { episodes.size }
    val glow = rememberArtworkGlow(episodes.getOrNull(pagerState.currentPage)?.imageUrl)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                // Clear at both ends, so it has no edge against the bar or the next row.
                drawRect(
                    Brush.verticalGradient(
                        0f to glow.value.copy(alpha = 0f),
                        0.4f to glow.value.copy(alpha = 0.7f),
                        1f to glow.value.copy(alpha = 0f),
                    ),
                )
            }
            .padding(top = 12.dp),
    ) {
        BoxWithConstraints {
            val posterWidth = min(maxWidth - 48.dp, MaxPosterWidth)
            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(posterWidth),
                contentPadding = PaddingValues(horizontal = 24.dp),
                pageSpacing = 8.dp,
                key = { episodes[it].id },
            ) { page ->
                val episode = episodes[page]
                FeaturedPoster(
                    episode = episode,
                    onOpen = { onOpen(episode) },
                    modifier = Modifier
                        .graphicsLayer {
                            val distance = pagerState.getOffsetDistanceInPages(page).absoluteValue.coerceAtMost(1f)
                            scaleX = 1f - 0.06f * distance
                            scaleY = 1f - 0.06f * distance
                        },
                )
            }
        }
        PagerDots(pagerState, Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun FeaturedPoster(
    episode: FeaturedEpisode,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val request = remember(episode.imageUrl) { homePosterRequest(context, episode.imageUrl) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.capsuleColor)
            .clickable(onClickLabel = "Details", onClick = onOpen),
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        PosterScrim()
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.headlineMediumEmphasized,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = episode.label,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** The container color of a theme made from the artwork at [url], easing from one to the next.
 * The app's own until the first is ready, or if one can't be loaded. */
@Composable
private fun rememberArtworkGlow(url: String?): State<Color> {
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val artworkColor by produceState<Color?>(null, url, isDark) {
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(128, 128)
            // Its pixels are read below, which a hardware bitmap doesn't allow.
            .allowHardware(false)
            .build()
        val drawable = (context.imageLoader.execute(request) as? SuccessResult)?.drawable
        value = drawable?.let {
            withContext(Dispatchers.Default) {
                themeColorScheme(
                    seedColor = it.toBitmap().extractThemeColor(),
                    isDark = isDark,
                    paletteStyle = ThemePaletteStyle.DYNAMIC,
                    seedFromArtwork = true,
                ).primaryContainer
            }
        }
    }
    return animateColorAsState(
        targetValue = artworkColor ?: MaterialTheme.colorScheme.primaryContainer,
        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "artworkGlow",
    )
}

/** Which page is showing: its dot stretches into a pill. Nothing for a single page. */
@Composable
private fun PagerDots(state: PagerState, modifier: Modifier = Modifier) {
    if (state.pageCount < 2) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        repeat(state.pageCount) { index ->
            val selected = index == state.currentPage
            val width by animateDpAsState(
                targetValue = if (selected) 24.dp else 8.dp,
                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                label = "dotWidth",
            )
            Box(
                Modifier
                    .width(width)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                    ),
            )
        }
    }
}

/** The club's banners, moving on every [BANNER_INTERVAL_MS] unless one's being swiped. */
@Composable
private fun Banners(
    banners: List<ClubBanner>,
    onClick: (ClubBanner) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState { banners.size }
    LaunchedEffect(pagerState, banners.size) {
        if (banners.size < 2) return@LaunchedEffect
        while (true) {
            delay(BANNER_INTERVAL_MS)
            if (!pagerState.isScrollInProgress) {
                // Back to the first from the end, which in a wide window comes before the last
                // banner is the current one.
                pagerState.animateScrollToPage(if (pagerState.canScrollForward) pagerState.currentPage + 1 else 0)
            }
        }
    }
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints {
            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(min(maxWidth - 32.dp, MaxBannerWidth)),
                contentPadding = PaddingValues(horizontal = 16.dp),
                pageSpacing = 8.dp,
                key = { banners[it].id.ifBlank { banners[it].imageUrl.orEmpty() } },
            ) { page ->
                val banner = banners[page]
                AsyncImage(
                    model = remember(banner.imageUrl) { homeBannerRequest(context, banner.imageUrl) },
                    contentDescription = "Club banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(BANNER_ASPECT_RATIO)
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.capsuleColor)
                        .clickable { onClick(banner) },
                )
            }
        }
        PagerDots(pagerState, Modifier.padding(top = 12.dp))
    }
}

/** Opens what [banner] links to: club content and groupings in the app, anything else (the
 * radio page, the free trial...) in the browser. */
private fun openBanner(context: Context, banner: ClubBanner, onOpenLink: (ClubLink) -> Unit) {
    val url = banner.url ?: return
    parseClubLink(url)?.let {
        onOpenLink(it)
        return
    }
    // Straight to a browser: with "Open club links in the app" on, a plain view intent for a
    // club page would come back to the app, which can't open it.
    val view = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching {
        context.startActivity(
            Intent(view).apply {
                selector = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)
            },
        )
    }.recoverCatching { context.startActivity(view) }
}
