package com.music.muses.desktop

import com.music.muses.data.model.SearchHistoryEntity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import java.io.BufferedWriter
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.Writer
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.zip.GZIPOutputStream

/** Where each export section comes from. Tests hand in fakes; the app hands in [DesktopLiveExportSource]. */
internal interface ExportSource {
    fun listeningMonths(): List<ExportMonth> = emptyList()
    fun localHistory(): List<ExportSong> = emptyList()
    fun accountHistory(): List<ExportSong> = emptyList()
    fun searches(): List<ExportSearch> = emptyList()

    /** The per-play log (P16) as a ready JSON array, or null when there is none. */
    fun events(): JsonArray? = null
}

/** The real data of this computer. Read-only. */
internal class DesktopLiveExportSource : ExportSource {

    override fun listeningMonths(): List<ExportMonth> =
        DesktopListeningStats.snapshotMonths().map { DesktopExportMapping.exportMonth(it) }

    override fun localHistory(): List<ExportSong> =
        DesktopPersistence().history().map { DesktopExportMapping.exportSong(it) }

    // The signed-in account's history lives on YouTube's side; nothing is kept here to export.
    override fun accountHistory(): List<ExportSong> = emptyList()

    override fun searches(): List<ExportSearch> {
        val recent: List<SearchHistoryEntity> = DesktopSearchHistory.recent.value
        return recent.map { DesktopExportMapping.exportSearch(it) }
    }

    override fun events(): JsonArray? = runCatching { DesktopPlayLogExport.section() }.getOrNull()
}

/**
 * Writes the `muses.export` format (see docs/EXPORT_FORMAT.md) as streaming JSON: one record at a
 * time goes to the writer, so the file is never built as one big string.
 */
internal object DesktopExporter {

    /**
     * Writes [source] to [out]. The caller owns [out] and closes it; this flushes (and, for gzip,
     * finishes the compressed stream) but does not close.
     */
    fun export(
        source: ExportSource,
        out: OutputStream,
        gzip: Boolean,
        now: Instant = Instant.now(),
        appVersion: String = System.getProperty("muses.version") ?: "1.0.0",
    ) {
        val target: OutputStream = if (gzip) GZIPOutputStream(out) else out
        val writer = BufferedWriter(OutputStreamWriter(target, StandardCharsets.UTF_8), 64 * 1024)
        writeDocument(writer, source, now, appVersion)
        writer.flush()
        if (target is GZIPOutputStream) target.finish() else out.flush()
    }

    private fun q(value: String): String = JsonPrimitive(value).toString()

    private fun nonNegative(value: Long): Long = if (value < 0L) 0L else value

    private fun writeDocument(w: Writer, source: ExportSource, now: Instant, appVersion: String) {
        w.write("{\n")
        w.write("\"schema\":" + q(DesktopExportFormat.SCHEMA) + ",\n")
        w.write("\"version\":" + DesktopExportFormat.VERSION + ",\n")
        w.write("\"exportedAt\":" + q(now.truncatedTo(ChronoUnit.SECONDS).toString()) + ",\n")
        w.write("\"app\":{\"name\":" + q(DesktopExportFormat.APP_NAME) + ",\"version\":" + q(appVersion) + "},\n")
        w.write("\"sections\":{\n")

        w.write("\"listeningMonths\":[")
        val months: List<ExportMonth> = source.listeningMonths()
        months.forEachIndexed { index: Int, month: ExportMonth ->
            if (index > 0) w.write(",")
            w.write("\n")
            writeMonth(w, month)
        }
        w.write("\n],\n")

        w.write("\"history\":{\n")
        w.write("\"local\":")
        writeSongs(w, source.localHistory())
        w.write(",\n\"account\":")
        writeSongs(w, source.accountHistory())
        w.write("\n},\n")

        w.write("\"searches\":[")
        val searches: List<ExportSearch> = source.searches()
        searches.forEachIndexed { index: Int, row: ExportSearch ->
            if (index > 0) w.write(",")
            w.write("\n")
            w.write(
                "{\"id\":" + q(row.id) +
                    ",\"title\":" + q(row.title) +
                    ",\"subtitle\":" + q(row.subtitle) +
                    ",\"artworkUrl\":" + (if (row.artworkUrl == null) "null" else q(row.artworkUrl)) +
                    ",\"entityType\":" + q(row.entityType) +
                    ",\"timestamp\":" + nonNegative(row.timestamp) + "}",
            )
        }
        w.write("\n]")

        // EVENTS P16 hook: the per-play log, written only when it holds something.
        val events: JsonArray? = source.events()
        if (events != null && events.isNotEmpty()) {
            w.write(",\n\"events\":")
            w.write(events.toString())
        }
        w.write("\n")

        w.write("}\n}\n")
    }

    private fun writeSongs(w: Writer, songs: List<ExportSong>) {
        w.write("[")
        songs.forEachIndexed { index: Int, song: ExportSong ->
            if (index > 0) w.write(",")
            w.write("\n")
            w.write("{" + songFields(song.videoId, song.title, song.artists, song.album, song.durationMs, song.artworkUrl) + "}")
        }
        w.write("\n]")
    }

    private fun songFields(
        videoId: String,
        title: String,
        artists: String,
        album: String?,
        durationMs: Long,
        artworkUrl: String?,
    ): String {
        val sb = StringBuilder()
        sb.append("\"videoId\":").append(q(videoId))
        sb.append(",\"title\":").append(q(title))
        sb.append(",\"artists\":").append(q(artists))
        if (album != null) sb.append(",\"album\":").append(q(album))
        sb.append(",\"durationMs\":").append(nonNegative(durationMs))
        if (artworkUrl != null) sb.append(",\"artworkUrl\":").append(q(artworkUrl))
        return sb.toString()
    }

    private fun writeMonth(w: Writer, month: ExportMonth) {
        w.write("{\"month\":" + q(month.month) + ",\"tracks\":[")
        month.tracks.forEachIndexed { index: Int, track: ExportMonthTrack ->
            if (index > 0) w.write(",")
            w.write("\n")
            w.write(
                "{" + songFields(track.videoId, track.title, track.artists, track.album, track.durationMs, track.artworkUrl) +
                    ",\"listenedMs\":" + nonNegative(track.listenedMs) +
                    ",\"plays\":" + (if (track.plays < 0) 0 else track.plays) + "}",
            )
        }
        w.write("],\"hours\":[")
        for (hour in 0 until 24) {
            if (hour > 0) w.write(",")
            w.write(nonNegative(month.hours.getOrElse(hour) { 0L }).toString())
        }
        w.write("],\"days\":{")
        var first = true
        for ((day, ms) in month.days) {
            if (!first) w.write(",")
            first = false
            w.write(q(day) + ":" + nonNegative(ms))
        }
        w.write("}}")
    }
}
