/*
 * From AutoMix (https://github.com/heydavidf/automix), Copyright (C) 2026 David Finnegan, AGPL-3.0-only.
 * Via BitChord PC 1.12 (GPL-3.0). Kotlin port for Muses. See NOTICE_AUTOMIX.md.
 */
package com.music.muses.desktop

import com.music.muses.playback.automix.AudibleBounds
import com.music.muses.playback.automix.BeatSide
import com.music.muses.playback.automix.LocalGrid
import com.music.muses.playback.automix.MixAnalysis
import com.music.muses.playback.automix.VocalWindow
import com.music.muses.playback.automix.audibleBounds
import com.music.muses.playback.automix.camelotOf
import com.music.muses.playback.automix.energyCurve
import com.music.muses.playback.automix.localGrid
import com.music.muses.playback.smart.BeatTracker
import com.music.muses.playback.smart.MelSpectrogram
import com.music.muses.playback.smart.TrackFeatures
import com.music.muses.playback.smart.VocalSpectrogram
import com.music.muses.playback.smart.VocalTracker

/** Measures what AutoMix needs beyond Muses' own analysis. */
internal class DesktopMixAnalysis(
    private val beats: BeatTracker,
    private val vocals: VocalTracker,
    private val stopped: () -> Boolean,
    /** (rate, channels, (start, length) in seconds) to interleaved float per window. */
    private val decodeWindows: (Double, Int, List<Pair<Double, Double>>) -> List<FloatArray>?,
) {
    /**
     * [mono] is the whole track at [monoRate]; [beatPcm] is it at the beat model's rate, possibly
     * cut short by the decoder's ceiling.
     */
    fun measure(mono: FloatArray, monoRate: Double, beatPcm: FloatArray?, features: TrackFeatures.Features): MixAnalysis {
        val duration: Double = mono.size / monoRate
        // A track past the analysis ceiling has no known end, so nothing is measured there.
        val complete: Boolean = mono.size < DesktopTrackAnalyzer.MAX_SAMPLES

        val head: BeatSide? = beatPcm?.let { side(headOf(it), 0.0) }
        val tail: BeatSide? = when {
            !complete || beatPcm == null -> null
            duration <= BEAT_WINDOW_SEC -> head
            else -> tailSide(beatPcm, duration - BEAT_WINDOW_SEC)
        }
        val headGrid: LocalGrid? = head?.let(::localGrid)
        val tailGrid: LocalGrid? = tail?.let(::localGrid)
        val beatSec: Double? = headGrid?.beatIntervalSec ?: tailGrid?.beatIntervalSec
        val bounds: AudibleBounds = audibleBounds(mono, monoRate)

        return MixAnalysis(
            headGrid = headGrid,
            tailGrid = tailGrid,
            headBeats = head,
            tailBeats = tail,
            vocals = vocalWindows(duration, complete),
            audibleStartSec = bounds.audibleStartSec,
            audibleEndSec = if (complete) bounds.audibleEndSec else 0.0,
            energyCurve = energyCurve(mono, monoRate, if (beatSec != null) beatSec * 16 else 4.0),
            camelot = camelotOf(features.key),
            keyConfidence = features.keyConfidence,
            introEndSec = features.introEndTime.takeIf { it > 0 },
            outroStartSec = features.outroStartTime.takeIf { it > 0 && complete },
        )
    }

    private fun headOf(pcm: FloatArray): FloatArray {
        val length: Int = (BEAT_WINDOW_SEC * MelSpectrogram.sampleRate).toInt()
        return if (pcm.size <= length) pcm else pcm.copyOfRange(0, length)
    }

    private fun tailSide(pcm: FloatArray, start: Double): BeatSide? {
        val rate: Double = MelSpectrogram.sampleRate
        val from: Int = (start * rate).toInt()
        val to: Int = from + (BEAT_WINDOW_SEC * rate).toInt()
        // Half a second of slack: the two decodes need not end on the same sample.
        if (from < pcm.size && to <= pcm.size + (rate / 2).toInt()) {
            return side(pcm.copyOfRange(from, minOf(to, pcm.size)), start)
        }
        val window: FloatArray = decodeWindows(rate, 1, listOf(start to BEAT_WINDOW_SEC))?.firstOrNull() ?: return null
        return side(window, start)
    }

    private fun side(pcm: FloatArray, offset: Double): BeatSide? {
        if (stopped()) return null
        val grid: BeatTracker.Grid = runCatching { beats.track(pcm, offset) }.getOrNull() ?: return null
        return BeatSide(grid.beats, grid.downbeats, grid.bpm, grid.beatConfidence)
    }

    /** One window at the start and up to two at the end. */
    private fun vocalWindows(duration: Double, complete: Boolean): List<VocalWindow> {
        if (stopped() || !VocalSpectrogram.available) return emptyList()
        val starts = ArrayList<Double>()
        if (VOCAL_WINDOW_SEC <= duration) starts += 0.0
        if (complete) {
            for (k in 1..2) {
                val start: Double = duration - k * VOCAL_WINDOW_SEC
                if (start >= VOCAL_WINDOW_SEC) starts += start
            }
        }
        if (starts.isEmpty()) return emptyList()
        starts.sort()
        val stereo: List<FloatArray> =
            decodeWindows(VOCAL_RATE, 2, starts.map { it to VOCAL_WINDOW_SEC }) ?: return emptyList()
        return starts.zip(stereo).mapNotNull { (start, samples) ->
            if (stopped() || samples.size < 2) return@mapNotNull null
            val left = FloatArray(samples.size / 2) { samples[it * 2] }
            val right = FloatArray(samples.size / 2) { samples[it * 2 + 1] }
            val curve: FloatArray = vocals.track(left, right, VOCAL_RATE) ?: return@mapNotNull null
            VocalWindow(start, VocalSpectrogram.frameRate, curve.map { it.toDouble() })
        }
    }

    private companion object {
        const val BEAT_WINDOW_SEC: Double = 59.0
        const val VOCAL_RATE: Double = 44_100.0

        /** Just under the vocal model's fixed input, about 22.8 s. */
        const val VOCAL_WINDOW_SEC: Double = 22.0
    }
}
