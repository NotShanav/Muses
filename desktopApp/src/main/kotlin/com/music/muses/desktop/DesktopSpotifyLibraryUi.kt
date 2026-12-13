package com.music.muses.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.muses.data.model.Song
import com.music.muses.data.model.isMatchMissing
import com.music.muses.data.model.isMatchPending
import com.music.muses.data.spotify.SpotifyImportTrack
import com.music.muses.data.spotify.SpotifyImporter
import com.music.muses.data.spotify.SpotifyLibrary
import com.music.muses.data.spotify.SpotifyPlaylist
import com.music.muses.data.spotify.SpotifyTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** At most this many searches for YouTube Music versions run at once. */
private const val MATCH_AT_ONCE = 4

private sealed interface SpotifyLoad {
    data object Loading : SpotifyLoad
    data object NeedsSignIn : SpotifyLoad
    data class Failed(val message: String) : SpotifyLoad
    data class Ready(val playlists: List<SpotifyPlaylist>) : SpotifyLoad
}

/**
 * Spotify only supplies the playlists and the track lists. Each track is matched to a YouTube Music
 * version in the background and played through Muses's normal queue and source; Spotify audio is
 * never played.
 *
 * Shows the library (playlists plus Liked Songs), and a playlist page whose rows start pending and
 * become playable as the matcher resolves them. Leaving a page cancels its matching.
 *
 * [cookieKey] changes when the cookie is saved, which reloads the library. [onSignIn] opens the
 * existing Spotify cookie setup.
 */
