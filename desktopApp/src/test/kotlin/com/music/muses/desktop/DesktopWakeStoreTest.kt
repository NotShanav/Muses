package com.music.muses.desktop

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WAKE W2: the model file format and the runtime switch logic. No real settings, no real microphone. */
class DesktopWakeStoreTest {

    private fun model(aliases: List<String> = listOf("hey muses", "hay muses")): WakeModel {
        val a: Array<FloatArray> = Array(30) { i -> FloatArray(WakeFeatures.COEFFS) { c -> (i * 0.01f) - (c * 0.1f) } }
        val b: Array<FloatArray> = Array(25) { i -> FloatArray(WakeFeatures.COEFFS) { c -> (c * 0.05f) + i } }
        return WakeModel(listOf(WakeTemplate(a), WakeTemplate(b)), 4.25f, aliases)
    }

    @Test
    fun encodeThenDecodeGivesTheSameModel() {
        val original: WakeModel = model()
        val back: WakeModel? = WakeModelStore.decode(WakeModelStore.encode(original))
        assertNotNull(back)
        assertEquals(2, back.templates.size)
        assertEquals(4.25f, back.baseThreshold, 0.0f)
        assertEquals(original.aliases, back.aliases)
        for (t in 0 until 2) {
            val x: Array<FloatArray> = original.templates[t].frames
            val y: Array<FloatArray> = back.templates[t].frames
            assertEquals(x.size, y.size)
            for (f in x.indices) assertContentEquals(x[f], y[f])
        }
    }

    @Test
    fun badBytesGiveNullAndNeverThrow() {
        assertNull(WakeModelStore.decode(ByteArray(0)))
        assertNull(WakeModelStore.decode(byteArrayOf(9, 0, 0, 0, 1)))
        assertNull(WakeModelStore.decode(ByteArray(200) { 7 }))
        val good: ByteArray = WakeModelStore.encode(model())
        assertNull(WakeModelStore.decode(good.copyOf(good.size / 2)))
        val wrongVersion: ByteArray = good.copyOf()
        wrongVersion[0] = 2
        assertNull(WakeModelStore.decode(wrongVersion))
    }

    @Test
    fun saveLoadAndDeleteUseTheFolder() {
        val dir: Path = Files.createTempDirectory("wake-store-test")
        try {
            assertNull(WakeModelStore.load(dir))
            assertTrue(WakeModelStore.save(model(), dir))
            assertTrue(Files.isRegularFile(WakeModelStore.path(dir)))
            assertFalse(Files.exists(dir.resolve("wake-model.bin.tmp")))
            assertEquals(listOf("hey muses", "hay muses"), WakeModelStore.load(dir)?.aliases)
            WakeModelStore.delete(dir)
            assertNull(WakeModelStore.load(dir))
            Files.write(WakeModelStore.path(dir), byteArrayOf(1, 2, 3))
            assertNull(WakeModelStore.load(dir))
        } finally {
            runCatching { Files.deleteIfExists(WakeModelStore.path(dir)) }
            runCatching { Files.deleteIfExists(dir) }
        }
    }

    @Test
    fun listenerRunsOnlyWhenAllThreeSwitchesAreOn() {
        val m: WakeModel = model()
        assertTrue(DesktopWakeRuntime.shouldRun(true, true, m))
        assertFalse(DesktopWakeRuntime.shouldRun(false, true, m))
        assertFalse(DesktopWakeRuntime.shouldRun(true, false, m))
        assertFalse(DesktopWakeRuntime.shouldRun(true, true, null))
    }

    @Test
    fun playingModeNames() {
        assertEquals(WakePlayingMode.STRICTER, DesktopWakeSettings.parseMode(""))
        assertEquals(WakePlayingMode.STRICTER, DesktopWakeSettings.parseMode("nonsense"))
        assertEquals(WakePlayingMode.OFF, DesktopWakeSettings.parseMode("OFF"))
        assertEquals(0.5f, DesktopWakeSettings.clamp01(Float.NaN), 0f)
        assertEquals(1f, DesktopWakeSettings.clamp01(3f), 0f)
        assertEquals(0f, DesktopWakeSettings.clamp01(-1f), 0f)
    }
}
