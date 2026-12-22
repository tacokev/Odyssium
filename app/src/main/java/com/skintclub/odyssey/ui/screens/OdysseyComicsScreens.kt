package com.skintclub.odyssey.ui.screens

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Size
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.R
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.club.ClubContent
import com.skintclub.odyssey.club.ClubGrouping
import com.skintclub.odyssey.club.ODYSSEY_COMIC_ROUTE
import com.skintclub.odyssey.club.loadComicImageUrls
import com.skintclub.odyssey.constants.ThumbnailCornerRadius
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.theme.capsuleColor
import com.skintclub.odyssey.ui.utils.appBarScrollBehavior
import com.skintclub.odyssey.ui.utils.backToMain
import com.skintclub.odyssey.ui.utils.collapsingTopAppBarColors
import com.skintclub.odyssey.viewmodels.OdysseyViewModel
import kotlinx.coroutines.CancellationException

/** A comic's shape before its image has loaded - an Elsewhere in Odyssey strip's (700px
 * wide, ~4200-4300px tall), the most common kind - so placeholders take up about the space
 * the comic will. */
private const val COMIC_FALLBACK_ASPECT_RATIO = 700f / 4264f
private const val MAX_COMIC_ZOOM = 4f

private const val ELSEWHERE_PREFIX = "Elsewhere in Odyssey"

private fun isElsewhereSeries(series: ClubGrouping) = series.name.startsWith("$ELSEWHERE_PREFIX - ")

/** A series' name without the part every tile would repeat: `Elsewhere in Odyssey - "New
 * Talent"` -> `New Talent`. */
private fun comicSeriesTitle(series: ClubGrouping): String =
    series.name
        .removePrefix("$ELSEWHERE_PREFIX - ")
        .removeSurrounding("\"")
        .ifBlank { series.name }

/** A comic's name without the series prefix: `Elsewhere in Odyssey #179: "Planet Bog"` ->
 * `#179: "Planet Bog"`, `Elsewhere in Odyssey - "The Cow Story"` -> `"The Cow Story"`. */
private fun comicTitle(comic: ClubContent): String =
    (comic.shortName ?: comic.name).removePrefix(ELSEWHERE_PREFIX).trimStart(' ', '-', ':').ifBlank { comic.name }

private fun ClubGrouping.comicArticles() = contentList.filter { it.type == "Article" }

private fun comicRoute(series: ClubGrouping, comic: ClubContent) =
    "odyssey_comic/${Uri.encode(series.id)}/${Uri.encode(comic.id)}"

private val numberedComicRegex = Regex("""^#(\d+)\s*[:-]?\s*(.*)$""")

/** A comic's grid tile title and subtitle. A numbered strip splits into its title and number
 * (`#179: "Planet Bog"` -> `Planet Bog` / `#179`), so the one-line title isn't mostly number;
 * anything else is titled as-is under its series' name. */
private fun comicTileText(comic: ClubContent, series: ClubGrouping): Pair<String, String> {
    val title = comicTitle(comic)
    val match = numberedComicRegex.matchEntire(title)
    val rest = match?.groupValues?.get(2)?.trim()?.removeSurrounding("\"")
    return if (match != null && !rest.isNullOrBlank()) {
        rest to "#${match.groupValues[1]}"
    } else {
        title to comicSeriesTitle(series)
    }
}

/** Every comic series, in the club's own index order, reached from Home's "Comics" tile. */
@Composable
fun OdysseyComicsScreen(
    navController: NavController,
    viewModel: OdysseyViewModel,
) {
    val context = LocalContext.current
    val clubClient = remember { ClubClient(context) }
    val series by viewModel.comicSeries.collectAsState()

    ComicTileGrid(navController, "Comics") {
        items(items = series, key = { it.id }) { grouping ->
            val count = grouping.comicArticles().size
            ComicSeriesTile(
                title = comicSeriesTitle(grouping),
                subtitle = if (isElsewhereSeries(grouping)) "$ELSEWHERE_PREFIX · $count comics" else "$count comics",
                thumbnailUrl = grouping.imageUrl,
                modifier = Modifier.clickable {
                    navController.navigate("odyssey_comic_series/${Uri.encode(grouping.id)}")
                },
            )
        }
    }
}

