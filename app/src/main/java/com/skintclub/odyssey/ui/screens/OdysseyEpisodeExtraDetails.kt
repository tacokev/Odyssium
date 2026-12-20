@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.skintclub.odyssey.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.Surface
import androidx.compose.material3.carousel.CarouselDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.toShape
import androidx.compose.ui.res.painterResource
import com.skintclub.odyssey.R
import com.skintclub.odyssey.ui.utils.carouselCaption
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.skintclub.odyssey.LocalPlayerConnection
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.club.ClubContent
import com.skintclub.odyssey.club.ClubContentDetails
import com.skintclub.odyssey.constants.ThumbnailCornerRadius
import com.skintclub.odyssey.playback.queues.OdysseyQueue
import com.skintclub.odyssey.viewmodels.OdysseyViewModel.OdysseyAlbum
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.CancellationException

/**
 * The episode page's "About this episode" group: the description, then the extra details (air
 * date, bible verse, crew, themes, characters, devotional) as one segmented block, and the
 * recommendations under it. The details are loaded from the content's full detail once the
 * page opens - shown from the session cache immediately when it's already been fetched,
 * otherwise fetched here, and that fetch is cancelled if the page is left (or replaced, as the
 * randomizer does) before it finishes. Each field only appears when the club actually has it.
 * [showRecommendations] off leaves out "You might also like" (audiobooks don't get it).
 */
@Composable
fun OdysseyEpisodeExtraDetails(
    navController: NavController,
    contentId: String?,
    albums: List<OdysseyAlbum>,
    description: String?,
    showRecommendations: Boolean = true,
) {
    val context = LocalContext.current
    val clubClient = remember { ClubClient(context) }
    var details by remember(contentId) { mutableStateOf(contentId?.let { clubClient.cachedContentDetails(it) }) }
    var loading by remember(contentId) { mutableStateOf(contentId != null && details == null) }

    if (contentId != null) {
        LaunchedEffect(contentId) {
            suspend fun load() {
                loading = true
                details = try {
                    clubClient.getContentDetails(contentId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                }
                loading = false
            }
            if (details == null) load()
            // Failed because the login was lost, and "Attempt auto login" has since logged back in.
            ClubClient.loginRestored.collect { if (details == null) load() }
        }
    }

    val about = remember(details) { details?.let(::aboutSegments).orEmpty() }
    val showLoading = details == null && loading
    val recommendations = details?.takeIf { showRecommendations }?.let { recommendationsOf(it, contentId) }.orEmpty()
    if (description == null && !showLoading && about.isEmpty() && recommendations.isEmpty()) return

    // Already-cached details show straight away; fetched ones fade and slide up into place.
    val slideOffset = with(LocalDensity.current) { 24.dp.roundToPx() }
    val aboutState = remember(contentId) { MutableTransitionState(about.isNotEmpty()) }
    aboutState.targetState = about.isNotEmpty()

    if (description != null || showLoading || about.isNotEmpty()) {
        DetailSectionTitle("About this episode")
        Column(modifier = Modifier.clip(SegmentGroupShape)) {
            description?.let {
                InfoSegment { ExpandableText(it, collapsedMaxLines = 4) }
            }
            if (showLoading) {
                if (description != null) Spacer(Modifier.height(SegmentGap))
                InfoSegment {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                        ContainedLoadingIndicator(modifier = Modifier.size(40.dp))
                    }
                }
            }
            AnimatedVisibility(
                visibleState = aboutState,
                enter = fadeIn(tween(350)) + slideInVertically(tween(350)) { slideOffset },
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(SegmentGap),
                    modifier = Modifier.padding(top = if (description != null) SegmentGap else 0.dp),
                ) {
                    about.forEach { segment -> AboutSegmentContent(segment) }
                }
            }
        }
    }

    val recsState = remember(contentId) { MutableTransitionState(recommendations.isNotEmpty()) }
    recsState.targetState = recommendations.isNotEmpty()
    AnimatedVisibility(
        visibleState = recsState,
        enter = fadeIn(tween(350)) + slideInVertically(tween(350)) { slideOffset },
    ) {
        Column {
            DetailSectionTitle("You might also like")
            RecommendationsCarousel(navController, recommendations, albums)
        }
    }
}

private val SegmentGroupShape = RoundedCornerShape(20.dp)
private val SegmentGap = 3.dp

/** One piece of the "About this episode" group. */
private sealed interface AboutSegment {
    data class Fact(@DrawableRes val icon: Int, val label: String, val value: String) : AboutSegment
    data class Themes(val themes: List<String>) : AboutSegment
    data class Characters(val characters: List<com.skintclub.odyssey.club.ClubCharacter>) : AboutSegment
    data class Devotional(val text: String) : AboutSegment
}

