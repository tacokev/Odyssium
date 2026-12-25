package com.skintclub.odyssey.playback

import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Where [ad] was in some airing, and what the story sounds like just [before] and just [after] it
 * (every [step]th frame of the fingerprints). */
class AdPlace(val ad: RadioAds.Ad, val before: IntArray, val after: IntArray, val step: Int)

/**
 * Finds the ads in an airing there are no timestamps for. The story around an ad stays the same
 * whatever the ad is, so this looks for what surrounded each ad in an airing that does have
 * timestamps ([AdPlace]). What's between the two is the ad.
 */
class AdFinder(private val dataSourceFactory: DataSource.Factory) {
    /**
     * Calls [onFound] with each ad as it's found. [ads] has the places to look for each one, in
     * order: where it was in the airing with timestamps, then any others it's been in. Throws if
     * the audio can't be read.
     *
     * It's only read around where each ad should be, so the first is found in time. With
     * [searchAll], the whole episode is then searched for any that weren't there. That isn't for
     * audio that's still being streamed: the player holds its cache entry then, so everything
     * read here is downloaded a second time.
     */
    suspend fun find(
        uri: Uri,
        cacheKey: String,
        ads: List<List<AdPlace>>,
        searchAll: Boolean,
        onFound: suspend (RadioAds.Ad) -> Unit,
    ) = withAudio(uri, cacheKey) { extractor, source, format ->
        /** Looks around [expected] for the ad that was in [place]. */
        suspend fun findAt(place: AdPlace, expected: Long): RadioAds.Ad? {
            suspend fun look(fromMs: Long, toMs: Long, fingerprint: IntArray, nearMs: Long) =
                extractor.fingerprint(source, format, fromMs, toMs).find(fingerprint, place.step, nearMs)

            // Ads have mostly stayed where they were, and as long, so that's tried first.
            val startMs = (
                look(expected - BEFORE_MS - NEAR_MS, expected + NEAR_MS, place.before, expected - BEFORE_MS)
                    ?: look(expected - BEFORE_MS - MARGIN_MS, expected + MARGIN_MS, place.before, expected - BEFORE_MS)
            )?.plus(BEFORE_MS) ?: return null
            val sameEnd = startMs + place.ad.endMs - place.ad.startMs
            var endMs = look(sameEnd + GAP_MS - NEAR_MS, sameEnd + BEFORE_MS + NEAR_MS, place.after, sameEnd + GAP_MS)
            var from: Long = startMs
            // The first match, as there's no story before it to resemble.
            while (endMs == null && from < startMs + MAX_AD_MS) {
                endMs = look(from, from + CHUNK_MS + BEFORE_MS, place.after, from)
                from += CHUNK_MS
            }
            return endMs?.let { RadioAds.Ad(startMs, it - GAP_MS) }
        }

        /** [edgeMs], moved by what [shift] says for the audio around it. */
        suspend fun moved(edgeMs: Long, shift: (FloatArray, Int) -> Int): Long {
            val audio = mutableListOf<FloatArray>()
            var rate = 0
            val startMs = extractor.decode(source, format, edgeMs - EDGE_MS, edgeMs + EDGE_MS) { mono, sampleRate ->
                audio += mono
                rate = sampleRate
            }
            if (audio.isEmpty()) return edgeMs
            val levels = audioLevels(audio.reduce(FloatArray::plus), rate)
            return (edgeMs + shift(levels, ((edgeMs - startMs) / LEVEL_STEP_MS).roundToInt())).coerceAtLeast(0)
        }

        suspend fun report(ad: RadioAds.Ad) {
            if (ad.endMs - ad.startMs !in MIN_AD_MS..MAX_AD_MS) return
            val skip = RadioAds.Ad(moved(ad.startMs, ::adStartShift), moved(ad.endMs, ::adEndShift))
            Timber.i("Moved $ad into the silence around it: $skip")
            onFound(skip)
        }

        // How much later the story is than in the airing with timestamps, from the ads so far.
        var shift = 0L
        val missing = mutableListOf<List<AdPlace>>()
        ads.forEach { places ->
            val found = places.withIndex().firstNotNullOfOrNull { (index, place) ->
                // Any after the first are from other airings, which the shift isn't for.
                val found = findAt(place, if (index == 0) place.ad.startMs + shift else place.ad.startMs)
                Timber.i("Ad at ${place.ad} in another airing: found $found in $cacheKey")
                if (found != null && index == 0) shift = found.endMs - place.ad.endMs
                found
            }
            if (found == null) missing += places else report(found)
        }
        if (searchAll && missing.isNotEmpty()) {
            val episode = extractor.fingerprint(source, format, 0, Long.MAX_VALUE)
            missing.forEach { places ->
                val found = places.firstNotNullOfOrNull { place ->
                    val startMs = episode.find(place.before, place.step, place.ad.startMs - BEFORE_MS)?.plus(BEFORE_MS)
                        ?: return@firstNotNullOfOrNull null
                    val endMs = episode.from(startMs).find(place.after, place.step, startMs)?.minus(GAP_MS)
                        ?: return@firstNotNullOfOrNull null
                    RadioAds.Ad(startMs, endMs)
                }
                Timber.i("Searched all of $cacheKey: found $found")
                if (found != null) report(found)
            }
        }
    }

