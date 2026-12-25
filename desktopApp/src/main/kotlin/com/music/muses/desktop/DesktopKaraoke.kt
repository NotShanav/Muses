/*
 * Karaoke: ported from BitChord PC 1.12 (karaoke/session.ts and store.ts), GPL-3.0.
 * Copyright (C) 2026 Kushagra Singh (BitChord). Part of Muses, GPL-3.0-or-later.
 */
package com.music.muses.desktop

import com.music.muses.data.model.Song
import com.music.muses.playback.karaoke.KaraokeStream
import com.music.muses.playback.karaoke.MaskAt
import com.music.muses.playback.karaoke.MaskStore
import com.music.muses.playback.karaoke.MaskWindow
import com.music.muses.playback.smart.VocalTracker
import java.util.concurrent.ConcurrentHashMap
import java.util.prefs.Preferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking

/** The switch and the vocal level, kept across launches. Off by default. */
object DesktopKaraokeSettings {
    private val prefs: Preferences = Preferences.userRoot().node("com/music/muses/karaoke")
    private val enabledState = MutableStateFlow(runCatching { prefs.getBoolean("enabled", false) }.getOrDefault(false))
    private val levelState = MutableStateFlow(
        runCatching { prefs.getFloat("level", 0.2f) }.getOrDefault(0.2f).coerceIn(0f, 1f),
    )

    val enabled: StateFlow<Boolean> = enabledState.asStateFlow()

    /** 1 the original vocal, 0 as much of it out as the mask finds. */
    val level: StateFlow<Float> = levelState.asStateFlow()

    fun setEnabled(on: Boolean) {
        enabledState.value = on
        runCatching { prefs.putBoolean("enabled", on) }
    }

    fun setLevel(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        levelState.value = clamped
        runCatching { prefs.putFloat("level", clamped) }
    }
}

/**
 * Works out vocal masks just ahead of the playhead on a low-priority thread of its own, and
 * near the end of a track the next one's first window. Any failure leaves the song untouched.
 */
internal class DesktopKaraoke(private val quality: () -> String) : AutoCloseable {

    private class Playing(val song: Song, val stream: DesktopStream, val positionSec: Double, val durationSec: Double)

    /** A whole track as interleaved 16-bit stereo at the model's rate, in blocks. */
    private class Pcm(val blocks: List<ShortArray>, val frames: Int)

    private class Entry(val videoId: String, val stream: DesktopStream) {
        val masks = MaskStore()

        // The rest belongs to the worker thread.
        var pcm: Pcm? = null
        val pastEnd = HashSet<Int>()
        var failed = false

        fun has(index: Int): Boolean = masks.has(index) || index in pastEnd
    }

    private val entries = ConcurrentHashMap<String, Entry>()

    @Volatile private var playing: Playing? = null

    /** What the queue plays next; set by the engine. */
    @Volatile var next: Song? = null

    @Volatile private var closed = false
    private var thread: Thread? = null

    /** A next track that could not be resolved, so it is not asked for again every tick. */
    private var unresolved: String? = null

    private val vocals by lazy {
        VocalTracker(
            modelPath = { DesktopAnalysisRuntime.modelPath(VocalTracker.MODEL_ASSET) },
            inferenceThreads = { (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 2) },
        )
    }

