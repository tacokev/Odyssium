package com.skintclub.odyssey.club

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** What the app's screens currently show, for the player service (Android Auto, voice
 * search) to use while the app is open: newer than the grouping cache, which a like or a
 * playlist edit only reaches at the next refresh. Null until the app has loaded its content;
 * the service reads the cache itself until then. */
object OdysseyLiveLibrary {
    /** The groupings with local playlists merged in, as the selected profile sees them (see
     * [withLocalPlaylists]). */
    val groupings = MutableStateFlow<List<ClubGrouping>?>(null)

    /** Content the video player has added to a club playlist, for the app's screens to show it. */
    val playlistAdditions = MutableSharedFlow<PlaylistAddition>(extraBufferCapacity = 16)

    /** Videos liked or unliked in the video player, for the app's screens to show it. */
    val likeChanges = MutableSharedFlow<LikeChange>(extraBufferCapacity = 16)

    data class LikeChange(val contentId: String, val liked: Boolean)

    data class PlaylistAddition(val playlistId: String, val contentIds: List<String>)
}
