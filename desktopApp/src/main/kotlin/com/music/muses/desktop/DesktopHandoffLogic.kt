package com.music.muses.desktop

import com.music.muses.data.model.Song
import com.music.muses.data.model.durationMillis
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs

/*
 * HANDOFF H1: the pure part of "Cross-device sync (experimental)". A small separate Android app
 * (Muses Handler) reports what its media session is playing; Muses on the computer can then pick
 * the same track up at the same second. Nothing in this file touches a socket, a window or the
 * player, so all of it is unit-tested.
 *
 * Clock model: the phone stamps everything with its own monotonic clock (SystemClock.elapsedRealtime).
 * [HandoffSnapshot.offsetMs] is "computer wall clock minus phone clock", so a phone timestamp `t`
 * is `t + offsetMs` on this computer. That keeps the sync maths independent of either device's
 * date and time settings.
 */

internal data class HandoffSnapshot(
    val deviceId: String,
    val deviceName: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    /** True only while the phone's session is in the playing state. */
    val playing: Boolean,
    /** Where the phone's playhead was at [positionAtElapsedMs]. */
    val positionMs: Long,
    /** Phone clock reading that [positionMs] belongs to (the session's last position update). */
    val positionAtElapsedMs: Long,
    val speed: Float,
    val sourceApp: String,
    /** Phone clock reading when this snapshot was sent. */
    val sentAtElapsedMs: Long,
    /** Computer wall clock minus phone clock, at the moment this snapshot arrived. */
    val offsetMs: Long,
    /** Computer wall clock when this snapshot arrived. */
    val receivedAtWallMs: Long,
    val seq: Long,
    /** False when the phone's player reports no position; then the runtime can only be matched, not the second. */
    val positionKnown: Boolean = true,
) {
    val hasTrack: Boolean get() = title.isNotBlank()

    /** Where the phone's playhead is at the computer wall-clock instant [nowWallMs]. */
    fun livePositionMs(nowWallMs: Long): Long {
        if (!positionKnown) return 0L
        val base = if (playing) {
            val nowPhone = nowWallMs - offsetMs
            val travelled = ((nowPhone - positionAtElapsedMs) * speed.coerceIn(0.1f, 4f)).toLong()
            positionMs + travelled.coerceAtLeast(0L)
        } else {
            positionMs
        }
        val clamped = base.coerceAtLeast(0L)
        return if (durationMs > 0L) clamped.coerceAtMost(durationMs) else clamped
    }
}

internal object HandoffLogic {

    const val PROTOCOL = 2
    const val MAX_TEXT = 300
    const val STALE_AFTER_MS = 30 * 60_000L
    const val DEFAULT_LOAD_MS = 1_500L
    const val MIN_LOAD_MS = 200L
    const val MAX_LOAD_MS = 8_000L

    /** Drift (ms) between where the phone is and where the computer is that is still "in sync". */
    const val DRIFT_TOLERANCE_MS = 250L

    /** A seek takes a moment to land, so aim slightly ahead of where the phone is. */
    const val SEEK_LEAD_MS = 120L

    private val json = Json { ignoreUnknownKeys = true; isLenient = false }

    /**
     * Reads a snapshot the phone sent. [phoneOffsetMs] is the offset the phone measured with its
     * own ping (computer minus phone); when it sent none, the arrival time stands in for it, which
     * is wrong only by the one-way latency of the network (a few milliseconds on Wi-Fi).
     */
    fun parseSnapshot(body: String, receivedAtWallMs: Long, deviceName: String): HandoffSnapshot? {
        val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val protocol = obj.long("v") ?: return null
        if (protocol != PROTOCOL.toLong()) return null
        val sentAt = obj.long("sentAtElapsedMs") ?: return null
        val offset = obj.long("offsetMs") ?: (receivedAtWallMs - sentAt)
        return HandoffSnapshot(
            deviceId = obj.text("deviceId").ifBlank { "phone" },
            deviceName = deviceName.take(MAX_TEXT),
            title = obj.text("title"),
            artist = obj.text("artist"),
            album = obj.text("album"),
            durationMs = (obj.long("durationMs") ?: 0L).coerceAtLeast(0L),
            playing = obj.bool("playing"),
            positionMs = (obj.long("positionMs") ?: 0L).coerceAtLeast(0L),
            positionAtElapsedMs = obj.long("positionAtElapsedMs") ?: sentAt,
            speed = (obj.double("speed") ?: 1.0).toFloat().takeIf { it > 0f } ?: 1f,
            sourceApp = obj.text("sourceApp"),
            sentAtElapsedMs = sentAt,
            offsetMs = offset,
            receivedAtWallMs = receivedAtWallMs,
            seq = obj.long("seq") ?: 0L,
            positionKnown = obj["positionKnown"]?.let { (it as? JsonPrimitive)?.booleanOrNull } ?: true,
        )
    }

    /** What the person is told when there is nothing to continue; null when there is. */
    fun problemWith(snapshot: HandoffSnapshot?, nowWallMs: Long): String? = when {
        snapshot == null -> "No phone has reported anything yet."
        !snapshot.hasTrack -> "Nothing is playing on ${snapshot.deviceName.ifBlank { "the phone" }}."
        nowWallMs - snapshot.receivedAtWallMs > STALE_AFTER_MS ->
            "The last update from ${snapshot.deviceName.ifBlank { "the phone" }} is too old. Play something on the phone first."
        else -> null
    }

