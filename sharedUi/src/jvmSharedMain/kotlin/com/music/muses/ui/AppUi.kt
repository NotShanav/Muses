package com.music.muses.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.music.muses.data.settings.LibrarySort
import com.music.muses.data.settings.LibraryViewType
import kotlinx.coroutines.flow.StateFlow

/**
 * What the shared pages — Home, Explore, Library, Search and the rows they are
 * built from — need from the app around them: a handful of the user's settings
 * and which tracks are on disk. The phone answers from `AppSettings` and
 * `Downloads`, the desktop from its own stores; the pages read the same values
 * either way. Installed once at start, beside [com.music.muses.ui.player.PlayerPlatform].
 */
interface AppUiHost {
    /** A swipe on a track row plays it next rather than adding it to the end of the queue. */
    val swipeToPlayNext: StateFlow<Boolean>

    /** Home's Recents shelf as a paged list of rows or as a row of cards. */
    val homeRecentsViewType: StateFlow<LibraryViewType>

    fun setHomeRecentsViewType(value: LibraryViewType)

    /** Playlist browse ids pinned to the front of the Library's Playlists shelf, in pin order. */
    val pinnedPlaylists: StateFlow<List<String>>

    /** How a Library "Show all" grid is ordered. */
    val librarySort: StateFlow<LibrarySort>

    /**
     * True where the Library's Playlists shelf lists its playlists in a grid on the page itself
     * (up to [LIBRARY_INLINE_PLAYLISTS], most recently opened first) rather than a short row with a
     * "Show all" behind it. Off by default, so a host that does not ask keeps the short row.
     */
    val inlinePlaylists: Boolean get() = false

    /** Playlist browse id to the time (epoch ms) it was last opened, for the most-recent-first order. */
    val playlistLastOpened: StateFlow<Map<String, Long>> get() = NO_PLAYLIST_HISTORY

    /** Records that the playlist [browseId] was just opened. */
    fun notePlaylistOpened(browseId: String) {}

    /** Video ids of the tracks already downloaded, for the mark on their rows. */
    @Composable
    fun downloadedIds(): Set<String>
}

/** How many cards (the new-playlist tile counts) the Library's inline Playlists grid shows before "Show all". */
const val LIBRARY_INLINE_PLAYLISTS = 20

private val NO_PLAYLIST_HISTORY: StateFlow<Map<String, Long>> =
    kotlinx.coroutines.flow.MutableStateFlow(emptyMap())

object AppUi {
    @Volatile
    private var installed: AppUiHost? = null

    fun install(host: AppUiHost) {
        installed = host
    }

    val host: AppUiHost
        get() = checkNotNull(installed) { "AppUi.install was not called" }
}

/**
 * Whether the feeds answer a pull at the top with a refresh.
 *
 * On a phone that is a drag with a finger. A window has no such gesture — only
 * the mouse wheel, which scrolling up past the top of a page would turn into a
 * refresh nobody asked for — so the desktop switches it off.
 */
val LocalPullToRefreshEnabled = staticCompositionLocalOf { true }
