package com.music.muses.desktop

import com.music.muses.data.lyrics.LyricLine
import com.music.muses.data.lyrics.LyricWord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** DESKLYRICS DL1: pure rules. */
class DesktopDeskLyricsTest {
    private val sung = LyricLine(1_000, "hold on", listOf(LyricWord(1_000, 1_400, "hold"), LyricWord(2_000, 2_600, "on")))

    @Test
    fun wordTimingFollowsTheProvider() {
        val words = DeskTiming.words(sung, null)
        assertEquals(listOf("hold", "on"), words.map { it.text })
        assertEquals(0.5f, words[0].progress(1_200), 0.05f)
        assertEquals(0f, words[1].progress(1_900))
        assertTrue(words[1].startMs in 1_990L..2_010L)
    }

    @Test
    fun lineSyncSpreadsWordsWithoutDraggingOverAnInterlude() {
        val words = DeskTiming.words(LyricLine(0, "one two"), 60_000)
        assertEquals(0L, words.first().startMs)
        assertEquals(words[0].endMs, words[1].startMs)
        assertTrue(words.last().endMs < 5_000)
    }

    @Test
    fun romanizedWordsBorrowTheOriginalTimings() {
        val said = LyricLine(1_000, "tham lo", listOf(LyricWord(1_000, 2_600, "tham lo")), timingSource = sung)
        assertEquals(listOf(1_000L, 2_000L), DeskTiming.words(said, null).map { it.startMs })
    }

    @Test
    fun plainLyricsAreNotSynced() {
        assertTrue(!DeskTiming.isSynced(listOf(LyricLine(0, "a"), LyricLine(0, "b"))))
        assertTrue(DeskTiming.isSynced(listOf(LyricLine(0, "a"), LyricLine(5, "b"))))
    }

    @Test
    fun genrePicksTheStyleButAPickedStyleWins() {
        assertEquals(DeskStyle.POSTER, DeskGenre.styleFor("Hip-Hop/Rap", "x", null))
        assertEquals(DeskStyle.TYPEWRITER, DeskGenre.styleFor("Pop", "rain", "Lofi Nights"))
        assertEquals(DeskStyle.REFLECTION, DeskGenre.styleFor("Bollywood", "Pyaar Hai", null))
        assertEquals(DeskStyle.CLEAN, DeskGenre.styleFor("Pop", "Glove", null))
        assertEquals(DeskStyle.CLEAN, DeskGenre.styleFor(null, "x", null))
        assertEquals(DeskStyle.ROOFTOP, DeskGenre.resolve(DeskStyle.ROOFTOP, "Metal", "x", null))
    }

    @Test
    fun genreAnswerMustBeTheSameSong() {
        val body = """{"results":[{"wrapperType":"track","artistName":"Other","trackName":"Halo","primaryGenreName":"Rock"},
            {"wrapperType":"track","artistName":"Beyoncé","trackName":"Halo","primaryGenreName":"Pop"}]}"""
        assertEquals("Pop", DeskGenreLookup.match(body, "Halo", "Beyoncé"))
        assertEquals("", DeskGenreLookup.match(body, "Halo", "Nobody"))
    }

    @Test
    fun springOvershootsAndSettles() {
        assertEquals(0f, DeskSpring.ease(0f))
        assertEquals(1f, DeskSpring.ease(1f))
        assertTrue((1..99).any { DeskSpring.ease(it / 100f) > 1.02f })
    }
}
