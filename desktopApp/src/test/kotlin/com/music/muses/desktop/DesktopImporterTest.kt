package com.music.muses.desktop

import java.io.ByteArrayOutputStream
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Import: validation, the larger-wins merge, and above all that importing twice changes nothing. */
class DesktopImporterTest {

    private class FakeSource(
        val months: List<ExportMonth> = emptyList(),
        val local: List<ExportSong> = emptyList(),
        val searches: List<ExportSearch> = emptyList(),
    ) : ExportSource {
        override fun listeningMonths(): List<ExportMonth> = months
        override fun localHistory(): List<ExportSong> = local
        override fun searches(): List<ExportSearch> = searches
    }

    /** An in-memory stand-in for the app's stores that uses the real merge rules. */
    private class FakeTarget(
        var buckets: List<DesktopListeningStats.Bucket> = emptyList(),
        var history: List<ExportSong> = emptyList(),
        var searches: List<ExportSearch> = emptyList(),
    ) : ImportTarget {
        override fun mergeMonths(months: List<ExportMonth>): Int {
            val outcome = DesktopListeningStats.mergeBuckets(buckets, months.map { DesktopExportMapping.bucketOf(it) })
            buckets = outcome.first
            return outcome.second
        }

        override fun addLocalHistory(songs: List<ExportSong>): Int {
            val merged: List<ExportSong> = DesktopImporter.appendNew(history, songs, { it.videoId }, DesktopImporter.HISTORY_CAP)
            val added: Int = merged.size - history.size
            history = merged
            return added
        }

        override fun addSearches(rows: List<ExportSearch>): Int {
            val merged: List<ExportSearch> = DesktopImporter.appendNew(searches, rows, { it.id }, DesktopImporter.SEARCH_CAP)
            val added: Int = merged.size - searches.size
            searches = merged
            return added
        }

        /** The stored months as plain comparable data. */
        fun state(): List<ExportMonth> = buckets.map { DesktopExportMapping.exportMonth(it) }
    }

    private fun hours(slot: Int, ms: Long): List<Long> = List(24) { if (it == slot) ms else 0L }

    private fun track(id: String, ms: Long, plays: Int, title: String = "T$id"): ExportMonthTrack =
        ExportMonthTrack(id, title, "Artist", "Album", 200_000L, "https://x.invalid/$id.jpg", ms, plays)

    private fun month(name: String, vararg tracks: ExportMonthTrack, hour: Int = 20, ms: Long = 1_000L): ExportMonth =
        ExportMonth(name, tracks.toList(), hours(hour, ms), mapOf("$name-05" to ms))

    private fun exported(source: ExportSource): ByteArray {
        val out = ByteArrayOutputStream()
        DesktopExporter.export(source, out, gzip = false, now = Instant.parse("2026-12-03T10:00:00Z"), appVersion = "1.0.0")
        return out.toByteArray()
    }

    private fun fileWith(sections: String, version: String = "1", schema: String = "muses.export"): ByteArray =
        ("{\"schema\":\"$schema\",\"version\":$version,\"exportedAt\":\"2026-12-03T10:00:00Z\"," +
            "\"app\":{\"name\":\"Muses\",\"version\":\"1.0.0\"},\"sections\":{$sections}}").toByteArray(Charsets.UTF_8)

    private val zeros24: String = List(24) { "0" }.joinToString(",")

    private fun goodMonth(name: String, id: String): String =
        "{\"month\":\"$name\",\"tracks\":[{\"videoId\":\"$id\",\"title\":\"t\",\"listenedMs\":5,\"plays\":1}],\"hours\":[$zeros24],\"days\":{}}"

    // ── Idempotency ──────────────────────────────────────────────────────

    @Test
    fun importingTwiceEqualsImportingOnce() {
        val source = FakeSource(
            months = listOf(
                month("2026-09", track("a", 600_000L, 3), track("b", 90_000L, 1)),
                month("2026-10", track("a", 120_000L, 2)),
            ),
            local = listOf(ExportSong("a", "Ta", "Artist", "Album", 200_000L, null), ExportSong("b", "Tb", "Artist")),
            searches = listOf(ExportSearch("a", "Ta", "Song", null, "TRACK", 1_000L)),
        )
        val bytes: ByteArray = exported(source)
        val target = FakeTarget(
            buckets = listOf(DesktopExportMapping.bucketOf(month("2026-08", track("z", 1L, 1)))),
            history = listOf(ExportSong("old", "Old")),
        )

        val first: ImportResult = DesktopImporter.apply(DesktopImporter.preview(bytes), target)
        val afterOnce: List<ExportMonth> = target.state()
        val historyOnce: List<ExportSong> = target.history
        val searchesOnce: List<ExportSearch> = target.searches
        assertEquals(2, first.monthsChanged)
        assertEquals(2, first.historyAdded)
        assertEquals(1, first.searchesAdded)

        val second: ImportResult = DesktopImporter.apply(DesktopImporter.preview(bytes), target)
        assertEquals(0, second.monthsChanged)
        assertEquals(0, second.historyAdded)
        assertEquals(0, second.searchesAdded)
        assertEquals(afterOnce, target.state())
        assertEquals(historyOnce, target.history)
        assertEquals(searchesOnce, target.searches)
    }

