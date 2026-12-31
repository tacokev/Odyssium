package com.skintclub.odyssey.playback

import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.skintclub.odyssey.club.ClubClient
import okhttp3.OkHttpClient
import java.io.IOException
import kotlinx.coroutines.runBlocking

/** Scheme for a placeholder URI that stands in for a video's file when it's downloaded: its
 * real URL and cookie (see [ClubClient.fetchVideoSource]) don't last. */
const val ODYSSEY_VIDEO_URI_SCHEME = "odyssey-video"

/**
 * [episodes], but with videos ([ODYSSEY_VIDEO_URI_SCHEME]) downloaded straight from the network.
 * A video can be over a gigabyte, so going through the player's cache, as episodes do, would
 * push out every episode kept there.
 */
@androidx.annotation.OptIn(UnstableApi::class)
fun withVideoDownloads(clubClient: ClubClient, episodes: DataSource.Factory): DataSource.Factory {
    val network = OkHttpDataSource.Factory(OkHttpClient.Builder().build())
        .setUserAgent("Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
    val videos = ResolvingDataSource.Factory(odysseyNetworkDataSource(network)) { resolveVideoDownload(clubClient, it) }
    return DataSource.Factory { VideoOrEpisodeDataSource(videos.createDataSource(), episodes.createDataSource()) }
}

/** A video's single file, rather than the stream it plays from, with the cookies the club
 * site's player sends. */
@androidx.annotation.OptIn(UnstableApi::class)
private fun resolveVideoDownload(clubClient: ClubClient, dataSpec: DataSpec): DataSpec {
    val contentId = dataSpec.uri.authority?.takeIf { it.isNotBlank() } ?: throw IOException("No content id in ${dataSpec.uri}")
    val source = runBlocking { clubClient.fetchVideoSource(contentId) }
    val url = source?.downloadUrl ?: throw IOException("The club has no file to download for video $contentId")
    return dataSpec.withUri(url.toUri()).withAdditionalHeaders(
        buildMap {
            put("Sec-Fetch-Dest", "video")
            source.cookieHeader?.let { put("Cookie", it) }
        },
    )
}

/** Reads from [videos] or [episodes], whichever the opened URI is for. */
@androidx.annotation.OptIn(UnstableApi::class)
private class VideoOrEpisodeDataSource(
    private val videos: DataSource,
    private val episodes: DataSource,
) : DataSource {
    private var current: DataSource = episodes

    override fun addTransferListener(transferListener: TransferListener) {
        videos.addTransferListener(transferListener)
        episodes.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        current = if (dataSpec.uri.scheme == ODYSSEY_VIDEO_URI_SCHEME) videos else episodes
        return current.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = current.read(buffer, offset, length)

    override fun getUri(): Uri? = current.uri

    override fun getResponseHeaders(): Map<String, List<String>> = current.responseHeaders

    override fun close() = current.close()
}
