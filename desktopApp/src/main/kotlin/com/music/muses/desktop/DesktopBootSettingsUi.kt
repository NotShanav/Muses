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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun bootModeLabel(mode: BootPlayMode): String = when (mode) {
    BootPlayMode.ALWAYS -> "Always"
    BootPlayMode.AFTER_RESTART -> "After restart"
    BootPlayMode.ONCE_A_DAY -> "Once a day"
    BootPlayMode.NEVER -> "Never"
}

internal fun bootImageSourceLabel(source: BootImageSource): String = when (source) {
    BootImageSource.BUILT_IN -> "Built-in"
    BootImageSource.MINE -> "My images"
    BootImageSource.BOTH -> "Both"
}

/**
 * Settings > Experimental > "Startup animation": when it plays, a button that plays it now over the live UI,
 * the picture source (bundled / the user's folder / both) and the random order switch.
 * `rowVisible(title, subtitle)` is the settings search filter; `toggle` is the settings switch row.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun DesktopBootSettingsRows(
    rowVisible: @Composable (String, String) -> Boolean,
    toggle: @Composable (title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) -> Unit,
) {
    BootWhenRow(rowVisible)
    BootImagesRow(rowVisible)
    val shuffleTitle = "Random order"
    val shuffleSubtitle = "Shuffle the pictures on every start so the animation is never the same fixed queue. " +
        "Off plays them in the same order each time."
    val shuffle: Boolean by DesktopBootImages.shuffle.collectAsState()
    toggle(shuffleTitle, shuffleSubtitle, shuffle, DesktopBootImages::setShuffle)
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun BootWhenRow(rowVisible: @Composable (String, String) -> Boolean) {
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun BootImagesRow(rowVisible: @Composable (String, String) -> Boolean) {
    val title = "Animation pictures"
    val subtitle = "Muses ships with its own pictures. Choose My images to use yours instead: put " +
        "${BootImageRules.MIN_USER_IMAGES} to ${BootImageRules.MAX_USER_IMAGES} pictures (JPG, PNG, WebP, BMP or GIF, " +
        "any size or shape) in the folder below. Both mixes yours with the built-in ones."
    if (!rowVisible(title, subtitle)) return
    val source: BootImageSource by DesktopBootImages.source.collectAsState()
    var scan: BootFolderScan? by remember { mutableStateOf(null) }
    var tick: Int by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(tick) {
        scan = withContext(Dispatchers.IO) { runCatching { DesktopBootImages.scanSummary() }.getOrNull() }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = DesktopSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in BootImageSource.values()) {
                FilterChip(
                    colors = desktopChipColors(),
                    selected = source == option,
                    onClick = { DesktopBootImages.setSource(option) },
                    label = { Text(bootImageSourceLabel(option)) },
                )
            }
        }
        val current: BootFolderScan? = scan
        if (current != null) {
            Text(
                BootImageRules.statusLine(source, current.count),
                style = MaterialTheme.typography.bodySmall,
                color = DesktopSecondary,
            )
            Text("Folder: ${current.folder}", style = MaterialTheme.typography.bodySmall, color = DesktopSecondary)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                scope.launch {
                    withContext(Dispatchers.IO) { DesktopBootImages.openFolder() }
                    tick += 1
                }
            }) { Text("Open images folder") }
            OutlinedButton(onClick = { tick += 1 }) { Text("Rescan folder") }
        }
    }
}
