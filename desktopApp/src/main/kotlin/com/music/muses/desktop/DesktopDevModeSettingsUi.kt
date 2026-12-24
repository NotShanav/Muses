package com.music.muses.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.nio.file.Files
import java.nio.file.Path

/*
 * DEV D4: the "Developer mode" rows of Settings > Experimental. Same row pattern as the other
 * experimental groups: the caller supplies the search filter and the toggle row.
 */

@Composable
internal fun DesktopDevModeSettingsRows(
    rowVisible: @Composable (title: String, subtitle: String) -> Boolean,
    toggle: @Composable (title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) -> Unit,
) {
    val enabled by DesktopDevMode.enabled.collectAsState()
    toggle(
        "Developer mode",
        "For people who build and test Muses: shows where Muses keeps your voice model, trained wake word, covers and " +
            "start-up pictures, lets you keep them across uninstalls and test builds, and lets you move that folder.",
        enabled,
        DesktopDevMode::setEnabled,
    )
    if (!enabled) return

    val keep by DesktopDevMode.keepData.collectAsState()
    toggle(
        "Keep my data when Muses is uninstalled",
        "Off (the normal setting): your voice model, trained wake word, covers and start-up pictures are stored with the app, " +
            "so a clean uninstall removes them like any other app. On: they are stored in a separate folder that uninstalling, " +
            "reinstalling or updating Muses, including test builds, leaves alone. Takes effect at the next start; your data " +
            "moves by itself.",
        keep,
    ) { value -> DesktopDevMode.setKeepData(value) }

    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<DevDataInfo?>(null) }
    var tick by remember { mutableStateOf(0) }
    var note by remember { mutableStateOf("") }
    LaunchedEffect(tick, keep) { info = withContext(Dispatchers.IO) { runCatching { DesktopDevMode.describe() }.getOrNull() } }

    if (!rowVisible("Data folder", "Where Muses keeps the voice model, wake word and other durable data")) return
    val current = info
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text("Data folder", style = MaterialTheme.typography.bodyLarge)
        if (current == null) {
            Text("Reading...", color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
        } else {
            Text(current.root.toString(), style = MaterialTheme.typography.bodyMedium)
            DesktopDevMode.summaryLines(current).forEach { line ->
                Text(line, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (note.isNotBlank()) Text(note, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                scope.launch(Dispatchers.IO) { openFolder(DesktopDataHome.folder("voice").parent ?: DesktopDataHome.root()) }
            }) { Text("Open data folder") }
            OutlinedButton(onClick = {
                scope.launch(Dispatchers.IO) { DesktopTrackLog.directory?.let { openFolder(it) } }
            }) { Text("Open log folder") }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                scope.launch(Dispatchers.IO) {
                    val chosen = chooseFolder(current?.root)
                    if (chosen != null) {
                        DesktopDataHome.setOverride(chosen.toString())
                        note = "Folder saved. Restart Muses and your data moves there by itself."
                        tick += 1
                    }
                }
            }) { Text("Change data folder...") }
            if (current?.savedOverride != null) {
                OutlinedButton(onClick = {
                    DesktopDataHome.setOverride(null)
                    note = "Back to the default folder. Restart Muses and your data moves back by itself."
                    tick += 1
                }) { Text("Use the default folder") }
            }
        }
    }
}

private fun openFolder(dir: Path) {
    runCatching {
        Files.createDirectories(dir)
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            Desktop.getDesktop().open(dir.toFile())
        }
    }
}

private fun chooseFolder(start: Path?): Path? = runCatching {
    val chooser = javax.swing.JFileChooser(start?.parent?.toFile() ?: java.io.File(System.getProperty("user.home")))
    chooser.fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY
    chooser.dialogTitle = "Muses data folder (voice model, wake word, covers)"
    if (chooser.showOpenDialog(null) != javax.swing.JFileChooser.APPROVE_OPTION) return null
    chooser.selectedFile?.toPath()
}.getOrNull()
