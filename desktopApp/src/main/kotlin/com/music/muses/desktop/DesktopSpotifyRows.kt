package com.music.muses.desktop

import com.music.muses.data.model.SPOTIFY_MISSING_PREFIX
import com.music.muses.data.model.SPOTIFY_PENDING_PREFIX
import com.music.muses.data.model.Song
import com.music.muses.data.model.isMatchMissing
import com.music.muses.data.model.isMatchPending
import com.music.muses.data.model.isUnresolvedSpotify
import com.music.muses.data.spotify.SpotifyTrack

/**
 * The rows of a Spotify playlist page, and what becomes of each: pending until the matcher has
 * found its YouTube Music version, then that version, or the missing state when there is none.
 * Pure, so the rules can be checked without a window.
 */
internal object DesktopSpotifyRows {

    /** What the import language option offers. Null, the default, means no filter. */
    val LANGUAGES: List<String?> = listOf(
        null, "English", "Hindi", "Tamil", "Telugu", "Kannada", "Malayalam", "Punjabi", "Marathi", "Bengali", "Bhojpuri", "Gujarati",
    )

    fun languageLabel(language: String?): String = language ?: "No filter"

    /** A track Spotify listed, not yet matched: carries the `sp:` prefix, so it cannot be played. */
    fun pending(track: SpotifyTrack): Song = row(SPOTIFY_PENDING_PREFIX, track)

    /** A track with no YouTube Music version: carries the missing prefix, and the row says so. */
    fun missing(track: SpotifyTrack): Song = row(SPOTIFY_MISSING_PREFIX, track)

    private fun row(prefix: String, track: SpotifyTrack): Song = Song(
        videoId = prefix + track.id,
        title = track.title,
        artist = track.artist,
        thumbnailUrl = track.imageUrl,
        albumName = track.album,
    )

    /**
     * The row once matched. The Spotify cover is kept when the match has none, so a resolved row does
     * not lose its picture; everything else is the YouTube Music song's own.
     */
    fun resolved(track: SpotifyTrack, match: Song): Song =
        if (match.thumbnailUrl == null && track.imageUrl != null) match.copy(thumbnailUrl = track.imageUrl) else match

    /** The rows that can be played, in page order. Pending and missing rows are left out of the queue. */
    fun playable(rows: List<Song>): List<Song> = rows.filterNot { it.isUnresolvedSpotify }

    /** Where in [playable] a tap on `rows[tapped]` starts, or null for a row that cannot be played. */
    fun queueIndex(rows: List<Song>, tapped: Int): Int? {
        val row = rows.getOrNull(tapped) ?: return null
        if (row.isUnresolvedSpotify) return null
        return rows.take(tapped).count { !it.isUnresolvedSpotify }
    }

    /** The line under a row's title. */
    fun status(row: Song): String = when {
        row.isMatchPending -> "Finding the YouTube Music version…"
        row.isMatchMissing -> "No YouTube Music version found"
        else -> row.artist
    }

    /** How many rows are still pending, and how many found nothing, for the page's summary line. */
    fun summary(rows: List<Song>): String {
        val pending = rows.count { it.isMatchPending }
        val missing = rows.count { it.isMatchMissing }
        return buildString {
            append("${rows.size - pending - missing} of ${rows.size} ready")
            if (pending > 0) append(", $pending matching")
            if (missing > 0) append(", $missing not found")
        }
    }

    /** A cache key for one match: the same track under another language is a different question. */
    fun cacheKey(trackId: String, language: String?): String = "$trackId|${language.orEmpty()}"
}

/**
 * Remembers matches for the session, so reopening a playlist does not search again. Only found
 * matches are kept: a search that failed must be able to try again on the next visit. Bounded.
 */
internal object DesktopSpotifyMatchCache {
    private const val LIMIT = 5_000

    private val map = object : LinkedHashMap<String, Song>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Song>?): Boolean = size > LIMIT
    }

    @Synchronized
    fun get(key: String): Song? = map[key]

    @Synchronized
    fun put(key: String, song: Song) {
        map[key] = song
    }

    @Synchronized
    fun clear() = map.clear()
}
