package com.skintclub.odyssey.constants

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Superseded by [ThemeColorSourceKey]; still read once, as that setting's default, so the old
 * switch's choice carries over (on -> artwork, off -> wallpaper). */
val DynamicThemeKey = booleanPreferencesKey("dynamicTheme")
/** Superseded by [MaterialYouKey], [ArtworkThemeKey] and [ThemeSeedColorKey]; still read once, as
 * their defaults, so its choice carries over. */
val ThemeColorSourceKey = stringPreferencesKey("themeColorSource")
val DarkModeKey = stringPreferencesKey("darkMode")
val PureBlackKey = booleanPreferencesKey("pureBlack")
val MaterialYouKey = booleanPreferencesKey("materialYou")
val ArtworkThemeKey = booleanPreferencesKey("artworkTheme")
val ThemeSeedColorKey = intPreferencesKey("themeSeedColor")
val ThemePaletteStyleKey = stringPreferencesKey("themePaletteStyle")

/** Whether the app checks GitHub for a new release when it opens (at most once a day). */
val AutoUpdateCheckKey = booleanPreferencesKey("autoUpdateCheck")
val LastUpdateCheckKey = longPreferencesKey("lastUpdateCheck")
/** A release the user chose to skip: the launch check doesn't offer it again. */
val SkippedUpdateVersionKey = stringPreferencesKey("skippedUpdateVersion")
val DefaultOpenTabKey = stringPreferencesKey("defaultOpenTab")
val GridItemsSizeKey = stringPreferencesKey("gridItemSize")
val SliderStyleKey = stringPreferencesKey("sliderStyle")

// Metrolist's slider styles.
enum class SliderStyle {
    DEFAULT,
    WAVY,
    SLIM,
    SQUIGGLY,
}

/** Track thickness (dp, 2-10) for the non-default slider styles, as in Metrolist. */
val SliderTrackThicknessKey = floatPreferencesKey("sliderTrackThicknessDp")

const val SYSTEM_DEFAULT = "SYSTEM_DEFAULT"
val ContentLanguageKey = stringPreferencesKey("contentLanguage")
val ContentCountryKey = stringPreferencesKey("contentCountry")
val HideExplicitKey = booleanPreferencesKey("hideExplicit")
val ProxyEnabledKey = booleanPreferencesKey("proxyEnabled")
val ProxyUrlKey = stringPreferencesKey("proxyUrl")
val ProxyTypeKey = stringPreferencesKey("proxyType")
val SimilarContent = booleanPreferencesKey("similarContent")

/** The player's seek back / forward buttons, either side of play-pause, on every player style. */
val SeekIncrementKey = stringPreferencesKey("seekIncrement")

enum class SeekIncrement(
    val backMs: Long,
    val forwardMs: Long,
) {
    OFF(0L, 0L),
    TEN(10_000L, 10_000L),
    THIRTY(30_000L, 30_000L),
    BACK_TEN_FORWARD_THIRTY(10_000L, 30_000L),
}

/**
 * When on, the next / previous buttons on Bluetooth (and wired) headphones, speakers and car
 * stereos fast forward / rewind within the episode instead of skipping it.
 */
val BluetoothSeekButtonsKey = booleanPreferencesKey("bluetoothSeekButtons")
val BluetoothRewindSecondsKey = intPreferencesKey("bluetoothRewindSeconds")
val BluetoothFastForwardSecondsKey = intPreferencesKey("bluetoothFastForwardSeconds")
const val BLUETOOTH_SEEK_MIN_SECONDS = 5
const val BLUETOOTH_SEEK_MAX_SECONDS = 45
const val BLUETOOTH_SEEK_DEFAULT_SECONDS = 15

/** Whether content opened from a club link starts playing right away, rather than waiting on its
 * page (or paused, for a video). On by default. */
val PlayLinksKey = booleanPreferencesKey("playLinks")

val AudioQualityKey = stringPreferencesKey("audioQuality")

enum class AudioQuality {
    AUTO,
    HIGH,
    LOW,
}

val PersistentQueueKey = booleanPreferencesKey("persistentQueue")
val SkipSilenceKey = booleanPreferencesKey("skipSilence")

/** Skip the ads in free radio episodes (see [com.skintclub.odyssey.playback.AdSkipper]). */
val SkipAdsKey = booleanPreferencesKey("skipAds")

