package com.music.muses.desktop

import com.music.muses.data.model.Song
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardOpenOption
import java.util.Timer
import java.util.TimerTask
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * One play, as written to `plays.jsonl`.
 *
 * Only these fields are logged. No search text, no account, no stream URL.
 */
internal data class DesktopPlayEvent(
    /** Epoch ms when the play started (approximate: first sample minus its delta). */
    val t: Long,
    val id: String,
    val title: String,
    val artists: List<String>,
    val album: String?,
    /** Track length in ms, 0 when unknown. */
    val durMs: Long,
    val playedMs: Long,
    /** True when the play reached the "counts as a play" threshold. False is a skip. */
    val counted: Boolean,
    val src: String,
) {
    /** The union key used by the exporter and importer. */
    val key: String get() = "$t|$id"
}

/**
 * Turns the 5 s listening samples into one event per play.
 *
 * [DesktopListeningStats.record] is called every few seconds with a small delta, so a play is only
 * known to be over when another track arrives, when nothing has been heard for [gapMs], or when
 * [flushAll] is called. Pure apart from [clock] and [sink], so it is tested without a file.
 */
internal class DesktopPlayAccumulator(
    private val clock: () -> Long,
    private val gapMs: Long,
    private val sink: (DesktopPlayEvent) -> Unit,
) {
    private class Pending(
        val startedAt: Long,
        var song: Song,
        var playedMs: Long,
        var counted: Boolean,
        var lastAt: Long,
    )

    private val lock = Any()
    private var pending: Pending? = null

    fun note(song: Song, playedMs: Long, counted: Boolean) {
        synchronized(lock) {
            val now: Long = clock()
            val current: Pending? = pending
            if (current != null) {
                val otherTrack: Boolean = current.song.videoId != song.videoId
                val silent: Boolean = now - current.lastAt > gapMs
                // A second "counted" for the same track can only be a new play of it.
                val again: Boolean = current.counted && counted
                if (otherTrack || silent || again) {
                    emit(current)
                    pending = null
                }
            }
            val added: Long = playedMs.coerceAtLeast(0L)
            val target: Pending = pending ?: Pending(
                startedAt = now - added,
                song = song,
                playedMs = 0L,
                counted = false,
                lastAt = now,
            ).also { pending = it }
            target.song = DesktopListeningStats.mergeSong(target.song, song)
            target.playedMs += added
            if (counted) target.counted = true
            target.lastAt = now
        }
    }

    /** Ends the pending play if nothing has been heard for the gap. */
    fun flushIdle() {
        synchronized(lock) {
            val current: Pending = pending ?: return
            if (clock() - current.lastAt > gapMs) {
                emit(current)
                pending = null
            }
        }
    }

    /** Ends the pending play now (app exit). */
    fun flushAll() {
        synchronized(lock) {
            val current: Pending = pending ?: return
            emit(current)
            pending = null
        }
    }

    private fun emit(p: Pending) {
        val event = DesktopPlayEvent(
            t = p.startedAt,
            id = p.song.videoId,
            title = p.song.title,
            artists = DesktopPlayLog.splitArtists(p.song.artist),
            album = p.song.albumName?.takeIf(String::isNotBlank),
            durMs = DesktopPlayLog.parseDurationMs(p.song.durationText),
            playedMs = p.playedMs,
            counted = p.counted,
            src = DesktopPlayLog.SRC_DESKTOP,
        )
        try {
            sink(event)
        } catch (_: Exception) {
            // Never into playback.
        }
    }
}

/**
 * Append-only per-play history: `plays.jsonl` in the app data folder, one JSON object per line.
 *
 * The monthly totals in [DesktopListeningStats] stay as they are; this is the log that "every play
 * from the start" can be exported from. Nothing here ever throws into playback.
 */
internal object DesktopPlayLog {

    const val SRC_DESKTOP: String = "desktop"
    private const val FILE_NAME: String = "plays.jsonl"

    /** A pause longer than this ends the play; the next sample starts a new one. */
    private const val GAP_MS: Long = 30_000L
    private const val IDLE_CHECK_MS: Long = 10_000L

    private val json: Json = Json { ignoreUnknownKeys = true }
    private val writeLock = Any()

