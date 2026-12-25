/*
 * From AutoMix (https://github.com/heydavidf/automix), Copyright (C) 2026 David Finnegan, AGPL-3.0-only.
 * Via BitChord PC 1.12 (GPL-3.0). Kotlin port for Muses. See NOTICE_AUTOMIX.md.
 */
package com.music.muses.playback.automix

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AutoMixPlannerTest {

    private fun near(expected: Double, actual: Double) {
        assertTrue(abs(expected - actual) < 1e-6, "expected $expected, got $actual")
    }

    private fun track(id: String, bpm: Double = 120.0): AutoMixTrack = AutoMixTrack(
        fileKey = id,
        durationSec = 240.0,
        bpm = bpm,
        beatIntervalSec = 60 / bpm,
        firstDownbeatSec = 0.5,
        gridConfidence = 0.9,
        camelot = CamelotKey(8, 'A'),
        keyConfidence = 0.9,
        energyCurve = List(30) { 0.5 },
        introEndSec = 16.0,
        outroStartSec = 216.0,
    )

    private fun sung(start: Double, seconds: Int): VocalWindow = VocalWindow(start, 10.0, List(seconds * 10) { 0.6 })

    private fun plan(out: AutoMixTrack, inn: AutoMixTrack, earliest: Double = 0.0, seam: String? = null): MixPlan =
        planTransition(PlanInput(out, inn, haveAnalysis = true, earliestOutSec = earliest, seamReason = seam))

    private fun facts(): PairFacts = PairFacts(true, true, true, false, false, false, false, 60.0, 10, "a", "b")

    @Test
    fun routesEachPair() {
        assertEquals(StyleId.SEAM, selectStrategy(facts().copy(runwaySec = 1.0)).style.id)
        assertEquals(StyleId.CROSSFADE, selectStrategy(facts().copy(haveAnalysis = false)).style.id)
        assertEquals("groove", selectStrategy(facts()).strategy)
        assertEquals("groove-clash", selectStrategy(facts().copy(keysClash = true)).strategy)
        assertEquals(StyleId.BEAT_ECHO_OUT, selectStrategy(facts().copy(vocalClash = true)).style.id)
        assertEquals("phrase", selectStrategy(facts().copy(beatLocked = false)).strategy)
        assertEquals(StyleId.SOFT_LANDING, selectStrategy(facts().copy(soft = true)).style.id)
        assertEquals(StyleId.EARLY_HANDOVER, selectStrategy(facts().copy(strongEntry = true)).selected)
        assertEquals(StyleId.QUICK_SWAP, selectStrategy(facts().copy(barsAvailable = 4)).style.id)
    }

    @Test
    fun breaksTiesByThePair() {
        assertEquals(193484642L, pairHash("a", "b"))
        val picks: Set<StyleId> = listOf("b", "c", "d", "e", "f", "g")
            .map { selectStrategy(facts().copy(inId = it)).selected }.toSet()
        assertEquals(setOf(StyleId.BASS_SWAP, StyleId.FILTER_SWEEP), picks)
    }

    @Test
    fun beatMatchesOnThePhrase() {
        val p: MixPlan = plan(track("a"), track("b", 118.0))
        assertTrue(styleOf(p.style).beatMatched)
        near(120.0 / 118.0, p.rate)
        assertEquals(8, p.bars)
        near(0.0, (p.mixOutTrackTime - 0.5) % 16.0)
        assertTrue(p.mixOutTrackTime + p.durationSec <= 240.0)
    }

    @Test
    fun handlesShortAndUnstretchablePairs() {
        val short: AutoMixTrack = track("a").copy(durationSec = 40.0, outroStartSec = 36.0)
        assertTrue(plan(short, track("b")).durationSec <= 10.0)
        val far: MixPlan = plan(track("a"), track("b", 90.0))
        assertEquals("phrase", far.decision.strategy)
        near(1.0, far.rate)
    }

    @Test
    fun softLandingSkipsSilence() {
        val out: AutoMixTrack = track("a").copy(
            tailBeats = BeatSide(emptyList(), emptyList(), 120.0, 0.4),
            audibleEndSec = 231.0,
        )
        val p: MixPlan = plan(out, track("b").copy(audibleStartSec = 1.2))
        assertEquals(StyleId.SOFT_LANDING, p.style)
        near(230.7, p.mixOutTrackTime + p.durationSec)
        near(1.2, p.mixInTrackTime)
    }

    @Test
    fun seamVocalsAndLateStarts() {
        val seam: MixPlan = plan(track("a").copy(audibleEndSec = 238.0), track("b"), seam = "same album")
        assertEquals(StyleId.SEAM, seam.style)
        near(237.92, seam.mixOutTrackTime)
        val clash: MixPlan = plan(
            track("a").copy(vocals = listOf(sung(170.0, 70))),
            track("b").copy(vocals = listOf(sung(0.0, 45))),
        )
        assertEquals("groove-clash", clash.decision.strategy)
        val late: MixPlan = plan(track("a"), track("b"), earliest = 230.0)
        assertTrue(late.mixOutTrackTime >= 230.0)
        assertTrue(late.mixOutTrackTime + late.durationSec <= 240.0)
    }

    @Test
    fun lanes() {
        val hp: List<Key> = styleOf(StyleId.FILTER_HANDOVER).out.hp
        near(20.0, laneValue(hp, 0.0))
        near(1800.0, laneValue(hp, 1.0))
        near(sqrt(20.0 * 1800.0), laneValue(hp, 0.5))
        near(20.0, laneValue(Lane.HP, emptyList(), 0.5))
        val style: Style = styleOf(StyleId.BASS_SWAP)
        val a: Double = laneValue(style.out.gain, 0.5)
        val b: Double = laneValue(style.into.gain, 0.5)
        near(1.0, a * a + b * b)
    }
}