/** Play episodes as they aired on the radio (see RadioMode.kt). */
val RadioModeKey = booleanPreferencesKey("radioMode")
val AudioNormalizationKey = booleanPreferencesKey("audioNormalization")
val AutoSkipNextOnErrorKey = booleanPreferencesKey("autoSkipNextOnError")
val StopMusicOnTaskClearKey = booleanPreferencesKey("stopMusicOnTaskClear")

/** Show what's playing as the Discord status (see [com.skintclub.odyssey.discord.DiscordRpc]). */
val DiscordPresenceKey = booleanPreferencesKey("discordPresence")

val MaxImageCacheSizeKey = intPreferencesKey("maxImageCacheSize")
val MaxSongCacheSizeKey = intPreferencesKey("maxSongCacheSize")

val PauseListenHistoryKey = booleanPreferencesKey("pauseListenHistory")
val PauseSearchHistoryKey = booleanPreferencesKey("pauseSearchHistory")
val DisableScreenshotKey = booleanPreferencesKey("disableScreenshot")

val ChipSortTypeKey = stringPreferencesKey("chipSortType")
val SongSortTypeKey = stringPreferencesKey("songSortType")
val SongSortDescendingKey = booleanPreferencesKey("songSortDescending")
val PlaylistSongSortTypeKey = stringPreferencesKey("playlistSongSortType")
val PlaylistSongSortDescendingKey = booleanPreferencesKey("playlistSongSortDescending")
val AutoPlaylistSongSortTypeKey = stringPreferencesKey("autoPlaylistSongSortType")
val AutoPlaylistSongSortDescendingKey = booleanPreferencesKey("autoPlaylistSongSortDescending")
val ArtistSortTypeKey = stringPreferencesKey("artistSortType")
val ArtistSortDescendingKey = booleanPreferencesKey("artistSortDescending")
val AlbumSortTypeKey = stringPreferencesKey("albumSortType")
val AlbumSortDescendingKey = booleanPreferencesKey("albumSortDescending")
val PlaylistSortTypeKey = stringPreferencesKey("playlistSortType")
val PlaylistSortDescendingKey = booleanPreferencesKey("playlistSortDescending")
val ArtistSongSortTypeKey = stringPreferencesKey("artistSongSortType")
val ArtistSongSortDescendingKey = booleanPreferencesKey("artistSongSortDescending")
val MixSortTypeKey = stringPreferencesKey("mixSortType")
val MixSortDescendingKey = booleanPreferencesKey("albumSortDescending")

val SongFilterKey = stringPreferencesKey("songFilter")
val ArtistFilterKey = stringPreferencesKey("artistFilter")
val AlbumFilterKey = stringPreferencesKey("albumFilter")

val ArtistViewTypeKey = stringPreferencesKey("artistViewType")
val AlbumViewTypeKey = stringPreferencesKey("albumViewType")
val PlaylistViewTypeKey = stringPreferencesKey("playlistViewType")

val PlaylistEditLockKey = booleanPreferencesKey("playlistEditLock")
val QuickPicksKey = stringPreferencesKey("discover")
val QueueEditLockKey = booleanPreferencesKey("queueEditLock")

enum class LibraryViewType {
    LIST,
    GRID,
    ;

    fun toggle() =
        when (this) {
            LIST -> GRID
            GRID -> LIST
        }
}

enum class SongFilter {
    LIBRARY,
    LIKED,
    DOWNLOADED,
}

enum class ArtistFilter {
    LIBRARY,
    LIKED,
}

enum class AlbumFilter {
    LIBRARY,
    LIKED,
}

enum class SongSortType {
    CREATE_DATE,
    NAME,
    ARTIST,
    PLAY_TIME,
}

enum class PlaylistSongSortType {
    CUSTOM,
    CREATE_DATE,
    NAME,
    ARTIST,
    PLAY_TIME,
}

enum class AutoPlaylistSongSortType {
    CREATE_DATE,
    NAME,
    ARTIST,
    PLAY_TIME,
}

enum class ArtistSortType {
    CREATE_DATE,
    NAME,
    SONG_COUNT,
    PLAY_TIME,
}

enum class ArtistSongSortType {
    CREATE_DATE,
    NAME,
    PLAY_TIME,
}

enum class AlbumSortType {
    CREATE_DATE,
    NAME,
    ARTIST,
    YEAR,
    SONG_COUNT,
    LENGTH,
    PLAY_TIME,
}

