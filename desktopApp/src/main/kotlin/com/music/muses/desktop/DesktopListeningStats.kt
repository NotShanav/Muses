package com.music.muses.desktop

import com.music.muses.data.model.Song
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Base64
import java.util.Locale
import java.util.prefs.Preferences

/** One track's listening inside a month. */
data class DesktopReplayEntry(
    val song: Song,
    val listenedMs: Long,
    val plays: Int,
)

/** A charted artist, album or genre — counted by name, with whatever the credit carried. */
data class DesktopRankedEntry(
    val title: String,
    val subtitle: String?,
    val artworkUrl: String?,
    val browseId: String?,
    val ms: Long,
    val plays: Int,
)

/** The stretches a Replay can cover. Months and years, because that is how the listening is kept. */
enum class DesktopReplayPeriod(val chip: String) {
    THIS_MONTH("This month"),
    THIS_YEAR("This year"),
    ALL_TIME("All time"),
    ;

    fun covers(month: String, today: LocalDate): Boolean = when (this) {
        // Anything migrated from the store that predates monthly buckets.
        THIS_MONTH -> month == YearMonth.from(today).toString()
        THIS_YEAR -> month.startsWith("${today.year}-")
        ALL_TIME -> true
    }
}

data class DesktopReplaySummary(
    val period: DesktopReplayPeriod = DesktopReplayPeriod.ALL_TIME,
    val label: String = "",
    val totalMs: Long = 0L,
    val totalPlays: Int = 0,
    val songs: List<DesktopReplayEntry> = emptyList(),
    val artists: List<DesktopRankedEntry> = emptyList(),
    val albums: List<DesktopRankedEntry> = emptyList(),
    val hourOfDay: List<Long> = List(24) { 0L },
    /** `YYYY-MM-DD` of the day with the most listening. */
    val busiestDay: String? = null,
    val busiestDayMs: Long = 0L,
    val distinctSongs: Int = 0,
    val distinctArtists: Int = 0,
    val distinctAlbums: Int = 0,
    /** The earliest month with anything in it, `YYYY-MM`. */
    val since: String? = null,
) {
    /** One track is enough: a small Replay is a small Replay, and it grows. */
    val isEmpty: Boolean get() = songs.isEmpty()

    val minutes: Long get() = totalMs / 60_000L
    val hours: Long get() = totalMs / 3_600_000L

    val peakHour: Int?
        get() = hourOfDay.withIndex().filter { it.value > 0 }.maxByOrNull { it.value }?.index
}

/**
 * What has been listened to, kept in monthly buckets so a Replay can be asked for a period.
 *
 * Mirrors Android's `ListeningStats`: per month, the tracks heard with their time and play count,
 * the hour-of-day spread, and the per-day totals that name the busiest day.
 */
object DesktopListeningStats {

    private val preferences: Preferences = Preferences.userRoot().node("com.music.muses.desktop.stats")
    private val lock = Any()

    /** A month's listening. */
    internal data class Bucket(
        val month: String,
        val tracks: MutableMap<String, DesktopReplayEntry> = LinkedHashMap(),
        val hours: LongArray = LongArray(24),
        val days: MutableMap<String, Long> = LinkedHashMap(),
    )

    fun record(song: Song, playedMs: Long, countsAsPlay: Boolean) {
        if (song.videoId.isBlank() || (playedMs <= 0L && !countsAsPlay)) return
        DesktopPlayLog.note(song, playedMs, countsAsPlay) // P16: per-play history
        val at = Instant.now().atZone(ZoneId.systemDefault())
        synchronized(lock) {
            val buckets = read().associateByTo(LinkedHashMap(), Bucket::month)
            val key = YearMonth.from(at).toString()
            val bucket = buckets.getOrPut(key) { Bucket(key) }
            val previous = bucket.tracks[song.videoId]
            bucket.tracks[song.videoId] = DesktopReplayEntry(
                song = mergeSong(previous?.song, song),
                listenedMs = (previous?.listenedMs ?: 0L) + playedMs.coerceAtLeast(0L),
                plays = (previous?.plays ?: 0) + if (countsAsPlay) 1 else 0,
            )
            val added = playedMs.coerceAtLeast(0L)
            bucket.hours[at.hour] += added
            val day = at.toLocalDate().toString()
            bucket.days[day] = (bucket.days[day] ?: 0L) + added
            write(buckets.values.toList())
        }
    }

    fun summary(period: DesktopReplayPeriod = DesktopReplayPeriod.ALL_TIME): DesktopReplaySummary =
        synchronized(lock) { summarise(read(), period, LocalDate.now()) }

