package com.music.muses.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopCreditsTest {
    @Test
    fun noEntryNameIsUsedTwice() {
        val names: List<String> = DesktopCredits.entries.map { it.name.trim().lowercase() }
        assertEquals(names.size, names.toSet().size, "duplicate credit names: " + names.groupBy { it }.filter { it.value.size > 1 }.keys)
    }

    @Test
    fun everyEntryHasANameAUseALicenceAndAnHttpsLink() {
        DesktopCredits.entries.forEach { credit ->
            assertTrue(credit.name.isNotBlank(), "blank name")
            assertTrue(credit.use.isNotBlank(), "${credit.name}: blank use")
            assertTrue(credit.licence.isNotBlank(), "${credit.name}: blank licence")
            assertTrue(credit.url.startsWith("https://"), "${credit.name}: link is not https: ${credit.url}")
            assertFalse(credit.url.contains(" "), "${credit.name}: link has a space")
        }
    }

    @Test
    fun everyGroupHasEntries() {
        DesktopCreditGroup.entries.forEach { group ->
            assertTrue(DesktopCredits.inGroup(group).isNotEmpty(), "${group.name} is empty")
        }
    }

    @Test
    fun theProjectsNamedInTheNoticeFilesAreCredited() {
        val names: Set<String> = DesktopCredits.entries.map { it.name }.toSet()
        assertTrue("BitChord" in names)
        assertTrue("QuickBuds" in names)
        assertTrue("sherpa-onnx" in names)
    }

    @Test
    fun aboutHoldsCreditsAndTheMemoryReport() {
        assertEquals(
            listOf(DesktopSettingsSection.CREDITS, DesktopSettingsSection.DIAGNOSTICS),
            DesktopSettingsCategory.ABOUT.sections,
        )
        assertEquals(DesktopSettingsCategory.ABOUT, categoryOf(DesktopSettingsSection.DIAGNOSTICS))
        assertFalse(DesktopSettingsSection.DIAGNOSTICS in DesktopSettingsCategory.ADVANCED.sections)
    }
}