enum class PlaylistSortType {
    CREATE_DATE,
    NAME,
    SONG_COUNT,
    LAST_UPDATED,
}

enum class MixSortType {
    CREATE_DATE,
    NAME,
    LAST_UPDATED,
}

enum class GridItemSize {
    SMALL,
    BIG,
}

enum class MyTopFilter {
    ALL_TIME,
    DAY,
    WEEK,
    MONTH,
    YEAR,
    ;

    fun toTimeMillis(): Long =
        when (this) {
            DAY ->
                LocalDateTime
                    .now()
                    .minusDays(1)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()
            WEEK ->
                LocalDateTime
                    .now()
                    .minusWeeks(1)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()
            MONTH ->
                LocalDateTime
                    .now()
                    .minusMonths(1)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()
            YEAR ->
                LocalDateTime
                    .now()
                    .minusMonths(12)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli()
            ALL_TIME -> 0
        }
}

enum class QuickPicks {
    QUICK_PICKS,
    LAST_LISTEN,
}

// Metrolist's expanded player backgrounds. A saved value from before (DEFAULT, BLUR, ...) reads
// back as the default, SOLID.
enum class PlayerBackgroundStyle {
    BLURRED_ARTWORK,
    SOLID,
    GRADIENT,
    ANIMATED_GRADIENT,
    LIQUID,
}

/** The mini player's own background choices (under [MiniPlayerBackgroundStyleKey]). */
enum class MiniPlayerBackgroundStyle {
    DEFAULT,
    GRADIENT,
    BLUR,
}

val TopSize = stringPreferencesKey("topSize")

val PlayerBackgroundStyleKey = stringPreferencesKey("playerBackgroundStyle")
val PlayerStyleKey = stringPreferencesKey("playerStyle")

// Metrolist's player types. A saved style that's since been removed (DEFAULT, APPLE) reads back
// as the default, MODERN - see String.toEnum.
enum class PlayerStyle {
    MODERN,
    VINTAGE,
    CLASSIC,
}

/** Off (default): the expanded player shows the album's cover. On: each episode's own cover,
 * where the club has one (the album cover otherwise). */
val PlayerEpisodeCoverKey = booleanPreferencesKey("playerEpisodeCover")

/** How the cover sits in the expanded player (Metrolist's "Thumbnail" setting). */
val PlayerThumbnailStyleKey = stringPreferencesKey("playerThumbnailStyle")

enum class PlayerThumbnailStyle {
    COMPACT,
    FULLSCREEN,
}

/** Hide the status and navigation bars while the player is expanded. */
val ImmersivePlayerKey = booleanPreferencesKey("immersivePlayer")

/** A rounded-rectangle (rather than pill/round) play button on the Modern player. */
val RoundedRectPlayButtonKey = booleanPreferencesKey("useRoundedRectPlayButton")

val MiniPlayerStyleKey = stringPreferencesKey("miniPlayerStyle")
val MiniPlayerBackgroundStyleKey = stringPreferencesKey("miniPlayerBackgroundStyle")
val PureBlackMiniPlayerKey = booleanPreferencesKey("pureBlackMiniPlayer")

enum class MiniPlayerStyle {
    EXPRESSIVE,
    DEFAULT,
    MODERN,
}

val CompactNavigationBarKey = booleanPreferencesKey("compactNavigationBar")
val FloatingNavBarKey = booleanPreferencesKey("floatingNavBar")
val FloatingTopBarKey = booleanPreferencesKey("floatingTopBar")
val ShowLyricsKey = booleanPreferencesKey("showLyrics")
val LyricsTextPositionKey = stringPreferencesKey("lyricsTextPosition")
val PlayerTextAlignmentKey = stringPreferencesKey("playerTextAlignment")
val LyricsClickKey = booleanPreferencesKey("lyricsClick")
val TranslateLyricsKey = booleanPreferencesKey("translateLyrics")

val PlayerVolumeKey = floatPreferencesKey("playerVolume")
val RepeatModeKey = intPreferencesKey("repeatMode")

val SearchSourceKey = stringPreferencesKey("searchSource")
val SwipeThumbnailKey = booleanPreferencesKey("swipeThumbnail")

enum class SearchSource {
    LOCAL,
    ONLINE,
    ;

    fun toggle() =
        when (this) {
            LOCAL -> ONLINE
            ONLINE -> LOCAL
        }
}

val ClubAccessTokenKey = stringPreferencesKey("odysseyAccessToken")