@Composable
internal fun DesktopSpotifyLibraryUi(
    cookieKey: String,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onPlay: (songs: List<Song>, startIndex: Int, sourceTitle: String) -> Unit,
    contentPadding: PaddingValues,
) {
    var load by remember { mutableStateOf<SpotifyLoad>(SpotifyLoad.Loading) }
    var open by remember { mutableStateOf<SpotifyPlaylist?>(null) }
    var language by remember { mutableStateOf<String?>(null) }
    var reloads by remember { mutableIntStateOf(0) }

    LaunchedEffect(cookieKey, reloads) {
        load = SpotifyLoad.Loading
        load = loadSpotifyPlaylists()
    }

    Column(Modifier.fillMaxSize().padding(contentPadding)) {
        val playlist = open
        if (playlist != null) {
            SpotifyPlaylistPage(
                playlist = playlist,
                language = language,
                onLanguage = { language = it },
                onBack = { open = null },
                onSignIn = onSignIn,
                onPlay = onPlay,
            )
            return@Column
        }
        SpotifyHeader(title = "Spotify", onBack = onBack)
        when (val state = load) {
            SpotifyLoad.Loading -> SpotifyMessage("Loading your Spotify library…", Modifier.weight(1f))
            SpotifyLoad.NeedsSignIn -> SpotifySignInMessage(Modifier.weight(1f), onSignIn)
            is SpotifyLoad.Failed -> SpotifyMessage(state.message, Modifier.weight(1f), "Try again") { reloads++ }
            is SpotifyLoad.Ready -> {
                LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)) {
                    items(state.playlists, key = { it.id }) { item ->
                        SpotifyListRow(
                            imageUrl = item.imageUrl,
                            title = item.name,
                            subtitle = item.owner.orEmpty(),
                            alpha = 1f,
                            onClick = { open = item },
                        )
                    }
                    item {
                        TextButton(onClick = { DesktopSpotifyAuth.clear(); reloads++ }) {
                            Text("Forget my Spotify cookie", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotifyPlaylistPage(
    playlist: SpotifyPlaylist,
    language: String?,
    onLanguage: (String?) -> Unit,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onPlay: (List<Song>, Int, String) -> Unit,
) {
    var tracks by remember(playlist.id) { mutableStateOf<List<SpotifyTrack>>(emptyList()) }
    var tracksDone by remember(playlist.id) { mutableStateOf(false) }
    var failure by remember(playlist.id) { mutableStateOf<SpotifyLoad?>(null) }
    var rows by remember(playlist.id, language) { mutableStateOf<List<Song>>(emptyList()) }
    var reloads by remember(playlist.id) { mutableIntStateOf(0) }

    LaunchedEffect(playlist.id, reloads) {
        tracks = emptyList()
        tracksDone = false
        failure = null
        try {
            SpotifyLibrary.tracks(playlist.id) { page -> tracks = page }
            tracksDone = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = spotifyFailure(e)
        }
    }

    // The matcher: bounded, and cancelled with this effect when the page is left or the language changes.
    LaunchedEffect(playlist.id, language, tracksDone) {
        if (!tracksDone) return@LaunchedEffect
        val list: List<SpotifyTrack> = tracks
        rows = list.map { track ->
            DesktopSpotifyMatchCache.get(DesktopSpotifyRows.cacheKey(track.id, language))
                ?.let { DesktopSpotifyRows.resolved(track, it) }
                ?: DesktopSpotifyRows.pending(track)
        }
        val gate = Semaphore(MATCH_AT_ONCE)
        coroutineScope {
            list.forEachIndexed { index, track ->
                if (!rows[index].isMatchPending) return@forEachIndexed
                launch {
                    val match: Song? = gate.withPermit { withContext(Dispatchers.IO) { matchSpotifyTrack(track, language) } }
                    if (match != null) DesktopSpotifyMatchCache.put(DesktopSpotifyRows.cacheKey(track.id, language), match)
                    rows = rows.toMutableList().also { current ->
                        if (index < current.size) {
                            current[index] = match?.let { DesktopSpotifyRows.resolved(track, it) } ?: DesktopSpotifyRows.missing(track)
                        }
                    }
                }
            }
        }
    }

    // Until the matcher has set the rows up, the tracks read so far show as pending.
    val shown: List<Song> = if (rows.size == tracks.size) rows else tracks.map(DesktopSpotifyRows::pending)
    val playable: List<Song> = DesktopSpotifyRows.playable(shown)

    Column(Modifier.fillMaxSize()) {
        SpotifyHeader(title = playlist.name, onBack = onBack)
        when (val problem = failure) {
            SpotifyLoad.NeedsSignIn -> { SpotifySignInMessage(Modifier.weight(1f), onSignIn); return@Column }
            is SpotifyLoad.Failed -> { SpotifyMessage(problem.message, Modifier.weight(1f), "Try again") { reloads++ }; return@Column }
            else -> Unit
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                DesktopSpotifyRows.summary(shown) + if (!tracksDone) "…" else "",
                color = DesktopSecondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(enabled = playable.isNotEmpty(), onClick = { onPlay(playable, 0, playlist.name) }) { Text("Play") }
            TextButton(enabled = playable.isNotEmpty(), onClick = { onPlay(playable.shuffled(), 0, playlist.name) }) { Text("Shuffle") }
        }
        // The import language option: how a search is steered. No filter by default.
        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(DesktopSpotifyRows.LANGUAGES) { option ->
                FilterChip(
                    colors = desktopChipColors(),
                    selected = language == option,
                    onClick = { onLanguage(option) },
                    label = { Text(DesktopSpotifyRows.languageLabel(option)) },
                )
            }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)) {
            itemsIndexed(shown, key = { index, song -> "$index:${song.videoId}" }) { index, song ->
                SpotifyListRow(
                    imageUrl = song.thumbnailUrl,
                    title = song.title,
                    subtitle = DesktopSpotifyRows.status(song),
                    alpha = if (song.isMatchMissing || song.isMatchPending) 0.55f else 1f,
                    onClick = {
                        // Only a resolved row plays; the queue is every resolved song, from this one on.
                        val start = DesktopSpotifyRows.queueIndex(shown, index)
                        if (start != null) onPlay(playable, start, playlist.name)
                    },
                )
            }
        }
    }
}

@Composable
private fun SpotifyHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) {
            Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = DesktopSecondary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(4.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SpotifyListRow(imageUrl: String?, title: String, subtitle: String, alpha: Float, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp).alpha(alpha),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsyncImage(model = imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = DesktopSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SpotifySignInMessage(modifier: Modifier, onSignIn: () -> Unit) =
    SpotifyMessage("Sign in with your Spotify cookie", modifier, "Add cookie", onSignIn)

@Composable
private fun SpotifyMessage(message: String, modifier: Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(message, style = MaterialTheme.typography.titleMedium)
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

/** The library, or why not. Never throws: no cookie and an expired token both read as needing sign-in. */
private suspend fun loadSpotifyPlaylists(): SpotifyLoad {
    if (!DesktopSpotifyAuth.hasCookie) return SpotifyLoad.NeedsSignIn
    return try {
        SpotifyLoad.Ready(SpotifyLibrary.playlists())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        spotifyFailure(e)
    }
}

/** An expired or missing sign-in is its own state; anything else is a plain, secret-free message. */
private fun spotifyFailure(e: Exception): SpotifyLoad =
    if (e is IllegalStateException && e.message?.contains("sign-in expired", ignoreCase = true) == true) {
        SpotifyLoad.NeedsSignIn
    } else {
        SpotifyLoad.Failed("Couldn't reach Spotify. Check your connection and try again.")
    }

/** The YouTube Music version of [track], or null. With a [language], the search is steered toward it. */
private suspend fun matchSpotifyTrack(track: SpotifyTrack, language: String?): Song? =
    try {
        if (language == null) {
            SpotifyImporter.matchTrack(track)
        } else {
            SpotifyImporter.resolveToSongs(listOf(SpotifyImportTrack(track.title, track.artist)), language) { _, _ -> }
                .first.firstOrNull()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
