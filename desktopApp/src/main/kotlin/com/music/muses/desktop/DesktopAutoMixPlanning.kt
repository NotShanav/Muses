/*
 * Seam rules from AutoMix (https://github.com/heydavidf/automix), Copyright (C) 2026 David Finnegan,
 * AGPL-3.0-only (autodj.ts), via BitChord PC 1.12 (GPL-3.0). Kotlin port for Muses.
 */
package com.music.muses.desktop

import com.music.muses.data.model.Song
import com.music.muses.playback.automix.AutoMixTrack
import com.music.muses.playback.automix.MixPlan
import com.music.muses.playback.automix.PlanInput
import com.music.muses.playback.automix.planTransition
import com.music.muses.playback.automix.toAutoMixTrack
import com.music.muses.playback.smart.TrackAnalysis

/**
 * The coming AutoMix plan and what decides it. [bars] and [mixAlbumTracks] are written by the UI
 * thread; everything else belongs to the audio thread.
 */
internal class DesktopAutoMixPlanning {
    @Volatile var bars: Int = 16
    @Volatile var mixAlbumTracks: Boolean = false

    class Armed(
        val plan: MixPlan,
        val outgoingId: String,
        val incomingId: String,
        /** Planned against an opened incoming deck, so it may start. */
        val deckOpen: Boolean,
        val bars: Int,
        val mixAlbumTracks: Boolean,
    )

    var armed: Armed? = null
        private set

    private var seekedId: String? = null
    private var seekedToSec: Double = 0.0

    fun invalidate() {
        armed = null
    }

    fun seeked(songId: String, seconds: Double) {
        seekedId = songId
        seekedToSec = seconds
        armed = null
    }

    /** For a new track: whatever was seeked belongs to the last one. */
    fun reset() {
        seekedId = null
        armed = null
    }

    fun update(
        outgoing: Song,
        incoming: Song,
        outgoingAnalysis: TrackAnalysis,
        incomingAnalysis: TrackAnalysis,
        outDurationSec: Double,
        inDurationSec: Double,
        deckOpen: Boolean,
        /** Where the next block to be mixed starts on the outgoing track. */
        decodedSec: Double,
        outRate: Double,
    ): MixPlan {
        val wantedBars: Int = bars
        val wantedAlbum: Boolean = mixAlbumTracks
        val held: Armed? = armed
        // Close to the mix the plan is frozen, so a shrinking runway cannot change its style.
        if (held != null && held.deckOpen && deckOpen &&
            held.outgoingId == outgoing.videoId && held.incomingId == incoming.videoId &&
            held.bars == wantedBars && held.mixAlbumTracks == wantedAlbum &&
            held.plan.mixOutTrackTime - decodedSec in -LATE_SEC..LOCK_SEC
        ) {
            return held.plan
        }
        val seamReason: String? = when {
            !wantedAlbum && sameAlbum(outgoing, incoming) -> "same album"
            seekedId == outgoing.videoId && outDurationSec - seekedToSec < SEEK_TOO_LATE_SEC ->
                "seeked too near the end"
            else -> null
        }
        val plan: MixPlan = planTransition(
            PlanInput(
                outgoing = mixTrack(outgoing.videoId, outgoingAnalysis, outDurationSec),
                incoming = mixTrack(incoming.videoId, incomingAnalysis, inDurationSec),
                haveAnalysis = outgoingAnalysis.mix != null && incomingAnalysis.mix != null,
                earliestOutSec = decodedSec,
                outRate = outRate,
                maxBars = wantedBars,
                inDeckDurationSec = inDurationSec,
                seamReason = seamReason,
            ),
        )
        armed = Armed(plan, outgoing.videoId, incoming.videoId, deckOpen, wantedBars, wantedAlbum)
        return plan
    }

    /** The deck's own length wins over the analysed copy's. */
    private fun mixTrack(id: String, analysis: TrackAnalysis, durationSec: Double): AutoMixTrack {
        val track: AutoMixTrack = analysis.toAutoMixTrack()
        return track.copy(fileKey = id, durationSec = if (durationSec > 0) durationSec else track.durationSec)
    }

    private fun sameAlbum(left: Song, right: Song): Boolean {
        if (!left.albumId.isNullOrBlank() && left.albumId == right.albumId) return true
        return !left.albumName.isNullOrBlank() && left.albumName == right.albumName && left.artist == right.artist
    }

    private companion object {
        const val SEEK_TOO_LATE_SEC = 10.0
        const val LOCK_SEC = 8.0
        const val LATE_SEC = 0.5
    }
}
