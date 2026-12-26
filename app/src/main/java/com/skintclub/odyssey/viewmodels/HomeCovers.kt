package com.skintclub.odyssey.viewmodels

import android.content.Context
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.skintclub.odyssey.club.ClubBanner
import com.skintclub.odyssey.club.ClubContent
import com.skintclub.odyssey.playback.queues.odysseyEpisodeCoverUrl
import com.skintclub.odyssey.ui.utils.coverThumbCacheKey

// The image requests for the alternate Home page's rows. The rows and the startup prefetch share
// them, so a prefetched cover is found in memory under the same key and at the same size. Each
// kind has its own key: under the bare URL, the same cover at another size would replace it.

private fun homeCoverRequest(context: Context, url: String?, cacheKey: String, width: Int, height: Int = width) =
    ImageRequest.Builder(context)
        .data(url)
        .size(width, height)
        // What AsyncImage asks for with ContentScale.Crop.
        .scale(Scale.FILL)
        .precision(Precision.INEXACT)
        .apply { if (url != null) memoryCacheKey(cacheKey) }
        .build()

/** A card in the Continue listening, Latest episodes and Albums for you rows. An album's page
 * shows this bitmap while its own full-size cover loads. */
fun homeShelfCoverRequest(context: Context, url: String?) =
    homeCoverRequest(context, url, coverThumbCacheKey(url.orEmpty()), 320)

/** One of the big Featured posters. */
fun homePosterRequest(context: Context, url: String?) = homeCoverRequest(context, url, "home-poster/$url", 1080)

/** A poster in the New on the Club carousel. */
fun homeNewContentRequest(context: Context, url: String?) = homeCoverRequest(context, url, "home-new/$url", 600)

/** A club banner, at the club's own size. */
fun homeBannerRequest(context: Context, url: String?) = homeCoverRequest(context, url, "home-banner/$url", 960, 400)

/** The art New on the Club shows for this. */
val ClubContent.homeThumbnailUrl: String?
    get() = thumbnailMedium?.takeIf { it.isNotBlank() } ?: thumbnailSmall

/** How many covers of a row to prefetch: about what fits on the screen before it's scrolled. */
private const val PREFETCH_PER_ROW = 4

/** The first covers of each row that isn't [hidden], in the page's default order. */
fun homeRowCoverRequests(
    context: Context,
    feed: HomeFeed,
    shelves: HomeShelves,
    hidden: Set<String>,
): List<ImageRequest> {
    fun <T> row(section: HomeSection, items: List<T>, count: Int, url: (T) -> String?, request: (Context, String?) -> ImageRequest) =
        if (section.id in hidden) emptyList()
        else items.take(count).mapNotNull { url(it)?.takeIf(String::isNotBlank) }.map { request(context, it) }

    return row(HomeSection.Featured, shelves.featured, 2, { it.imageUrl }, ::homePosterRequest) +
        row(HomeSection.Continue, shelves.continueListening, PREFETCH_PER_ROW, { odysseyEpisodeCoverUrl(it.episode.episode) }, ::homeShelfCoverRequest) +
        row(HomeSection.New, feed.newContent, PREFETCH_PER_ROW, { it.homeThumbnailUrl }, ::homeNewContentRequest) +
        row(HomeSection.Banners, feed.banners, 2, ClubBanner::imageUrl, ::homeBannerRequest) +
        row(HomeSection.Latest, shelves.latest, PREFETCH_PER_ROW, { it.coverUrl }, ::homeShelfCoverRequest) +
        row(HomeSection.ForYou, shelves.forYou, PREFETCH_PER_ROW, { it.coverUrl }, ::homeShelfCoverRequest)
}