/** Episodes liked while logged out, kept on the device since there's no club account to save
 * them to. Shown as liked only while logged out. */
val LoggedOutLikesKey = stringSetPreferencesKey("loggedOutLikes")
val ClubRefreshTokenKey = stringPreferencesKey("odysseyRefreshToken")
val ClubViewerIdKey = stringPreferencesKey("odysseyViewerId")
val ClubPinKey = stringPreferencesKey("odysseyPin")

/** The profile last picked (and its PIN, if it has one), kept when the club drops the login so
 * logging back in goes straight to it (see ClubClient.rememberedProfileIn). Only logging out
 * forgets them. */
val ClubLastViewerIdKey = stringPreferencesKey("odysseyLastViewerId")
val ClubLastPinKey = stringPreferencesKey("odysseyLastPin")

/** The selected profile's name and picture, shown in Settings > Account. */
val ClubProfileNameKey = stringPreferencesKey("odysseyProfileName")
val ClubProfilePictureKey = stringPreferencesKey("odysseyProfilePicture")

/** Whether listen history from before it was kept per profile has been given to a profile
 * (see eventsForCurrentProfile). */
val ListenHistoryAssignedKey = booleanPreferencesKey("listenHistoryAssignedToProfile")
val OdysseySortReversedKey = booleanPreferencesKey("odysseySortReversed")
val EpisodesSortReversedKey = booleanPreferencesKey("episodesSortReversed")
val SeriesSortReversedKey = booleanPreferencesKey("seriesSortReversed")
val CollectionsSortReversedKey = booleanPreferencesKey("collectionsSortReversed")
val AudiobooksSortReversedKey = booleanPreferencesKey("audiobooksSortReversed")
val PodcastsSortReversedKey = booleanPreferencesKey("podcastsSortReversed")
val PartyNameKey = stringPreferencesKey("partyName")
val PartyServerKey = stringPreferencesKey("partyServer")

/** Whether what was heard in a party goes in the listen history, and has its progress kept. */
val PartyHistoryKey = booleanPreferencesKey("partyHistory")
val AudiotriviaClipSecondsKey = intPreferencesKey("audiotriviaClipSeconds")
val AudiotriviaRequirePartKey = booleanPreferencesKey("audiotriviaRequirePart")
val AudiotriviaAutocompleteKey = booleanPreferencesKey("audiotriviaAutocomplete")
val ClubContentGroupingsCacheKey = stringPreferencesKey("clubContentGroupingsCache")

/** The profile [ClubContentGroupingsCacheKey] was fetched for. Its listening progress is that
 * profile's, so it's only shown while that profile is selected. */
val ClubContentGroupingsViewerKey = stringPreferencesKey("clubContentGroupingsViewer")

/** JSON-encoded [com.skintclub.odyssey.club.SecretEpisodesState]: the locally-added "Secret
 * Episodes", their local like state, and their local playlist memberships. */
val SecretEpisodesKey = stringPreferencesKey("secretEpisodes")

/** Playlists made in the app, kept only on this device (see LocalPlaylistStore), as JSON. */
val LocalPlaylistsKey = stringPreferencesKey("localPlaylists")
val ExcludeBonusEpisodesKey = booleanPreferencesKey("excludeBonusEpisodes")
val ExcludeSubsequentPartsKey = booleanPreferencesKey("excludeSubsequentParts")
val RandomizerListModeKey = stringPreferencesKey("randomizerListMode")
val RandomizerPlaylistIdKey = stringPreferencesKey("randomizerPlaylistId")
val RandomizerPlayOnPressKey = booleanPreferencesKey("randomizerPlayOnPress")
val RandomizerNonRepeatingKey = booleanPreferencesKey("randomizerNonRepeating")

/** The next and previous buttons go through the randomizer's list (see RandomizerButtons.kt). */
val RandomizerButtonsKey = booleanPreferencesKey("randomizerButtons")

val ClubAudioLoadModeKey = stringPreferencesKey("clubAudioLoadMode")

enum class ClubAudioLoadMode {
    SIGNED_COOKIE,
    CONTENT_REQUEST,
}

val ShowEpisodeNumberKey = booleanPreferencesKey("showEpisodeNumber")

/** Settings > Content > "Transcriptions": whether the player offers an imported episode
 * transcript in place of the cover art. Off by default. */
val TranscriptsEnabledKey = booleanPreferencesKey("transcriptsEnabled")

