package com.music.muses.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * P12: the small-window rules, kept out of `DesktopApp.kt` so the hooks there are one-liners.
 *
 * Uses the four-way [DesktopSizeClass] from P11 (`DesktopWindowClass.kt`: Wide 1100 dp and up,
 * Medium 700 to 1099, Compact 500 to 699, Mini under 500), so these rules switch at the same
 * widths as the top bar and sidebar. Wide returns the old behaviour for every rule. Mini is
 * treated like Compact here (mini mode shows the full-screen player anyway).
 */
internal object DesktopCompactMath {

    /** Under this width the window shows the full-screen player only (mini mode). */
    const val MINI_MODE_BELOW_DP: Float = 500f

    private const val MEDIUM_CARD_SCALE: Float = 0.88f
    private const val COMPACT_CARD_SCALE: Float = 0.76f
    private const val MIN_CARD_DP: Float = 96f

    fun isMiniMode(widthDp: Float): Boolean = widthDp.isFinite() && widthDp > 0f && widthDp < MINI_MODE_BELOW_DP

    /** Medium and Compact drop the secondary pill controls (shuffle, repeat, buds). */
    fun hideSecondary(windowClass: DesktopSizeClass): Boolean = windowClass != DesktopSizeClass.WIDE

    /** Which pill element ids are drawn in [windowClass]. Wide: all of them, as before. */
    fun pillShows(id: String, windowClass: DesktopSizeClass): Boolean = when (windowClass) {
        DesktopSizeClass.WIDE -> true
        DesktopSizeClass.MEDIUM -> id != "shuffle" && id != "repeat" && id != "buds"
        // Art, title, play/pause and next only.
        DesktopSizeClass.COMPACT, DesktopSizeClass.MINI -> id == "artwork" || id == "metadata" || id == "play" || id == "next"
    }

    /** The progress bar and the time line need width; Compact keeps the title alone. */
    fun pillShowsProgress(windowClass: DesktopSizeClass): Boolean = windowClass != DesktopSizeClass.COMPACT && windowClass != DesktopSizeClass.MINI

    /** A shelf card's width, smaller in narrower windows; never below [MIN_CARD_DP]. */
    fun shelfCardWidth(baseDp: Float, windowClass: DesktopSizeClass): Float {
        val scale: Float = when (windowClass) {
            DesktopSizeClass.WIDE -> 1f
            DesktopSizeClass.MEDIUM -> MEDIUM_CARD_SCALE
            DesktopSizeClass.COMPACT, DesktopSizeClass.MINI -> COMPACT_CARD_SCALE
        }
        if (windowClass == DesktopSizeClass.WIDE) return baseDp
        return (baseDp * scale).coerceAtLeast(MIN_CARD_DP).coerceAtMost(baseDp)
    }

    /** The album column of a song row, only where there is room for it. */
    fun showAlbumColumn(windowClass: DesktopSizeClass): Boolean = windowClass == DesktopSizeClass.WIDE

    /** The duration column, dropped in Compact so the row's buttons are never squeezed out. */
    fun showDuration(windowClass: DesktopSizeClass): Boolean = windowClass != DesktopSizeClass.COMPACT && windowClass != DesktopSizeClass.MINI
}

/**
 * The action cluster of a collection row: a fixed width where it is wide (so the duration column
 * lines up down the table), its natural width in Compact so the buttons can never be clipped.
 */
internal fun Modifier.desktopCompactActions(windowClass: DesktopSizeClass, fixedWidth: Dp): Modifier =
    if (windowClass == DesktopSizeClass.COMPACT || windowClass == DesktopSizeClass.MINI) this else this.width(fixedWidth)

/**
 * Mini mode (window under 500 dp): the full-screen player is what the window shows. This opens it
 * when the window gets that small, or when a track appears while it is. It is keyed on those two
 * only, so the back button (which closes the player) is not undone on the next recomposition.
 */
@Composable
internal fun DesktopMiniModeAutoOpen(hasSong: Boolean, playerOpen: Boolean, open: () -> Unit) {
    val mini: Boolean = DesktopCompactMath.isMiniMode(LocalDesktopAdaptive.current.widthDp)
    LaunchedEffect(mini, hasSong) {
        if (mini && hasSong && !playerOpen) open()
    }
}

/** The back-to-library button of mini mode, top start over the player. */
@Composable
internal fun BoxScope.DesktopMiniBackButton(onBack: () -> Unit) {
    Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = "Back to library",
        tint = Color.White,
        modifier = Modifier
            .align(Alignment.TopStart)
            .padding(start = 8.dp, top = 8.dp)
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(onClick = onBack)
            .padding(8.dp),
    )
}