    /**
     * Export hook (P13): a read-only copy of every month, oldest first. The buckets are decoded
     * fresh from the store on each call, so nothing here is shared with the live data.
     */
    internal fun snapshotMonths(): List<Bucket> =
        synchronized(lock) { read().sortedBy(Bucket::month) }

    /**
     * Import hook (P14): folds [incoming] months into the store with [mergeBuckets] and writes the
     * result once. Returns how many months changed; when none did, nothing is written, so importing
     * the same file again touches nothing.
     */
    internal fun importMonths(incoming: List<Bucket>): Int = synchronized(lock) {
        if (incoming.isEmpty()) return@synchronized 0
        val outcome: Pair<List<Bucket>, Int> = mergeBuckets(read(), incoming)
        if (outcome.second > 0) write(outcome.first)
        outcome.second
    }

    /**
     * The merge rule, apart from the store. Per month and videoId the larger `listenedMs` and the
     * larger `plays` win; hours and days take the larger value per slot; months only one side has
     * are kept. Nothing is ever removed or lowered, and merging the same months twice gives the
     * same result as merging them once. Returns the merged months and how many of them changed.
     */
    internal fun mergeBuckets(existing: List<Bucket>, incoming: List<Bucket>): Pair<List<Bucket>, Int> {
        val merged: LinkedHashMap<String, Bucket> = LinkedHashMap()
        for (bucket in existing) merged[bucket.month] = copyOfBucket(bucket)
        var changed = 0
        for (add in incoming) {
            val target: Bucket? = merged[add.month]
            if (target == null) {
                val hasContent: Boolean = add.tracks.isNotEmpty() ||
                    add.hours.any { it > 0L } || add.days.values.any { it > 0L }
                if (hasContent) {
                    merged[add.month] = copyOfBucket(add)
                    changed++
                }
                continue
            }
            var touched = false
            for ((id, entry) in add.tracks) {
                val have: DesktopReplayEntry? = target.tracks[id]
                if (have == null) {
                    target.tracks[id] = entry
                    touched = true
                } else {
                    val next = DesktopReplayEntry(
                        song = keepLocalSong(have.song, entry.song),
                        listenedMs = maxOf(have.listenedMs, entry.listenedMs),
                        plays = maxOf(have.plays, entry.plays),
                    )
                    if (next != have) {
                        target.tracks[id] = next
                        touched = true
                    }
                }
            }
            for (hour in 0 until 24) {
                if (add.hours[hour] > target.hours[hour]) {
                    target.hours[hour] = add.hours[hour]
                    touched = true
                }
            }
            for ((day, ms) in add.days) {
                if (ms > (target.days[day] ?: 0L)) {
                    target.days[day] = ms
                    touched = true
                }
            }
            if (touched) changed++
        }
        return merged.values.toList() to changed
    }

    private fun copyOfBucket(bucket: Bucket): Bucket = Bucket(
        month = bucket.month,
        tracks = LinkedHashMap(bucket.tracks),
        hours = bucket.hours.copyOf(),
        days = LinkedHashMap(bucket.days),
    )

    /** What is already stored wins; the import only fills what is blank. */
    private fun keepLocalSong(local: Song, imported: Song): Song = local.copy(
        title = local.title.ifBlank { imported.title },
        artist = local.artist.ifBlank { imported.artist },
        thumbnailUrl = local.thumbnailUrl?.takeIf { it.isNotBlank() } ?: imported.thumbnailUrl,
        durationText = local.durationText?.takeIf { it.isNotBlank() } ?: imported.durationText,
        albumName = local.albumName?.takeIf { it.isNotBlank() } ?: imported.albumName,
        albumId = local.albumId ?: imported.albumId,
    )

    /** Everything recorded, thrown away. */
    fun clear() = synchronized(lock) {
        DesktopPreferenceChunks.write(preferences, KEY_BUCKETS, "")
        DesktopPreferenceChunks.write(preferences, KEY_ENTRIES, "")
    }