    /** From the audio thread, once a block while Karaoke is on. */
    fun heard(song: Song, stream: DesktopStream, positionSec: Double, durationSec: Double) {
        playing = Playing(song, stream, positionSec, durationSec)
        if (thread == null && !closed) {
            thread = Thread(::run, "Muses-Karaoke").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
                start()
            }
        }
    }

    fun masksFor(videoId: String, stream: DesktopStream): MaskStore? = entries[keyOf(videoId, stream)]?.masks

    override fun close() {
        closed = true
        thread?.interrupt()
        // Quitting tears native libraries down; give a running decode or model pass a moment to leave.
        runCatching { thread?.join(1_000) }
    }

    /** Another source may be another recording, so it gets masks of its own. */
    private fun keyOf(videoId: String, stream: DesktopStream): String = "$videoId|${stream.sourceId}"

    private fun run() {
        try {
            while (!closed) {
                runCatching { tick() }.onFailure {
                    if (it is InterruptedException) return
                    DesktopTrackLog.log("karaoke: ${it.message}")
                }
                Thread.sleep(TICK_MS)
            }
        } catch (_: InterruptedException) {
            // Closing.
        } finally {
            entries.clear()
            runCatching { vocals.release() }
        }
    }

    private fun tick() {
        if (!DesktopKaraokeSettings.enabled.value) {
            // Off: hold nothing, and let a failed song be tried again next time.
            if (entries.isNotEmpty()) {
                entries.clear()
                vocals.release()
            }
            unresolved = null
            return
        }
        if (!DesktopAnalysisRuntime.available) return
        val now = playing ?: return
        val key = keyOf(now.song.videoId, now.stream)
        val upcoming = next?.videoId
        // Only the playing track and the next are held.
        entries.entries.removeIf { it.key != key && it.value.videoId != upcoming }

        val entry = entries.getOrPut(key) { Entry(now.song.videoId, now.stream) }
        if (!entry.failed) {
            entry.masks.dropBefore(now.positionSec)
            val (first, second) = MaskStore.neededWindows(now.positionSec)
            val wanted = listOf(first, second).firstOrNull { !entry.has(it) }
            // One window a tick, so a seek is noticed between them.
            if (wanted != null) {
                compute(entry, wanted) { playing?.song?.videoId == entry.videoId }
                return
            }
        }
        prefetch(now)
    }

    private fun prefetch(now: Playing) {
        if (now.durationSec <= 0.0 || now.durationSec - now.positionSec > NEXT_FROM_END_SEC) return
        val song = next ?: return
        if (song.videoId == now.song.videoId || song.videoId == unresolved) return
        val entry = entries.values.firstOrNull { it.videoId == song.videoId } ?: run {
            val stream = resolve(song)
            if (stream == null) {
                unresolved = song.videoId
                return
            }
            Entry(song.videoId, stream).also { entries[keyOf(song.videoId, stream)] = it }
        }
        if (!entry.failed && !entry.has(0)) compute(entry, 0) { next?.videoId == entry.videoId }
    }

    /** The file, or what the sources would play. An addon is not asked before its track plays. */
    private fun resolve(song: Song): DesktopStream? {
        DesktopDownloadManager.savedFile(song)?.let { return DesktopStream(it.toAbsolutePath().toString()) }
        if (DesktopMusicSources.mayServeFromAddon(song)) return null
        return runCatching { runBlocking { DesktopMusicSources.resolve(song, quality()).getOrNull() } }.getOrNull()
    }

    private fun compute(entry: Entry, index: Int, current: () -> Boolean) {
        val stillWanted: () -> Boolean = { !closed && DesktopKaraokeSettings.enabled.value && current() }
        runCatching {
            val pcm = entry.pcm ?: decode(entry.stream, stillWanted)?.also { entry.pcm = it }
            if (pcm == null) {
                // Called off is not a failure.
                if (stillWanted()) fail(entry, "could not decode")
                return
            }
            val from = index.toLong() * MaskStore.STEP_SEC * MaskStore.MODEL_RATE
            if (from >= pcm.frames) {
                entry.pastEnd += index
                return
            }
            val length = minOf(MaskStore.WINDOW_SAMPLES.toLong(), pcm.frames - from).toInt()
            val left = FloatArray(length)
            val right = FloatArray(length)
            for (i in 0 until length) {
                val at = (from.toInt() + i) * 2
                left[i] = pcm.blocks[at / BLOCK][at % BLOCK] / 32768f
                right[i] = pcm.blocks[(at + 1) / BLOCK][(at + 1) % BLOCK] / 32768f
            }
            val mask = vocals.maskWindow(left, right, MaskStore.MODEL_RATE.toDouble())
            if (mask == null) {
                // A sliver at the very end is too short for the model; that is no fault of the song.
                if (length < MaskStore.MODEL_RATE) entry.pastEnd += index else fail(entry, "no mask")
                return
            }
            val start = (index * MaskStore.STEP_SEC).toDouble()
            entry.masks.add(index, MaskWindow(start, mask.values, mask.frames))
        }.onFailure { fail(entry, it.message ?: it.javaClass.simpleName) }
    }

    private fun fail(entry: Entry, why: String) {
        entry.failed = true
        entry.pcm = null
        DesktopTrackLog.log("karaoke: ${entry.videoId} plays untouched ($why)")
    }

    private fun decode(stream: DesktopStream, wanted: () -> Boolean): Pcm? {
        val decoder = DesktopAudioDecoder()
        try {
            val opened = decoder.open(
                url = stream.url,
                headers = stream.headers,
                requested = DesktopPcmFormat(MaskStore.MODEL_RATE, channels = 2, bytesPerSample = 4, isFloat = true),
                windowed = stream.windowedReads,
                transport = stream.transport,
            )
            if (opened.isFailure) return null
            val blocks = ArrayList<ShortArray>()
            var total = 0
            while (total < MAX_SAMPLES) {
                if (!wanted()) return null
                val samples = decoder.readSamples() ?: break
                val count = decoder.sampleCount
                for (i in 0 until count) {
                    if (total == MAX_SAMPLES) break
                    if (total % BLOCK == 0) blocks.add(ShortArray(BLOCK))
                    blocks[total / BLOCK][total % BLOCK] = (samples[i] * 32767f).coerceIn(-32768f, 32767f).toInt().toShort()
                    total++
                }
            }
            return if (total >= 2) Pcm(blocks, total / 2) else null
        } finally {
            decoder.close()
        }
    }

    private companion object {
        const val TICK_MS = 250L
        const val NEXT_FROM_END_SEC = 40.0
        const val BLOCK = 1 shl 18

        /** Twenty minutes of stereo; past that a track plays untouched. */
        const val MAX_SAMPLES = 20 * 60 * MaskStore.MODEL_RATE * 2
    }
}

