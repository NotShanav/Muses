package com.music.muses.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.music.muses.data.model.Song
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val SETTLE_MS = 2_000L
private const val GAP_MS = 750L

/**
 * Once the current song is playing and its lyrics are in, fetches the stream link and lyrics of the
 * [next] songs, one at a time. Nothing is decoded or analysed here.
 */
@Composable
internal fun DesktopPreloadNext(next: List<Song>, ready: Boolean, quality: String) {
    LaunchedEffect(next.map(Song::videoId), ready, quality) {
        if (!ready) return@LaunchedEffect
        delay(SETTLE_MS)
        withContext(Dispatchers.IO) {
            for (song in next) {
                runCatching { DesktopMusicSources.resolve(song, quality) }
                coroutineContext.ensureActive()
                // A failed lookup is dropped, so playing the song asks again.
                val lyrics = runCatching { DesktopLyricsClient.lookup(song) }.getOrNull()
                coroutineContext.ensureActive()
                if (lyrics?.isSuccess != true) DesktopLyricsClient.forget(song.videoId)
                delay(GAP_MS)
            }
        }
    }
}
