package com.music.muses.desktop

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Ported from the phone's SleepTimerTest (BitChord adaptation), plus the desktop's own driver rules. */
class DesktopSleepFadeTest {

    @AfterTest
    fun tearDown() = DesktopSleepTimer.cancel()

    @Test
    fun customSliderSpansOneStepToTwelveHours() {
        assertEquals(DesktopSleepFade.STEP_MINUTES, DesktopSleepFade.minutesAt(0f))
        assertEquals(DesktopSleepFade.MAX_MINUTES, DesktopSleepFade.minutesAt(1f))
        assertEquals(DesktopSleepFade.STEP_MINUTES, DesktopSleepFade.minutesAt(-0.5f))
        assertEquals(DesktopSleepFade.MAX_MINUTES, DesktopSleepFade.minutesAt(1.5f))
        assertEquals(DesktopSleepFade.STEP_MINUTES, DesktopSleepFade.minutesAt(Float.NaN))
    }

    @Test
    fun customSliderLandsOnWholeSteps() {
        for (i in 0..100) {
            assertEquals(0, DesktopSleepFade.minutesAt(i / 100f) % DesktopSleepFade.STEP_MINUTES)
        }
    }

    @Test
    fun fractionOfIsTheInverseOfMinutesAt() {
        for (minutes in DesktopSleepFade.STEP_MINUTES..DesktopSleepFade.MAX_MINUTES step DesktopSleepFade.STEP_MINUTES) {
            assertEquals(minutes, DesktopSleepFade.minutesAt(DesktopSleepFade.fractionOf(minutes)))
        }
    }

    @Test
    fun fadeKeepsFullVolumeWhenDisabledOrOutsideTheWindow() {
        assertEquals(1.0f, DesktopSleepFade.calculateFadeVolume(45_000L), 0.001f)
        assertEquals(1.0f, DesktopSleepFade.calculateFadeVolume(30_000L), 0.001f)
        assertEquals(1.0f, DesktopSleepFade.calculateFadeVolume(15_000L, fadeOutEnabled = false), 0.001f)
    }

    @Test
    fun fadeIsLinearOverTheLastThirtySeconds() {
        assertEquals(0.5f, DesktopSleepFade.calculateFadeVolume(15_000L), 0.001f)
        assertEquals(0.25f, DesktopSleepFade.calculateFadeVolume(7_500L), 0.001f)
        assertEquals(0.0f, DesktopSleepFade.calculateFadeVolume(0L), 0.001f)
        assertEquals(0.0f, DesktopSleepFade.calculateFadeVolume(-100L), 0.001f)
    }

    @Test
    fun theLabelReadsInHoursAndMinutes() {
        assertEquals("5 min", DesktopSleepFade.formatMinutes(5))
        assertEquals("45 min", DesktopSleepFade.formatMinutes(45))
        assertEquals("1 h", DesktopSleepFade.formatMinutes(60))
        assertEquals("1 h 30 min", DesktopSleepFade.formatMinutes(90))
        assertEquals("12 h", DesktopSleepFade.formatMinutes(720))
    }

    @Test
    fun aTickWithNoTimedTimerLeavesTheVolumeAlone() {
        val step = DesktopSleepFade.step(null)
        assertEquals(1f, step.fade, 0.0001f)
        assertFalse(step.expired)
    }

    @Test
    fun aTickAtTheDeadlineExpires() {
        assertTrue(DesktopSleepFade.step(0L).expired)
        assertTrue(DesktopSleepFade.step(-5L).expired)
        assertFalse(DesktopSleepFade.step(1L).expired)
    }

    @Test
    fun theFadeNeverReachesZeroBeforeTheDeadline() {
        // Zero is only for the expiry tick, which pauses and restores the volume at once.
        assertTrue(DesktopSleepFade.step(1L).fade > 0f)
    }

    @Test
    fun theDriverTicksFastOnlyNearTheEnd() {
        assertEquals(DesktopSleepFade.IDLE_TICK_MS, DesktopSleepFade.tickDelayMs(10 * 60_000L))
        assertEquals(DesktopSleepFade.TICK_MS, DesktopSleepFade.tickDelayMs(30_000L))
        assertEquals(DesktopSleepFade.TICK_MS, DesktopSleepFade.tickDelayMs(5_000L))
        assertEquals(DesktopSleepFade.TICK_MS, DesktopSleepFade.tickDelayMs(0L))
    }

    @Test
    fun customStartTakesFiveMinutesToTwelveHoursAndNothingElse() {
        assertTrue(DesktopSleepTimer.startCustom(5))
        assertEquals(5, DesktopSleepTimer.minutes.value)
        assertTrue(DesktopSleepTimer.startCustom(720))
        assertEquals(720, DesktopSleepTimer.minutes.value)
        DesktopSleepTimer.cancel()
        assertFalse(DesktopSleepTimer.startCustom(4))
        assertFalse(DesktopSleepTimer.startCustom(721))
        assertFalse(DesktopSleepTimer.startCustom(-1))
        assertFalse(DesktopSleepTimer.startCustom(Int.MIN_VALUE))
        assertNull(DesktopSleepTimer.minutes.value)
    }
}
