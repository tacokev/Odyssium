package com.skintclub.odyssey.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import okhttp3.OkHttpClient

private const val CLUB_DOMAIN = "adventuresinodyssey.com"
private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

/** Streams the club's videos, uncached. Every request to its media hosts carries the CloudFront
 * cookies [cookieHeader] gives, the way the club site's player sends them - including each
 * segment of an HLS stream. It's read on the player's loader threads. */
@androidx.annotation.OptIn(UnstableApi::class)
fun videoStreamDataSource(context: Context, cookieHeader: () -> String?): DataSource.Factory {
    val upstream = DefaultDataSource.Factory(
        context,
        OkHttpDataSource.Factory(OkHttpClient.Builder().build()).setUserAgent(USER_AGENT),
    )
    return ResolvingDataSource.Factory(upstream) { spec ->
        val host = spec.uri.host.orEmpty()
        if (!host.endsWith(CLUB_DOMAIN, ignoreCase = true)) return@Factory spec
        val headers = buildMap {
            cookieHeader()?.let { put("Cookie", it) }
            put("Sec-Fetch-Dest", "video")
            // The media CDN rejects requests without a Range header (see
            // resolveOdysseyDataSpec); only forced when ExoPlayer isn't sending its own.
            if (host == ODYSSEY_MEDIA_HOST && spec.position == 0L && spec.length == C.LENGTH_UNSET.toLong()) {
                put("Range", "bytes=0-")
            }
        }
        spec.withAdditionalHeaders(headers)
    }
}

/** Reads a downloaded video, and nothing else: no network, and no writing to the downloads. */
@androidx.annotation.OptIn(UnstableApi::class)
fun downloadedVideoSourceFactory(downloadCache: Cache) = ProgressiveMediaSource.Factory(
    CacheDataSource.Factory()
        .setCache(downloadCache)
        .setCacheWriteDataSinkFactory(null),
)