private fun aboutSegments(loaded: ClubContentDetails): List<AboutSegment> = buildList {
    // A regular episode's air_date isn't its real air date, so it's only shown for everything
    // else (podcasts, specials, ...).
    if (!loaded.subtype.equals("Episode", ignoreCase = true)) {
        formatAirDate(loaded.airDate)?.let { add(AboutSegment.Fact(R.drawable.info, "Air date", it)) }
    }
    loaded.bibleVerse?.takeIf { it.isNotBlank() }?.let { add(AboutSegment.Fact(R.drawable.bookmark, "Bible verse", it)) }
    loaded.authors.orEmpty().mapNotNull { it.name?.takeIf(String::isNotBlank) }.distinct()
        .takeIf { it.isNotEmpty() }
        ?.let { add(AboutSegment.Fact(R.drawable.ml_edit, "Crew", it.joinToString(", "))) }

    (loaded.tags.orEmpty().mapNotNull { it.name?.takeIf(String::isNotBlank) } +
        listOfNotNull(loaded.longTheme?.takeIf { it.isNotBlank() }))
        .distinct()
        .takeIf { it.isNotEmpty() }
        ?.let { add(AboutSegment.Themes(it)) }

    loaded.characters.orEmpty()
        .filter { !it.name.isNullOrBlank() }
        .distinctBy { it.id ?: it.name }
        .takeIf { it.isNotEmpty() }
        ?.let { add(AboutSegment.Characters(it)) }

    loaded.devotional
        ?.let { HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim() }
        ?.takeIf { it.isNotBlank() }
        ?.let { add(AboutSegment.Devotional(it)) }
}

private fun recommendationsOf(loaded: ClubContentDetails, contentId: String?): List<ClubContent> =
    loaded.recommendations.orEmpty()
        .filter { it.id.isNotBlank() && it.id != contentId }
        .distinctBy { it.id }

/** A tonal tile in a segmented group, with an optional small [label] on top. */
@Composable
private fun InfoSegment(
    label: String? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        content()
    }
}

@Composable
private fun AboutSegmentContent(segment: AboutSegment) {
    when (segment) {
        is AboutSegment.Fact -> FactTile(segment.icon, segment.label, segment.value)
        is AboutSegment.Themes -> InfoSegment("Themes") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                segment.themes.forEach { theme ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ) {
                        Text(
                            text = theme,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
        is AboutSegment.Characters -> InfoSegment("Featured characters") {
            // Each character in a different Material expressive shape.
            val shapes = listOf(
                MaterialShapes.Cookie9Sided,
                MaterialShapes.Clover4Leaf,
                MaterialShapes.Sunny,
                MaterialShapes.Cookie6Sided,
                MaterialShapes.Flower,
                MaterialShapes.Pentagon,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(segment.characters, key = { _, it -> it.id ?: it.name!! }) { index, character ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(68.dp),
                    ) {
                        AsyncImage(
                            model = character.thumbnailMedium ?: character.thumbnailSmall,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(shapes[index % shapes.size].toShape())
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = character.name!!,
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        is AboutSegment.Devotional -> InfoSegment("Devotional") {
            ExpandableText(segment.text, collapsedMaxLines = 4)
        }
    }
}

/** One fact (air date, bible verse, crew) as a tonal tile in a segmented group. */
@Composable
private fun FactTile(
    @DrawableRes icon: Int,
    label: String,
    value: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .clip(MaterialShapes.Cookie4Sided.toShape())
                .background(MaterialTheme.colorScheme.primaryContainer),
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(text = value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Recommended episodes as a Material multi-browse carousel. Tapping one opens its details page:
 * the episode page when it's in an album (so the randomizer-style browsing continues), otherwise
 * the content page (a podcast...). */
@Composable
private fun RecommendationsCarousel(
    navController: NavController,
    recommendations: List<ClubContent>,
    albums: List<OdysseyAlbum>,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val locations = remember(albums) {
        buildMap {
            albums.forEach { album ->
                album.episodes.forEachIndexed { index, episode ->
                    (episode["id"] as? String)?.let { put(it, album.name to index) }
                }
            }
        }
    }
    val carouselState = rememberCarouselState { recommendations.size }
    HorizontalMultiBrowseCarousel(
        state = carouselState,
        flingBehavior = CarouselDefaults.multiBrowseFlingBehavior(carouselState),
        preferredItemWidth = 128.dp,
        itemSpacing = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp)),
    ) { index ->
        val content = recommendations[index]
        Column(
            modifier = Modifier.clickable {
                val location = locations[content.id]
                if (location != null) {
                    navController.navigate("odyssey_episode/${Uri.encode(location.first)}/${location.second}")
                } else {
                    // Not in an album (a podcast...): its content page.
                    navController.navigate(odysseyContentRoute(content.id))
                }
            },
        ) {
            AsyncImage(
                model = content.thumbnailMedium ?: content.thumbnailSmall,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .maskClip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            Column(Modifier.carouselCaption(carouselItemDrawInfo)) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = content.shortName?.takeIf { it.isNotBlank() } ?: content.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** "2020-03-09T06:00:00.000Z" -> "March 9, 2020". Only the date part is used: the club stores
 * air dates as midnight US time, so converting to local time could land on the wrong day. */
private fun formatAirDate(airDate: String?): String? {
    val date = airDate?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    return date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
}
