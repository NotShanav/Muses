package com.music.muses.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate

/** An export source that counts what it hands over, so the result summary can say what was written. */
private class CountingExportSource(private val inner: ExportSource) : ExportSource {
    var months: Int = 0
    var tracks: Int = 0
    var history: Int = 0
    var searches: Int = 0
    var events: Int = 0

    override fun listeningMonths(): List<ExportMonth> {
        val list: List<ExportMonth> = inner.listeningMonths()
        months = list.size
        tracks = list.sumOf { it.tracks.size }
        return list
    }

    override fun localHistory(): List<ExportSong> {
        val list: List<ExportSong> = inner.localHistory()
        history = list.size
        return list
    }

    override fun accountHistory(): List<ExportSong> = inner.accountHistory()

    override fun searches(): List<ExportSearch> {
        val list: List<ExportSearch> = inner.searches()
        searches = list.size
        return list
    }

    override fun events(): kotlinx.serialization.json.JsonArray? {
        val array: kotlinx.serialization.json.JsonArray? = inner.events()
        events = array?.size ?: 0
        return array
    }
}

/**
 * P15: the "Your data" group of Settings > Account and sync. Export writes one file with
 * [DesktopExporter]; import reads one with [DesktopImporter], shows what it holds, and merges only
 * when asked. All file work runs on Dispatchers.IO; the file choosers are the only thing on the UI
 * thread (they are modal by nature).
 */
@Composable
internal fun DesktopDataTransferGroup() {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var gzip by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<ImportPreview?>(null) }
    var previewName by remember { mutableStateOf("") }

    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        Text(
            "YOUR DATA",
            color = DesktopSecondary,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
        )
        Text(
            "Save your listening history, recent plays and searches to one file, or bring them back from one. " +
                "Passwords, cookies and sign-in details are never included.",
            color = DesktopSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        Row(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    val extension: String = if (gzip) ".json.gz" else ".json"
                    val chooser = javax.swing.JFileChooser().apply {
                        dialogTitle = "Export all my data"
                        selectedFile = File("muses-export-" + LocalDate.now() + extension)
                    }
                    if (chooser.showSaveDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
                        val target: File = chooser.selectedFile
                        busy = true
                        status = "Exporting…"
                        scope.launch {
                            status = withContext(Dispatchers.IO) { runExport(target, gzip) }
                            busy = false
                        }
                    }
                },
            ) { Text("Export all my data") }
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    val chooser = javax.swing.JFileChooser().apply { dialogTitle = "Import data" }
                    if (chooser.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
                        val source: File = chooser.selectedFile
                        busy = true
                        status = "Reading " + source.name + "…"
                        scope.launch {
                            val result: ImportPreview = withContext(Dispatchers.IO) { readPreview(source) }
                            previewName = source.name
                            preview = result
                            status = null
                            busy = false
                        }
                    }
                },
            ) { Text("Import data") }
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = gzip, onCheckedChange = { gzip = it }, enabled = !busy)
            Spacer(Modifier.width(4.dp))
            Text("Compress the export (.json.gz)", style = MaterialTheme.typography.bodySmall)
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        status?.let { message ->
            Text(message, Modifier.padding(top = 8.dp), color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }

    val shown: ImportPreview? = preview
    if (shown != null) {
        DesktopImportPreviewDialog(
            fileName = previewName,
            preview = shown,
            busy = busy,
            onCancel = { if (!busy) preview = null },
            onMerge = {
                busy = true
                status = "Merging…"
                scope.launch {
                    status = withContext(Dispatchers.IO) { runMerge(shown) }
                    preview = null
                    busy = false
                }
            },
        )
    }
}

@Composable
private fun DesktopImportPreviewDialog(
    fileName: String,
    preview: ImportPreview,
    busy: Boolean,
    onCancel: () -> Unit,
    onMerge: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (preview.ok) "Import " + fileName else "Can't import this file") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!preview.ok) {
                    Text(preview.error ?: "The file could not be read.")
                } else {
                    val tracks: Int = preview.months.sumOf { it.tracks.size }
                    Text("This file holds:")
                    Text("• " + preview.months.size + " months of listening (" + tracks + " track entries)")
                    Text("• " + preview.localHistory.size + " recent plays")
                    Text("• " + preview.searches.size + " recent searches")
                    if (preview.events.isNotEmpty()) Text("• " + preview.events.size + " plays of the play log")
                    if (preview.accountHistory.isNotEmpty()) {
                        Text("Account history (" + preview.accountHistory.size + ") is not imported.", color = DesktopSecondary)
                    }
                    val skipped: Int = preview.sections.sumOf { it.skipped }
                    if (skipped > 0) {
                        Text("$skipped items are damaged and will be skipped:", color = DesktopSecondary)
                        preview.sections.flatMap { it.notes }.take(5).forEach { note ->
                            Text("– $note", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text("Merging only adds to your library. Nothing is deleted or lowered, and importing the same file twice changes nothing.")
                }
            }
        },
        confirmButton = {
            if (preview.ok) TextButton(onClick = onMerge, enabled = !busy) { Text("Merge into my library") }
            else TextButton(onClick = onCancel) { Text("Close") }
        },
        dismissButton = {
            if (preview.ok) TextButton(onClick = onCancel, enabled = !busy) { Text("Cancel") }
        },
    )
}

// ── File work (called on Dispatchers.IO; each returns a sentence for the user) ──

private fun runExport(target: File, gzip: Boolean): String {
    val counting = CountingExportSource(DesktopLiveExportSource())
    val temp = File(target.path + ".part")
    return try {
        temp.outputStream().buffered().use { out -> DesktopExporter.export(counting, out, gzip) }
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        "Exported " + counting.months + " months of listening, " + counting.history + " recent plays and " +
            counting.searches + " searches" + (if (counting.events > 0) ", " + counting.events + " plays of the play log" else "") + " to " + target.name + "."
    } catch (e: Exception) {
        runCatching { temp.delete() }
        "The export did not work: " + (e.message ?: "the file could not be written") + ". Nothing was changed."
    }
}

private fun readPreview(source: File): ImportPreview = try {
    source.inputStream().buffered().use { input -> DesktopImporter.preview(input) }
} catch (e: Exception) {
    DesktopImporter.preview(ByteArray(0)).copy(error = "The file could not be opened: " + (e.message ?: "unknown error"))
}

private fun runMerge(preview: ImportPreview): String = try {
    val result: ImportResult = DesktopImporter.apply(preview)
    when {
        result.error != null -> result.error
        result.failures.isNotEmpty() ->
            "Part of the import did not work (" + result.failures.joinToString("; ") + "). The rest was merged."
        result.monthsChanged == 0 && result.historyAdded == 0 && result.searchesAdded == 0 && result.eventsAdded == 0 ->
            "Nothing new: your library already had everything in this file."
        else -> "Merged " + result.monthsChanged + " months, " + result.historyAdded +
            " recent plays, " + result.searchesAdded + " searches and " + result.eventsAdded + " logged plays."
    }
} catch (e: Exception) {
    "The import did not work: " + (e.message ?: "unknown error") + ". Your library was not changed."
}
