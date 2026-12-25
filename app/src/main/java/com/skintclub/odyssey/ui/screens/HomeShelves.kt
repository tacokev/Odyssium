package com.skintclub.odyssey.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.skintclub.odyssey.R
import com.skintclub.odyssey.club.ClubContent
import com.skintclub.odyssey.playback.queues.odysseyEpisodeToMediaMetadata
import com.skintclub.odyssey.ui.component.episodeProgressText
import com.skintclub.odyssey.ui.theme.capsuleColor
import com.skintclub.odyssey.ui.utils.carouselCaption
import com.skintclub.odyssey.ui.utils.coverThumbCacheKey
import com.skintclub.odyssey.viewmodels.AlbumEpisode
import com.skintclub.odyssey.viewmodels.ContinueEpisode
import com.skintclub.odyssey.viewmodels.NewContentKind
import com.skintclub.odyssey.viewmodels.OdysseyViewModel.OdysseyAlbum
import com.skintclub.odyssey.viewmodels.publishedLabel

// The alternate Home page's rows.

private val ShelfPadding = PaddingValues(horizontal = 16.dp)
private val ShelfSpacing = 12.dp
private val CoverShape = RoundedCornerShape(8.dp)

/** A row's title. With [onClick], an arrow beside it opens everything the row is a part of. */
@Composable
fun ShelfTitle(
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 4.dp)
            .clip(MaterialTheme.shapes.small)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp)
            .semantics { heading() },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleLargeEmphasized,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (onClick != null) {
            Icon(
                painter = painterResource(R.drawable.navigate_next),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/** Started episodes, each with how much is left; the one playing has a moving wave. */
@Composable
fun ContinueShelf(
    episodes: List<ContinueEpisode>,
    playingId: String?,
    isPlaying: Boolean,
    onPlay: (ContinueEpisode) -> Unit,
    onOpen: (ContinueEpisode) -> Unit,
) {
    val context = LocalContext.current
    LazyRow(contentPadding = ShelfPadding, horizontalArrangement = Arrangement.spacedBy(ShelfSpacing)) {
        items(episodes, key = { it.id }) { item ->
            val metadata = remember(item.episode) {
                odysseyEpisodeToMediaMetadata(context, item.episode.episode, showEpisodeNumber = false)
            }
            val playing = isPlaying && item.id == playingId
            ShelfCard(
                imageUrl = metadata.thumbnailUrl,
                title = metadata.title,
                subtitle = episodeProgressText(item.progress),
                onClick = { onPlay(item) },
                onClickLabel = if (playing) "Pause" else "Resume",
                onLongClick = { onOpen(item) },
                onLongClickLabel = "Details",
                width = 164.dp,
                belowCover = {
                    LinearWavyProgressIndicator(
                        progress = { item.progress.fraction },
                        amplitude = { if (playing) 1f else 0f },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                },
            )
        }
    }
}

/** The club's newest content as a carousel of tall posters, squeezing at the edge. */
@Composable
fun NewContentCarousel(
    contents: List<ClubContent>,
    kinds: Map<String, NewContentKind>,
    onOpen: (ClubContent) -> Unit,
) {
    val context = LocalContext.current
    HorizontalMultiBrowseCarousel(
        state = rememberCarouselState { contents.size },
        preferredItemWidth = 190.dp,
        itemSpacing = 8.dp,
        contentPadding = ShelfPadding,
        modifier = Modifier.fillMaxWidth().height(250.dp),
    ) { index ->
        val content = contents.getOrNull(index) ?: return@HorizontalMultiBrowseCarousel
        val thumbnail = content.thumbnailMedium?.takeIf { it.isNotBlank() } ?: content.thumbnailSmall
        val request = remember(thumbnail) {
            ImageRequest.Builder(context).data(thumbnail).size(600, 600).build()
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .maskClip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.capsuleColor)
                .clickable { onOpen(content) },
        ) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            PosterScrim()
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .carouselCaption(carouselItemDrawInfo)
                    .padding(16.dp),
            ) {
                Text(
                    text = listOfNotNull(kinds[content.id]?.label, publishedLabel(content)).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = content.name,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Darkens the bottom of a poster so white text reads over any art. */
@Composable
fun BoxScope.PosterScrim() {
    Box(
        Modifier
            .matchParentSize()
            .background(
                Brush.verticalGradient(
                    0.35f to Color.Transparent,
                    0.7f to Color.Black.copy(alpha = 0.6f),
                    1f to Color.Black.copy(alpha = 0.9f),
                ),
            ),
    )
}

/** Episode covers, each opening its episode page. */
@Composable
fun EpisodeShelf(
    episodes: List<AlbumEpisode>,
    navController: NavController,
) {
    val context = LocalContext.current
    LazyRow(contentPadding = ShelfPadding, horizontalArrangement = Arrangement.spacedBy(ShelfSpacing)) {
        items(episodes, key = { "${it.album.name}/${it.index}" }) { item ->
            val metadata = remember(item) { odysseyEpisodeToMediaMetadata(context, item.episode, showEpisodeNumber = false) }
            // The episode's own art where it has some, the album cover otherwise.
            val cover = (item.episode["image_medium"] as? String)?.takeIf { it.isNotBlank() } ?: metadata.thumbnailUrl
            ShelfCard(
                imageUrl = cover,
                title = metadata.title,
                subtitle = item.album.name,
                onClick = { navController.navigate("odyssey_episode/${Uri.encode(item.album.name)}/${item.index}") },
            )
        }
    }
}

/** Album covers, each opening its album. */
@Composable
fun AlbumShelf(
    albums: List<OdysseyAlbum>,
    navController: NavController,
) {
    LazyRow(contentPadding = ShelfPadding, horizontalArrangement = Arrangement.spacedBy(ShelfSpacing)) {
        items(albums, key = { it.name }) { album ->
            ShelfCard(
                imageUrl = album.coverUrl,
                title = album.name,
                subtitle = "${album.episodes.size} episodes",
                onClick = { navController.navigate("odyssey_album/${Uri.encode(album.name)}") },
            )
        }
    }
}

@Composable
private fun ShelfCard(
    imageUrl: String?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    width: Dp = 148.dp,
    belowCover: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val request = remember(imageUrl) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .size(320, 320)
            // An album's page shows this bitmap while its own full-size cover loads.
            .apply { if (imageUrl != null) memoryCacheKey(coverThumbCacheKey(imageUrl)) }
            .build()
    }
    Column(
        modifier = Modifier
            .width(width)
            .clip(CoverShape)
            .combinedClickable(
                onClickLabel = onClickLabel,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            ),
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(CoverShape)
                .background(MaterialTheme.colorScheme.capsuleColor),
        )
        belowCover()
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmallEmphasized,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
