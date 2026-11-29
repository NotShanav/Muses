package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopLiquidChromeTest {
    @Test
    fun idsAreUniqueAndDoNotCollideWithThePill() {
        assertEquals(DesktopLiquidChrome.IDS.size, DesktopLiquidChrome.IDS.toSet().size)
        assertTrue("pill" !in DesktopLiquidChrome.IDS && "pill-preview" !in DesktopLiquidChrome.IDS)
    }

    @Test
    fun selectorOffsetIsTheActiveTab() {
        assertEquals(0, DesktopLiquidChrome.selectorOffsetPx(0, 82f))
        assertEquals(164, DesktopLiquidChrome.selectorOffsetPx(2, 82f))
        assertEquals(0, DesktopLiquidChrome.selectorOffsetPx(-1, 82f))
        assertEquals(0, DesktopLiquidChrome.selectorOffsetPx(1, Float.NaN))
    }

    @Test
    fun tintTranslationCompletesTheSlide() {
        assertEquals(0f, DesktopLiquidChrome.tintTranslationPx(2f, 2, 80f))
        assertEquals(-40f, DesktopLiquidChrome.tintTranslationPx(1.5f, 2, 80f))
        assertEquals(0f, DesktopLiquidChrome.tintTranslationPx(Float.NaN, 1, 80f))
    }

    @Test
    fun chromeEngineFollowsTheSameGatingAsThePill() {
        assertTrue(desktopLiquidEngineActive(DesktopPillMaterial.LIQUID_GLASS, true, false, true))
        assertTrue(!desktopLiquidEngineActive(DesktopPillMaterial.GLASS, true, false, true))
        assertTrue(!desktopLiquidEngineActive(DesktopPillMaterial.LIQUID_GLASS, true, true, true))
    }
}