    /** Whether the story before the ad in [place] is at the same time in this audio, so nothing's
     * been added or taken out before it. Much quicker than finding the ad itself. */
    suspend fun startsInPlace(uri: Uri, cacheKey: String, place: AdPlace): Boolean =
        withAudio(uri, cacheKey) { extractor, source, format ->
            val expected = place.ad.startMs - BEFORE_MS
            extractor.fingerprint(source, format, expected - NEAR_MS, place.ad.startMs + NEAR_MS)
                .find(place.before, place.step, expected) != null
        }

    private suspend fun <T> withAudio(
        uri: Uri,
        cacheKey: String,
        block: suspend (MediaExtractor, ExtractorSource, MediaFormat) -> T,
    ): T = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        val source = ExtractorSource(dataSourceFactory, uri, cacheKey)
        try {
            extractor.setDataSource(source)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("No audio in $uri")
            extractor.selectTrack(track)
            block(extractor, source, extractor.getTrackFormat(track))
        } finally {
            extractor.release()
            source.close()
        }
    }

    private class Fingerprints(val startMs: Double, val frames: IntArray) {
        fun find(fingerprint: IntArray, step: Int, nearMs: Long): Long? =
            frames.findFingerprint(fingerprint, step, frameAt(nearMs))
                ?.let { (startMs + it * FINGERPRINT_FRAME_MS).roundToLong() }

        /** The part from [ms] on. */
        fun from(ms: Long): Fingerprints {
            val frame = frameAt(ms).coerceIn(0, frames.size)
            return Fingerprints(startMs + frame * FINGERPRINT_FRAME_MS, frames.copyOfRange(frame, frames.size))
        }

        private fun frameAt(ms: Long) = ((ms - startMs) / FINGERPRINT_FRAME_MS).roundToInt()
    }

    private suspend fun MediaExtractor.fingerprint(
        source: ExtractorSource,
        format: MediaFormat,
        fromMs: Long,
        toMs: Long,
    ): Fingerprints {
        val fingerprinter = StoryFingerprinter()
        var resampler: Resampler? = null
        val startMs = decode(source, format, fromMs, toMs) { mono, sampleRate ->
            (resampler ?: Resampler(sampleRate, fingerprinter).also { resampler = it }).add(mono)
        }
        return Fingerprints(startMs, fingerprinter.frames)
    }

    /**
     * Decodes the selected track from [fromMs] to [toMs], or to where the audio ends, and gives it
     * to [onAudio] in mono with its sample rate, some at a time. Returns when its first sample is
     * in ms, which can be a little off from [fromMs].
     */
    private suspend fun MediaExtractor.decode(
        source: ExtractorSource,
        format: MediaFormat,
        fromMs: Long,
        toMs: Long,
        onAudio: (FloatArray, Int) -> Unit,
    ): Double = coroutineScope {
        seekTo(fromMs.coerceAtLeast(0) * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val toUs = if (toMs == Long.MAX_VALUE) toMs else toMs * 1000
        // Handled on another thread, in blocks: a few steps per decoded frame in between
        // the codec's own look like so little work that they're left to the slowest core.
        val blocks = Channel<ShortArray>(4)
        var channels = 1
        var sampleRate = 0
        val handled = launch(Dispatchers.Default) {
            for (block in blocks) {
                val scale = 1 / (32768f * channels)
                val mono = FloatArray(block.size / channels) { sample ->
                    var sum = 0
                    for (channel in 0 until channels) sum += block[sample * channels + channel]
                    sum * scale
                }
                onAudio(mono, sampleRate)
            }
        }
        var block = ShortArray(0)
        var filled = 0
        var startUs = C.TIME_UNSET
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            while (true) {
                currentCoroutineContext().ensureActive()
                // Kept full, so there's a frame ready to take out without waiting for each one.
                var fed = false
                while (!inputDone) {
                    val index = codec.dequeueInputBuffer(0)
                    if (index < 0) break
                    val size = if (sampleTime in 0 until toUs) readSampleData(codec.getInputBuffer(index)!!, 0) else -1
                    if (size < 0) {
                        codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(index, 0, size, sampleTime, 0)
                        advance()
                    }
                    fed = true
                }
                val index = codec.dequeueOutputBuffer(info, if (fed) 0 else 1_000)
                if (index < 0) continue
                if (info.size > 0) {
                    if (startUs == C.TIME_UNSET) {
                        startUs = info.presentationTimeUs
                        channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        sampleRate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        block = ShortArray(sampleRate * channels * BLOCK_SECONDS)
                    }
                    val samples = codec.getOutputBuffer(index)!!.asShortBuffer()
                    while (samples.hasRemaining()) {
                        val count = minOf(samples.remaining(), block.size - filled)
                        samples.get(block, filled, count)
                        filled += count
                        if (filled == block.size) {
                            blocks.send(block)
                            block = ShortArray(block.size)
                            filled = 0
                        }
                    }
                }
                codec.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
            if (filled > 0) blocks.send(block.copyOf(filled))
        } finally {
            blocks.close()
            codec.release()
        }
        // The extractor reports an unreadable file as one that has ended.
        source.error?.let { throw it }
        handled.join()
        if (startUs == C.TIME_UNSET) 0.0 else startUs / 1000.0
    }

    companion object {
        /** From the start of the "before" fingerprint to the ad, and from the ad to "after". */
        const val BEFORE_MS = 7_000L
        const val GAP_MS = 1_000L

        private const val MIN_AD_MS = 5_000L
        private const val MAX_AD_MS = 5 * 60_000L

        /** How far from where it should be an ad is looked for, at first and after that. */
        private const val NEAR_MS = 2_000L
        private const val MARGIN_MS = 30_000L

        /** How much is read either side of an edge to find the silence there. */
        private const val EDGE_MS = 2_000L

        /** How much is read at a time looking for the end of an ad. */
        private const val CHUNK_MS = 45_000L

        private const val BLOCK_SECONDS = 2
    }
}

