package com.skintclub.odyssey.playback

import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import timber.log.Timber

/*
 * Which of the CDN's files an episode's cached audio came from.
 *
 * An episode's club version and each of its radio airings are different files, but all are cached
 * under its content id, so neither the id nor a freshly fetched URL says which one is really
 * playing. The file's name is kept with the cached audio itself, so it goes when the audio does.
 */

private const val SOURCE_FILE_METADATA = "odyssey_source_file"

/** Recorded when an episode's cached audio is from more than one file, or partly from an unknown one. */
private const val MIXED_SOURCES = ""

private fun Cache.recordedSourceFile(key: String): String? =
    getContentMetadata(key).get(SOURCE_FILE_METADATA, null as String?)

/** Records that audio now being added to [key] is from [file] (null if that isn't known). */
private fun Cache.recordSourceFile(key: String, file: String?) {
    runCatching {
        val recorded = recordedSourceFile(key)
        val updated = if (getCachedSpans(key).isEmpty() || recorded == file) file else MIXED_SOURCES
        if (updated == recorded) return
        applyContentMetadataMutations(
            key,
            ContentMetadataMutations().set(SOURCE_FILE_METADATA, updated ?: MIXED_SOURCES),
        )
    }.onFailure { Timber.w(it, "Couldn't record the source file of $key") }
}

/** Radio airings' files have their air date in their names; the club version's don't. */
fun isRadioFile(name: String): Boolean = airDateRegex.containsMatchIn(name)

private val airDateRegex = Regex("""_\d{4}-\d{2}-\d{2}_|^\d{2}-\d{2}-\d{4}""")

private fun Cache.isComplete(key: String): Boolean {
    val length = ContentMetadata.getContentLength(getContentMetadata(key))
    return length != C.LENGTH_UNSET.toLong() && isCached(key, 0, length)
}

/** Whether all of [key]'s audio is in one of [caches]. */
fun isFullyCached(key: String, vararg caches: Cache): Boolean =
    runCatching { caches.any { it.isComplete(key) } }.getOrDefault(false)

/** The name of the one file [key]'s audio is played from, given the player's two caches, or null
 * if that isn't known for certain. */
fun playingSourceFile(key: String, downloadCache: Cache, playerCache: Cache): String? =
    runCatching {
        // A finished download is all that's read; otherwise both caches can be.
        val caches = if (downloadCache.isComplete(key)) listOf(downloadCache) else listOf(downloadCache, playerCache)
        caches
            // While the first part is still being streamed it's recorded, but not in the cache yet.
            .filter { it.getCachedSpans(key).isNotEmpty() || it.recordedSourceFile(key) != null }
            .map { it.recordedSourceFile(key) }
            .distinct()
            .singleOrNull()
            ?.takeIf { it != MIXED_SOURCES }
    }.getOrNull()

/** [upstream] (the network), recording in [cache] which file each request is for. Sits directly
 * below [cache], so it only sees what isn't cached yet, before any of it is written. */
fun recordingSourceFile(cache: Cache, upstream: DataSource.Factory): DataSource.Factory =
    DataSource.Factory {
        object : HookedDataSource(upstream.createDataSource()) {
            override fun onOpened(dataSpec: DataSpec) {
                dataSpec.key?.let { cache.recordSourceFile(it, dataSpec.uri.lastPathSegment) }
            }
        }
    }

/** [upstream], which reads through [playerCache], copying what's recorded there to
 * [downloadCache]. For downloads, which reuse whatever has already been streamed. */
fun copyingSourceFile(downloadCache: Cache, playerCache: Cache, upstream: DataSource.Factory): DataSource.Factory =
    DataSource.Factory {
        object : HookedDataSource(upstream.createDataSource()) {
            private var key: String? = null
            private var playerKey: String? = null

            override fun onOpened(dataSpec: DataSpec) {
                key = dataSpec.key
                playerKey = dataSpec.key?.let { playerCacheKey(dataSpec.uri, it) }
                copy()
            }

            // Again at the end: the part that wasn't streamed yet is only requested on the way.
            override fun onClosed() {
                copy()
                key = null
            }

            private fun copy() {
                val playerKey = playerKey ?: return
                key?.let { downloadCache.recordSourceFile(it, playerCache.recordedSourceFile(playerKey)) }
            }
        }
    }

private abstract class HookedDataSource(private val upstream: DataSource) : DataSource by upstream {
    abstract fun onOpened(dataSpec: DataSpec)

    open fun onClosed() {}

    override fun open(dataSpec: DataSpec): Long = upstream.open(dataSpec).also { onOpened(dataSpec) }

    override fun close() {
        try {
            upstream.close()
        } finally {
            onClosed()
        }
    }

    // A Java default method, which delegation leaves out.
    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders
}