    /**
     * The aggregation, apart from where the buckets came from.
     *
     * Split out so it can be checked without a store: the real one is the listener's own play
     * history, and a test that wrote to it would be rewriting what it is meant to be reporting.
     */
    internal fun summarise(
        buckets: List<Bucket>,
        period: DesktopReplayPeriod,
        today: LocalDate,
    ): DesktopReplaySummary {
        val inPeriod = buckets.filter { period.covers(it.month, today) }
        val entries = inPeriod.flatMap { it.tracks.values }
            .groupBy { it.song.videoId }
            .map { (_, plays) ->
                DesktopReplayEntry(
                    song = plays.map(DesktopReplayEntry::song).reduce { a, b -> mergeSong(a, b) },
                    listenedMs = plays.sumOf(DesktopReplayEntry::listenedMs),
                    plays = plays.sumOf(DesktopReplayEntry::plays),
                )
            }
            .filter { it.listenedMs > 0L || it.plays > 0 }

        val hours = LongArray(24)
        inPeriod.forEach { bucket -> bucket.hours.forEachIndexed { hour, ms -> hours[hour] += ms } }
        val days = LinkedHashMap<String, Long>()
        inPeriod.forEach { bucket ->
            bucket.days.forEach { (day, ms) -> days[day] = (days[day] ?: 0L) + ms }
        }
        val busiest = days.maxByOrNull { it.value }

        return DesktopReplaySummary(
            period = period,
            label = labelFor(period, today),
            totalMs = entries.sumOf(DesktopReplayEntry::listenedMs),
            totalPlays = entries.sumOf(DesktopReplayEntry::plays),
            songs = entries.sortedByDescending(DesktopReplayEntry::listenedMs),
            artists = rank(entries) { it.song.artist.ifBlank { "Unknown Artist" } },
            albums = rank(entries) { it.song.albumName?.takeIf(String::isNotBlank) ?: "Unknown Album" },
            hourOfDay = hours.toList(),
            busiestDay = busiest?.key,
            busiestDayMs = busiest?.value ?: 0L,
            distinctSongs = entries.size,
            distinctArtists = entries.map { it.song.artist.ifBlank { "Unknown Artist" } }.distinct().size,
            distinctAlbums = entries.mapNotNull { it.song.albumName?.takeIf(String::isNotBlank) }.distinct().size,
            since = buckets.map(Bucket::month).filter { it != LEGACY_MONTH }.minOrNull(),
        )
    }

    /** The credit as the lead artist, not the whole billing — a guest verse is not a chart entry. */
    internal fun primaryArtist(credit: String): String =
        credit.split(",", "&", " feat.", " ft.", " x ", " × ")
            .firstOrNull()?.trim()?.takeIf(String::isNotBlank) ?: credit.trim()

    private fun rank(
        entries: List<DesktopReplayEntry>,
        by: (DesktopReplayEntry) -> String,
    ): List<DesktopRankedEntry> = entries
        .groupBy(by)
        .map { (name, plays) ->
            val lead = plays.maxByOrNull(DesktopReplayEntry::listenedMs)?.song
            DesktopRankedEntry(
                title = name,
                subtitle = null,
                artworkUrl = lead?.thumbnailUrl,
                browseId = null,
                ms = plays.sumOf(DesktopReplayEntry::listenedMs),
                plays = plays.sumOf(DesktopReplayEntry::plays),
            )
        }
        .sortedByDescending(DesktopRankedEntry::ms)

    private fun labelFor(period: DesktopReplayPeriod, today: LocalDate): String = when (period) {
        DesktopReplayPeriod.THIS_MONTH ->
            today.month.name.lowercase(Locale.ROOT).replaceFirstChar(Char::uppercase)
        DesktopReplayPeriod.THIS_YEAR -> today.year.toString()
        DesktopReplayPeriod.ALL_TIME -> "All time"
    }

    internal fun mergeSong(old: Song?, current: Song): Song = old?.copy(
        title = current.title.ifBlank { old.title },
        artist = current.artist.ifBlank { old.artist },
        thumbnailUrl = current.thumbnailUrl ?: old.thumbnailUrl,
        albumId = current.albumId ?: old.albumId,
        albumName = current.albumName ?: old.albumName,
    ) ?: current

    // ── Storage ──────────────────────────────────────────────────────────

    private fun read(): List<Bucket> {
        val stored = DesktopPreferenceChunks.read(preferences, KEY_BUCKETS).orEmpty()
        val buckets = stored.lineSequence()
            .filter(String::isNotBlank)
            .mapNotNull(::decodeBucketLine)
            .fold(LinkedHashMap<String, Bucket>()) { acc, (month, line) ->
                acc.getOrPut(month) { Bucket(month) }.also { applyLine(it, line) }
                acc
            }
        if (buckets.isNotEmpty()) return buckets.values.toList()
        return migrateLegacy()
    }

    /**
     * The flat, undated store this replaced.
     *
     * There is no month to file those plays under, so they go to a bucket no dated period matches:
     * counting them as this month's listening would be a straight invention.
     */
    private fun migrateLegacy(): List<Bucket> {
        val legacy = DesktopPreferenceChunks.read(preferences, KEY_ENTRIES).orEmpty()
            .lineSequence()
            .filter(String::isNotBlank)
            .mapNotNull(::decodeLegacy)
            .toList()
        if (legacy.isEmpty()) return emptyList()
        val bucket = Bucket(LEGACY_MONTH)
        legacy.forEach { bucket.tracks[it.song.videoId] = it }
        return listOf(bucket)
    }