/** The audio [cacheKey] is played from, for a [MediaExtractor] to read. */
private class ExtractorSource(
    private val factory: DataSource.Factory,
    private val uri: Uri,
    private val cacheKey: String,
) : MediaDataSource() {
    /** Why reading failed, which the extractor doesn't pass on. */
    @Volatile
    var error: Exception? = null
        private set

    private var open: DataSource? = null
    private var position = 0L
    private var length = C.LENGTH_UNSET.toLong()

    @Synchronized
    override fun getSize(): Long = reading {
        if (length == C.LENGTH_UNSET.toLong()) openAt(0)
        length
    }

    /** The last few blocks read. The extractor goes back to the file's index for every second of
     * audio, which would otherwise mean a new request each time. */
    private val blocks = object : LinkedHashMap<Long, ByteArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Long, ByteArray>) = size > MAX_BLOCKS
    }

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int = reading {
        var read = 0
        while (read < size) {
            val at = position + read
            val block = blocks[at / BLOCK_SIZE] ?: readBlock(at / BLOCK_SIZE).also { blocks[at / BLOCK_SIZE] = it }
            val from = (at % BLOCK_SIZE).toInt()
            val count = minOf(block.size - from, size - read)
            if (count <= 0) break
            block.copyInto(buffer, offset + read, from, from + count)
            read += count
        }
        if (read == 0 && size > 0) -1 else read
    }

    private fun readBlock(index: Long): ByteArray {
        val start = index * BLOCK_SIZE
        if (length != C.LENGTH_UNSET.toLong() && start >= length) return ByteArray(0)
        if (open == null || start != position) openAt(start)
        val block = ByteArray(BLOCK_SIZE)
        var read = 0
        while (read < BLOCK_SIZE) {
            val count = open!!.read(block, read, BLOCK_SIZE - read)
            if (count == C.RESULT_END_OF_INPUT) break
            read += count
        }
        position += read
        return if (read == BLOCK_SIZE) block else block.copyOf(read)
    }

    private fun openAt(position: Long) {
        close()
        val source = factory.createDataSource()
        open = source
        val remaining = source.open(DataSpec.Builder().setUri(uri).setKey(cacheKey).setPosition(position).build())
        if (remaining != C.LENGTH_UNSET.toLong()) length = position + remaining
        this.position = position
    }

    private inline fun <T> reading(block: () -> T): T =
        try {
            block()
        } catch (e: Exception) {
            error = e
            throw e
        }

    @Synchronized
    override fun close() {
        runCatching { open?.close() }
        open = null
    }

    private companion object {
        const val BLOCK_SIZE = 64 * 1024
        const val MAX_BLOCKS = 16
    }
}