    /** Same data root as the voice files and the migration: LOCALAPPDATA\Muses or XDG_DATA_HOME/muses. */
    fun logFile(
        env: (String) -> String? = System::getenv,
        home: String = System.getProperty("user.home").orEmpty(),
        windows: Boolean = DesktopPlatform.isWindows,
    ): Path {
        val root: Path = if (windows) {
            env("LOCALAPPDATA")?.takeIf { it.isNotBlank() }?.let(Paths::get)
                ?: Paths.get(home, "AppData", "Local")
        } else {
            env("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(Paths::get)
                ?: Paths.get(home, ".local", "share")
        }
        return root.resolve(if (windows) "Muses" else "muses").resolve(FILE_NAME)
    }

    private val accumulator: DesktopPlayAccumulator by lazy {
        val acc = DesktopPlayAccumulator(System::currentTimeMillis, GAP_MS) { append(it) }
        try {
            val timer = Timer("muses-playlog", true)
            timer.scheduleAtFixedRate(object : TimerTask() {
                override fun run() {
                    try {
                        acc.flushIdle()
                    } catch (_: Exception) {
                    }
                }
            }, IDLE_CHECK_MS, IDLE_CHECK_MS)
            Runtime.getRuntime().addShutdownHook(Thread {
                try {
                    acc.flushAll()
                } catch (_: Exception) {
                }
            })
        } catch (_: Exception) {
            // Without the timer the play is still written when the next one starts.
        }
        acc
    }

    /** The one call [DesktopListeningStats.record] makes. */
    fun note(song: Song, playedMs: Long, counted: Boolean) {
        try {
            accumulator.note(song, playedMs, counted)
        } catch (_: Exception) {
        }
    }

    /** Writes one event. Thread-safe, one write per line, never throws. */
    fun append(event: DesktopPlayEvent, file: Path = logFile()) {
        try {
            val line: ByteArray = (encode(event) + "\n").toByteArray(StandardCharsets.UTF_8)
            synchronized(writeLock) {
                file.parent?.let { Files.createDirectories(it) }
                val prefix: ByteArray = if (endsMidLine(file)) "\n".toByteArray(StandardCharsets.UTF_8) else ByteArray(0)
                // One write call and the stream is closed after it: the line is on disk when this returns.
                Files.write(file, prefix + line, StandardOpenOption.CREATE, StandardOpenOption.APPEND)
            }
        } catch (_: Exception) {
        }
    }

    /** True when the file's last byte is not a newline, i.e. a half-written line is waiting. */
    private fun endsMidLine(file: Path): Boolean {
        if (!Files.isRegularFile(file)) return false
        RandomAccessFile(file.toFile(), "r").use { raf ->
            val length: Long = raf.length()
            if (length == 0L) return false
            raf.seek(length - 1L)
            return raf.read() != '\n'.code
        }
    }

    /**
     * Streams the log, one event at a time. A line that does not decode (a half-written last line,
     * or damage anywhere) is skipped. Returns how many lines were skipped.
     */
    fun read(file: Path = logFile(), onEvent: (DesktopPlayEvent) -> Unit): Int {
        if (!Files.isRegularFile(file)) return 0
        var skipped = 0
        try {
            Files.newBufferedReader(file, StandardCharsets.UTF_8).use { reader ->
                while (true) {
                    val line: String = reader.readLine() ?: break
                    if (line.isBlank()) continue
                    val event: DesktopPlayEvent? = decode(line)
                    if (event == null) skipped++ else onEvent(event)
                }
            }
        } catch (_: Exception) {
            // An unreadable tail (bad bytes) ends the stream; what was read stands.
        }
        return skipped
    }

    // ── Line format ──────────────────────────────────────────────────────

    fun encode(event: DesktopPlayEvent): String = buildJsonObject {
        put("t", event.t)
        put("id", event.id)
        put("title", event.title)
        put("artists", buildJsonArray { event.artists.forEach { add(it) } })
        put("album", event.album)
        put("durMs", event.durMs)
        put("playedMs", event.playedMs)
        put("counted", event.counted)
        put("src", event.src)
    }.toString()

    fun decode(line: String): DesktopPlayEvent? {
        try {
            val o = json.parseToJsonElement(line).jsonObject
            val t: Long = o["t"]?.jsonPrimitive?.longOrNull ?: return null
            val id: String = o["id"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank) ?: return null
            val artists: List<String> = (o["artists"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()
            return DesktopPlayEvent(
                t = t,
                id = id,
                title = o["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                artists = artists,
                album = o["album"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank),
                durMs = o["durMs"]?.jsonPrimitive?.longOrNull ?: 0L,
                playedMs = o["playedMs"]?.jsonPrimitive?.longOrNull ?: 0L,
                counted = o["counted"]?.jsonPrimitive?.booleanOrNull ?: false,
                src = o["src"]?.jsonPrimitive?.contentOrNull ?: SRC_DESKTOP,
            )
        } catch (_: Exception) {
            return null
        }
    }

    /** "3:45" or "1:02:03" to ms; 0 when absent or unreadable. */
    fun parseDurationMs(text: String?): Long {
        if (text.isNullOrBlank()) return 0L
        val parts: List<Long> = text.trim().split(':').map { it.trim().toLongOrNull() ?: return 0L }
        if (parts.isEmpty() || parts.size > 3 || parts.any { it < 0L }) return 0L
        var seconds = 0L
        for (part in parts) seconds = seconds * 60L + part
        return seconds * 1_000L
    }

    /** The credit as a list of names: split on commas and " & ". Blank credit gives an empty list. */
    fun splitArtists(credit: String): List<String> =
        credit.split(",", " & ").map(String::trim).filter(String::isNotBlank)
}
