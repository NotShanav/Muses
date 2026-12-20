package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WAKE W3: alias learning, verification, preset matching, validation and the JSON helpers. Pure text. */
class DesktopWakeTextTest {

    private val aliases: List<String> = listOf("hey muses", "hey musis", "hey museums")

    private fun preset(
        id: String,
        trigger: String,
        command: String = "next song",
        enabled: Boolean = true,
    ): WakePreset = WakePreset(id = id, trigger = trigger, command = command, enabled = enabled)

    // ---- aliases ----

    @Test
    fun learnsAliasesMostFrequentFirst() {
        val learned: List<String> = WakeAliasLearner.learn(
            listOf("hey muses", "hey musis", "hey muses", "hey museums"),
        )
        assertEquals(listOf("hey muses", "hey musis", "hey museums"), learned)
    }

    @Test
    fun learnNormalisesAndUsesTheMostCommonLength() {
        val learned: List<String> = WakeAliasLearner.learn(listOf("Hey, Muses!", "hey muses.", "hey muses play"))
        assertEquals(listOf("hey muses"), learned)
    }

    @Test
    fun learnIsCappedAtFourAndHandlesEmptyInput() {
        val many = listOf("aa bb", "cc dd", "ee ff", "gg hh", "ii jj", "kk ll")
        assertEquals(4, WakeAliasLearner.learn(many).size)
        assertTrue(WakeAliasLearner.learn(emptyList()).isEmpty())
        assertTrue(WakeAliasLearner.learn(listOf("", "  ", "...")).isEmpty())
    }

    // ---- verifier ----

    @Test
    fun acceptsTheWakeWordAndReturnsTheRest() {
        assertEquals(WakeVerdict.Accepted("play bad guy"), WakeVerifier.verify("hey musis play bad guy", aliases))
        assertEquals(WakeVerdict.Accepted("play bad guy"), WakeVerifier.verify("Hey Muses, play bad guy", aliases))
        assertEquals(WakeVerdict.Accepted(""), WakeVerifier.verify("hey muses", aliases))
    }

    @Test
    fun skipsOneOpeningFillerAndToleratesAJoinedWord() {
        assertEquals(WakeVerdict.Accepted("next song"), WakeVerifier.verify("okay hey muses next song", aliases))
        assertEquals(WakeVerdict.Accepted("pause"), WakeVerifier.verify("um hey muses pause", aliases))
        assertEquals(WakeVerdict.Accepted("pause"), WakeVerifier.verify("heymuses pause", aliases))
    }

    @Test
    fun keepsApostrophesInTheRest() {
        assertEquals(WakeVerdict.Accepted("play don't stop"), WakeVerifier.verify("hey muses play don't stop", aliases))
    }

    @Test
    fun rejectsOtherSpeech() {
        assertEquals(WakeVerdict.Rejected, WakeVerifier.verify("play bad guy", aliases))
        assertEquals(WakeVerdict.Rejected, WakeVerifier.verify("what is the weather today", aliases))
        assertEquals(WakeVerdict.Rejected, WakeVerifier.verify("", aliases))
        assertEquals(WakeVerdict.Rejected, WakeVerifier.verify("hey siri play bad guy", aliases))
    }

    @Test
    fun noAliasesAcceptsEverythingUnchanged() {
        assertEquals(WakeVerdict.Accepted("anything at all"), WakeVerifier.verify("anything at all", emptyList()))
        assertEquals(WakeVerdict.Accepted(""), WakeVerifier.verify("", emptyList()))
    }

    // ---- words ----

    @Test
    fun wordComparison() {
        assertTrue(WakeWords.same("daddys", "daddies"))
        assertTrue(WakeWords.same("musis", "muses"))
        assertFalse(WakeWords.same("play", "pray"))
        assertFalse(WakeWords.same("", "home"))
        assertEquals(1, WakeWords.editDistance("muses", "musis"))
        assertEquals(3, WakeWords.editDistance("abc", ""))
    }

