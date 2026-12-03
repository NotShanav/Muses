package com.music.muses.desktop

import com.music.muses.data.model.EntityType
import com.music.muses.data.model.SearchHistoryEntity
import com.music.muses.data.model.Song
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream

/** What one section of a file held and what was kept. */
internal data class ImportSectionReport(
    val section: String,
    val found: Int,
    val accepted: Int,
    val skipped: Int,
    val notes: List<String>,
)

/** Everything a file would add, checked. Reading it changes nothing. */
internal data class ImportPreview(
    val error: String?,
    val exportedAt: String?,
    val appVersion: String?,
    val months: List<ExportMonth>,
    val localHistory: List<ExportSong>,
    val accountHistory: List<ExportSong>,
    val searches: List<ExportSearch>,
    val sections: List<ImportSectionReport>,
    /** The per-play log section (P16); raw rows, each checked when it is applied. */
    val events: JsonArray = JsonArray(emptyList()),
) {
    /** False when the file as a whole could not be used; [error] says why. */
    val ok: Boolean get() = error == null
}

internal data class ImportResult(
    val error: String?,
    val monthsChanged: Int,
    val historyAdded: Int,
    val searchesAdded: Int,
    val failures: List<String>,
    val eventsAdded: Int = 0,
)

/** Where an import lands. Tests hand in a fake; the app hands in [DesktopLiveImportTarget]. */
internal interface ImportTarget {
    /** Merges months with the larger-wins rule; returns how many changed. */
    fun mergeMonths(months: List<ExportMonth>): Int

    /** Appends tracks not yet in this computer's history; returns how many were added. */
    fun addLocalHistory(songs: List<ExportSong>): Int

    /** Adds searches not yet present; returns how many were added. */
    fun addSearches(rows: List<ExportSearch>): Int

    /** Appends plays of the per-play log not yet present; returns how many were added. */
    fun addEvents(events: JsonArray): Int = 0
}

internal class DesktopLiveImportTarget : ImportTarget {

    override fun mergeMonths(months: List<ExportMonth>): Int =
        DesktopListeningStats.importMonths(months.map { DesktopExportMapping.bucketOf(it) })

    override fun addLocalHistory(songs: List<ExportSong>): Int {
        val persistence = DesktopPersistence()
        val existing: List<Song> = persistence.history()
        val incoming: List<Song> = songs.map { DesktopExportMapping.songOf(it) }
        val merged: List<Song> = DesktopImporter.appendNew(existing, incoming, { it.videoId }, DesktopImporter.HISTORY_CAP)
        val added: Int = merged.size - existing.size
        if (added > 0) persistence.saveHistory(merged)
        return added
    }

    override fun addSearches(rows: List<ExportSearch>): Int {
        val existing: List<SearchHistoryEntity> = DesktopSearchHistory.recent.value
        val room: Int = DesktopImporter.SEARCH_CAP - existing.size
        if (room <= 0) return 0
        val known: Set<String> = existing.map { it.id }.toSet()
        val fresh: List<ExportSearch> = rows.filter { it.id !in known }.take(room)
        // Newest is first in the file; record oldest first so the newest ends on top.
        for (row in fresh.reversed()) {
            val type: EntityType = runCatching { EntityType.valueOf(row.entityType) }.getOrDefault(EntityType.TRACK)
            DesktopSearchHistory.record(
                SearchHistoryEntity(
                    id = row.id,
                    title = row.title,
                    subtitle = row.subtitle,
                    artworkUrl = row.artworkUrl,
                    entityType = type,
                    timestamp = row.timestamp,
                ),
            )
        }
        return fresh.size
    }

    override fun addEvents(events: JsonArray): Int = DesktopPlayLogExport.importSection(events)
}

