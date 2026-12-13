package com.music.muses.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.muses.ui.player.LyricsAnchor

/**
 * "Current line: Top / Center", a two-option chip row that sits beside the lyrics blur toggle in
 * Settings. Top is the default and how the panel has always scrolled.
 */
@Composable
internal fun DesktopLyricsAnchorRow() {
    val anchor: LyricsAnchor by DesktopPlayerSettings.lyricsAnchor.collectAsState()
    Column(Modifier.padding(vertical = 10.dp)) {
        Text("Current line", style = MaterialTheme.typography.bodyLarge)
        Text(
            "Where the line being sung sits in the lyrics panel",
            color = DesktopSecondary,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            LyricsAnchor.entries.forEach { option: LyricsAnchor ->
                FilterChip(
                    colors = desktopChipColors(),
                    selected = anchor == option,
                    onClick = { DesktopPlayerSettings.setLyricsAnchor(option) },
                    label = { Text(if (option == LyricsAnchor.TOP) "Top" else "Center") },
                )
            }
        }
    }
}