/** Whether the player is showing the transcript instead of the cover art (toggled from the
 * player's menu), kept from episode to episode. */
val ShowTranscriptKey = booleanPreferencesKey("showTranscript")

/** "Show club playlists in library": whether your club playlists show in the library and
 * "Add to playlist". On by default; off hides them there without touching them on the club.
 * (Stored under its old name, from when the setting was called "Sync playlists".) */
val ShowClubPlaylistsKey = booleanPreferencesKey("syncPlaylists")

/** "Sync playlists": whether playlists made in the app are kept in step with a copy on the
 * club, for the selected profile (see OdysseyViewModel.syncPlaylistToClub). Off by default. */
val SyncPlaylistsToClubKey = booleanPreferencesKey("syncPlaylistsToClub")

/** "Attempt auto login": when the club stops accepting the login, try the login page in the
 * background first (see tryLoginSilently), and only ask if it wants an email and password.
 * Off by default. */
val AutoLoginKey = booleanPreferencesKey("clubAutoLogin")

/** "Alternate home page" (Appearance): Home shows posters of what's new and rows of content
 * above smaller category tiles, instead of just the big tiles. Off by default. */
val AlternateHomeKey = booleanPreferencesKey("alternateHome")

/** The alternate Home page's sections in order, as comma-separated HomeSection ids (the default
 * order when empty), and the ids of the ones left out. */
val HomeSectionOrderKey = stringPreferencesKey("homeSectionOrder")
val HomeHiddenSectionsKey = stringSetPreferencesKey("homeHiddenSections")

/** Leaves the banners that link to a badge out of the alternate Home page's. On by default. */
val HideBadgeBannersKey = booleanPreferencesKey("hideBadgeBanners")

/** Whether the welcome screen has been seen (and left, by logging in or skipping). It's only
 * shown once: logged out after that, the app is used without an account (see FreeRadio). */
val WelcomeSeenKey = booleanPreferencesKey("welcomeSeen")

/** Whether the welcome screen's second page, about opening club links in the app, is still to be
 * shown. Only set on leaving the first page, so it's never shown to anyone already past that. */
val LinksIntroPendingKey = booleanPreferencesKey("linksIntroPending")

/** Whether the free Home's "Have a Club membership?" card was closed, for good. Logging in is
 * still in Settings > Account. */
val ClubMembershipCardDismissedKey = booleanPreferencesKey("clubMembershipCardDismissed")

/** The free radio episodes as last fetched (JSON, see FreeRadio), so they show offline. */
val FreeRadioEpisodesKey = stringPreferencesKey("freeRadioEpisodes")

/** Free radio episodes downloaded without an account, as JSON: content id -> when the download
 * was started (epoch ms). Each is deleted a week after (see FreeRadio). */
val FreeRadioDownloadsKey = stringPreferencesKey("freeRadioDownloads")

/** Whether the playing episode's listening progress is saved to the club (see
 * EpisodeProgressSync). On by default. */
val SyncEpisodeProgressKey = booleanPreferencesKey("syncEpisodeProgress")

/** Whether History also lists what the profile listened to on the club (from each episode's
 * club progress). On by default. */
val ShowClubHistoryKey = booleanPreferencesKey("showClubHistory")

/** Whether tapping an unfinished episode in History starts it from the club's saved position
 * rather than the beginning. On by default. */
val ResumeFromHistoryKey = booleanPreferencesKey("resumeFromHistory")

/** The episode ids of the running bulk download (Settings > Storage > Bulk Download), comma
 * separated, so its progress survives the app being closed. Removed once it's done. */
val BulkDownloadIdsKey = stringPreferencesKey("bulkDownloadIds")

/** ISO date (YYYY-MM-DD) from the club's own "membership_expires" field, cached from the
 * last /viewer fetch so it can be checked on app open without a network round trip. */
val ClubMembershipExpiresKey = stringPreferencesKey("clubMembershipExpires")

enum class RandomizerListMode {
    OFF,
    BLACKLIST,
    WHITELIST,
}
val InnerTubeCookieKey = stringPreferencesKey("innerTubeCookie")
val VisitorDataKey = stringPreferencesKey("visitorData")
val AccountNameKey = stringPreferencesKey("accountName")
val AccountEmailKey = stringPreferencesKey("accountEmail")
val AccountChannelHandleKey = stringPreferencesKey("accountChannelHandle")