/**
 * Reads a `muses.export` file back (see docs/EXPORT_FORMAT.md): [preview] validates and counts and
 * never writes, [apply] merges what the preview accepted.
 *
 * Skipping is as small as it can be: a month that is invalid is skipped whole, a bad history or
 * search row is skipped alone, a section of the wrong shape is skipped, and the rest of the file is
 * still imported. Only a file that is not a usable export at all (not JSON, wrong schema, too new,
 * too big) is refused, with a message.
 */
internal object DesktopImporter {

    const val MAX_BYTES: Long = 200L * 1024L * 1024L
    const val SUPPORTED_VERSION: Int = 1

    const val HISTORY_CAP: Int = 100
    const val SEARCH_CAP: Int = 20

    private const val MAX_ID = 200
    private const val MAX_TITLE = 500
    private const val MAX_ARTISTS = 1000
    private const val MAX_URL = 2048
    private const val MAX_TYPE = 16
    private const val MAX_MS = 10_000_000_000_000L
    private const val MAX_DURATION_MS = 1_000_000_000L
    private const val MAX_PLAYS = 10_000_000L
    private const val MAX_TIMESTAMP = 100_000_000_000_000L
    private const val MAX_MONTHS = 2400
    private const val MAX_TRACKS_PER_MONTH = 100_000
    private const val MAX_DAYS_PER_MONTH = 400
    private const val MAX_ROWS = 100_000
    private const val MAX_EVENTS = 2_000_000
    private const val MAX_NOTES = 5

    private val monthPattern = Regex("^(\\d{4})-(0[1-9]|1[0-2])$")
    private val dayPattern = Regex("^\\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])$")
    private val entityTypes: Set<String> = setOf("TRACK", "ALBUM", "ARTIST", "PLAYLIST")

    private class Invalid(message: String) : Exception(message)

    // ── Public API ───────────────────────────────────────────────────────

    /** Validates [input] (plain or gzip JSON) without writing anything. [maxBytes] is the size cap. */
    fun preview(input: InputStream, maxBytes: Long = MAX_BYTES): ImportPreview {
        val text: String = try {
            readText(input, maxBytes)
        } catch (e: Invalid) {
            return refused(e.message ?: "The file could not be read.")
        } catch (e: IOException) {
            return refused("The file could not be read: " + (e.message ?: "unknown error"))
        }
        val root: JsonElement = try {
            Json.parseToJsonElement(text)
        } catch (e: Exception) {
            return refused("This file is not valid JSON, so it cannot be imported.")
        }
        return previewTree(root)
    }

    fun preview(bytes: ByteArray, maxBytes: Long = MAX_BYTES): ImportPreview =
        preview(java.io.ByteArrayInputStream(bytes), maxBytes)

    /** Merges what [preview] accepted into [target]. Nothing is deleted or lowered. */
    fun apply(preview: ImportPreview, target: ImportTarget = DesktopLiveImportTarget()): ImportResult {
        if (preview.error != null) return ImportResult(preview.error, 0, 0, 0, emptyList())
        val failures: MutableList<String> = ArrayList()
        var months = 0
        var history = 0
        var searches = 0
        var events = 0
        if (preview.months.isNotEmpty()) {
            try {
                months = target.mergeMonths(preview.months)
            } catch (e: Exception) {
                failures.add("listening months: " + (e.message ?: e.javaClass.simpleName))
            }
        }
        if (preview.localHistory.isNotEmpty()) {
            try {
                history = target.addLocalHistory(preview.localHistory)
            } catch (e: Exception) {
                failures.add("history: " + (e.message ?: e.javaClass.simpleName))
            }
        }
        if (preview.searches.isNotEmpty()) {
            try {
                searches = target.addSearches(preview.searches)
            } catch (e: Exception) {
                failures.add("searches: " + (e.message ?: e.javaClass.simpleName))
            }
        }
        if (preview.events.isNotEmpty()) {
            try {
                events = target.addEvents(preview.events)
            } catch (e: Exception) {
                failures.add("plays: " + (e.message ?: e.javaClass.simpleName))
            }
        }
        return ImportResult(null, months, history, searches, failures, events)
    }

