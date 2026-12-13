package com.music.muses.data

import com.music.muses.data.innertube.Innertube
import com.music.muses.data.innertube.InnertubeParser
import com.music.muses.data.model.ArtistPage
import com.music.muses.data.model.ShelfItem
import com.music.muses.data.model.Song
import com.music.muses.data.model.WatchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URLDecoder

/**
 * The YouTube Music calls the Top Picks row and the Radio shelf need that the repository does not
 * have: an artist's landing page with its Mix and Shuffle buttons, a watch queue started from a
 * playlist, and the "Mixed for you" page. All of it is YouTube's own data. A new file so the big
 * repository stays as it is; the only edit elsewhere is `Innertube.nextPlaylist`.
 */
internal object TopPicksYt {

    /** An artist's landing page, and the two queues the header's buttons start. */
    data class ArtistLanding(
        val page: ArtistPage,
        /** The header's Mix button: the artist's radio, them and the artists around them. */
        val radio: WatchTarget?,
        /** The header's Shuffle button: the artist's own catalogue, shuffled. */
        val shuffle: WatchTarget?,
    )

    /** The landing page alone, one request. A Top Picks card needs the header and each shelf's first card. */
    suspend fun artistLanding(browseId: String): Result<ArtistLanding> = io {
        val response = Innertube.browse(browseId)
        ArtistLanding(
            page = InnertubeParser.parseArtistPage(response),
            radio = headerWatchTarget(response, "startRadioButton"),
            shuffle = headerWatchTarget(response, "playButton"),
        )
    }

    /**
     * The queue a watch target starts: a mix, a playlist radio, or an artist's Mix or Shuffle button.
     * Music videos are dropped, as everywhere a queue is built for the listener rather than picked.
     */
    suspend fun watchQueue(target: WatchTarget): Result<List<Song>> = io {
        InnertubeParser.parseWatchQueue(
            Innertube.nextPlaylist(target.playlistId, target.videoId, target.params),
        ).filterNot { it.isVideo }
    }

    /**
     * The cards of the signed-in "Mixed for you" page: My Supermix, Discover Mix, New Release Mix and
     * the numbered My Mixes. Empty when signed out.
     */
    suspend fun mixedForYou(): Result<List<ShelfItem>> = io {
        if (Innertube.cookie == null) return@io emptyList()
        InnertubeParser.parseLibraryItems(Innertube.browse("FEmusic_mixed_for_you"))
    }

    /** A radio seeded from one track: what YouTube Music plays after it. */
    fun radioOf(videoId: String): WatchTarget = WatchTarget(playlistId = "RDAMVM$videoId", videoId = videoId)

    /**
     * The queue behind one of the artist header's buttons: `startRadioButton` is Mix (an `RDEM…`
     * radio), `playButton` is Shuffle (`RDAO…`). Both are a `watchEndpoint` carrying a seed track and
     * params; the params arrive percent-encoded and are decoded here, since `next` wants them as base64.
     */
    internal fun headerWatchTarget(response: JsonObject, button: String): WatchTarget? {
        val header = response.obj("header") ?: return null
        val renderer = header.obj("musicImmersiveHeaderRenderer") ?: header.obj("musicVisualHeaderRenderer") ?: return null
        val endpoint = renderer.obj(button)?.obj("buttonRenderer")?.obj("navigationEndpoint")?.obj("watchEndpoint")
            ?: return null
        val playlistId = endpoint.str("playlistId") ?: return null
        return WatchTarget(
            playlistId = playlistId,
            videoId = endpoint.str("videoId"),
            params = endpoint.str("params")?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) },
        )
    }

    private fun JsonElement?.obj(key: String): JsonObject? = (this as? JsonObject)?.get(key) as? JsonObject

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private suspend fun <T> io(block: suspend () -> T): Result<T> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(block())
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
