package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** BOOT B4: playlist, play-mode rules and the procedural maths. */
class DesktopBootScenesTest {

    @Test
    fun playlistStartsProceduralAndUsesEverythingOnce() {
        val list: List<BootSceneRef> = BootPlaylist.build(6, 5)
        assertEquals(BootSceneRef(false, 0), list[0])
        assertEquals(11, list.size)
        assertEquals(6, list.count { it.art })
        assertEquals((0 until 6).toList(), list.filter { it.art }.map { it.id })
        assertEquals((0 until 5).toList(), list.filter { !it.art }.map { it.id })
        // two pictures between procedural scenes
        assertTrue(list[1].art && list[2].art && !list[3].art)
    }

    @Test
    fun playlistWithoutPicturesIsAllProcedural() {
        val list: List<BootSceneRef> = BootPlaylist.build(0, 5)
        assertEquals(5, list.size)
        assertTrue(list.none { it.art })
    }

    @Test
    fun playlistWithFewProceduralKeepsEveryPicture() {
        val list: List<BootSceneRef> = BootPlaylist.build(20, 5)
        assertEquals(25, list.size)
        assertEquals(20, list.count { it.art })
    }

    @Test
    fun emptyPlaylistIsSafe() {
        assertTrue(BootPlaylist.build(0, 0).isEmpty())
        assertNull(BootPlaylist.at(emptyList(), 3))
        val list: List<BootSceneRef> = BootPlaylist.build(0, 5)
        assertEquals(list[2], BootPlaylist.at(list, 7))
        assertEquals(list[4], BootPlaylist.at(list, -1))
    }

    @Test
    fun modesRoundTripAndUnknownIsNever() {
        for (m in BootPlayMode.values()) assertEquals(m, BootPlayRules.modeOf(m.code))
        assertEquals(BootPlayMode.NEVER, BootPlayRules.modeOf(99))
        assertEquals(BootPlayMode.NEVER, BootPlayRules.modeOf(-1))
    }

    @Test
    fun alwaysAndNever() {
        assertTrue(BootPlayRules.shouldPlay(BootPlayMode.ALWAYS, 100, 100, 5, 5))
        assertTrue(!BootPlayRules.shouldPlay(BootPlayMode.NEVER, 100, 0, 5, 0))
    }

    @Test
    fun onceADay() {
        assertTrue(BootPlayRules.shouldPlay(BootPlayMode.ONCE_A_DAY, null, 0, 20_000, 0))
        assertTrue(!BootPlayRules.shouldPlay(BootPlayMode.ONCE_A_DAY, null, 0, 20_000, 20_000))
        assertTrue(BootPlayRules.shouldPlay(BootPlayMode.ONCE_A_DAY, null, 0, 20_001, 20_000))
    }

    @Test
    fun afterRestartNeedsANewBoot() {
        assertTrue(BootPlayRules.shouldPlay(BootPlayMode.AFTER_RESTART, 5_000_000, 0, 20_000, 0))
        assertTrue(!BootPlayRules.shouldPlay(BootPlayMode.AFTER_RESTART, 5_000_000, 5_000_001, 20_001, 20_000))
        assertTrue(BootPlayRules.shouldPlay(BootPlayMode.AFTER_RESTART, 5_010_000, 5_000_000, 20_000, 20_000))
        // boot time unknown: once a day
        assertTrue(!BootPlayRules.shouldPlay(BootPlayMode.AFTER_RESTART, null, 0, 20_000, 20_000))
        assertTrue(BootPlayRules.shouldPlay(BootPlayMode.AFTER_RESTART, null, 0, 20_001, 20_000))
    }

    @Test
    fun proceduralMathStaysInRange() {
        for (bars in listOf(1, 2, 28)) {
            for (bar in 0 until bars) {
                for (step in 0..20) {
                    val v: Float = BootProceduralMath.barHeight(bar, bars, step / 20f)
                    assertTrue(v in 0.06f..1f)
                }
            }
        }
        for (layer in 0..3) {
            for (step in 0..20) {
                val v: Float = BootProceduralMath.waveHeight(layer, step / 20f, step / 7f)
                assertTrue(v in 0f..1f)
            }
        }
        for (step in 0..20) {
            val x: Float = BootProceduralMath.noteX(3, 9, step / 20f)
            assertTrue(x >= 0f && x < 1f)
        }
        assertEquals(0f, BootProceduralMath.noteX(0, 0, 0.5f))
    }
}