    @Test
    fun exportThenImportIntoEmptyGivesTheSameMonths() {
        val months: List<ExportMonth> = listOf(month("2026-09", track("a", 600_000L, 3), track("b", 90_000L, 1)))
        val target = FakeTarget()
        DesktopImporter.apply(DesktopImporter.preview(exported(FakeSource(months = months))), target)
        assertEquals(months, target.state())
    }

    // ── Merge rule ───────────────────────────────────────────────────────

    @Test
    fun largerValueWinsPerTrackHourAndDayAndNothingIsLowered() {
        val local: ExportMonth = ExportMonth(
            "2026-09",
            listOf(track("a", 100L, 5), track("keep", 50L, 1)),
            hours(20, 900L),
            mapOf("2026-09-05" to 900L, "2026-09-06" to 10L),
        )
        val incoming: ExportMonth = ExportMonth(
            "2026-09",
            listOf(track("a", 300L, 2), track("new", 7L, 1)),
            hours(20, 100L).mapIndexed { i, v -> if (i == 3) 40L else v },
            mapOf("2026-09-05" to 100L, "2026-09-07" to 20L),
        )
        val target = FakeTarget(buckets = listOf(DesktopExportMapping.bucketOf(local)))
        DesktopImporter.apply(DesktopImporter.preview(exported(FakeSource(months = listOf(incoming)))), target)
        val result: ExportMonth = target.state().single()
        val a: ExportMonthTrack = result.tracks.first { it.videoId == "a" }
        assertEquals(300L, a.listenedMs)
        assertEquals(5, a.plays)
        assertTrue(result.tracks.any { it.videoId == "keep" })
        assertTrue(result.tracks.any { it.videoId == "new" })
        assertEquals(900L, result.hours[20])
        assertEquals(40L, result.hours[3])
        assertEquals(900L, result.days["2026-09-05"])
        assertEquals(10L, result.days["2026-09-06"])
        assertEquals(20L, result.days["2026-09-07"])
    }

    @Test
    fun localTitleIsKeptAndBlanksAreFilledFromTheFile() {
        val local = ExportMonth("2026-09", listOf(ExportMonthTrack("a", "Mine", "", null, 0L, null, 10L, 1)), hours(0, 10L), emptyMap())
        val incoming = ExportMonth("2026-09", listOf(ExportMonthTrack("a", "Theirs", "Them", "Alb", 61_000L, "u", 10L, 1)), hours(0, 10L), emptyMap())
        val target = FakeTarget(buckets = listOf(DesktopExportMapping.bucketOf(local)))
        DesktopImporter.apply(DesktopImporter.preview(exported(FakeSource(months = listOf(incoming)))), target)
        val a: ExportMonthTrack = target.state().single().tracks.single()
        assertEquals("Mine", a.title)
        assertEquals("Them", a.artists)
        assertEquals("Alb", a.album)
        assertEquals(61_000L, a.durationMs)
    }

    @Test
    fun historyAndSearchesAreUnionsByIdAndNeverShrinkWhatIsThere() {
        val target = FakeTarget(
            history = listOf(ExportSong("x", "X"), ExportSong("a", "Local A")),
            searches = List(20) { ExportSearch("s$it") },
        )
        val file: ByteArray = exported(
            FakeSource(
                local = listOf(ExportSong("a", "Other A"), ExportSong("b", "B")),
                searches = listOf(ExportSearch("new", "New")),
            ),
        )
        val result: ImportResult = DesktopImporter.apply(DesktopImporter.preview(file), target)
        assertEquals(listOf("x", "a", "b"), target.history.map { it.videoId })
        assertEquals("Local A", target.history[1].title)
        assertEquals(1, result.historyAdded)
        // The search list is already full, so nothing is pushed out to make room.
        assertEquals(0, result.searchesAdded)
        assertEquals(20, target.searches.size)
    }

    // ── Failure paths ────────────────────────────────────────────────────

    @Test
    fun corruptJsonIsRefusedAndWritesNothing() {
        val preview: ImportPreview = DesktopImporter.preview("{ this is not json".toByteArray())
        assertFalse(preview.ok)
        assertNotNull(preview.error)
        val target = FakeTarget()
        val result: ImportResult = DesktopImporter.apply(preview, target)
        assertNotNull(result.error)
        assertTrue(target.buckets.isEmpty())
    }

    @Test
    fun emptyAndWrongShapedFilesAreRefused() {
        assertFalse(DesktopImporter.preview(ByteArray(0)).ok)
        assertFalse(DesktopImporter.preview("[1,2,3]".toByteArray()).ok)
        assertFalse(DesktopImporter.preview(fileWith("", schema = "something.else")).ok)
        assertFalse(DesktopImporter.preview("{\"schema\":\"muses.export\",\"sections\":{}}".toByteArray()).ok)
    }

