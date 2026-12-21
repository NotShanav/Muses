package com.music.muses.desktop

import com.music.muses.data.model.SearchResult
import com.music.muses.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WAKE X1: picking an exact song for a wake phrase (pure rules). */
class DesktopWakeSongPickTest {

    private fun song(id: String, title: String = "Title $id", artist: String = "Artist"): Song =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null)

    private fun base(): WakePreset = WakePreset("p1", "daddy's home", "next song", silent = true)

    @Test
    fun commandForReadsLikeACommand() {
        assertEquals("play Back in Black by AC/DC", WakeSongPick.commandFor(" Back in Black ", " AC/DC "))
        assertEquals("play Solo", WakeSongPick.commandFor("Solo", "  "))
    }

    @Test
    fun withSongPinsTheSongAndRewritesTheCommand() {
        val s = song("abcdefghijk", "Back in Black", "AC/DC")
        val p: WakePreset = WakeSongPick.withSong(base(), s, "ignored")
        assertTrue(WakeSongPick.isPinned(p))
        assertEquals("abcdefghijk", p.songId)
        assertEquals("Back in Black", p.songTitle)
        assertEquals("AC/DC", p.songArtist)
        assertEquals("play Back in Black by AC/DC", p.command)
        assertEquals("daddy's home", p.trigger)
    }

    @Test
    fun withSongNullClearsThePinAndUsesTheTypedCommand() {
        val pinned: WakePreset = WakeSongPick.withSong(base(), song("abcdefghijk"), "")
        val typed: WakePreset = WakeSongPick.withSong(pinned, null, "  pause  ")
        assertFalse(WakeSongPick.isPinned(typed))
        assertNull(typed.songId)
        assertEquals("", typed.songTitle)
        assertEquals("pause", typed.command)
    }

    @Test
    fun voiceSongOfIsNullForATypedCommandAndExactForAPinnedOne() {
        assertNull(WakeSongPick.voiceSongOf(base()))
        val p: WakePreset = WakeSongPick.withSong(base(), song("abcdefghijk", "Solo", "Frank"), "")
        val v: VoiceSong = assertNotNull(WakeSongPick.voiceSongOf(p))
        assertEquals("abcdefghijk", v.videoId)
        assertEquals("Solo", v.title)
        assertEquals("Frank", v.artist)
        val payload: Song = v.payload as Song
        assertEquals("abcdefghijk", payload.videoId)
    }

    @Test
    fun aBlankSongIdCountsAsNotPinned() {
        val p: WakePreset = base().copy(songId = "  ")
        assertFalse(WakeSongPick.isPinned(p))
        assertNull(WakeSongPick.voiceSongOf(p))
        assertNull(WakeSongPick.songOf(p))
    }

    @Test
    fun songOfGivesBackWhatWasSaved() {
        val p: WakePreset = WakeSongPick.withSong(base(), song("abcdefghijk", "Solo", "Frank"), "")
        val s: Song = assertNotNull(WakeSongPick.songOf(p))
        assertEquals("Solo", s.title)
        assertEquals("Frank", s.artist)
    }

    @Test
    fun summaryShowsTheSongOrTheCommand() {
        assertEquals("Silent: next song", WakeSongPick.summary(base()))
        val loud: WakePreset = WakeSongPick.withSong(base().copy(silent = false), song("abcdefghijk", "Solo", "Frank"), "")
        assertEquals("plays Solo - Frank", WakeSongPick.summary(loud))
        val quiet: WakePreset = loud.copy(silent = true)
        assertEquals("Silent: plays Solo - Frank", WakeSongPick.summary(quiet))
    }

    @Test
    fun songsOfKeepsOnlySongsWithoutRepeatsAndCaps() {
        val results: List<SearchResult> = buildList {
            add(SearchResult.TopTrack(song("a1")))
            add(SearchResult.Track(song("a1")))
            add(SearchResult.Track(song("")))
            for (i in 2..30) add(SearchResult.Track(song("a$i")))
        }
        val out: List<Song> = WakeSongPick.songsOf(results)
        assertEquals(WakeSongPick.MAX_RESULTS, out.size)
        assertEquals("a1", out[0].videoId)
        assertEquals(out.map { it.videoId }.toSet().size, out.size)
    }

    @Test
    fun searchNeedsAtLeastTwoLetters() {
        assertFalse(WakeSongPick.searchable(""))
        assertFalse(WakeSongPick.searchable(" a "))
        assertTrue(WakeSongPick.searchable("ac"))
    }

    @Test
    fun distinctSongsDropsRepeatsAndBlanksAndCaps() {
        val list: List<Song> = listOf(song("x"), song("x"), song(""), song("y"), song("z"))
        assertEquals(listOf("x", "y", "z"), WakeSongPick.distinctSongs(list).map { it.videoId })
        assertEquals(2, WakeSongPick.distinctSongs(list, max = 2).size)
    }

    @Test
    fun anOldSavedPresetWithoutSongFieldsStillLoads() {
        val json = """[{"id":"a","trigger":"daddy's home","command":"next song","silent":true,"enabled":true}]"""
        val loaded: List<WakePreset> = WakePresetJson.decode(json)
        assertEquals(1, loaded.size)
        assertNull(loaded[0].songId)
        assertEquals("", loaded[0].songTitle)
    }

    @Test
    fun aPinnedPresetSurvivesSaveAndLoad() {
        val p: WakePreset = WakeSongPick.withSong(base(), song("abcdefghijk", "Solo", "Frank"), "")
        val back: List<WakePreset> = WakePresetJson.decode(WakePresetJson.encode(listOf(p)))
        assertEquals(listOf(p), back)
    }

    @Test
    fun aSavedPresetIsNotFlaggedWhenAPickedSongReplacesTheCommandCheck() {
        assertNull(WakeSettingsLogic.commandMessageFor(true, "That is not a command I know."))
        assertEquals("x", WakeSettingsLogic.commandMessageFor(false, "x"))
    }

    @Test
    fun mutedStatusSaysSoOnlyOnceTheWakeWordIsSetUp() {
        val m = WakeModel(listOf(WakeTemplate(arrayOf(floatArrayOf(1f)))), 3f, listOf("hey muses"))
        assertTrue(WakeSettingsLogic.statusLine(true, m, "Hey Muses", muted = true).startsWith("Muted"))
        assertTrue(WakeSettingsLogic.statusLine(true, null, "Hey Muses", muted = true).startsWith("Not set up"))
        assertTrue(WakeSettingsLogic.statusLine(false, m, "Hey Muses", muted = true).startsWith("Voice commands are off"))
        assertTrue(WakeSettingsLogic.statusLine(true, m, "Hey Muses", muted = false).startsWith("Ready"))
    }

    @Test
    fun mutedStopsTheListenerButNotTheSettings() {
        val m = WakeModel(listOf(WakeTemplate(arrayOf(floatArrayOf(1f)))), 3f, emptyList())
        assertTrue(DesktopWakeRuntime.shouldRun(true, true, m, muted = false))
        assertFalse(DesktopWakeRuntime.shouldRun(true, true, m, muted = true))
        assertTrue(DesktopWakeRuntime.shouldRun(true, true, m))
    }
}