/** A series cover's card shape: the tallest covers' (337x400), which most arcs since Snow Way
 * Home use - older ones run 354x400 or square. */
private const val SERIES_COVER_ASPECT_RATIO = 337f / 400f

/** [CoverGridTile], but for series covers, which (unlike the square art elsewhere) come in
 * several shapes. Every tile gets the same card, so the grid lines up, with the cover fitted
 * whole inside it - cropping cut titles off the top of tall covers, and logos and borders off
 * the sides of square ones. */
@Composable
private fun ComicSeriesTile(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val request = remember(thumbnailUrl) {
        ImageRequest.Builder(context)
            .data(thumbnailUrl)
            .size(320, 380)
            .crossfade(false)
            .build()
    }

    val painter = rememberAsyncImagePainter(request)
    val intrinsicSize = painter.intrinsicSize
    val coverAspectRatio = if (intrinsicSize.isSpecified && intrinsicSize.width > 0 && intrinsicSize.height > 0) {
        intrinsicSize.width / intrinsicSize.height
    } else {
        SERIES_COVER_ASPECT_RATIO
    }
    val shape = RoundedCornerShape(ThumbnailCornerRadius)

    Column(modifier = modifier.padding(12.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(SERIES_COVER_ASPECT_RATIO)
                .clip(shape)
                .background(MaterialTheme.colorScheme.capsuleColor),
        ) {
            // Sized to the cover's own shape (limited by width if it's wider than the card,
            // by height if narrower) so the cover gets rounded corners of its own, not just
            // the card around it.
            Image(
                painter = painter,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .aspectRatio(coverAspectRatio, matchHeightConstraintsFirst = coverAspectRatio < SERIES_COVER_ASPECT_RATIO)
                    .clip(shape),
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One comic series as a grid of its comics, each opening [OdysseyComicReaderScreen]. */
@Composable
fun OdysseyComicSeriesScreen(
    navController: NavController,
    viewModel: OdysseyViewModel,
    groupingId: String,
) {
    val allSeries by viewModel.comicSeries.collectAsState()
    val series = allSeries.firstOrNull { it.id == groupingId } ?: return

    ComicTileGrid(navController, comicSeriesTitle(series)) {
        items(items = series.comicArticles(), key = { it.id }) { comic ->
            val (title, subtitle) = comicTileText(comic, series)
            CoverGridTile(
                title = title,
                subtitle = subtitle,
                thumbnailUrl = comic.thumbnailSmall ?: series.imageUrl,
                modifier = Modifier.clickable {
                    navController.navigate(comicRoute(series, comic))
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComicTileGrid(
    navController: NavController,
    title: String,
    content: LazyGridScope.() -> Unit,
) {
    val scrollBehavior = appBarScrollBehavior()

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = LocalPlayerAwareWindowInsets.current
            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top + WindowInsetsSides.Bottom)
            .asPaddingValues(),
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        content = content,
    )

    ComicTopBar(navController, title, scrollBehavior)
}

private sealed interface ComicImagesState {
    data object Loading : ComicImagesState
    data object Failed : ComicImagesState
    class Ready(val imageUrls: List<String>) : ComicImagesState
}

/** One comic's images, full width top to bottom, zoomable with two fingers. Ends with buttons
 * to the previous and next comics - through the series, then on into the series either side. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OdysseyComicReaderScreen(
    navController: NavController,
    viewModel: OdysseyViewModel,
    groupingId: String,
    contentId: String,
) {
    val context = LocalContext.current
    val clubClient = remember { ClubClient(context) }
    val allSeries by viewModel.comicSeries.collectAsState()
    val series = allSeries.firstOrNull { it.id == groupingId } ?: return
    val comics = series.comicArticles()
    val comic = comics.firstOrNull { it.id == contentId } ?: return
    val next = remember(allSeries, series, comic) {
        comics.getOrNull(comics.indexOf(comic) + 1)?.let { series to it }
            ?: allSeries.getOrNull(allSeries.indexOf(series) + 1)
                ?.let { nextSeries -> nextSeries.comicArticles().firstOrNull()?.let { nextSeries to it } }
    }
    val previous = remember(allSeries, series, comic) {
        comics.getOrNull(comics.indexOf(comic) - 1)?.let { series to it }
            ?: allSeries.getOrNull(allSeries.indexOf(series) - 1)
                ?.let { previousSeries -> previousSeries.comicArticles().lastOrNull()?.let { previousSeries to it } }
    }
    val scrollBehavior = appBarScrollBehavior()
    val listModifier = Modifier
        .fillMaxSize()
        .nestedScroll(scrollBehavior.nestedScrollConnection)
    val contentPadding = LocalPlayerAwareWindowInsets.current
        .only(WindowInsetsSides.Top + WindowInsetsSides.Bottom)
        .asPaddingValues()
    val openComic: (ClubGrouping, ClubContent) -> Unit = { toSeries, toComic ->
        navController.navigate(comicRoute(toSeries, toComic)) {
            // Back from the next comic returns to the grid, not through every
            // comic read along the way.
            popUpTo(ODYSSEY_COMIC_ROUTE) { inclusive = true }
        }
    }
    val navButtons: LazyListScope.() -> Unit = {
        if (previous != null || next != null) {
            item(key = "previous_next") {
                ComicNavButtons(
                    previousTitle = previous?.second?.let(::comicTitle),
                    nextTitle = next?.second?.let(::comicTitle),
                    onPrevious = { previous?.let { (s, c) -> openComic(s, c) } },
                    onNext = { next?.let { (s, c) -> openComic(s, c) } },
                )
            }
        }
    }

    ComicImagesContent(clubClient, contentId, listModifier, contentPadding, navButtons)
    // Warm the next comic's image list so the Next button opens straight to it.
    LaunchedEffect(next) {
        next?.let { (_, nextComic) ->
            runCatching { loadComicImageUrls(context, clubClient, nextComic.id) }
        }
    }

    ComicTopBar(navController, comicTitle(comic), scrollBehavior)
}

@Composable
private fun ComicImagesContent(
    clubClient: ClubClient,
    contentId: String,
    modifier: Modifier,
    contentPadding: PaddingValues,
    footer: LazyListScope.() -> Unit,
) {
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    val state by produceState<ComicImagesState>(ComicImagesState.Loading, contentId, attempt) {
        value = ComicImagesState.Loading
        value = try {
            ComicImagesState.Ready(loadComicImageUrls(context, clubClient, contentId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ComicImagesState.Failed
        }
    }

    when (val current = state) {
        ComicImagesState.Loading -> CenteredLoading()
        ComicImagesState.Failed -> CenteredRetry("Couldn't load this comic") { attempt++ }
        is ComicImagesState.Ready -> PinchZoomBox(key = contentId) { LazyColumn(contentPadding = contentPadding, modifier = modifier) {
            if (current.imageUrls.isEmpty()) {
                // A story's prose version: an Article in the series with no comic in it.
                item(key = "empty") {
                    Text(
                        text = "There's no comic to show for this one.",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
            itemsIndexed(current.imageUrls, key = { index, _ -> "image_$index" }) { _, url ->
                ComicImage(url, contentDescription = null)
            }
            footer()
        } }
    }
}

/** Two-finger pinch zooms [content] (1x to 4x) around the fingers, and two fingers pan it.
 * Zoomed in, one finger also pans sideways while the list underneath still scrolls up and
 * down. Zoom resets when [key] changes (another comic). */
@Composable
private fun PinchZoomBox(key: Any, content: @Composable () -> Unit) {
    var scale by remember(key) { mutableFloatStateOf(1f) }
    var offset by remember(key) { mutableStateOf(Offset.Zero) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(key) {
                fun clamp(value: Offset, scale: Float): Offset {
                    val maxX = (scale - 1f) * size.width / 2f
                    val maxY = (scale - 1f) * size.height / 2f
                    return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
                }
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    do {
                        // Initial pass, so a pinch is taken before the list sees it as a scroll.
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = false)
                            val newScale = (scale * zoom).coerceIn(1f, MAX_COMIC_ZOOM)
                            val applied = newScale / scale
                            val center = Offset(size.width / 2f, size.height / 2f)
                            // Keeps the point between the fingers under them as the scale changes.
                            val moved = offset * applied + (centroid - center) * (1f - applied) + pan
                            scale = if (newScale < 1.02f) 1f else newScale
                            offset = if (scale == 1f) Offset.Zero else clamp(moved, scale)
                            event.changes.forEach { it.consume() }
                        } else if (pressed == 1 && scale > 1f) {
                            // Sideways only: the list keeps the up-and-down part as its scroll.
                            val pan = event.calculatePan()
                            offset = clamp(offset.copy(x = offset.x + pan.x), scale)
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
    ) {
        content()
    }
}

/** "Previous" or "Next" over the comic's title, which is often too long to show whole. */
@Composable
private fun ComicNavLabel(label: String, title: String, alignment: Alignment.Horizontal, modifier: Modifier) {
    Column(horizontalAlignment = alignment, modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Previous and next comic buttons side by side; either is left out when there's no comic
 * that way. */
@Composable
private fun ComicNavButtons(
    previousTitle: String?,
    nextTitle: String?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 24.dp),
    ) {
        if (previousTitle != null) {
            FilledTonalButton(onClick = onPrevious, modifier = Modifier.weight(1f, fill = nextTitle != null)) {
                Icon(painterResource(R.drawable.arrow_back), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                ComicNavLabel("Previous", previousTitle, Alignment.Start, Modifier.weight(1f, fill = false))
            }
        }
        if (nextTitle != null) {
            FilledTonalButton(onClick = onNext, modifier = Modifier.weight(1f, fill = previousTitle != null)) {
                ComicNavLabel("Next", nextTitle, Alignment.End, Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Icon(painterResource(R.drawable.arrow_forward), contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun CenteredLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingIndicator()
    }
}

@Composable
private fun CenteredRetry(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = onRetry) { Text("Retry") }
    }
}

@Composable
private fun ComicPlaceholder(content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(COMIC_FALLBACK_ASPECT_RATIO),
    ) {
        content()
    }
}

/** One comic image at full width. It's decoded at its original size (700px wide for a strip)
 * rather than the screen's, which for a ~4300px-tall strip would be a ~28MB bitmap for no
 * extra detail. */
@Composable
private fun ComicImage(
    url: String,
    contentDescription: String?,
) {
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    val request = remember(url, attempt) {
        ImageRequest.Builder(context)
            .data(url)
            .size(Size.ORIGINAL)
            .setParameter("attempt", attempt, memoryCacheKey = null)
            .build()
    }
    val painter = rememberAsyncImagePainter(request)
    val painterState = painter.state
    val intrinsicSize = painter.intrinsicSize
    val aspectRatio = if (intrinsicSize.isSpecified && intrinsicSize.width > 0 && intrinsicSize.height > 0) {
        intrinsicSize.width / intrinsicSize.height
    } else {
        COMIC_FALLBACK_ASPECT_RATIO
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio),
    ) {
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxSize(),
        )
        when (painterState) {
            is AsyncImagePainter.State.Loading -> LoadingIndicator()
            is AsyncImagePainter.State.Error -> TextButton(onClick = { attempt++ }) { Text("Couldn't load comic - retry") }
            else -> {}
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComicTopBar(
    navController: NavController,
    title: String,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    TopAppBar(
        title = { Text(title) },
        scrollBehavior = scrollBehavior,
        colors = collapsingTopAppBarColors(),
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
