package com.music.muses.desktop

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The export format: the model round-trips, gzip works, and no credential can be in the schema. */
class DesktopExporterTest {

    private val json: Json = Json { ignoreUnknownKeys = true }
    private val at: Instant = Instant.parse("2026-12-03T10:15:42.999Z")

    private class FakeSource(
        val months: List<ExportMonth> = emptyList(),
        val local: List<ExportSong> = emptyList(),
        val account: List<ExportSong> = emptyList(),
        val searches: List<ExportSearch> = emptyList(),
    ) : ExportSource {
        override fun listeningMonths(): List<ExportMonth> = months
        override fun localHistory(): List<ExportSong> = local
        override fun accountHistory(): List<ExportSong> = account
        override fun searches(): List<ExportSearch> = searches
    }

    private fun hours(slot: Int, ms: Long): List<Long> = List(24) { if (it == slot) ms else 0L }

    private val sample: FakeSource = FakeSource(
        months = listOf(
            ExportMonth(
                month = "2026-10",
                tracks = listOf(
                    ExportMonthTrack("a", "Shayar", "Prabhakar Raj", "Shayar", 201_000L, "https://x.invalid/a.jpg", 600_000L, 3),
                    ExportMonthTrack("b", "Quote \" and \\ and \n newline é 日本", "Artist, Other", null, 0L, null, 5_000L, 1),
                ),
                hours = hours(22, 605_000L),
                days = mapOf("2026-10-10" to 605_000L),
            ),
            ExportMonth("2026-11", emptyList(), hours(3, 0L), emptyMap()),
        ),
        local = listOf(ExportSong("a", "Shayar", "Prabhakar Raj", "Shayar", 201_000L, null)),
        account = emptyList(),
        searches = listOf(ExportSearch("a", "Shayar", "Song", null, "TRACK", 1_764_756_900_000L)),
    )

    private fun exportPlain(source: ExportSource): String {
        val out = ByteArrayOutputStream()
        DesktopExporter.export(source, out, gzip = false, now = at, appVersion = "9.9.9")
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    @Test
    fun roundTripsThroughTheModel() {
        val doc: ExportDocument = json.decodeFromString(ExportDocument.serializer(), exportPlain(sample))
        assertEquals("muses.export", doc.schema)
        assertEquals(1, doc.version)
        assertEquals("2026-12-03T10:15:42Z", doc.exportedAt)
        assertEquals(ExportApp("Muses", "9.9.9"), doc.app)
        assertEquals(sample.months, doc.sections.listeningMonths)
        assertEquals(sample.local, doc.sections.history.local)
        assertEquals(sample.account, doc.sections.history.account)
        assertEquals(sample.searches, doc.sections.searches)
    }

    @Test
    fun emptySourceIsStillAValidDocument() {
        val doc: ExportDocument = json.decodeFromString(ExportDocument.serializer(), exportPlain(FakeSource()))
        assertEquals(1, doc.version)
        assertTrue(doc.sections.listeningMonths.isEmpty())
        assertTrue(doc.sections.searches.isEmpty())
    }

    @Test
    fun gzipHoldsTheSameDocument() {
        val plain: String = exportPlain(sample)
        val out = ByteArrayOutputStream()
        DesktopExporter.export(sample, out, gzip = true, now = at, appVersion = "9.9.9")
        val bytes: ByteArray = out.toByteArray()
        assertEquals(0x1f, bytes[0].toInt() and 0xff)
        assertEquals(0x8b, bytes[1].toInt() and 0xff)
        val unpacked: String = GZIPInputStream(ByteArrayInputStream(bytes)).use { String(it.readBytes(), Charsets.UTF_8) }
        assertEquals(plain, unpacked)
    }

    @Test
    fun hoursAlwaysHave24EntriesAndNothingIsNegative() {
        val odd = FakeSource(
            months = listOf(ExportMonth("2026-01", listOf(ExportMonthTrack("z", listenedMs = -5L, plays = -2)), listOf(1L, -4L), mapOf("2026-01-01" to -9L))),
        )
        val doc: ExportDocument = json.decodeFromString(ExportDocument.serializer(), exportPlain(odd))
        val month: ExportMonth = doc.sections.listeningMonths[0]
        assertEquals(24, month.hours.size)
        assertEquals(listOf(1L, 0L), month.hours.take(2))
        assertEquals(0L, month.tracks[0].listenedMs)
        assertEquals(0, month.tracks[0].plays)
        assertEquals(0L, month.days["2026-01-01"])
    }

    private fun collectKeys(element: JsonElement, into: MutableSet<String>) {
        if (element is JsonObject) {
            for ((key, value) in element) {
                into.add(key)
                collectKeys(value, into)
            }
        } else if (element is JsonArray) {
            element.forEach { collectKeys(it, into) }
        }
    }

    @Test
    fun aCookieLikeTitleIsPlainTextAndNoCredentialFieldExists() {
        val cookie = "SAPISID=abc123; __Secure-3PSID=xyz; Authorization: Bearer token123"
        val text: String = exportPlain(
            FakeSource(
                months = listOf(ExportMonth("2026-10", listOf(ExportMonthTrack("c", cookie, "me@example.invalid")), hours(0, 1L), emptyMap())),
            ),
        )
        // The text is in the file only as the value of a title, never as a key.
        val doc: ExportDocument = json.decodeFromString(ExportDocument.serializer(), text)
        assertEquals(cookie, doc.sections.listeningMonths[0].tracks[0].title)

        val keys: MutableSet<String> = LinkedHashSet()
        collectKeys(json.parseToJsonElement(text), keys)
        val forbidden = Regex("cookie|token|secret|password|e-?mail|account.?id|device|sapisid|authorization", RegexOption.IGNORE_CASE)
        val bad: List<String> = keys.filter { forbidden.containsMatchIn(it) }
        assertTrue(bad.isEmpty(), "credential-like keys in the schema: $bad")
        assertFalse(keys.contains("sessionId"))
    }

    @Test
    fun durationTextConvertsBothWays() {
        assertEquals(225_000L, DesktopExportMapping.durationTextToMs("3:45"))
        assertEquals(3_723_000L, DesktopExportMapping.durationTextToMs("1:02:03"))
        assertEquals(0L, DesktopExportMapping.durationTextToMs(null))
        assertEquals(0L, DesktopExportMapping.durationTextToMs("soon"))
        assertEquals("3:45", DesktopExportMapping.msToDurationText(225_000L))
        assertEquals("1:02:03", DesktopExportMapping.msToDurationText(3_723_000L))
        assertEquals(null, DesktopExportMapping.msToDurationText(0L))
    }
}