val LanguageCodeToName =
    mapOf(
        "af" to "Afrikaans",
        "az" to "Azərbaycan",
        "id" to "Bahasa Indonesia",
        "ms" to "Bahasa Malaysia",
        "ca" to "Català",
        "cs" to "Čeština",
        "da" to "Dansk",
        "de" to "Deutsch",
        "et" to "Eesti",
        "en-GB" to "English (UK)",
        "en" to "English (US)",
        "es" to "Español (España)",
        "es-419" to "Español (Latinoamérica)",
        "eu" to "Euskara",
        "fil" to "Filipino",
        "fr" to "Français",
        "fr-CA" to "Français (Canada)",
        "gl" to "Galego",
        "hr" to "Hrvatski",
        "zu" to "IsiZulu",
        "is" to "Íslenska",
        "it" to "Italiano",
        "sw" to "Kiswahili",
        "lt" to "Lietuvių",
        "hu" to "Magyar",
        "nl" to "Nederlands",
        "no" to "Norsk",
        "or" to "Odia",
        "uz" to "O‘zbe",
        "pl" to "Polski",
        "pt-PT" to "Português",
        "pt" to "Português (Brasil)",
        "ro" to "Română",
        "sq" to "Shqip",
        "sk" to "Slovenčina",
        "sl" to "Slovenščina",
        "fi" to "Suomi",
        "sv" to "Svenska",
        "bo" to "Tibetan བོད་སྐད།",
        "vi" to "Tiếng Việt",
        "tr" to "Türkçe",
        "bg" to "Български",
        "ky" to "Кыргызча",
        "kk" to "Қазақ Тілі",
        "mk" to "Македонски",
        "mn" to "Монгол",
        "ru" to "Русский",
        "sr" to "Српски",
        "uk" to "Українська",
        "el" to "Ελληνικά",
        "hy" to "Հայերեն",
        "iw" to "עברית",
        "ur" to "اردو",
        "ar" to "العربية",
        "fa" to "فارسی",
        "ne" to "नेपाली",
        "mr" to "मराठी",
        "hi" to "हिन्दी",
        "bn" to "বাংলা",
        "pa" to "ਪੰਜਾਬੀ",
        "gu" to "ગુજરાતી",
        "ta" to "தமிழ்",
        "te" to "తెలుగు",
        "kn" to "ಕನ್ನಡ",
        "ml" to "മലയാളം",
        "si" to "සිංහල",
        "th" to "ภาษาไทย",
        "lo" to "ລາວ",
        "my" to "ဗမာ",
        "ka" to "ქართული",
        "am" to "አማርኛ",
        "km" to "ខ្មែរ",
        "zh-CN" to "中文 (简体)",
        "zh-TW" to "中文 (繁體)",
        "zh-HK" to "中文 (香港)",
        "ja" to "日本語",
        "ko" to "한국어",
    )

