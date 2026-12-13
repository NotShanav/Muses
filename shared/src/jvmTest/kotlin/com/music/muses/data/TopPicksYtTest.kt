package com.music.muses.data

import com.music.muses.data.model.WatchTarget
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TopPicksYtTest {
    private fun response(header: String) = Json.parseToJsonElement("""{"header":$header}""").jsonObject

    @Test
    fun artistHeaderButtonsBecomeWatchTargets() {
        val json = response(
            """{"musicImmersiveHeaderRenderer":{
              "startRadioButton":{"buttonRenderer":{"navigationEndpoint":{"watchEndpoint":
                {"playlistId":"RDEMabc","videoId":"v1","params":"wAEB%3D%3D"}}}},
              "playButton":{"buttonRenderer":{"navigationEndpoint":{"watchEndpoint":
                {"playlistId":"RDAOxyz","videoId":"v2"}}}}}}""",
        )
        assertEquals(WatchTarget("RDEMabc", "v1", "wAEB=="), TopPicksYt.headerWatchTarget(json, "startRadioButton"))
        assertEquals(WatchTarget("RDAOxyz", "v2", null), TopPicksYt.headerWatchTarget(json, "playButton"))
    }

    @Test
    fun aHeaderWithoutTheButtonGivesNothingAndNeverThrows() {
        assertNull(TopPicksYt.headerWatchTarget(response("""{"musicImmersiveHeaderRenderer":{}}"""), "startRadioButton"))
        assertNull(TopPicksYt.headerWatchTarget(response("""{"somethingElse":{}}"""), "playButton"))
        assertNull(TopPicksYt.headerWatchTarget(Json.parseToJsonElement("{}").jsonObject, "playButton"))
    }

    @Test
    fun aTrackRadioIsTheRdamvmMixOfThatTrack() {
        assertEquals(WatchTarget("RDAMVMid1", "id1", null), TopPicksYt.radioOf("id1"))
    }

    @Test
    fun theMoodForTheHourIsAlwaysOneOfTheCoreMoods() {
        repeat(50) { hour ->
            val mood = TopPicks.moodFor(LocalDateTime.of(2026, 12, 13, hour % 24, 0))
            assertTrue(mood.isCoreMood)
        }
    }
}
