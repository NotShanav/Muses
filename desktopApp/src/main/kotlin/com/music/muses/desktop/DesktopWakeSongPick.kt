package com.music.muses.desktop

import com.music.muses.data.model.SearchFilter
import com.music.muses.data.model.SearchResult
import com.music.muses.data.model.Song
import com.music.muses.data.model.UserPlaylist

/*
 * WAKE X1: pick the exact song for a wake phrase. A preset that carries a song id plays that song directly, so the
 * "Did you mean...?" list never appears. The rules here are pure (tested); the sources below read the app's own
 * search and playlists. Nothing the owner says is stored: only the chosen song's id, title and artist.
 */

internal object WakeSongPick {

    const val MAX_RESULTS: Int = 12
    const val MIN_QUERY_LETTERS: Int = 2

    /** The readable command kept in [WakePreset.command] for a pinned preset (display only, never parsed). */
    fun commandFor(title: String, artist: String): String {
        val t: String = title.trim()
        val a: String = artist.trim()
        return if (a.isEmpty()) "play $t" else "play $t by $a"
    }

    fun isPinned(p: WakePreset): Boolean = !p.songId.isNullOrBlank()

    /** "Title - Artist" for a row. */
    fun rowLabel(song: Song): String =
        if (song.artist.isBlank()) song.title else song.title + " - " + song.artist

    /** What the preset list shows under the trigger. */
    fun summary(p: WakePreset): String {
        val prefix: String = if (p.silent) "Silent: " else ""
        if (!isPinned(p)) return prefix + p.command
        val who: String = if (p.songArtist.isBlank()) p.songTitle else p.songTitle + " - " + p.songArtist
        return prefix + "plays " + who
    }

    /** The preset's song as the controller plays it, or null when the preset is a typed command. */
    fun voiceSongOf(p: WakePreset): VoiceSong? {
        val id: String = p.songId?.takeIf { it.isNotBlank() } ?: return null
        val song = Song(
            videoId = id,
            title = p.songTitle,
            artist = p.songArtist,
            thumbnailUrl = p.songThumb,
        )
        return VoiceSong(videoId = id, title = p.songTitle, artist = p.songArtist, payload = song)
    }

    /** The song a pinned preset was saved with, for showing it in the editor. */
    fun songOf(p: WakePreset): Song? {
        val id: String = p.songId?.takeIf { it.isNotBlank() } ?: return null
        return Song(videoId = id, title = p.songTitle, artist = p.songArtist, thumbnailUrl = p.songThumb)
    }

    /** [base] with [song] pinned (or with the pin removed when [song] is null; [typedCommand] is then used). */
    fun withSong(base: WakePreset, song: Song?, typedCommand: String): WakePreset =
        if (song == null) {
            base.copy(command = typedCommand.trim(), songId = null, songTitle = "", songArtist = "", songThumb = null)
        } else {
            base.copy(
                command = commandFor(song.title, song.artist),
                songId = song.videoId,
                songTitle = song.title,
                songArtist = song.artist,
                songThumb = song.thumbnailUrl,
            )
        }

    /** Songs out of mixed search results, no repeats, capped. Artists, albums and playlists are skipped. */
    fun songsOf(results: List<SearchResult>): List<Song> {
        val out = ArrayList<Song>()
        val seen = HashSet<String>()
        for (r in results) {
            val song: Song? = when (r) {
                is SearchResult.TopTrack -> r.song
                is SearchResult.Track -> r.song
                else -> null
            }
            if (song == null || song.videoId.isBlank()) continue
            if (!seen.add(song.videoId)) continue
            out.add(song)
            if (out.size >= MAX_RESULTS) break
        }
        return out
    }

    /** A search runs only once there are enough letters, so typing does not fire a request per key. */
    fun searchable(query: String): Boolean = query.trim().length >= MIN_QUERY_LETTERS

    /** A song list with no repeats, capped for the picker. */
    fun distinctSongs(songs: List<Song>, max: Int = 200): List<Song> {
        val seen = HashSet<String>()
        val out = ArrayList<Song>()
        for (s in songs) {
            if (s.videoId.isBlank() || !seen.add(s.videoId)) continue
            out.add(s)
            if (out.size >= max) break
        }
        return out
    }
}

/** One playlist the picker can open: a local one (songs known) or an account one (songs fetched when opened). */
internal data class WakePickPlaylist(
    val key: String,
    val title: String,
    /** Songs already in memory (local playlists); null for an account playlist that has to be fetched. */
    val songs: List<Song>?,
    /** Browse id of an account playlist ("VL..."), null for a local one. */
    val browseId: String?,
)

internal object DesktopWakePickSources {

    /** Set by the app (`// WAKE X1 hook` in DesktopApp.kt) so the settings page can list the account's playlists. */
    @Volatile
    var accountPlaylists: () -> List<UserPlaylist> = { emptyList() }

    /** Local playlists first, then the account's. Never throws. */
    fun playlists(): List<WakePickPlaylist> {
        val out = ArrayList<WakePickPlaylist>()
        val local: List<DesktopPlaylist> = runCatching { DesktopPersistence().playlists() }.getOrDefault(emptyList())
        for (p in local) out.add(WakePickPlaylist("local:" + p.id, p.title, p.songs, null))
        val account: List<UserPlaylist> = runCatching { accountPlaylists() }.getOrDefault(emptyList())
        for (p in account) out.add(WakePickPlaylist("yt:" + p.playlistId, p.title, null, p.browseId))
        return out
    }

    /** The songs of one playlist. Account playlists are fetched (first page). Empty on any failure. */
    suspend fun songsOf(playlist: WakePickPlaylist): List<Song> {
        val known: List<Song>? = playlist.songs
        if (known != null) return WakeSongPick.distinctSongs(known)
        val id: String = playlist.browseId ?: return emptyList()
        val page: DesktopCollection = DesktopSearchClient.browse(id).getOrNull() ?: return emptyList()
        return WakeSongPick.distinctSongs(page.songs)
    }

    /** Songs matching [query] from the same search the app uses. Empty on any failure. */
    suspend fun search(query: String): List<Song> {
        if (!WakeSongPick.searchable(query)) return emptyList()
        val found: List<SearchResult> =
            DesktopMusicSources.search(query.trim(), SearchFilter.SONGS).getOrNull().orEmpty()
        return WakeSongPick.songsOf(found)
    }
}