    /** [existing] first, then those of [incoming] whose id is new, never beyond [cap] in total. */
    fun <T> appendNew(existing: List<T>, incoming: List<T>, id: (T) -> String, cap: Int): List<T> {
        val result: MutableList<T> = ArrayList(existing)
        val known: MutableSet<String> = HashSet()
        for (item in existing) known.add(id(item))
        for (item in incoming) {
            if (result.size >= cap) break
            if (known.add(id(item))) result.add(item)
        }
        return result
    }

    // ── Reading ──────────────────────────────────────────────────────────

    private fun refused(message: String): ImportPreview = ImportPreview(
        error = message,
        exportedAt = null,
        appVersion = null,
        months = emptyList(),
        localHistory = emptyList(),
        accountHistory = emptyList(),
        searches = emptyList(),
        sections = emptyList(),
    )

    /** Plain or gzip, never more than [maxBytes] of text (gzip bombs included). */
    private fun readText(input: InputStream, maxBytes: Long): String {
        val buffered = BufferedInputStream(input)
        buffered.mark(4)
        val first: Int = buffered.read()
        val second: Int = buffered.read()
        buffered.reset()
        val gzipped: Boolean = first == 0x1f && second == 0x8b
        val source: InputStream = if (gzipped) {
            try {
                GZIPInputStream(buffered)
            } catch (e: IOException) {
                throw Invalid("This file looks compressed but is damaged.")
            }
        } else {
            buffered
        }
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        var total = 0L
        try {
            while (true) {
                val n: Int = source.read(chunk)
                if (n < 0) break
                total += n.toLong()
                if (total > maxBytes) {
                    throw Invalid("This file is larger than " + (maxBytes / (1024L * 1024L)) + " MB, which is more than an export can be.")
                }
                out.write(chunk, 0, n)
            }
        } catch (e: IOException) {
            if (gzipped) throw Invalid("This file looks compressed but is damaged.")
            throw e
        }
        return String(out.toByteArray(), StandardCharsets.UTF_8)
    }

