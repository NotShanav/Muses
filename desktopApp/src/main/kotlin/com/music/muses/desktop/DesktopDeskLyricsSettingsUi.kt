package com.music.muses.desktop

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Settings > Experimental > Desktop lyrics. */
@Composable
internal fun DesktopDeskLyricsSettingsRows(
    rowVisible: @Composable (title: String, subtitle: String) -> Boolean,
    toggle: @Composable (title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) -> Unit,
) {
    val config by DesktopDeskLyrics.config.collectAsState()
    toggle(
        "Desktop lyrics (experimental)",
        "Animated lyrics on your desktop, behind your apps. Clicks pass through.",
        config.enabled,
    ) { on -> DesktopDeskLyrics.update { it.copy(enabled = on) } }
    if (!config.enabled) return

    val status by DesktopDeskLyrics.status.collectAsState()
    if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall, color = DesktopSecondary)

    if (rowVisible("Move lyrics", "desktop lyrics drag position reset")) {
        Text("Hold Ctrl + Alt and drag the lyrics to move them. Each style keeps its own spot.", style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { DesktopDeskLyrics.resetPositions() }) { Text("Reset positions") }
    }
    if (rowVisible("Lyric style", "desktop lyrics font genre")) {
        val kept by DesktopDeskLyrics.remembered.collectAsState()
        DeskChoice("Style", DeskStyle.entries, kept ?: config.style, { it.label }) { v -> DesktopDeskLyrics.pickStyle(v) }
        Text(
            if (kept != null) "This song's style is remembered." else "Pick a style while a song plays and it is remembered for that song.",
            style = MaterialTheme.typography.bodySmall,
        )
        if (kept != null) TextButton(onClick = { DesktopDeskLyrics.forgetSongStyle() }) { Text("Forget this song's style") }
    }
    if (rowVisible("Lyric position", "desktop lyrics left right")) {
        DeskChoice("Position", DeskSide.entries, config.side, { it.label }) { v -> DesktopDeskLyrics.update { it.copy(side = v) } }
    }
    if (rowVisible("Pronunciation", "desktop lyrics romanization")) {
        DeskChoice("Pronunciation (sends lyrics to Google Translate)", DeskPronunciation.entries, config.pronunciation, { it.label }) { v ->
            DesktopDeskLyrics.update { it.copy(pronunciation = v) }
        }
    }
    if (config.pronunciation == DeskPronunciation.UNDER) {
        toggle(
            "Larger pronunciation",
            "Show the pronunciation large and the original small under it.",
            config.largerPronunciation,
        ) { on -> DesktopDeskLyrics.update { it.copy(largerPronunciation = on) } }
    }
    toggle(
        "Look up genre for Auto style",
        "Sends the song title and artist to Apple's iTunes search.",
        config.genreLookup,
    ) { on -> DesktopDeskLyrics.update { it.copy(genreLookup = on) } }
    toggle(
        "Keep clear of the centre clock",
        "Lyrics stay out of the clock widget's area.",
        config.keepClearOfClock,
    ) { on -> DesktopDeskLyrics.update { it.copy(keepClearOfClock = on) } }
    if (config.keepClearOfClock) {
        val area = config.clock
        fun set(next: DeskClockArea) = DesktopDeskLyrics.update { it.copy(clock = next) }
        DeskEdge("Clock left edge", area.left, 0.15f..0.5f) { set(area.copy(left = it)) }
        DeskEdge("Clock right edge", area.right, 0.5f..0.85f) { set(area.copy(right = it)) }
        DeskEdge("Clock top edge", area.top, 0.1f..0.5f) { set(area.copy(top = it)) }
        DeskEdge("Clock bottom edge", area.bottom, 0.5f..0.75f) { set(area.copy(bottom = it)) }
    }
}

@Composable
private fun <T> DeskChoice(title: String, choices: List<T>, picked: T, label: (T) -> String, onPick: (T) -> Unit) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { choice ->
                FilterChip(selected = choice == picked, onClick = { onPick(choice) }, label = { Text(label(choice)) })
            }
        }
    }
}

@Composable
private fun DeskEdge(title: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Text("$title: ${(value * 100).toInt()} %", style = MaterialTheme.typography.bodySmall)
    Slider(value = value, onValueChange = onChange, valueRange = range)
}
