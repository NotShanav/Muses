package com.music.muses.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

/*
 * P11: the width classes of the compact layout (Wide 1100 and up, Medium 700 to 1099, Compact 500 to
 * 699, Mini under 500, all in dp).
 *
 * NAMING: the repo already has `DesktopWindowClass { COMPACT, MEDIUM, EXPANDED }` and
 * `LocalDesktopWindowClass` in DesktopAdaptive.kt (360 T2, breakpoints 600 and 980). They are left
 * alone, so this four-way class is `DesktopSizeClass` / `LocalDesktopSizeClass` / `sizeClassFor`.
 * P12 should read `LocalDesktopSizeClass`.
 */
internal enum class DesktopSizeClass { WIDE, MEDIUM, COMPACT, MINI }

/** Width in dp to its class. Boundaries: 500, 700 and 1100 belong to the wider class. NaN is Mini. */
internal fun sizeClassFor(widthDp: Float): DesktopSizeClass = when {
    !(widthDp >= DesktopSizeClassMath.COMPACT_FROM_DP) -> DesktopSizeClass.MINI
    widthDp < DesktopSizeClassMath.MEDIUM_FROM_DP -> DesktopSizeClass.COMPACT
    widthDp < DesktopSizeClassMath.WIDE_FROM_DP -> DesktopSizeClass.MEDIUM
    else -> DesktopSizeClass.WIDE
}

/** Where the legacy sidebar goes: nowhere (Modern interface), full, a narrow icon rail, or a drawer behind a menu button. */
internal enum class DesktopSidebarPlacement { NONE, FULL, RAIL, DRAWER }

internal object DesktopSizeClassMath {
    const val WIDE_FROM_DP = 1100f
    const val MEDIUM_FROM_DP = 700f
    const val COMPACT_FROM_DP = 500f

    /** Factor on the horizontal page padding. Wide is exactly 1 (today's look). */
    fun pageHorizontalFactor(sizeClass: DesktopSizeClass): Float = when (sizeClass) {
        DesktopSizeClass.WIDE -> 1f
        DesktopSizeClass.MEDIUM -> 0.75f
        DesktopSizeClass.COMPACT -> 0.5f
        DesktopSizeClass.MINI -> 0.5f
    }

    /** Modern top bar: the three tabs show icons only below Medium. */
    fun tabsIconOnly(sizeClass: DesktopSizeClass): Boolean =
        sizeClass == DesktopSizeClass.COMPACT || sizeClass == DesktopSizeClass.MINI

    fun sidebarPlacement(sizeClass: DesktopSizeClass, modernMode: Boolean): DesktopSidebarPlacement = when {
        modernMode -> DesktopSidebarPlacement.NONE
        sizeClass == DesktopSizeClass.WIDE -> DesktopSidebarPlacement.FULL
        sizeClass == DesktopSizeClass.MEDIUM -> DesktopSidebarPlacement.RAIL
        else -> DesktopSidebarPlacement.DRAWER
    }
}

/** The class of the shell's current width. Provided once by `DesktopFrame` (COMPACT P11 hook). */
internal val LocalDesktopSizeClass = compositionLocalOf { DesktopSizeClass.WIDE }

/** Convenience for composables that only need the current class. */
@Composable
internal fun currentDesktopSizeClass(): DesktopSizeClass = LocalDesktopSizeClass.current