    private fun previewTree(root: JsonElement): ImportPreview {
        val top: JsonObject = root as? JsonObject
            ?: return refused("This file is not a Muses export (the top level is not an object).")
        val schema: String? = (top["schema"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (schema != DesktopExportFormat.SCHEMA) {
            return refused("This file is not a Muses export (its schema is " + (schema ?: "missing") + ").")
        }
        val versionPrimitive: JsonPrimitive? = top["version"] as? JsonPrimitive
        val version: Long? = if (versionPrimitive != null && !versionPrimitive.isString) versionPrimitive.longOrNull else null
        if (version == null || version < 1L) {
            return refused("This export has no usable format version.")
        }
        if (version > SUPPORTED_VERSION.toLong()) {
            return refused(
                "This export was made by a newer version of Muses (format version " + version +
                    "; this one reads up to " + SUPPORTED_VERSION + "). Update Muses, then import it again.",
            )
        }
        val sections: JsonObject = top["sections"] as? JsonObject
            ?: return refused("This export has no sections to import.")

        val reports: MutableList<ImportSectionReport> = ArrayList()

        val months: List<ExportMonth> = readMonths(sections["listeningMonths"], reports)

        var local: List<ExportSong> = emptyList()
        var account: List<ExportSong> = emptyList()
        val historyElement: JsonElement? = sections["history"]
        if (historyElement != null && historyElement !is JsonNull) {
            val historyObject: JsonObject? = historyElement as? JsonObject
            if (historyObject == null) {
                val note = "history must be an object with local and account lists; the section was skipped"
                reports.add(ImportSectionReport("history.local", 0, 0, 0, listOf(note)))
            } else {
                local = readSongs("history.local", historyObject["local"], reports)
                account = readSongs("history.account", historyObject["account"], reports)
            }
        }
        val searches: List<ExportSearch> = readSearches(sections["searches"], reports)
        val events: JsonArray = readEvents(sections["events"], reports)

        return ImportPreview(
            error = null,
            exportedAt = (top["exportedAt"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.take(64),
            appVersion = ((top["app"] as? JsonObject)?.get("version") as? JsonPrimitive)?.takeIf { it.isString }?.content?.take(64),
            months = months,
            localHistory = local,
            accountHistory = account,
            searches = searches,
            sections = reports,
            events = events,
        )
    }

    /** The per-play log: a list of rows; each row is validated when it is applied (bad rows are skipped there). */
    private fun readEvents(element: JsonElement?, reports: MutableList<ImportSectionReport>): JsonArray {
        if (element == null || element is JsonNull) return JsonArray(emptyList())
        val array: JsonArray? = element as? JsonArray
        if (array == null) {
            reports.add(ImportSectionReport("events", 0, 0, 0, listOf("events must be a list; the section was skipped")))
            return JsonArray(emptyList())
        }
        val kept: List<JsonElement> = array.take(MAX_EVENTS)
        val skipped: Int = array.size - kept.size
        val notes: List<String> = if (skipped > 0) listOf("more than " + MAX_EVENTS + " plays; the rest were skipped") else emptyList()
        reports.add(ImportSectionReport("events", array.size, kept.size, skipped, notes))
        return JsonArray(kept)
    }

    // ── Sections ─────────────────────────────────────────────────────────

    private fun readMonths(element: JsonElement?, reports: MutableList<ImportSectionReport>): List<ExportMonth> {
        val name = "listeningMonths"
        if (element == null || element is JsonNull) return emptyList()
        val array: JsonArray? = element as? JsonArray
        if (array == null) {
            reports.add(ImportSectionReport(name, 0, 0, 0, listOf("not a list; the section was skipped")))
            return emptyList()
        }
        if (array.size > MAX_MONTHS) {
            reports.add(ImportSectionReport(name, array.size, 0, array.size, listOf("more than $MAX_MONTHS months; the section was skipped")))
            return emptyList()
        }
        val good: MutableList<ExportMonth> = ArrayList()
        val notes: MutableList<String> = ArrayList()
        var skipped = 0
        val seen: MutableMap<String, Int> = HashMap()
        array.forEachIndexed { index: Int, item: JsonElement ->
            try {
                val month: ExportMonth = parseMonth(item)
                val at: Int? = seen[month.month]
                if (at == null) {
                    seen[month.month] = good.size
                    good.add(month)
                } else {
                    // The same month twice in one file: keep both facts, larger wins, like a merge.
                    val merged = DesktopListeningStats.mergeBuckets(
                        listOf(DesktopExportMapping.bucketOf(good[at])),
                        listOf(DesktopExportMapping.bucketOf(month)),
                    ).first.first()
                    good[at] = DesktopExportMapping.exportMonth(merged)
                }
            } catch (e: Invalid) {
                skipped++
                if (notes.size < MAX_NOTES) notes.add("month #" + (index + 1) + ": " + e.message + "; skipped")
            } catch (e: Exception) {
                skipped++
                if (notes.size < MAX_NOTES) notes.add("month #" + (index + 1) + ": unreadable; skipped")
            }
        }
        reports.add(ImportSectionReport(name, array.size, good.size, skipped, notes))
        return good
    }

    private fun readSongs(name: String, element: JsonElement?, reports: MutableList<ImportSectionReport>): List<ExportSong> {
        if (element == null || element is JsonNull) return emptyList()
        val array: JsonArray? = element as? JsonArray
        if (array == null) {
            reports.add(ImportSectionReport(name, 0, 0, 0, listOf("not a list; the section was skipped")))
            return emptyList()
        }
        if (array.size > MAX_ROWS) {
            reports.add(ImportSectionReport(name, array.size, 0, array.size, listOf("more than $MAX_ROWS rows; the section was skipped")))
            return emptyList()
        }
        val good: MutableList<ExportSong> = ArrayList()
        val notes: MutableList<String> = ArrayList()
        var skipped = 0
        array.forEachIndexed { index: Int, item: JsonElement ->
            try {
                good.add(parseSong(item.asObject("track")))
            } catch (e: Invalid) {
                skipped++
                if (notes.size < MAX_NOTES) notes.add("row #" + (index + 1) + ": " + e.message + "; skipped")
            }
        }
        reports.add(ImportSectionReport(name, array.size, good.size, skipped, notes))
        return good
    }

    private fun readSearches(element: JsonElement?, reports: MutableList<ImportSectionReport>): List<ExportSearch> {
        val name = "searches"
        if (element == null || element is JsonNull) return emptyList()
        val array: JsonArray? = element as? JsonArray
        if (array == null) {
            reports.add(ImportSectionReport(name, 0, 0, 0, listOf("not a list; the section was skipped")))
            return emptyList()
        }
        if (array.size > MAX_ROWS) {
            reports.add(ImportSectionReport(name, array.size, 0, array.size, listOf("more than $MAX_ROWS rows; the section was skipped")))
            return emptyList()
        }
        val good: MutableList<ExportSearch> = ArrayList()
        val notes: MutableList<String> = ArrayList()
        var skipped = 0
        array.forEachIndexed { index: Int, item: JsonElement ->
            try {
                val obj: JsonObject = item.asObject("search")
                val type: String = obj.text("entityType", MAX_TYPE) ?: "TRACK"
                if (type !in entityTypes) throw Invalid("entityType $type is not known")
                good.add(
                    ExportSearch(
                        id = obj.requiredText("id", MAX_ID),
                        title = obj.text("title", MAX_TITLE) ?: "",
                        subtitle = obj.text("subtitle", MAX_TITLE) ?: "",
                        artworkUrl = obj.text("artworkUrl", MAX_URL),
                        entityType = type,
                        timestamp = obj.number("timestamp", MAX_TIMESTAMP),
                    ),
                )
            } catch (e: Invalid) {
                skipped++
                if (notes.size < MAX_NOTES) notes.add("row #" + (index + 1) + ": " + e.message + "; skipped")
            }
        }
        reports.add(ImportSectionReport(name, array.size, good.size, skipped, notes))
        return good
    }

    // ── Records ──────────────────────────────────────────────────────────

    private fun parseSong(obj: JsonObject): ExportSong = ExportSong(
        videoId = obj.requiredText("videoId", MAX_ID),
        title = obj.text("title", MAX_TITLE) ?: "",
        artists = obj.text("artists", MAX_ARTISTS) ?: "",
        album = obj.text("album", MAX_TITLE),
        durationMs = obj.number("durationMs", MAX_DURATION_MS),
        artworkUrl = obj.text("artworkUrl", MAX_URL),
    )

    private fun parseMonth(element: JsonElement): ExportMonth {
        val obj: JsonObject = element.asObject("month")
        val month: String = obj.requiredText("month", 16)
        val validMonth: Boolean = monthPattern.matches(month) || month == DesktopExportFormat.UNDATED_MONTH
        if (!validMonth) throw Invalid("month \"" + month.take(20) + "\" is not YYYY-MM")

        val tracks: MutableMap<String, ExportMonthTrack> = LinkedHashMap()
        val tracksElement: JsonElement? = obj["tracks"]
        if (tracksElement != null && tracksElement !is JsonNull) {
            val array: JsonArray = tracksElement as? JsonArray ?: throw Invalid("tracks is not a list")
            if (array.size > MAX_TRACKS_PER_MONTH) throw Invalid("more than $MAX_TRACKS_PER_MONTH tracks")
            for (item in array) {
                val t: JsonObject = item.asObject("track")
                val song: ExportSong = parseSong(t)
                val listened: Long = t.number("listenedMs", MAX_MS)
                val plays: Long = t.number("plays", MAX_PLAYS)
                val have: ExportMonthTrack? = tracks[song.videoId]
                tracks[song.videoId] = ExportMonthTrack(
                    videoId = song.videoId,
                    title = have?.title?.takeIf { it.isNotBlank() } ?: song.title,
                    artists = have?.artists?.takeIf { it.isNotBlank() } ?: song.artists,
                    album = have?.album ?: song.album,
                    durationMs = maxOf(have?.durationMs ?: 0L, song.durationMs),
                    artworkUrl = have?.artworkUrl ?: song.artworkUrl,
                    listenedMs = maxOf(have?.listenedMs ?: 0L, listened),
                    plays = maxOf(have?.plays ?: 0, plays.toInt()),
                )
            }
        }

        val hours: MutableList<Long> = ArrayList()
        val hoursElement: JsonElement? = obj["hours"]
        if (hoursElement == null || hoursElement is JsonNull) {
            for (i in 0 until 24) hours.add(0L)
        } else {
            val array: JsonArray = hoursElement as? JsonArray ?: throw Invalid("hours is not a list")
            if (array.size != 24) throw Invalid("hours has " + array.size + " entries, not 24")
            for (item in array) hours.add(item.asNumber("hours entry", MAX_MS))
        }

        val days: MutableMap<String, Long> = LinkedHashMap()
        val daysElement: JsonElement? = obj["days"]
        if (daysElement != null && daysElement !is JsonNull) {
            val map: JsonObject = daysElement as? JsonObject ?: throw Invalid("days is not a map")
            if (map.size > MAX_DAYS_PER_MONTH) throw Invalid("more than $MAX_DAYS_PER_MONTH days")
            for ((day, value) in map) {
                if (!dayPattern.matches(day)) throw Invalid("day \"" + day.take(20) + "\" is not YYYY-MM-DD")
                days[day] = value.asNumber("day total", MAX_MS)
            }
        }
        return ExportMonth(month, tracks.values.toList(), hours, days)
    }

    // ── Field helpers (each throws Invalid with a plain message) ─────────

    private fun JsonElement.asObject(what: String): JsonObject =
        this as? JsonObject ?: throw Invalid("$what is not an object")

    private fun JsonElement.asNumber(what: String, max: Long): Long {
        val primitive: JsonPrimitive = this as? JsonPrimitive ?: throw Invalid("$what is not a number")
        if (primitive.isString || this is JsonNull) throw Invalid("$what is not a number")
        val value: Long = primitive.longOrNull ?: throw Invalid("$what is not a whole number")
        if (value < 0L) throw Invalid("$what is negative")
        if (value > max) throw Invalid("$what is out of range")
        return value
    }

    /** Missing or null gives 0; anything else must be a whole number in 0..[max]. */
    private fun JsonObject.number(key: String, max: Long): Long {
        val element: JsonElement = this[key] ?: return 0L
        if (element is JsonNull) return 0L
        return element.asNumber(key, max)
    }

    /** Missing or null gives null; anything else must be a string of at most [max] characters. */
    private fun JsonObject.text(key: String, max: Int): String? {
        val element: JsonElement = this[key] ?: return null
        if (element is JsonNull) return null
        val primitive: JsonPrimitive = element as? JsonPrimitive ?: throw Invalid("$key is not text")
        if (!primitive.isString) throw Invalid("$key is not text")
        val value: String = primitive.content
        if (value.length > max) throw Invalid("$key is longer than $max characters")
        return value
    }

    private fun JsonObject.requiredText(key: String, max: Int): String {
        val value: String = text(key, max) ?: throw Invalid("$key is missing")
        if (value.isBlank()) throw Invalid("$key is empty")
        return value
    }
}