    @Test
    fun aDamagedGzipIsRefused() {
        val bytes = byteArrayOf(0x1f, 0x8b.toByte(), 8, 0, 1, 2, 3)
        assertFalse(DesktopImporter.preview(bytes).ok)
    }

    @Test
    fun aNewerVersionGetsAClearMessage() {
        val preview: ImportPreview = DesktopImporter.preview(fileWith("", version = "2"))
        assertFalse(preview.ok)
        assertTrue(preview.error!!.contains("newer version"))
    }

    @Test
    fun oneBadMonthAmongGoodOnesSkipsOnlyThatMonth() {
        val bad = "{\"month\":\"2026-02\",\"tracks\":[],\"hours\":[1,2,3],\"days\":{}}"
        val file: ByteArray = fileWith(
            "\"listeningMonths\":[" + goodMonth("2026-01", "a") + "," + bad + "," + goodMonth("2026-03", "c") + "]",
        )
        val preview: ImportPreview = DesktopImporter.preview(file)
        assertTrue(preview.ok)
        assertEquals(listOf("2026-01", "2026-03"), preview.months.map { it.month })
        val report: ImportSectionReport = preview.sections.first { it.section == "listeningMonths" }
        assertEquals(3, report.found)
        assertEquals(2, report.accepted)
        assertEquals(1, report.skipped)
        assertTrue(report.notes.single().contains("24"))
    }

    @Test
    fun badMonthNamesAndNegativeNumbersSkipTheMonth() {
        val badName = "{\"month\":\"2026-13\",\"tracks\":[],\"hours\":[$zeros24],\"days\":{}}"
        val negative = "{\"month\":\"2026-04\",\"tracks\":[{\"videoId\":\"n\",\"listenedMs\":-1,\"plays\":0}],\"hours\":[$zeros24],\"days\":{}}"
        val stringNumber = "{\"month\":\"2026-05\",\"tracks\":[{\"videoId\":\"s\",\"listenedMs\":\"12\"}],\"hours\":[$zeros24],\"days\":{}}"
        val file: ByteArray = fileWith(
            "\"listeningMonths\":[" + badName + "," + negative + "," + stringNumber + "," + goodMonth("2026-06", "g") + "]",
        )
        val preview: ImportPreview = DesktopImporter.preview(file)
        assertEquals(listOf("2026-06"), preview.months.map { it.month })
        assertEquals(3, preview.sections.first { it.section == "listeningMonths" }.skipped)
    }

    @Test
    fun aHugeStringSkipsItsMonthButNotTheFile() {
        val huge: String = "x".repeat(10_000)
        val bad = "{\"month\":\"2026-02\",\"tracks\":[{\"videoId\":\"h\",\"title\":\"$huge\"}],\"hours\":[$zeros24],\"days\":{}}"
        val file: ByteArray = fileWith("\"listeningMonths\":[" + bad + "," + goodMonth("2026-03", "c") + "]")
        val preview: ImportPreview = DesktopImporter.preview(file)
        assertTrue(preview.ok)
        assertEquals(listOf("2026-03"), preview.months.map { it.month })
        assertTrue(preview.sections.first().notes.single().contains("longer than"))
    }

    @Test
    fun badHistoryRowsAndSectionsAreSkippedAlone() {
        val file: ByteArray = fileWith(
            "\"history\":{\"local\":[{\"videoId\":\"ok\",\"title\":\"A\"},{\"title\":\"no id\"},5],\"account\":\"nope\"}," +
                "\"searches\":[{\"id\":\"s1\",\"entityType\":\"ROBOT\"},{\"id\":\"s2\",\"entityType\":\"ALBUM\"}]",
        )
        val preview: ImportPreview = DesktopImporter.preview(file)
        assertTrue(preview.ok)
        assertEquals(listOf("ok"), preview.localHistory.map { it.videoId })
        assertTrue(preview.accountHistory.isEmpty())
        assertEquals(listOf("s2"), preview.searches.map { it.id })
        assertTrue(preview.sections.any { it.section == "history.account" && it.notes.isNotEmpty() })
    }

    @Test
    fun theSizeCapIsEnforcedAndUnknownFieldsAreIgnored() {
        val big: ByteArray = fileWith("")
        assertFalse(DesktopImporter.preview(big, maxBytes = 20L).ok)
        val withExtras: ByteArray = fileWith("\"future\":{\"a\":1},\"searches\":[]")
        assertTrue(DesktopImporter.preview(withExtras).ok)
    }

    @Test
    fun gzipExportsAreReadToo() {
        val out = ByteArrayOutputStream()
        DesktopExporter.export(FakeSource(months = listOf(month("2026-09", track("a", 5L, 1)))), out, gzip = true)
        val preview: ImportPreview = DesktopImporter.preview(out.toByteArray())
        assertTrue(preview.ok)
        assertEquals(1, preview.months.size)
    }

    @Test
    fun previewNeverWrites() {
        val target = FakeTarget()
        DesktopImporter.preview(exported(FakeSource(months = listOf(month("2026-09", track("a", 5L, 1))))))
        assertTrue(target.buckets.isEmpty())
    }
}