val CountryCodeToName =
    mapOf(
        "DZ" to "Algeria",
        "AR" to "Argentina",
        "AU" to "Australia",
        "AT" to "Austria",
        "AZ" to "Azerbaijan",
        "BH" to "Bahrain",
        "BD" to "Bangladesh",
        "BY" to "Belarus",
        "BE" to "Belgium",
        "BO" to "Bolivia",
        "BA" to "Bosnia and Herzegovina",
        "BR" to "Brazil",
        "BG" to "Bulgaria",
        "KH" to "Cambodia",
        "CA" to "Canada",
        "CL" to "Chile",
        "HK" to "Hong Kong",
        "CO" to "Colombia",
        "CR" to "Costa Rica",
        "HR" to "Croatia",
        "CY" to "Cyprus",
        "CZ" to "Czech Republic",
        "DK" to "Denmark",
        "DO" to "Dominican Republic",
        "EC" to "Ecuador",
        "EG" to "Egypt",
        "SV" to "El Salvador",
        "EE" to "Estonia",
        "FI" to "Finland",
        "FR" to "France",
        "GE" to "Georgia",
        "DE" to "Germany",
        "GH" to "Ghana",
        "GR" to "Greece",
        "GT" to "Guatemala",
        "HN" to "Honduras",
        "HU" to "Hungary",
        "IS" to "Iceland",
        "IN" to "India",
        "ID" to "Indonesia",
        "IQ" to "Iraq",
        "IE" to "Ireland",
        "IL" to "Israel",
        "IT" to "Italy",
        "JM" to "Jamaica",
        "JP" to "Japan",
        "JO" to "Jordan",
        "KZ" to "Kazakhstan",
        "KE" to "Kenya",
        "KR" to "South Korea",
        "KW" to "Kuwait",
        "LA" to "Lao",
        "LV" to "Latvia",
        "LB" to "Lebanon",
        "LY" to "Libya",
        "LI" to "Liechtenstein",
        "LT" to "Lithuania",
        "LU" to "Luxembourg",
        "MK" to "Macedonia",
        "MY" to "Malaysia",
        "MT" to "Malta",
        "MX" to "Mexico",
        "ME" to "Montenegro",
        "MA" to "Morocco",
        "NP" to "Nepal",
        "NL" to "Netherlands",
        "NZ" to "New Zealand",
        "NI" to "Nicaragua",
        "NG" to "Nigeria",
        "NO" to "Norway",
        "OM" to "Oman",
        "PK" to "Pakistan",
        "PA" to "Panama",
        "PG" to "Papua New Guinea",
        "PY" to "Paraguay",
        "PE" to "Peru",
        "PH" to "Philippines",
        "PL" to "Poland",
        "PT" to "Portugal",
        "PR" to "Puerto Rico",
        "QA" to "Qatar",
        "RO" to "Romania",
        "RU" to "Russian Federation",
        "SA" to "Saudi Arabia",
        "SN" to "Senegal",
        "RS" to "Serbia",
        "SG" to "Singapore",
        "SK" to "Slovakia",
        "SI" to "Slovenia",
        "ZA" to "South Africa",
        "ES" to "Spain",
        "LK" to "Sri Lanka",
        "SE" to "Sweden",
        "CH" to "Switzerland",
        "TW" to "Taiwan",
        "TZ" to "Tanzania",
        "TH" to "Thailand",
        "TN" to "Tunisia",
        "TR" to "Turkey",
        "UG" to "Uganda",
        "UA" to "Ukraine",
        "AE" to "United Arab Emirates",
        "GB" to "United Kingdom",
        "US" to "United States",
        "UY" to "Uruguay",
        "VE" to "Venezuela (Bolivarian Republic)",
        "VN" to "Vietnam",
        "YE" to "Yemen",
        "ZW" to "Zimbabwe",
    )

/** Metrolist's sleep timer defaults: the length it opens on, and its two options. */
val SleepTimerDefaultMinutesKey = intPreferencesKey("sleepTimerDefaultMinutes")
/** Comment board: the ids of comments posted from this app, to show them on your own side. The
 * club doesn't say which comments are yours, and names aren't unique. */
val OwnCommentIdsKey = stringSetPreferencesKey("ownCommentIds")

val SleepTimerDefaultFinishCurrentKey = booleanPreferencesKey("sleepTimerDefaultFinishCurrent")
val SleepTimerDefaultFadeOutKey = booleanPreferencesKey("sleepTimerDefaultFadeOut")

/** Names of the albums added to the library from their album page. */
val LibraryAlbumsKey = stringSetPreferencesKey("libraryAlbums")

/** IDs of the series and collections added to the library from their page. (By ID, unlike
 * albums: their pages are opened by ID, and a series can share a name with an album.) */
val LibraryGroupingsKey = stringSetPreferencesKey("libraryGroupings")

/** Settings > Notifications: notify about new content on the club (see NewContentNotifier). */
val NewContentNotificationsKey = booleanPreferencesKey("newContentNotifications")
val NotifyNewEpisodesKey = booleanPreferencesKey("notifyNewEpisodes")
val NotifyNewComicsKey = booleanPreferencesKey("notifyNewComics")
val NotifyNewPodcastsKey = booleanPreferencesKey("notifyNewPodcasts")

/** How often to check for new content, in hours. */
val NewContentCheckHoursKey = intPreferencesKey("newContentCheckHours")

/** The newest content ids seen by the last check, so the next one only notifies about the
 * rest. Missing until the first check, which notifies about nothing. */
val NewContentSeenIdsKey = stringSetPreferencesKey("newContentSeenIds")

/** When the last check ran, and whether it worked. */
val NewContentLastCheckKey = longPreferencesKey("newContentLastCheck")

/** Settings > Notifications: notify when the club approves or turns down a posted comment
 * (see CommentReviewNotifier). */
val CommentReviewNotifyKey = booleanPreferencesKey("commentReviewNotify")
