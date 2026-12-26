package com.music.muses.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

    if (rowVisible("Lyric style", "desktop lyrics font genre preview " + DeskStyle.entries.joinToString(" ") { it.label })) {
        val kept by DesktopDeskLyrics.remembered.collectAsState()
        Text("Style", style = MaterialTheme.typography.bodyMedium)
        DeskStyleGrid(kept ?: config.style) { DesktopDeskLyrics.pickStyle(it) }
        Text(
            if (kept != null) "This song's style is remembered." else "Pick a style while a song plays and it is remembered for that song.",
            style = MaterialTheme.typography.bodySmall,
        )
        if (kept != null) TextButton(onClick = { DesktopDeskLyrics.forgetSongStyle() }) { Text("Forget this song's style") }
    }
    if (rowVisible("Move lyrics", "desktop lyrics drag position resize size scroll reset")) {
        Text("Hold Ctrl + Alt, then drag the lyrics to move them or scroll to resize them. Each style and side keeps its own spot and size.", style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { DesktopDeskLyrics.resetPositions() }) { Text("Reset positions and sizes") }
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

/** Each style's picture, drawn once and kept while the app runs. */
private val stylePictures = java.util.concurrent.ConcurrentHashMap<DeskStyle, ImageBitmap>()

/** Not lazy: the settings page already scrolls, and there are only a handful of styles. */
@Composable
private fun DeskStyleGrid(picked: DeskStyle, onPick: (DeskStyle) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        val columns = (maxWidth / 200.dp).toInt().coerceIn(2, 5)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DeskStyle.entries.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { style ->
                        DeskStyleTile(style, style == picked, Modifier.weight(1f)) { onPick(style) }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun DeskStyleTile(style: DeskStyle, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val picture by produceState(stylePictures[style], style) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                runCatching { DeskStylePreview.picture(style).toComposeImageBitmap() }.getOrNull()
            }?.also { stylePictures[style] = it }
        }
    }
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.clip(shape).selectable(selected = selected, role = Role.RadioButton, onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(DeskStylePreview.WIDTH.toFloat() / DeskStylePreview.HEIGHT)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.06f))
                .border(
                    if (selected) 3.dp else 1.dp,
                    if (selected) DesktopAccent else Color.White.copy(alpha = 0.12f),
                    shape,
                ),
        ) {
            picture?.let {
                // Under the border, so the ring of the picked style stays visible.
                Image(it, contentDescription = null, Modifier.fillMaxSize().padding(if (selected) 3.dp else 1.dp).clip(shape), filterQuality = FilterQuality.High)
            }
        }
        Text(
            style.label,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) DesktopAccent else DesktopSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun <T> DeskChoice(title: String, choices: List<T>, picked: T, label: (T) -> String, onPick: (T) -> Unit) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.desktopHorizontalScroll(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
