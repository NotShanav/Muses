package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** BOOT B2: the pure timing of the start-up animation. */
class DesktopBootTimelineTest {

    @Test
    fun sceneDurationsShrinkToTheFloor() {
        assertEquals(950L, BootTimeline.sceneDurationMs(0))
        var previous = Long.MAX_VALUE
        for (i in 0..40) {
            val d: Long = BootTimeline.sceneDurationMs(i)
            assertTrue(d <= previous)
            assertTrue(d >= 280L)
            previous = d
        }
        assertEquals(280L, BootTimeline.sceneDurationMs(40))
    }

    @Test
    fun sceneIndexMatchesStarts() {
        for (i in 0..30) {
            val start: Long = BootTimeline.sceneStartMs(i)
            assertEquals(i, BootTimeline.sceneIndexAt(start))
            assertEquals(i, BootTimeline.sceneIndexAt(start + BootTimeline.sceneDurationMs(i) - 1))
        }
        assertEquals(0, BootTimeline.sceneIndexAt(-50))
    }

    @Test
    fun speedRisesAndStaysInRange() {
        assertEquals(0f, BootTimeline.speedOf(0))
        var previous = -1f
        for (i in 0..20) {
            val s: Float = BootTimeline.speedOf(i)
            assertTrue(s in 0f..1f)
            assertTrue(s >= previous)
            previous = s
        }
    }

    @Test
    fun wipeOnlyInTheLastPartOfAScene() {
        val early: BootFrame = BootTimeline.frame(100, null, false)
        assertEquals(0f, early.wipeT)
        val late: BootFrame = BootTimeline.frame(949, null, false)
        assertTrue(late.wipeT > 0.9f)
        assertEquals(0, late.sceneIndex)
        assertEquals(1, BootTimeline.frame(950, null, false).sceneIndex)
    }

    @Test
    fun withoutReadyTheScenesNeverEnd() {
        for (e in listOf(0L, 5_000L, 60_000L, 3_600_000L)) {
            assertEquals(BootPhase.SCENES, BootTimeline.frame(e, null, false).phase)
        }
    }

    @Test
    fun fullEndingTimes() {
        // ready at once in scene 0: beat capped at 450 ms
        assertEquals(450L, BootTimeline.assemblyStartMs(0, false))
        assertEquals(450L + 900 + 300 + 350, BootTimeline.totalMs(0, false))
        assertEquals(BootPhase.SCENES, BootTimeline.frame(449, 0L, false).phase)
        assertEquals(BootPhase.ASSEMBLY, BootTimeline.frame(450, 0L, false).phase)
        assertEquals(BootPhase.HOLD, BootTimeline.frame(450 + 900, 0L, false).phase)
        assertEquals(BootPhase.EXIT, BootTimeline.frame(450 + 900 + 300, 0L, false).phase)
        assertEquals(BootPhase.DONE, BootTimeline.frame(450 + 900 + 300 + 350, 0L, false).phase)
    }

    @Test
    fun beatEndsWithTheSceneWhenItIsShorter() {
        // ready 900 ms in: scene 0 ends at 950, 50 ms away
        assertEquals(950L, BootTimeline.assemblyStartMs(900, false))
    }

    @Test
    fun quickEnding() {
        assertEquals(100L, BootTimeline.assemblyStartMs(100, true))
        assertEquals(100L + 650 + 150 + 300, BootTimeline.totalMs(100, true))
        assertEquals(BootPhase.ASSEMBLY, BootTimeline.frame(100, 100L, true).phase)
        assertEquals(BootPhase.DONE, BootTimeline.frame(1_200, 100L, true).phase)
    }

    @Test
    fun assemblyAndExitProgressAreMonotonic() {
        var asm = -1f
        var exit = -1f
        for (e in 0L..2_100L step 10) {
            val f: BootFrame = BootTimeline.frame(e, 0L, false)
            assertTrue(f.assemblyT >= asm)
            assertTrue(f.exitT >= exit)
            assertTrue(f.assemblyT in 0f..1f)
            assertTrue(f.exitT in 0f..1f)
            asm = f.assemblyT
            exit = f.exitT
        }
        assertEquals(1f, asm)
        assertEquals(1f, exit)
    }

    @Test
    fun scenesAreFrozenDuringTheEnding() {
        val a: BootFrame = BootTimeline.frame(500, 0L, false)
        val b: BootFrame = BootTimeline.frame(1_000, 0L, false)
        assertEquals(a.sceneIndex, b.sceneIndex)
        assertEquals(a.sceneT, b.sceneT)
    }

    @Test
    fun skipCutsTheBeatToNothing() {
        val f: BootFrame = BootTimeline.frameFor(false, 1_000, 200L, 1_000L)
        assertEquals(BootPhase.ASSEMBLY, f.phase)
        // skip before ready waits for ready, then goes straight to the assembly
        assertEquals(BootPhase.SCENES, BootTimeline.frameFor(false, 3_000, null, 500L).phase)
        assertEquals(BootPhase.ASSEMBLY, BootTimeline.frameFor(false, 4_000, 4_000L, 500L).phase)
    }

    @Test
    fun reducedAnimationHasNoScenes() {
        assertEquals(BootPhase.HOLD, BootTimeline.reducedFrame(10_000, null).phase)
        assertEquals(1f, BootTimeline.reducedFrame(0, null).assemblyT)
        assertEquals(BootPhase.HOLD, BootTimeline.reducedFrame(100, 0L).phase)
        assertEquals(BootPhase.EXIT, BootTimeline.reducedFrame(600, 0L).phase)
        assertEquals(BootPhase.DONE, BootTimeline.reducedFrame(800, 0L).phase)
        assertEquals(0f, BootTimeline.reducedFadeIn(0))
        assertEquals(1f, BootTimeline.reducedFadeIn(500))
    }
}
