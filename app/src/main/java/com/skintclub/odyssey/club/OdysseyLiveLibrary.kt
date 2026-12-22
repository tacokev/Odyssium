package com.skintclub.odyssey.club

import kotlinx.coroutines.flow.MutableStateFlow

/** What the app's screens currently show, for the player service (Android Auto, voice
 * search) to use while the app is open: newer than the grouping cache, which a like or a
 * playlist edit only reaches at the next refresh. Null until the app has loaded its content;
 * the service reads the cache itself until then. */
object OdysseyLiveLibrary {
    /** The groupings with local playlists merged in, as the selected profile sees them (see
     * [withLocalPlaylists]). */
    val groupings = MutableStateFlow<List<ClubGrouping>?>(null)
}
