package com.music.muses.desktop

import com.music.muses.data.model.Song
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The per-play log: line format, corrupt last line, play boundaries, and the events union. */
class DesktopPlayLogTest {

    private fun event(t: Long, id: String, counted: Boolean = true) = DesktopPlayEvent(
        t = t, id = id, title = "T $id", artists = listOf("A", "B"), album = "Alb",
        durMs = 200_000L, playedMs = 190_000L, counted = counted, src = "desktop",
    )

    private fun song(id: String, durationText: String? = "3:20") = Song(
        videoId = id, title = "T $id", artist = "A, B", thumbnailUrl = null,
        durationText = durationText, albumName = "Alb",
    )

    private fun tempFile(): Path {
        val dir: Path = Files.createTempDirectory("playlog")
        dir.toFile().deleteOnExit()
        return dir.resolve("plays.jsonl")
    }

    private fun readAll(file: Path): List<DesktopPlayEvent> {
        val out: MutableList<DesktopPlayEvent> = ArrayList()
        DesktopPlayLog.read(file) { out.add(it) }
        return out
    }

    @Test
    fun lineRoundTripsAndStaysOnOneLine() {
        val e = event(1_700_000_000_000L, "abc").copy(title = "Line\nbreak \"quoted\"")
        val line: String = DesktopPlayLog.encode(e)
        assertFalse(line.contains('\n'))
        assertEquals(e, DesktopPlayLog.decode(line))
    }

    @Test
    fun nullAlbumRoundTrips() {
        val e = event(5L, "x").copy(album = null)
        assertNull(DesktopPlayLog.decode(DesktopPlayLog.encode(e))?.album)
    }

    @Test
    fun corruptOrHalfWrittenLastLineIsSkipped() {
        val file: Path = tempFile()
        DesktopPlayLog.append(event(1L, "a"), file)
        DesktopPlayLog.append(event(2L, "b"), file)
        val half: String = DesktopPlayLog.encode(event(3L, "c")).dropLast(15)
        Files.write(file, half.toByteArray(StandardCharsets.UTF_8), StandardOpenOption.APPEND)
        val out: MutableList<DesktopPlayEvent> = ArrayList()
        val skipped: Int = DesktopPlayLog.read(file) { out.add(it) }
        assertEquals(listOf("a", "b"), out.map(DesktopPlayEvent::id))
        assertEquals(1, skipped)
    }

    @Test
    fun appendAfterHalfLineStartsOnANewLine() {
        val file: Path = tempFile()
        DesktopPlayLog.append(event(1L, "a"), file)
        Files.write(file, "{\"t\":9,\"id\"".toByteArray(StandardCharsets.UTF_8), StandardOpenOption.APPEND)
        DesktopPlayLog.append(event(2L, "b"), file)
        assertEquals(listOf("a", "b"), readAll(file).map(DesktopPlayEvent::id))
    }

    @Test
    fun missingFileReadsAsEmpty() {
        assertTrue(readAll(tempFile()).isEmpty())
    }

    @Test
    fun durationTextParses() {
        assertEquals(225_000L, DesktopPlayLog.parseDurationMs("3:45"))
        assertEquals(3_723_000L, DesktopPlayLog.parseDurationMs("1:02:03"))
        assertEquals(0L, DesktopPlayLog.parseDurationMs(null))
        assertEquals(0L, DesktopPlayLog.parseDurationMs("live"))
    }

    @Test
    fun artistsAreSplit() {
        assertEquals(listOf("A", "B", "C"), DesktopPlayLog.splitArtists("A, B & C"))
        assertTrue(DesktopPlayLog.splitArtists("").isEmpty())
    }

    @Test
    fun accumulatorWritesOneLinePerPlayAndMarksSkips() {
        var now = 1_000_000L
        val out: MutableList<DesktopPlayEvent> = ArrayList()
        val acc = DesktopPlayAccumulator({ now }, 30_000L) { out.add(it) }
        acc.note(song("a"), 5_000L, false)
        now += 5_000L
        acc.note(song("a"), 5_000L, true)
        now += 5_000L
        acc.note(song("b"), 4_000L, false) // a ends, b begins
        assertEquals(1, out.size)
        assertEquals("a", out[0].id)
        assertEquals(10_000L, out[0].playedMs)
        assertTrue(out[0].counted)
        assertEquals(200_000L, out[0].durMs)
        acc.flushAll() // b is a skip
        assertEquals(2, out.size)
        assertEquals("b", out[1].id)
        assertFalse(out[1].counted)
    }

    @Test
    fun silenceEndsAPlay() {
        var now = 0L
        val out: MutableList<DesktopPlayEvent> = ArrayList()
        val acc = DesktopPlayAccumulator({ now }, 30_000L) { out.add(it) }
        acc.note(song("a"), 5_000L, false)
        now += 10_000L
        acc.flushIdle()
        assertTrue(out.isEmpty()) // a pause is not the end
        now += 40_000L
        acc.flushIdle()
        assertEquals(1, out.size)
    }

    @Test
    fun secondCountedPlayOfSameTrackIsANewPlay() {
        var now = 0L
        val out: MutableList<DesktopPlayEvent> = ArrayList()
        val acc = DesktopPlayAccumulator({ now }, 30_000L) { out.add(it) }
        acc.note(song("a"), 5_000L, true)
        now += 5_000L
        acc.note(song("a"), 5_000L, true)
        assertEquals(1, out.size)
    }

    @Test
    fun failingSinkNeverThrows() {
        val acc = DesktopPlayAccumulator({ 0L }, 1L) { throw IllegalStateException("disk full") }
        acc.note(song("a"), 1_000L, true)
        acc.flushAll()
    }

    @Test
    fun unionIsByTimeAndIdAndSorted() {
        val merged = DesktopPlayLogExport.merge(
            listOf(event(2L, "b"), event(1L, "a")),
            listOf(event(2L, "b"), event(2L, "c"), event(3L, "a")),
        )
        assertEquals(listOf("a", "b", "c", "a"), merged.map(DesktopPlayEvent::id))
        assertEquals(listOf(1L, 2L, 2L, 3L), merged.map(DesktopPlayEvent::t))
    }

    @Test
    fun exportThenImportAddsOnlyWhatIsMissing() {
        val source: Path = tempFile()
        DesktopPlayLog.append(event(1L, "a"), source)
        DesktopPlayLog.append(event(2L, "b"), source)
        val section = DesktopPlayLogExport.section(source)
        val target: Path = tempFile()
        DesktopPlayLog.append(event(2L, "b"), target)
        assertEquals(1, DesktopPlayLogExport.importSection(section, target))
        assertEquals(0, DesktopPlayLogExport.importSection(section, target))
        assertEquals(2, readAll(target).size)
    }

    @Test
    fun logFileFollowsThePlatformRule() {
        val win: Path = DesktopPlayLog.logFile({ if (it == "LOCALAPPDATA") "C:\\L" else null }, "C:\\U", true)
        assertTrue(win.toString().endsWith("plays.jsonl"))
        assertTrue(win.toString().contains("Muses"))
        val lin: Path = DesktopPlayLog.logFile({ if (it == "XDG_DATA_HOME") "/x" else null }, "/home/u", false)
        assertEquals("/x/muses/plays.jsonl", lin.toString().replace('\\', '/'))
    }
}
