package com.skintclub.odyssey.playback

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Serves cover art to Android Auto, which only shows artwork from content:// (or app
 * resource) URIs, never from the web. [artworkUri] turns a cover's web address into one of
 * these; Auto then opens it here, and the image is downloaded once and kept in the cache.
 *
 * It's exported (Auto has to reach it), so it only serves covers the app itself handed out
 * through [artworkUri] in this process - anyone else asking for an arbitrary address gets
 * nothing, rather than having the app fetch it for them.
 */
class AutoArtworkProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val context = context ?: throw FileNotFoundException()
        val key = uri.lastPathSegment ?: throw FileNotFoundException()
        val file = File(cacheDir(context), key)
        if (!file.exists()) {
            val url = knownUrls[key] ?: throw FileNotFoundException("Unknown artwork $key")
            download(url, file)
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "image/*"

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private fun download(url: String, file: File) {
        val response = runCatching { http.newCall(Request.Builder().url(url).build()).execute() }
            .getOrElse { throw FileNotFoundException("Couldn't fetch artwork: ${it.message}") }
        response.use {
            val body = it.body
            if (!it.isSuccessful || body == null) throw FileNotFoundException("Artwork fetch failed: ${it.code}")
            val partial = File(file.parentFile, file.name + ".part")
            partial.outputStream().use { out -> body.byteStream().copyTo(out) }
            partial.renameTo(file)
        }
        prune(file.parentFile ?: return)
    }

    companion object {
        private val http by lazy { OkHttpClient() }

        /** Cache key -> web address, for every cover handed out this process. */
        private val knownUrls = ConcurrentHashMap<String, String>()

        private const val MAX_CACHED = 600

        private fun cacheDir(context: Context) = File(context.cacheDir, "auto_artwork").apply { mkdirs() }

        /** A content:// URI Android Auto can show [url] from; null for no or a non-web URL. */
        fun artworkUri(context: Context, url: String?): Uri? {
            if (url.isNullOrBlank() || !(url.startsWith("https://") || url.startsWith("http://"))) return null
            val key = sha1(url)
            knownUrls[key] = url
            return Uri.Builder()
                .scheme("content")
                .authority("${context.packageName}.artwork")
                .appendPath(key)
                .build()
        }

        private fun sha1(text: String): String =
            MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

        /** Keeps the cache to [MAX_CACHED] covers, dropping the least recently fetched. */
        private fun prune(dir: File) {
            val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") } ?: return
            if (files.size <= MAX_CACHED) return
            files.sortedBy { it.lastModified() }.take(files.size - MAX_CACHED).forEach { it.delete() }
        }
    }
}