    /**
     * Where to start the computer's decoder so that, once it has loaded, it is where the phone
     * will be: the phone's position a moment from now. [loadMs] is how long a load usually takes.
     */
    fun startPositionMs(snapshot: HandoffSnapshot, nowWallMs: Long, loadMs: Long): Long {
        val ahead = if (snapshot.playing) loadMs.coerceIn(MIN_LOAD_MS, MAX_LOAD_MS) else 0L
        return snapshot.livePositionMs(nowWallMs + ahead)
    }

    /**
     * After the computer started playing: the position to seek to when it has drifted from the
     * phone by more than the tolerance, or null when it is close enough (or the phone is paused,
     * where there is nothing to keep in step with).
     *
     * [actualMs] is where the computer's player is at wall-clock [nowWallMs].
     */
    fun correctionMs(snapshot: HandoffSnapshot, actualMs: Long, nowWallMs: Long): Long? {
        if (!snapshot.playing || !snapshot.positionKnown) return null
        val expected = snapshot.livePositionMs(nowWallMs)
        if (abs(expected - actualMs) <= DRIFT_TOLERANCE_MS) return null
        val target = expected + SEEK_LEAD_MS
        return if (snapshot.durationMs > 0L) target.coerceAtMost(snapshot.durationMs) else target
    }

    /** Smooths the measured load time so one slow load does not decide the next handoff. */
    fun nextLoadEstimateMs(previous: Long, measured: Long): Long {
        val clampedPrev = previous.coerceIn(MIN_LOAD_MS, MAX_LOAD_MS)
        val clampedMeasured = measured.coerceIn(MIN_LOAD_MS, MAX_LOAD_MS)
        return ((clampedPrev * 2 + clampedMeasured) / 3).coerceIn(MIN_LOAD_MS, MAX_LOAD_MS)
    }

    /** The search to run for this track. Notification titles are messy, so the matcher cleans them. */
    fun queries(snapshot: HandoffSnapshot): List<String> =
        DesktopTrackMatcher.queries(targetSong(snapshot))

    /** The phone's track written as a [Song], only so the matcher can compare it with candidates. */
    fun targetSong(snapshot: HandoffSnapshot): Song = Song(
        videoId = "",
        title = snapshot.title,
        artist = snapshot.artist,
        thumbnailUrl = null,
        durationText = durationText(snapshot.durationMs),
    )

    /**
     * Picks the catalogue row for the phone's track. In order: the matcher's best row (same title
     * and artist, same version); else a row whose title and runtime both agree; else, when the
     * phone gave no runtime, the first row. A wrong guess on a runtime alone is worse than asking
     * the person to search, so a row with a runtime that disagrees is never picked by the last rule.
     */
    fun pick(candidates: List<Song>, snapshot: HandoffSnapshot): Song? {
        if (candidates.isEmpty()) return null
        val target = targetSong(snapshot)
        DesktopTrackMatcher.best(candidates, target)?.let { return it }
        val wantedTitle = DesktopTrackMatcher.searchableTitle(snapshot.title, snapshot.artist)
        val phoneKnowsRuntime = snapshot.durationMs > 0L
        val byTitleAndRuntime = candidates.firstOrNull { song ->
            val sameTitle = DesktopTrackMatcher.searchableTitle(song.title, song.artist)
                .equals(wantedTitle, ignoreCase = true)
            sameTitle && (!phoneKnowsRuntime || DesktopTrackMatcher.withinSeconds(song, target, 3))
        }
        if (byTitleAndRuntime != null) return byTitleAndRuntime
        if (!phoneKnowsRuntime) return candidates.firstOrNull()
        return candidates.firstOrNull { song ->
            song.durationMillis() > 0L && DesktopTrackMatcher.withinSeconds(song, target, 2) &&
                artistOverlaps(song.artist, snapshot.artist)
        }
    }

    internal fun artistOverlaps(a: String, b: String): Boolean {
        val left = a.lowercase().split(Regex("[,&/]| feat\\.? | ft\\.? | x ")).map { it.trim() }.filter { it.isNotEmpty() }
        val right = b.lowercase().split(Regex("[,&/]| feat\\.? | ft\\.? | x ")).map { it.trim() }.filter { it.isNotEmpty() }
        return left.any { l -> right.any { r -> l == r || l.contains(r) || r.contains(l) } }
    }

    fun durationText(ms: Long): String? {
        if (ms <= 0L) return null
        val total = ms / 1_000
        val hours = total / 3_600
        val minutes = (total % 3_600) / 60
        val seconds = total % 60
        return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
    }

    /** A pairing-code attempt written the way people type it: digits only. */
    fun normalizeCode(input: String?): String = input.orEmpty().filter { it.isDigit() }.take(12)

    private fun JsonObject.prim(key: String): JsonPrimitive? = this[key] as? JsonPrimitive
    private fun JsonObject.text(key: String): String = prim(key)?.contentOrNull.orEmpty().trim().take(MAX_TEXT)
    private fun JsonObject.long(key: String): Long? = prim(key)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
    private fun JsonObject.double(key: String): Double? = prim(key)?.doubleOrNull
    private fun JsonObject.bool(key: String): Boolean = prim(key)?.booleanOrNull ?: false
}
