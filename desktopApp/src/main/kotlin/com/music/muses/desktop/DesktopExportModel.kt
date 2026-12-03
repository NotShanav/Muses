package com.music.muses.desktop

import com.music.muses.data.model.SearchHistoryEntity
import com.music.muses.data.model.Song
import kotlinx.serialization.Serializable

/** Constants of the `muses.export` format. See `docs/EXPORT_FORMAT.md`. */
internal object DesktopExportFormat {
    const val SCHEMA: String = "muses.export"
    const val VERSION: Int = 1
    const val APP_NAME: String = "Muses"

    /** Plays carried over from the old undated store; same value as `DesktopListeningStats.LEGACY_MONTH`. */
    const val UNDATED_MONTH: String = "0000-00"
}

@Serializable
internal data class ExportApp(
    val name: String = "",
    val version: String = "",
)

/** A track without listening numbers (history rows). */
@Serializable
internal data class ExportSong(
    val videoId: String,
    val title: String = "",
    val artists: String = "",
    val album: String? = null,
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
)

/** A track inside a month. */
@Serializable
internal data class ExportMonthTrack(
    val videoId: String,
    val title: String = "",
    val artists: String = "",
    val album: String? = null,
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val listenedMs: Long = 0L,
    val plays: Int = 0,
)

@Serializable
internal data class ExportMonth(
    val month: String,
    val tracks: List<ExportMonthTrack> = emptyList(),
    val hours: List<Long> = emptyList(),
    val days: Map<String, Long> = emptyMap(),
)

@Serializable
internal data class ExportHistory(
    val local: List<ExportSong> = emptyList(),
    val account: List<ExportSong> = emptyList(),
)

@Serializable
internal data class ExportSearch(
    val id: String,
    val title: String = "",
    val subtitle: String = "",
    val artworkUrl: String? = null,
    val entityType: String = "TRACK",
    val timestamp: Long = 0L,
)

@Serializable
internal data class ExportSections(
    val listeningMonths: List<ExportMonth> = emptyList(),
    val history: ExportHistory = ExportHistory(),
    val searches: List<ExportSearch> = emptyList(),
)

@Serializable
internal data class ExportDocument(
    val schema: String = "",
    val version: Int = 0,
    val exportedAt: String = "",
    val app: ExportApp = ExportApp(),
    val sections: ExportSections = ExportSections(),
)

/** Conversions between the app's own types and the export model. Pure, no storage. */
internal object DesktopExportMapping {

    /** "3:45" or "1:02:03" to milliseconds; 0 when blank or not a duration. */
    fun durationTextToMs(text: String?): Long {
        if (text.isNullOrBlank()) return 0L
        val parts: List<String> = text.trim().split(':')
        if (parts.size !in 2..3) return 0L
        var seconds: Long = 0L
        for (part in parts) {
            val value: Long = part.trim().toLongOrNull() ?: return 0L
            if (value < 0L) return 0L
            seconds = seconds * 60L + value
        }
        return seconds * 1000L
    }

    /** Milliseconds to "m:ss" or "h:mm:ss"; null for 0 or less. */
    fun msToDurationText(ms: Long): String? {
        if (ms <= 0L) return null
        val total: Long = ms / 1000L
        val hours: Long = total / 3600L
        val minutes: Long = (total % 3600L) / 60L
        val seconds: Long = total % 60L
        val ss: String = seconds.toString().padStart(2, '0')
        return if (hours > 0L) {
            hours.toString() + ":" + minutes.toString().padStart(2, '0') + ":" + ss
        } else {
            minutes.toString() + ":" + ss
        }
    }

    fun exportSong(song: Song): ExportSong = ExportSong(
        videoId = song.videoId,
        title = song.title,
        artists = song.artist,
        album = song.albumName?.takeIf { it.isNotBlank() },
        durationMs = durationTextToMs(song.durationText),
        artworkUrl = song.thumbnailUrl?.takeIf { it.isNotBlank() },
    )

    fun songOf(row: ExportSong): Song = Song(
        videoId = row.videoId,
        title = row.title,
        artist = row.artists,
        thumbnailUrl = row.artworkUrl,
        durationText = msToDurationText(row.durationMs),
        albumName = row.album,
    )

    fun exportMonth(bucket: DesktopListeningStats.Bucket): ExportMonth {
        val tracks: List<ExportMonthTrack> = bucket.tracks.values.map { entry: DesktopReplayEntry ->
            ExportMonthTrack(
                videoId = entry.song.videoId,
                title = entry.song.title,
                artists = entry.song.artist,
                album = entry.song.albumName?.takeIf { it.isNotBlank() },
                durationMs = durationTextToMs(entry.song.durationText),
                artworkUrl = entry.song.thumbnailUrl?.takeIf { it.isNotBlank() },
                listenedMs = entry.listenedMs,
                plays = entry.plays,
            )
        }
        val days: Map<String, Long> = bucket.days.filter { it.value > 0L }
        return ExportMonth(
            month = bucket.month,
            tracks = tracks,
            hours = bucket.hours.toList(),
            days = days,
        )
    }

    fun bucketOf(month: ExportMonth): DesktopListeningStats.Bucket {
        val bucket = DesktopListeningStats.Bucket(month.month)
        for (track in month.tracks) {
            val song: Song = songOf(
                ExportSong(track.videoId, track.title, track.artists, track.album, track.durationMs, track.artworkUrl),
            )
            val have: DesktopReplayEntry? = bucket.tracks[track.videoId]
            bucket.tracks[track.videoId] = DesktopReplayEntry(
                song = song,
                listenedMs = maxOf(have?.listenedMs ?: 0L, track.listenedMs),
                plays = maxOf(have?.plays ?: 0, track.plays),
            )
        }
        month.hours.take(24).forEachIndexed { hour: Int, ms: Long -> bucket.hours[hour] = ms }
        for ((day, ms) in month.days) bucket.days[day] = ms
        return bucket
    }

    fun exportSearch(entity: SearchHistoryEntity): ExportSearch = ExportSearch(
        id = entity.id,
        title = entity.title,
        subtitle = entity.subtitle,
        artworkUrl = entity.artworkUrl,
        entityType = entity.entityType.name,
        timestamp = entity.timestamp,
    )
}
