package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlin.math.roundToInt

/**
 * LIQUID L4: shared gating and constants for the top nav, its selector blob and the floating bars.
 * Only the Liquid material turns the engine on; Glass and Classic keep exactly the look they had.
 */
internal object DesktopLiquidChrome {
    const val NAV_ID = "nav"
    const val NAV_SELECTION_ID = "navSelection"
    const val BAR_BOTTOM_NAV_ID = "bar:nav"
    const val BAR_MINI_ID = "bar:mini"

    /** Blob merge distance for chrome pieces (dp). */
    const val MERGE_DP = 24f

    /** Capsule radius (dp); the engine caps it to half the short side. */
    const val CAPSULE_DP = 999f

    /** All ids this part registers; they must stay unique per window. */
    val IDS: List<String> = listOf(NAV_ID, NAV_SELECTION_ID, BAR_BOTTOM_NAV_ID, BAR_MINI_ID)

    /** Layout x (px) of the selector piece: the active tab. The glass chases it with the follow spring. */
    fun selectorOffsetPx(activeIndex: Int, tabWidthPx: Float): Int =
        if (tabWidthPx.isNaN() || tabWidthPx.isInfinite()) 0 else (activeIndex.coerceAtLeast(0) * tabWidthPx).roundToInt()

    /**
     * Translation (px) of the accent tint inside the selector piece, so that layout offset + translation
     * equals the animated position `slide * tabWidth` (one motion, not two).
     */
    fun tintTranslationPx(slide: Float, activeIndex: Int, tabWidthPx: Float): Float =
        if (slide.isNaN() || tabWidthPx.isNaN() || tabWidthPx.isInfinite()) 0f
        else (slide - activeIndex.coerceAtLeast(0)) * tabWidthPx
}

/** True when the liquid engine draws the chrome (top nav, selector, floating bars). */
@Composable
internal fun rememberDesktopLiquidChromeActive(): Boolean {
    val custom by DesktopAdvancedAppearance.config.collectAsState()
    val reduceBlur by DesktopAppearanceSettings.reduceDynamicBlur.collectAsState()
    val hostReady = LocalDesktopLiquid.current != null && LocalDesktopGlass.current != null
    return desktopLiquidEngineActive(custom.pillConfig.pillMaterial, DesktopLiquidShader.available, reduceBlur, hostReady)
}