    // ---- preset matching ----

    @Test
    fun presetsHitOnTheWholeTrigger() {
        val list = listOf(preset("a", "daddy's home"))
        assertEquals("a", WakePresetMatcher.match("daddy's home", list)?.id)
        assertEquals("a", WakePresetMatcher.match("daddys home", list)?.id)
        assertEquals("a", WakePresetMatcher.match("daddies home", list)?.id)
        assertEquals("a", WakePresetMatcher.match("okay daddy's home please", list)?.id)
        assertNull(WakePresetMatcher.match("daddy", list))
        assertNull(WakePresetMatcher.match("play daddy's home", list))
        assertNull(WakePresetMatcher.match("", list))
    }

    @Test
    fun disabledPresetsNeverMatchAndTheLongestWins() {
        val off = listOf(preset("a", "movie night", enabled = false))
        assertNull(WakePresetMatcher.match("movie night", off))
        val both = listOf(preset("short", "movie night"), preset("long", "movie nights"))
        assertEquals("long", WakePresetMatcher.match("movie night", both)?.id)
    }

    // ---- validation ----

    @Test
    fun triggerValidation() {
        assertNull(WakePresetValidation.trigger("daddy's home", emptyList(), null))
        assertNotNull(WakePresetValidation.trigger("", emptyList(), null))
        assertNotNull(WakePresetValidation.trigger("home", emptyList(), null))
        assertNull(WakePresetValidation.trigger("housewarming", emptyList(), null))
        assertNotNull(WakePresetValidation.trigger("next song", emptyList(), null))
        val existing = listOf(preset("a", "daddys home"))
        assertNotNull(WakePresetValidation.trigger("daddy's home", existing, null))
        assertNull(WakePresetValidation.trigger("daddy's home", existing, "a"))
    }

    @Test
    fun commandValidation() {
        assertNotNull(WakePresetValidation.command("", emptyList()))
        assertNotNull(WakePresetValidation.command("   ", emptyList()))
        assertNull(WakePresetValidation.command("next song", emptyList()))
        assertNull(WakePresetValidation.command("play bad guy", emptyList()))
        assertNotNull(WakePresetValidation.command("blah blah blah", emptyList()))
    }

    // ---- storage helpers ----

    @Test
    fun jsonRoundTripAndBadData() {
        val list = listOf(preset("a", "daddy's home", "play bad guy"), preset("b", "movie night", enabled = false))
        assertEquals(list, WakePresetJson.decode(WakePresetJson.encode(list)))
        assertTrue(WakePresetJson.decode("not json").isEmpty())
        assertTrue(WakePresetJson.decode("").isEmpty())
        assertTrue(WakePresetJson.decode("{}").isEmpty())
    }

    @Test
    fun jsonIgnoresUnknownKeysAndDropsBrokenRows() {
        val text = """[{"id":"1","trigger":"a b","command":"next song","extra":5},
            {"id":"2","trigger":"c d","command":""},
            {"id":"1","trigger":"dup dup","command":"pause"}]"""
        val back: List<WakePreset> = WakePresetJson.decode(text)
        assertEquals(1, back.size)
        assertTrue(back[0].silent)
        assertTrue(back[0].enabled)
    }

    @Test
    fun upsertRemoveAndTheLimit() {
        var list: List<WakePreset> = emptyList()
        list = WakePresetJson.upserted(list, preset("a", " one two "))
        assertEquals("one two", list[0].trigger)
        list = WakePresetJson.upserted(list, preset("a", "three four"))
        assertEquals(1, list.size)
        assertEquals("three four", list[0].trigger)
        list = WakePresetJson.removed(list, "a")
        assertTrue(list.isEmpty())
        for (i in 0 until 40) list = WakePresetJson.upserted(list, preset("id$i", "word$i pair"))
        assertEquals(WakePresetJson.MAX_PRESETS, list.size)
    }
}
