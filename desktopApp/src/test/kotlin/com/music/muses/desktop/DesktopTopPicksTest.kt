package com.music.muses.desktop

import com.music.muses.data.model.HomeShelf
import com.music.muses.data.model.ShelfItem
import com.music.muses.data.model.TopPick
import com.music.muses.data.model.TopPickKind
import com.music.muses.data.model.TopPickMood
import com.music.muses.data.model.UiState
import com.music.muses.data.model.WatchTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopTopPicksTest {
    private val watch = WatchTarget("RDEMabc", "v1")

    @Test
    fun aStationCardCarriesItsIdAndTheCover() {
        val item = DesktopTopPicks.toItem(
            TopPick(kind = TopPickKind.FEATURED_ARTIST, title = "Artist", subtitle = "1M monthly listeners", images = listOf("u"), watch = watch),
            "toppick:2",
        )
        assertNotNull(item)
        assertEquals("Artist", item.title)
        assertEquals("toppick:2", item.browseId)
        assertEquals("u", item.thumbnailUrl)
        assertNull(item.videoId)
    }

    @Test
    fun aCardWithNothingBehindItIsLeftOut() {
        assertNull(DesktopTopPicks.toItem(TopPick(kind = TopPickKind.PERSONAL_STATION), "toppick:0"))
        assertNull(DesktopTopPicks.toItem(TopPick(kind = TopPickKind.LATEST_RELEASE, title = "T"), "toppick:0"))
        assertNull(DesktopTopPicks.toRadioItem(TopPick(kind = TopPickKind.ARTIST_AND_SIMILAR, title = "A"), "radio:0"))
    }

    @Test
    fun aMoodNeedsNoQueueAheadOfTheTap() {
        val item = DesktopTopPicks.toItem(TopPick(kind = TopPickKind.MOOD, mood = TopPickMood.FEEL_GOOD), "toppick:1")
        assertEquals("Feel Good", item?.title)
    }

    @Test
    fun aReleaseOpensItsOwnPage() {
        val item = DesktopTopPicks.toItem(
            TopPick(kind = TopPickKind.LATEST_RELEASE, title = "Album", artistName = "A", subtitle = "2026", browseId = "MPREx"),
            "toppick:0",
        )
        assertEquals("MPREx", item?.browseId)
        assertNull(DesktopTopPicksModel(listOf(TopPick(kind = TopPickKind.LATEST_RELEASE, browseId = "MPREx"))).pickFor("MPREx"))
    }

    @Test
    fun theModelHandsBackThePickBehindAnId() {
        val top = TopPick(kind = TopPickKind.FEATURED_ARTIST, title = "A", watch = watch)
        val radio = TopPick(kind = TopPickKind.ARTIST_AND_SIMILAR, title = "B", watch = watch)
        val model = DesktopTopPicksModel(listOf(top), listOf(radio))
        assertEquals(top, model.pickFor("toppick:0"))
        assertEquals(radio, model.pickFor("radio:0"))
        assertNull(model.pickFor("toppick:5"))
        assertNull(model.pickFor("radio:x"))
        assertNull(model.pickFor(null))
        assertEquals(listOf("Top Picks for You", "Radio"), model.shelves.map { it.title })
        assertEquals("B Radio", model.shelves[1].items.single().title)
    }

    @Test
    fun anEmptyModelAddsNoShelves() {
        assertTrue(DesktopTopPicksModel().shelves.isEmpty())
        val state = UiState.Success(listOf(HomeShelf("Quick picks", listOf(ShelfItem("t", "s", null, "v", null)))))
        assertEquals(state, DesktopTopPicks.withShelvesAtTop(state, emptyList()))
    }

    @Test
    fun theShelvesGoOnTopAndANamesakeProviderShelfIsNotDoubled() {
        val ours = HomeShelf("Radio", listOf(ShelfItem("A Radio", "Artist station", null, null, "radio:0")))
        val state = UiState.Success(listOf(HomeShelf("Radio", emptyList()), HomeShelf("Quick picks", emptyList())))
        val merged = DesktopTopPicks.withShelvesAtTop(state, listOf(ours)) as UiState.Success
        assertEquals(listOf("Radio", "Quick picks"), merged.data.map { it.title })
        assertEquals("radio:0", merged.data.first().items.single().browseId)
        assertEquals(UiState.Loading, DesktopTopPicks.withShelvesAtTop(UiState.Loading, listOf(ours)))
    }
}
