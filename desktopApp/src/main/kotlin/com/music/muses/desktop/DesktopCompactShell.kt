package com.music.muses.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/*
 * P11: the legacy sidebar in narrow windows. Medium shows a narrow icon rail, Compact and Mini hide
 * the sidebar behind a menu button in the top bar (it opens over the page as a drawer). New code
 * lives here; DesktopApp.kt only has small hooks marked `// COMPACT P11 hook`.
 */

/** How [DesktopSidebar] draws itself. FULL and DRAWER are the 220 dp sidebar; RAIL is icons only. */
internal enum class DesktopSidebarMode { FULL, RAIL, DRAWER }

internal val LocalDesktopSidebarMode = compositionLocalOf { DesktopSidebarMode.FULL }

/** Whether the drawer is open. Created by `DesktopFrame`, toggled by the legacy top bar's menu button. */
internal class DesktopSidebarDrawer {
    var open: Boolean by mutableStateOf(false)
}

internal val LocalDesktopSidebarDrawer = compositionLocalOf<DesktopSidebarDrawer?> { null }

/** The sidebar in the row beside the page: full at Wide, a rail at Medium, nothing otherwise. */
@Composable
internal fun DesktopSidebarSlot(placement: DesktopSidebarPlacement, sidebar: @Composable () -> Unit) {
    when (placement) {
        DesktopSidebarPlacement.FULL -> CompositionLocalProvider(LocalDesktopSidebarMode provides DesktopSidebarMode.FULL) { sidebar() }
        DesktopSidebarPlacement.RAIL -> CompositionLocalProvider(LocalDesktopSidebarMode provides DesktopSidebarMode.RAIL) { sidebar() }
        DesktopSidebarPlacement.DRAWER, DesktopSidebarPlacement.NONE -> Unit
    }
}

/** The drawer over the page (Compact and Mini, legacy interface), with a scrim that closes it. */
@Composable
internal fun DesktopSidebarDrawerHost(
    placement: DesktopSidebarPlacement,
    drawer: DesktopSidebarDrawer,
    sidebar: @Composable () -> Unit,
) {
    if (placement != DesktopSidebarPlacement.DRAWER || !drawer.open) return
    Box(Modifier.fillMaxSize().zIndex(3f)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { drawer.open = false },
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(220.dp)
                .background(MaterialTheme.colorScheme.background),
        ) {
            CompositionLocalProvider(LocalDesktopSidebarMode provides DesktopSidebarMode.DRAWER) { sidebar() }
        }
    }
}

/** One row of the rail. */
internal class DesktopRailItem(
    val icon: ImageVector,
    val label: String,
    val selected: Boolean,
    val dividerBefore: Boolean = false,
    val onClick: () -> Unit,
)

/** The icon rail: [items] from the top, [footer] at the bottom. Labels are hidden, kept as descriptions. */
@Composable
internal fun DesktopSidebarRail(items: List<DesktopRailItem>, footer: DesktopRailItem) {
    Box(
        Modifier
            .width(RAIL_WIDTH_DP.dp)
            .fillMaxHeight()
            .desktopWindowGlass(DesktopChromeEdge.END, fade = 0.07f),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 12.dp)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                items.forEach { item ->
                    if (item.dividerBefore) {
                        Spacer(Modifier.height(6.dp))
                        HorizontalDivider(color = desktopChromeDivider())
                        Spacer(Modifier.height(6.dp))
                    }
                    DesktopRailButton(item)
                }
            }
            HorizontalDivider(color = desktopChromeDivider())
            Spacer(Modifier.height(6.dp))
            DesktopRailButton(footer)
        }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(1.dp)
                .fillMaxHeight()
                .background(desktopChromeDivider()),
        )
    }
}

@Composable
private fun DesktopRailButton(item: DesktopRailItem) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (item.selected) Color.White.copy(alpha = 0.12f) else Color.Transparent)
            .fluidClickable(item.onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            item.icon,
            item.label,
            tint = if (item.selected) DesktopAccent else DesktopSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

private const val RAIL_WIDTH_DP = 64
