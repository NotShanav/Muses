package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** WAKE X3: with no learned spoken form the wake word is still taken off the front, using the name the owner typed. */
class DesktopWakeLabelFallbackTest {

    private fun rest(heard: String, aliases: List<String>, label: String): String? {
        val v: WakeVerdict = WakeVerifier.verify(heard, aliases, label)
        return (v as? WakeVerdict.Accepted)?.rest
    }

    @Test
    fun theWakeWordIsStrippedEvenWhenTheRecogniserSpelledItDifferently() {
        // "Javis" is one edit from "Jarvis".
        assertEquals("Protocol Broken Heart", rest("Hey Javis Protocol Broken Heart", emptyList(), "Hey Jarvis"))
        assertEquals("next song", rest("hey jarvis next song", emptyList(), "Hey Jarvis"))
    }

    @Test
    fun anOpeningFillerBeforeTheWakeWordIsSkipped() {
        assertEquals("next", rest("um hey jarvis next", emptyList(), "Hey Jarvis"))
    }

    @Test
    fun theWakeWordAloneLeavesNothing() {
        assertEquals("", rest("hey jarvis", emptyList(), "Hey Jarvis"))
        assertEquals(WakeDecision.NeedMore, WakeSession.decide("hey jarvis", emptyList(), emptyList(), "Hey Jarvis"))
    }

    @Test
    fun textThatDoesNotStartWithTheNameIsLeftAlone() {
        assertEquals("play something", rest("play something", emptyList(), "Hey Jarvis"))
        assertEquals("Hey Muses next", rest("Hey Muses next", emptyList(), "Hey Jarvis"))
    }

    @Test
    fun aBlankNameChangesNothing() {
        assertEquals("hey jarvis next", rest("hey jarvis next", emptyList(), ""))
        assertEquals("hey jarvis next", rest("hey jarvis next", emptyList(), "   "))
    }

    @Test
    fun learnedAliasesStillDecideAndTheNameIsIgnored() {
        assertEquals(WakeVerdict.Rejected, WakeVerifier.verify("hey aunty next", listOf("hey jarvis"), "Hey Jarvis"))
        assertEquals("next", rest("hey jarvis next", listOf("hey jarvis"), "Something Else"))
    }

    @Test
    fun aPresetIsMatchedAfterTheNameIsStripped() {
        val preset = WakePreset("a", "protocol broken heart", "next song")
        val d: WakeDecision = WakeSession.decide("Hey Javis Protocol Broken Heart", emptyList(), listOf(preset), "Hey Jarvis")
        assertEquals(WakeDecision.Preset(preset), d)
    }

    @Test
    fun withoutTheNameThePresetCannotMatchWhichWasTheBug() {
        val preset = WakePreset("a", "protocol broken heart", "next song")
        val d: WakeDecision = WakeSession.decide("Hey Javis Protocol Broken Heart", emptyList(), listOf(preset))
        assertTrue(d is WakeDecision.Normal)
    }
}
