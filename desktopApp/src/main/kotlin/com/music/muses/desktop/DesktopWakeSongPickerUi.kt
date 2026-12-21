package com.music.muses.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.muses.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * WAKE X1: "Pick a song" for a wake phrase. Two ways in, one tap each: search (the same search the app uses, results
 * as you type) or any playlist (local or the account's). Tapping a song returns it; nothing is played or stored here.
 */

private enum class WakePickTab { SEARCH, PLAYLISTS }

private val WAKE_PICKER_HEIGHT = 300.dp

@Composable
internal fun WakeSongPickerDialog(
    onPick: (Song) -> Unit,
    onClose: () -> Unit,
) {
    var tab: WakePickTab by remember { mutableStateOf(WakePickTab.SEARCH) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Pick a song") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        colors = desktopChipColors(),
                        selected = tab == WakePickTab.SEARCH,
                        onClick = { tab = WakePickTab.SEARCH },
                        label = { Text("Search") },
                    )
                    FilterChip(
                        colors = desktopChipColors(),
                        selected = tab == WakePickTab.PLAYLISTS,
                        onClick = { tab = WakePickTab.PLAYLISTS },
                        label = { Text("Playlists") },
                    )
                }
                Spacer(Modifier.height(10.dp))
                when (tab) {
                    WakePickTab.SEARCH -> WakePickSearch(onPick)
                    WakePickTab.PLAYLISTS -> WakePickPlaylists(onPick)
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
private fun WakePickSearch(onPick: (Song) -> Unit) {
    var query: String by remember { mutableStateOf("") }
    var results: List<Song> by remember { mutableStateOf<List<Song>>(emptyList()) }
    var busy: Boolean by remember { mutableStateOf(false) }
    var failed: Boolean by remember { mutableStateOf(false) }

    // Results follow the typing after a short pause. A newer query cancels the older request.
    LaunchedEffect(query) {
        failed = false
        if (!WakeSongPick.searchable(query)) {
            results = emptyList()
            busy = false
            return@LaunchedEffect
        }
        busy = true
        delay(350)
        try {
            val found: List<Song> = withContext(Dispatchers.IO) { DesktopWakePickSources.search(query) }
            results = found
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            results = emptyList()
            failed = true
        } finally {
            busy = false
        }
    }

    OutlinedTextField(
        value = query,
        onValueChange = { v: String -> query = v.take(80) },
        singleLine = true,
        label = { Text("Song or artist") },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    val note: String? = when {
        !WakeSongPick.searchable(query) -> "Type at least ${WakeSongPick.MIN_QUERY_LETTERS} letters."
        busy -> "Searching..."
        failed -> "The search did not work. Check your connection and try again."
        results.isEmpty() -> "No songs found."
        else -> null
    }
    if (note != null) {
        Text(note, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
    } else {
        WakeSongList(results, onPick)
    }
}

@Composable
private fun WakePickPlaylists(onPick: (Song) -> Unit) {
    val lists: List<WakePickPlaylist> = remember { DesktopWakePickSources.playlists() }
    var open: WakePickPlaylist? by remember { mutableStateOf<WakePickPlaylist?>(null) }
    var songs: List<Song> by remember { mutableStateOf<List<Song>>(emptyList()) }
    var loading: Boolean by remember { mutableStateOf(false) }

    val current: WakePickPlaylist? = open
    LaunchedEffect(current?.key) {
        songs = emptyList()
        if (current == null) return@LaunchedEffect
        loading = true
        try {
            songs = withContext(Dispatchers.IO) { DesktopWakePickSources.songsOf(current) }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            songs = emptyList()
        } finally {
            loading = false
        }
    }

    if (current == null) {
        if (lists.isEmpty()) {
            Text(
                "No playlists yet. Create one in Muses, or use Search.",
                color = DesktopSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            return
        }
        LazyColumn(Modifier.fillMaxWidth().height(WAKE_PICKER_HEIGHT)) {
            items(lists, key = { l: WakePickPlaylist -> l.key }) { l: WakePickPlaylist ->
                Text(
                    l.title,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().clickable { open = l }.padding(vertical = 10.dp),
                )
            }
        }
    } else {
        Row(Modifier.fillMaxWidth()) {
            TextButton(onClick = { open = null }) { Text("Back") }
            Text(
                current.title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 10.dp, start = 8.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        when {
            loading -> Text("Loading...", color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
            songs.isEmpty() -> Text("No songs in this playlist.", color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
            else -> WakeSongList(songs, onPick)
        }
    }
}

@Composable
private fun WakeSongList(songs: List<Song>, onPick: (Song) -> Unit) {
    LazyColumn(Modifier.fillMaxWidth().height(WAKE_PICKER_HEIGHT)) {
        items(songs, key = { s: Song -> s.videoId }) { s: Song ->
            Text(
                WakeSongPick.rowLabel(s),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().clickable { onPick(s) }.padding(vertical = 9.dp),
            )
        }
    }
}