    private fun write(buckets: List<Bucket>) {
        val text = buildString {
            buckets.forEach { bucket ->
                bucket.tracks.values.forEach { entry ->
                    append(encodeTrack(bucket.month, entry)).append('\n')
                }
                bucket.hours.forEachIndexed { hour, ms ->
                    if (ms > 0L) append(encodeHour(bucket.month, hour, ms)).append('\n')
                }
                bucket.days.forEach { (day, ms) ->
                    if (ms > 0L) append(encodeDay(bucket.month, day, ms)).append('\n')
                }
            }
        }
        DesktopPreferenceChunks.write(preferences, KEY_BUCKETS, text)
    }

    private fun decodeBucketLine(value: String): Pair<String, List<String>>? {
        val fields = value.split('|').map(::decodeField)
        val month = fields.getOrNull(0)?.takeIf(String::isNotBlank) ?: return null
        return month to fields
    }

    private fun applyLine(bucket: Bucket, fields: List<String>) {
        when (fields.getOrNull(1)) {
            ROW_TRACK -> {
                val id = fields.getOrNull(2)?.takeIf(String::isNotBlank) ?: return
                bucket.tracks[id] = DesktopReplayEntry(
                    song = Song(
                        videoId = id,
                        title = fields.getOrElse(3) { "" },
                        artist = fields.getOrElse(4) { "" },
                        thumbnailUrl = fields.getOrElse(5) { "" }.ifBlank { null },
                        albumName = fields.getOrElse(6) { "" }.ifBlank { null },
                        albumId = fields.getOrElse(7) { "" }.ifBlank { null },
                        durationText = fields.getOrElse(8) { "" }.ifBlank { null },
                    ),
                    listenedMs = fields.getOrElse(9) { "" }.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                    plays = fields.getOrElse(10) { "" }.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                )
            }
            ROW_HOUR -> {
                val hour = fields.getOrNull(2)?.toIntOrNull()?.takeIf { it in 0..23 } ?: return
                bucket.hours[hour] = fields.getOrNull(3)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            }
            ROW_DAY -> {
                val day = fields.getOrNull(2)?.takeIf(String::isNotBlank) ?: return
                bucket.days[day] = fields.getOrNull(3)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            }
        }
    }

    private fun encodeTrack(month: String, entry: DesktopReplayEntry) = listOf(
        month,
        ROW_TRACK,
        entry.song.videoId,
        entry.song.title,
        entry.song.artist,
        entry.song.thumbnailUrl.orEmpty(),
        entry.song.albumName.orEmpty(),
        entry.song.albumId.orEmpty(),
        entry.song.durationText.orEmpty(),
        entry.listenedMs.toString(),
        entry.plays.toString(),
    ).joinToString("|", transform = ::encodeField)

    private fun encodeHour(month: String, hour: Int, ms: Long) =
        listOf(month, ROW_HOUR, hour.toString(), ms.toString()).joinToString("|", transform = ::encodeField)

    private fun encodeDay(month: String, day: String, ms: Long) =
        listOf(month, ROW_DAY, day, ms.toString()).joinToString("|", transform = ::encodeField)

    private fun decodeLegacy(value: String): DesktopReplayEntry? {
        val fields = value.split('|').map(::decodeField)
        if (fields.size < 9 || fields[0].isBlank()) return null
        return DesktopReplayEntry(
            song = Song(
                videoId = fields[0],
                title = fields[1],
                artist = fields[2],
                thumbnailUrl = fields[3].ifBlank { null },
                albumName = fields[4].ifBlank { null },
                albumId = fields[5].ifBlank { null },
                durationText = fields[6].ifBlank { null },
            ),
            listenedMs = fields[7].toLongOrNull()?.coerceAtLeast(0L) ?: return null,
            plays = fields[8].toIntOrNull()?.coerceAtLeast(0) ?: return null,
        )
    }

    private fun encodeField(value: String): String = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(value.toByteArray(StandardCharsets.UTF_8))

    private fun decodeField(value: String): String = runCatching {
        String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8)
    }.getOrDefault("")

    /** Plays carried over from the undated store; no dated period matches it. */
    internal const val LEGACY_MONTH = "0000-00"

    private const val ROW_TRACK = "t"
    private const val ROW_HOUR = "h"
    private const val ROW_DAY = "d"
    private const val KEY_BUCKETS = "buckets"
    private const val KEY_ENTRIES = "entries"
}