/** The cut on the playing deck. Audio thread only. */
internal class DesktopKaraokeCut(private val karaoke: DesktopKaraoke) {
    private var stream: KaraokeStream? = null
    private var owner: Any? = null
    private var rate = 0
    private var masks: () -> MaskStore? = { null }
    private val maskAt = MaskAt { centre, channel, into ->
        masks()?.maskAt(centre, rate, minOf(channel, 1), into) ?: false
    }

    /** Samples of the array [process] or [drain] returned. */
    var outputCount: Int = 0
        private set

    /** A seek: what is held belongs to the old position. */
    fun reset() {
        stream?.reset()
    }

    /**
     * [samples] with the vocal turned down, or [samples] itself while Karaoke is off or at 100%.
     * [owner] changes with the track. [positionUs] is where the block's first frame sits.
     */
    fun process(
        owner: Any,
        song: Song,
        source: DesktopStream,
        durationUs: Long,
        samples: FloatArray,
        count: Int,
        channels: Int,
        sampleRate: Int,
        mayStart: Boolean,
        positionUs: () -> Long,
    ): FloatArray {
        outputCount = count
        val on = DesktopKaraokeSettings.enabled.value
        if (this.owner !== owner) {
            reset()
            this.owner = owner
        }
        if (channels !in 1..2 || sampleRate <= 0) {
            reset()
            return samples
        }
        if (stream?.channels != channels || rate != sampleRate) {
            stream = KaraokeStream(channels)
            rate = sampleRate
        }
        val active = stream ?: return samples
        if (!on && !active.engaged) return samples
        val level = DesktopKaraokeSettings.level.value
        val wanted = on && level < FULL && (mayStart || active.engaged)
        val position = positionUs()
        if (on) karaoke.heard(song, source, position / 1_000_000.0, durationUs / 1_000_000.0)
        val videoId = song.videoId
        masks = { karaoke.masksFor(videoId, source) }
        val out = active.process(
            samples,
            count,
            (position * sampleRate / 1_000_000L).coerceAtLeast(0L),
            wanted,
            level,
            maskAt,
        )
        outputCount = active.outputCount
        return out
    }

    /** The end of the track: what is still held, or null when the cut is not running. */
    fun drain(): FloatArray? {
        val active = stream ?: return null
        val out = active.drain(maskAt) ?: return null
        outputCount = active.outputCount
        return out
    }

    private companion object {
        const val FULL = 0.995f
    }
}
