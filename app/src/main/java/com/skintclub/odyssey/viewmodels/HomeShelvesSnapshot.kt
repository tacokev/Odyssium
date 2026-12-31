package com.skintclub.odyssey.viewmodels

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.skintclub.odyssey.viewmodels.OdysseyViewModel.OdysseyAlbum
import java.io.File
import java.time.Instant
import java.util.IdentityHashMap

/** [HomeShelves] as saved. The rows share a lot of episode lists (the latest episodes are mostly
 * one album's), so each list is kept once in [lists] and pointed to by its position. */
data class SavedHomeShelves(
    @SerializedName("viewerId") val viewerId: String,
    @SerializedName("lists") val lists: List<List<Map<String, Any>>>,
    @SerializedName("continue") val continueListening: List<SavedContinueEpisode>,
    @SerializedName("latest") val latest: List<SavedAlbum>,
    @SerializedName("forYou") val forYou: List<SavedAlbum>,
)

/** An album; [index] is the episode in it, for the latest episodes. */
data class SavedAlbum(
    @SerializedName("name") val name: String,
    @SerializedName("coverUrl") val coverUrl: String?,
    @SerializedName("list") val list: Int,
    @SerializedName("index") val index: Int,
)

data class SavedContinueEpisode(
    @SerializedName("id") val id: String,
    @SerializedName("list") val list: Int,
    @SerializedName("index") val index: Int,
    @SerializedName("albumName") val albumName: String?,
    @SerializedName("number") val number: Int?,
    @SerializedName("positionMs") val positionMs: Long,
    @SerializedName("lengthMs") val lengthMs: Long,
    @SerializedName("updatedAtMs") val updatedAtMs: Long?,
)

/** The alternate Home page's rows as last shown, so a cold start can draw them (and start on
 * their covers) without waiting for the whole library to be read. They belong to one profile.
 * The featured posters aren't kept: they come from [HomeFeedSnapshot]. */
object HomeShelvesSnapshot {
    private val gson = Gson()

    private fun file(context: Context) = File(context.filesDir, "home_shelves.json")

    /** The saved rows and the profile they're for, or null without a usable copy. */
    fun load(context: Context): Pair<String, HomeShelves>? =
        // Gson skips Kotlin's null checks, so a damaged file can also fail while it's converted.
        runCatching {
            val saved = gson.fromJson(file(context).readText(), SavedHomeShelves::class.java)
            saved.viewerId to saved.toShelves()
        }.getOrNull()

    fun save(context: Context, viewerId: String, shelves: HomeShelves) {
        runCatching {
            // Written beside it first, so being closed partway doesn't leave half a file.
            val temp = File(context.filesDir, "home_shelves.json.tmp")
            temp.writeText(gson.toJson(shelves.toSaved(viewerId)))
            temp.renameTo(file(context))
        }
    }

    private fun HomeShelves.toSaved(viewerId: String): SavedHomeShelves {
        val lists = mutableListOf<List<Map<String, Any>>>()
        val positions = IdentityHashMap<List<Map<String, Any>>, Int>()
        fun position(list: List<Map<String, Any>>) = positions.getOrPut(list) {
            lists += list
            lists.lastIndex
        }
        return SavedHomeShelves(
            viewerId = viewerId,
            continueListening = continueListening.map {
                SavedContinueEpisode(
                    id = it.id,
                    list = position(it.episode.queue),
                    index = it.episode.queueIndex,
                    albumName = it.episode.albumName,
                    number = it.episode.number,
                    positionMs = it.progress.positionMs,
                    lengthMs = it.progress.lengthMs,
                    updatedAtMs = it.progress.updatedAt?.toEpochMilli(),
                )
            },
            latest = latest.map { SavedAlbum(it.album.name, it.album.coverUrl, position(it.album.episodes), it.index) },
            forYou = forYou.map { SavedAlbum(it.name, it.coverUrl, position(it.episodes), 0) },
            lists = lists,
        )
    }

    private fun SavedHomeShelves.toShelves(): HomeShelves {
        fun SavedAlbum.toAlbum() = OdysseyAlbum(name, lists[list], coverUrl)
        return HomeShelves(
            continueListening = continueListening.map {
                val queue = lists[it.list]
                ContinueEpisode(
                    id = it.id,
                    episode = OdysseySearchEpisode(queue[it.index], queue, it.index, it.albumName, it.number),
                    progress = EpisodeProgress(
                        completed = false,
                        positionMs = it.positionMs,
                        lengthMs = it.lengthMs,
                        updatedAt = it.updatedAtMs?.let(Instant::ofEpochMilli),
                    ),
                )
            },
            // An index past the end would only crash later, while drawing.
            latest = latest.map { AlbumEpisode(it.toAlbum(), it.index).also { item -> item.episode } },
            forYou = forYou.map { it.toAlbum() },
        )
    }
}
