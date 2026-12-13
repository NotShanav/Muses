package com.music.muses.desktop

import com.music.muses.data.model.SPOTIFY_MISSING_PREFIX
import com.music.muses.data.model.SPOTIFY_PENDING_PREFIX
import com.music.muses.data.model.Song
import com.music.muses.data.model.isMatchMissing
import com.music.muses.data.model.isMatchPending
import com.music.muses.data.spotify.SpotifyTrack
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSpotifyRowsTest {
    private fun track(id: String, image: String? = "cover") = SpotifyTrack(id, "Title $id", "Artist", "Album", 200_000, image)
    private fun song(id: String, thumb: String? = "yt") = Song(videoId = id, title = "T", artist = "A", thumbnailUrl = thumb)

    @AfterTest
    fun tearDown() = DesktopSpotifyMatchCache.clear()

    @Test
    fun aTrackStartsPendingWithTheSpotifyPrefixAndItsCover() {
        val row = DesktopSpotifyRows.pending(track("a"))
        assertEquals(SPOTIFY_PENDING_PREFIX + "a", row.videoId)
        assertTrue(row.isMatchPending)
        assertEquals("cover", row.thumbnailUrl)
        assertEquals("Album", row.albumName)
    }

    @Test
    fun aTrackWithNoVersionIsMissingAndSaysSo() {
        val row = DesktopSpotifyRows.missing(track("a"))
        assertEquals(SPOTIFY_MISSING_PREFIX + "a", row.videoId)
        assertTrue(row.isMatchMissing)
        assertTrue(DesktopSpotifyRows.status(row).contains("No YouTube Music version"))
    }

    @Test
    fun aMatchKeepsTheSpotifyCoverOnlyWhenItHasNoneOfItsOwn() {
        assertEquals("cover", DesktopSpotifyRows.resolved(track("a"), song("v", thumb = null)).thumbnailUrl)
        assertEquals("yt", DesktopSpotifyRows.resolved(track("a"), song("v", thumb = "yt")).thumbnailUrl)
    }

    @Test
    fun onlyResolvedRowsAreQueuedAndATapStartsAtItsOwnPlace() {
        val rows = listOf(
            DesktopSpotifyRows.pending(track("a")),
            song("v1"),
            DesktopSpotifyRows.missing(track("b")),
            song("v2"),
        )
        assertEquals(listOf("v1", "v2"), DesktopSpotifyRows.playable(rows).map { it.videoId })
        assertNull(DesktopSpotifyRows.queueIndex(rows, 0))
        assertNull(DesktopSpotifyRows.queueIndex(rows, 2))
        assertEquals(0, DesktopSpotifyRows.queueIndex(rows, 1))
        assertEquals(1, DesktopSpotifyRows.queueIndex(rows, 3))
        assertNull(DesktopSpotifyRows.queueIndex(rows, 9))
        assertNull(DesktopSpotifyRows.queueIndex(rows, -1))
    }

    @Test
    fun theSummaryCountsReadyPendingAndMissing() {
        val rows = listOf(DesktopSpotifyRows.pending(track("a")), song("v1"), DesktopSpotifyRows.missing(track("b")))
        assertEquals("1 of 3 ready, 1 matching, 1 not found", DesktopSpotifyRows.summary(rows))
        assertEquals("1 of 1 ready", DesktopSpotifyRows.summary(listOf(song("v"))))
    }

    @Test
    fun noLanguageFilterIsTheDefaultAndFirst() {
        assertNull(DesktopSpotifyRows.LANGUAGES.first())
        assertEquals("No filter", DesktopSpotifyRows.languageLabel(null))
        assertEquals("Tamil", DesktopSpotifyRows.languageLabel("Tamil"))
        assertFalse(DesktopSpotifyRows.cacheKey("a", null) == DesktopSpotifyRows.cacheKey("a", "Tamil"))
    }

    @Test
    fun theMatchCacheKeepsFoundSongsOnly() {
        assertNull(DesktopSpotifyMatchCache.get("k"))
        DesktopSpotifyMatchCache.put("k", song("v"))
        assertEquals("v", DesktopSpotifyMatchCache.get("k")?.videoId)
    }
}
