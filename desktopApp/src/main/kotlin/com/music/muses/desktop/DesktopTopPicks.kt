package com.music.muses.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.music.muses.data.TopPicks
import com.music.muses.data.model.HomeShelf
import com.music.muses.data.model.ShelfItem
import com.music.muses.data.model.TopPick
import com.music.muses.data.model.TopPickKind
import com.music.muses.data.model.UiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/**
 * Home's two shelves of the app's own: "Top Picks for You" and "Radio", built from the account's
 * YouTube Music listening history and pulled from YouTube itself (see [TopPicks]).
 *
 * They are drawn by the Home screen that already exists, as ordinary shelves of cards, so the
 * section manager can hide, reorder and pin them (ids `app:top-picks` and `app:radio`). A station
 * card carries an id in its `browseId` (`toppick:3`, `radio:1`); [pickFor] turns it back into the
 * pick, and [TopPicks.queue] fetches the queue only when the card is tapped.
 */
internal class DesktopTopPicksModel(
    val topPicks: List<TopPick> = emptyList(),
    val radios: List<TopPick> = emptyList(),
) {
    /** Both shelves, top picks first; one that has no cards is left out. */
    val shelves: List<HomeShelf> by lazy {
        listOfNotNull(
            topPicks.mapIndexedNotNull { index, pick -> DesktopTopPicks.toItem(pick, DesktopTopPicks.TOP_PICK_PREFIX + index) }
                .takeIf { it.isNotEmpty() }
                ?.let { HomeShelf(title = DesktopTopPicks.TOP_PICKS_TITLE, items = it) },
            radios.mapIndexedNotNull { index, pick -> DesktopTopPicks.toRadioItem(pick, DesktopTopPicks.RADIO_PREFIX + index) }
                .takeIf { it.isNotEmpty() }
                ?.let { HomeShelf(title = DesktopTopPicks.RADIO_TITLE, items = it) },
        )
    }

    /** The pick behind a card id, or null for any other card (a release opens its page as usual). */
    fun pickFor(id: String?): TopPick? = when {
        id == null -> null
        id.startsWith(DesktopTopPicks.TOP_PICK_PREFIX) ->
            id.removePrefix(DesktopTopPicks.TOP_PICK_PREFIX).toIntOrNull()?.let(topPicks::getOrNull)
        id.startsWith(DesktopTopPicks.RADIO_PREFIX) ->
            id.removePrefix(DesktopTopPicks.RADIO_PREFIX).toIntOrNull()?.let(radios::getOrNull)
        else -> null
    }
}

internal object DesktopTopPicks {
    const val TOP_PICKS_TITLE = "Top Picks for You"
    const val RADIO_TITLE = "Radio"
    const val TOP_PICK_PREFIX = "toppick:"
    const val RADIO_PREFIX = "radio:"

    /** A Top Picks card as a Home card, or null when there is nothing behind it to show or play. */
    fun toItem(pick: TopPick, id: String): ShelfItem? {
        val cover = pick.images.firstOrNull()
        return when (pick.kind) {
            // A release opens its own page, like any album card on Home.
            TopPickKind.LATEST_RELEASE -> {
                val browseId = pick.browseId ?: return null
                ShelfItem(
                    title = pick.title.ifBlank { return null },
                    subtitle = listOf(pick.artistName.orEmpty(), pick.subtitle).filter { it.isNotBlank() }.joinToString(" · "),
                    thumbnailUrl = cover,
                    videoId = null,
                    browseId = browseId,
                )
            }
            TopPickKind.PERSONAL_STATION ->
                station(pick, id, "Your Station", "Made for you", cover)
            TopPickKind.MOOD -> {
                val mood = pick.mood ?: return null
                station(pick, id, moodLabel(mood.name), "Mood station", cover)
            }
            TopPickKind.ARTIST_AND_SIMILAR ->
                station(pick, id, "${pick.title} & Similar Artists", "Station", cover)
            TopPickKind.FEATURED_ARTIST ->
                station(pick, id, pick.title, pick.subtitle.ifBlank { "Shuffled" }, cover)
            TopPickKind.NEW_RELEASE_MIX ->
                station(pick, id, pick.title.ifBlank { "New Release Mix" }, pick.subtitle.ifBlank { "Made for you" }, cover)
            TopPickKind.DISCOVERY_STATION ->
                station(pick, id, "Discovery Station", "New to you", cover)
        }
    }

    /** An artist station for the Radio shelf. */
    fun toRadioItem(pick: TopPick, id: String): ShelfItem? {
        if (pick.watch == null || pick.title.isBlank()) return null
        return ShelfItem(
            title = "${pick.title} Radio",
            subtitle = "Artist station",
            thumbnailUrl = pick.images.firstOrNull(),
            videoId = null,
            browseId = id,
        )
    }

    /** "FEEL_GOOD" → "Feel Good". */
    fun moodLabel(name: String): String =
        name.lowercase().split('_').filter { it.isNotEmpty() }.joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

    /** [shelves] with [extra] at the top; a state that is not a loaded page is passed through unchanged. */
    fun withShelvesAtTop(state: UiState<List<HomeShelf>>, extra: List<HomeShelf>): UiState<List<HomeShelf>> {
        val loaded = state as? UiState.Success<List<HomeShelf>> ?: return state
        if (extra.isEmpty()) return state
        // A provider shelf of the same name would be a second copy of the same row.
        val taken = extra.map { it.title.lowercase() }.toSet()
        return UiState.Success(extra + loaded.data.filterNot { it.title.lowercase() in taken })
    }

    private fun station(pick: TopPick, id: String, title: String, subtitle: String, cover: String?): ShelfItem? {
        if (pick.watch == null && pick.kind != TopPickKind.MOOD) return null
        return ShelfItem(title = title, subtitle = subtitle, thumbnailUrl = cover, videoId = null, browseId = id)
    }
}

/**
 * Builds the two shelves once Home has loaded, and again when the account changes. Nothing is
 * shown until they are ready and a failure shows nothing, so Home is never held up by them.
 */
@Composable
internal fun rememberDesktopTopPicks(homeState: UiState<List<HomeShelf>>, signedIn: Boolean): DesktopTopPicksModel {
    var model by remember { mutableStateOf(DesktopTopPicksModel()) }
    val homeShelves: List<HomeShelf>? = (homeState as? UiState.Success<List<HomeShelf>>)?.data
    val loaded = homeShelves != null
    LaunchedEffect(loaded, signedIn) {
        if (!loaded) return@LaunchedEffect
        val shelves: List<HomeShelf> = homeShelves.orEmpty()
        model = try {
            withContext(Dispatchers.IO) {
                coroutineScope {
                    val picks = async { runCatching { TopPicks.build(shelves, TopPicks.LocalTaste()) }.getOrDefault(emptyList()) }
                    val radios = async { runCatching { TopPicks.radioStations() }.getOrDefault(emptyList()) }
                    DesktopTopPicksModel(picks.await(), radios.await())
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DesktopTopPicksModel()
        }
    }
    return model
}
