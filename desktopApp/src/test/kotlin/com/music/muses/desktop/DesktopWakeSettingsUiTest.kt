package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WAKE W5: the pure rules behind the wake word settings (status text, take progress, gating, detaching). */
class DesktopWakeSettingsUiTest {

    private fun model(aliases: List<String> = emptyList()): WakeModel {
        val frames: Array<FloatArray> = arrayOf(floatArrayOf(1f, 2f, 3f), floatArrayOf(4f, 5f, 6f))
        return WakeModel(listOf(WakeTemplate(frames)), 3f, aliases)
    }

    // ---- status line ----

    @Test
    fun statusSaysVoiceIsOffFirst() {
        val text: String = WakeSettingsLogic.statusLine(voiceOn = false, model = model(), label = "Hey Muses")
        assertContains(text, "Voice commands are off")
    }

    @Test
    fun statusSaysNotSetUpWithoutAModel() {
        val text: String = WakeSettingsLogic.statusLine(voiceOn = true, model = null, label = "Hey Muses")
        assertContains(text, "Not set up")
    }

    @Test
    fun statusReadyNamesThePhraseAndTheSpeechCheck() {
        val on: String = WakeSettingsLogic.statusLine(true, model(listOf("hey muses")), "Computer")
        assertContains(on, "Ready")
        assertContains(on, "Computer")
        assertContains(on, "speech check is on")
        val off: String = WakeSettingsLogic.statusLine(true, model(), "Computer")
        assertContains(off, "speech check is off")
    }

    @Test
    fun statusFallsBackToTheDefaultNameWhenTheLabelIsBlank() {
        val text: String = WakeSettingsLogic.statusLine(true, model(), "   ")
        assertContains(text, WakeSettingsLogic.DEFAULT_NAME)
    }

    // ---- takes ----

    @Test
    fun takeProgressCountsFromOneAndEndsAtTheTarget() {
        assertEquals("Take 1 of 6", WakeSettingsLogic.takeProgress(0, 6, false))
        assertEquals("Take 4 of 6", WakeSettingsLogic.takeProgress(3, 6, false))
        assertEquals("All 6 takes recorded.", WakeSettingsLogic.takeProgress(6, 6, false))
        assertEquals("Listening... say it now.", WakeSettingsLogic.takeProgress(2, 6, true))
    }

    @Test
    fun acceptedTextShowsProgressAndTheLastTake() {
        assertEquals("Good. 2 of 6 done.", WakeSettingsLogic.acceptedText(2, 6))
        assertEquals("Good. All 6 takes are in.", WakeSettingsLogic.acceptedText(6, 6))
    }

    @Test
    fun everyRejectionReasonHasPlainWords() {
        val reasons: List<String> =
            listOf("too short", "too long", "too quiet", "too different", "microphone problem")
        val seen = HashSet<String>()
        for (r in reasons) {
            val text: String = WakeSettingsLogic.rejectionText(r)
            assertTrue(text.isNotBlank(), r)
            assertFalse(text == r, r)
            assertTrue(seen.add(text), "each reason has its own sentence: $r")
        }
        assertContains(WakeSettingsLogic.rejectionText("something new"), "Try again")
    }

    @Test
    fun doneTextSaysWhetherTheSpeechCheckIsOn() {
        assertContains(WakeSettingsLogic.doneText(true), "speech check is on")
        assertContains(WakeSettingsLogic.doneText(false), "speech check is off")
    }

    // ---- preset gating ----

    @Test
    fun saveNeedsBothMessagesToBeNull() {
        assertTrue(WakeSettingsLogic.canSavePreset(null, null))
        assertFalse(WakeSettingsLogic.canSavePreset("x", null))
        assertFalse(WakeSettingsLogic.canSavePreset(null, "y"))
        assertFalse(WakeSettingsLogic.canSavePreset("x", "y"))
    }

    @Test
    fun emptyFieldsAreNotValidAndShowNoMessageYet() {
        assertNotNull(WakePresetValidation.trigger("", emptyList(), null))
        assertNotNull(WakePresetValidation.command("", emptyList()))
        assertNull(WakeSettingsLogic.shownMessage("", "Type the phrase you will say."))
        assertNull(WakeSettingsLogic.shownMessage("   ", "Type the phrase you will say."))
        assertEquals("Too short.", WakeSettingsLogic.shownMessage("ab", "Too short."))
        assertNull(WakeSettingsLogic.shownMessage("ab", null))
    }

    @Test
    fun aKnownCommandPassesAndGibberishDoesNot() {
        assertNull(WakePresetValidation.command("next song", emptyList()))
        assertNotNull(WakePresetValidation.command("blah blah blah", emptyList()))
    }

    @Test
    fun addPresetStopsAtTheLimit() {
        assertTrue(WakeSettingsLogic.canAddPreset(0))
        assertTrue(WakeSettingsLogic.canAddPreset(WakePresetJson.MAX_PRESETS - 1))
        assertFalse(WakeSettingsLogic.canAddPreset(WakePresetJson.MAX_PRESETS))
        assertFalse(WakeSettingsLogic.canAddPreset(WakePresetJson.MAX_PRESETS + 5))
    }

    // ---- small labels ----

    @Test
    fun sensitivityTextIsAPercentInsideZeroToOneHundred() {
        assertEquals("0%", WakeSettingsLogic.sensitivityText(0f))
        assertEquals("50%", WakeSettingsLogic.sensitivityText(0.5f))
        assertEquals("100%", WakeSettingsLogic.sensitivityText(1f))
        assertEquals("100%", WakeSettingsLogic.sensitivityText(7f))
        assertEquals("0%", WakeSettingsLogic.sensitivityText(-3f))
    }

    @Test
    fun everyPlayingModeHasALabelAndADetail() {
        val labels = HashSet<String>()
        for (m in WakePlayingMode.values()) {
            assertTrue(labels.add(WakeSettingsLogic.playingLabel(m)))
            assertTrue(WakeSettingsLogic.playingDetail(m).isNotBlank())
        }
        assertEquals(setOf("Same", "Stricter", "Off"), labels)
    }

    // ---- detaching the model from the enrollment's arrays ----

    @Test
    fun detachedModelSurvivesTheEnrollmentBeingZeroFilled() {
        val original: WakeModel = model(listOf("hey muses", "hey musis"))
        val detached: WakeModel = WakeSettingsLogic.detach(original)

        // What WakeEnrollment.clear() does to the arrays it kept.
        for (t in original.templates) for (frame in t.frames) frame.fill(0f)

        assertEquals(1, detached.templates.size)
        assertEquals(listOf(1f, 2f, 3f), detached.templates[0].frames[0].toList())
        assertEquals(listOf(4f, 5f, 6f), detached.templates[0].frames[1].toList())
        assertEquals(3f, detached.baseThreshold)
        assertEquals(listOf("hey muses", "hey musis"), detached.aliases)
    }

    @Test
    fun detachCopiesEveryArray() {
        val original: WakeModel = model()
        val detached: WakeModel = WakeSettingsLogic.detach(original)
        assertNotSame(original.templates[0], detached.templates[0])
        assertNotSame(original.templates[0].frames[0], detached.templates[0].frames[0])
        assertNotSame(original.aliases, detached.aliases)
    }
}
