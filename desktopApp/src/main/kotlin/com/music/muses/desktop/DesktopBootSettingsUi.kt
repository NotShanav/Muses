package com.music.muses.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal fun bootModeLabel(mode: BootPlayMode): String = when (mode) {
    BootPlayMode.ALWAYS -> "Always"
    BootPlayMode.AFTER_RESTART -> "After restart"
    BootPlayMode.ONCE_A_DAY -> "Once a day"
    BootPlayMode.NEVER -> "Never"
}

/**
 * Settings > Experimental > "Startup animation": when it plays, and a button that plays it now over the live UI.
 * `rowVisible(title, subtitle)` is the settings search filter.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun DesktopBootSettingsRows(rowVisible: @Composable (String, String) -> Boolean) {
    val title = "Startup animation (experimental)"
    val subtitle = "A short animation of ribbons and pictures while Muses starts, ending in the Muses icon. " +
        "Off by default. After restart means the first start after the PC itself restarted."
    if (!rowVisible(title, subtitle)) return
    val mode: BootPlayMode by DesktopBootSettings.mode.collectAsState()
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = DesktopSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in BootPlayMode.values()) {
                FilterChip(
                    colors = desktopChipColors(),
                    selected = mode == option,
                    onClick = { DesktopBootSettings.setMode(option) },
                    label = { Text(bootModeLabel(option)) },
                )
            }
        }
        OutlinedButton(onClick = { DesktopBootSession.requestPreview() }) { Text("Preview animation") }
    }
}
