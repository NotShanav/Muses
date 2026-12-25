package com.music.muses.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Settings > Experimental > Karaoke: the switch, and the vocal level while it is on. */
@Composable
internal fun DesktopKaraokeSettingsRows(
    rowVisible: @Composable (String, String) -> Boolean,
    toggle: @Composable (String, String, Boolean, (Boolean) -> Unit) -> Unit,
) {
    val enabled by DesktopKaraokeSettings.enabled.collectAsState()
    val level by DesktopKaraokeSettings.level.collectAsState()
    toggle(
        "Karaoke (experimental)",
        "Turns the lead vocal down on any song. AutoMix and crossfade pause while it is on.",
        enabled,
    ) { DesktopKaraokeSettings.setEnabled(it) }
    if (enabled && !DesktopAnalysisRuntime.available) {
        Text(
            "Karaoke can't run: the audio analysis library did not load in this build.",
            color = DesktopSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    if (enabled && rowVisible("Vocal level", "Karaoke")) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Vocal level", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${(level * 100).roundToInt()}%", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
            }
            DesktopBareSlider(level, { DesktopKaraokeSettings.setLevel((it * 100).roundToInt() / 100f) })
        }
    }
}
