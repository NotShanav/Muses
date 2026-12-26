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

    @Test
    fun onlyWholeLoveWordsTurnRed() {
        listOf("Love", "kisses,", "(ishq)", "प्यार", "사랑해", "love's").forEach { assertTrue(DeskKeywords.isRomantic(it), it) }
        listOf("glove", "heart", "dil", "lovely", "the", "...").forEach { assertTrue(!DeskKeywords.isRomantic(it), it) }
    }

    @Test
    fun magazineBlowsUpTheLongestWordTheLaterOnATie() {
        assertEquals(1, DeskColumnLook.bigWord(listOf("hold", "forever", "now")))
        assertEquals(2, DeskColumnLook.bigWord(listOf("kiss", "me", "slow")))
        assertEquals(-1, DeskColumnLook.bigWord(listOf("I", "a")))
    }

    @Test
    fun softFocusIsSharpJustPastHalfTheWord() {
        assertEquals(0f, DeskColumnLook.sharpness(0, 0, 1_000))
        assertEquals(1f, DeskColumnLook.sharpness(550, 0, 1_000))
    }

    @Test
    fun theBubblePopOvershootsAndSettles() {
        assertEquals(0f, DeskChatLook.pop(0f))
        assertEquals(1f, DeskChatLook.pop(1f))
        assertTrue((1..99).any { DeskChatLook.pop(it / 100f) > 1.02f })
    }

    @Test
    fun windowsLightFromTheStartOfTheWord() {
        assertTrue(!DeskLightsLook.lit(999, 1_000, 2_000, 0f, false))
        assertTrue(DeskLightsLook.lit(1_200, 1_000, 2_000, 0.1f, false))
        assertTrue(!DeskLightsLook.lit(1_200, 1_000, 2_000, 0.9f, false))
        assertTrue(DeskLightsLook.lit(1_000, 1_000, 2_000, 0.9f, true))
    }

    @Test
    fun aWordsWindowsStayInsideTheGrid() {
        val (cells, wide) = DeskLightsLook.cells("supercalifragilisticexpialidocious", 92)
        assertTrue(wide <= 92 && cells.isNotEmpty())
        assertTrue(cells.all { (x, y) -> x in 0 until wide && y in 0 until DeskLightsLook.ROWS })
    }

    @Test
    fun loveWordsLightRed() {
        listOf(0f, 0.3f, 0.9f).forEach { assertTrue(DeskLightsLook.colour(it, true).let { c -> c.red > c.green + 30 }) }
    }

    @Test
    fun joinedScriptsAreNeverSplitIntoLetters() {
        assertEquals(1, DeskComicLook.units("प्यार").size)
        assertEquals(1, DeskComicLook.units("사랑해").size)
        assertEquals(4, DeskComicLook.units("LOVE").size)
        assertEquals(4, DeskComicLook.units("CAFE\u0301").size)
    }

    @Test
    fun syllablesCoverEveryLetterOnce() {
        listOf("FORGETTING", "THE", "STRENGTH", "DOWN...", "I'M", "A").forEach { word ->
            assertEquals(word.indices.toList(), DeskComicLook.syllables(word).flatMap { it.toList() }, word)
        }
    }

    @Test
    fun versePlansAreRepeatableAndDoNotRepeatAtOnce() {
        val counts = List(40) { 1 + it % 6 }
        val a = DeskComicLook.plans(counts)
        assertEquals(a.map { it.kind to it.zone }, DeskComicLook.plans(counts).map { it.kind to it.zone })
        assertTrue((1 until a.size).all { a[it].zone != a[it - 1].zone && a[it].palette != a[it - 1].palette })
    }

    @Test
    fun eachSideHasItsOwnSizeWithinLimits() {
        assertEquals(listOf("LEFT", "RIGHT"), DeskResize.sides(DeskStyle.COMIC, DeskSide.ALTERNATE))
        assertEquals(listOf("CENTRE"), DeskResize.sides(DeskStyle.REFLECTION, DeskSide.ALTERNATE))
        assertEquals(1.06f, DeskResize.wheel(1f, 120), 0.001f)
        assertEquals(DeskResize.MAX, DeskResize.wheel(2f, 1200))
        assertEquals(DeskResize.MIN, DeskResize.wheel(0.5f, -1200))
        assertEquals(1f, DeskResize.parse(""))
        assertEquals(1f, DeskResize.parse("NaN"))
    }

    @Test
    fun everyStyleHasAPicture() {
        DeskStyle.entries.forEach { style ->
            val picture = DeskStylePreview.render(style)
            assertEquals(DeskStylePreview.WIDTH, picture.width)
            assertEquals(DeskStylePreview.HEIGHT, picture.height)
            // Something bright was painted on the dark tile.
            val painted = (0 until picture.height).any { y ->
                (0 until picture.width).any { x -> (picture.getRGB(x, y) shr 8 and 0xFF) > 160 }
            }
            assertTrue(painted, "${style.name} is blank")
        }
    }
}
