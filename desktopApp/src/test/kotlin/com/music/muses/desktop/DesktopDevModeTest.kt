package com.music.muses.desktop

import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** DEV D6: the sentences the Developer mode screen shows, so a warning cannot silently disappear. */
class DesktopDevModeTest {

    private fun info(
        inside: Boolean = false, env: Boolean = false, saved: String? = null, keep: Boolean = true,
        survives: Boolean = !inside && (keep || env || saved != null),
    ) = DevDataInfo(
        root = Paths.get("D", "MusesData"), insideInstall = inside, fromEnvironment = env, savedOverride = saved,
        keepData = keep, survivesUninstall = survives,
        voiceBytes = 640L shl 20, voiceModelPresent = true, wakeWordTrained = true, coverFiles = 3, bootPictures = 5,
    )

    @Test
    fun formatsSizes() {
        assertEquals("0 B", DesktopDevMode.formatBytes(0))
        assertEquals("2 KB", DesktopDevMode.formatBytes(2048))
        assertEquals("640 MB", DesktopDevMode.formatBytes(640L shl 20))
        assertEquals("1.5 GB", DesktopDevMode.formatBytes(3L shl 29))
    }

    @Test
    fun saysItIsKeptWhenOutsideTheInstallFolder() {
        val lines = DesktopDevMode.summaryLines(info())
        assertTrue(lines.first().startsWith("Kept outside the install folder"))
        assertTrue(lines.any { it.contains("Wake word: trained") && it.contains("640 MB") && it.contains("Covers: 3") })
    }

    @Test
    fun warnsLoudlyWhenAChosenFolderIsInsideTheInstallFolder() {
        assertTrue(DesktopDevMode.summaryLines(info(inside = true, keep = true)).first().contains("INSIDE the install folder"))
        assertTrue(DesktopDevMode.summaryLines(info(inside = true, keep = false, saved = "C:\\x")).first().contains("INSIDE the install folder"))
    }

    @Test
    fun theNormalSettingIsDescribedAsACleanUninstall() {
        val first = DesktopDevMode.summaryLines(info(inside = true, keep = false)).first()
        assertTrue(first.startsWith("Stored with the app"))
        assertTrue(first.contains("clean uninstall removes it"))
        assertTrue(first.contains("Keep my data when Muses is uninstalled"))
    }

    @Test
    fun mentionsAPendingMoveAndTheEnvironmentVariable() {
        assertTrue(DesktopDevMode.summaryLines(info(saved = "E:\\Muses")).any { it.contains("Restart Muses to finish moving") && it.contains("E:\\Muses") })
        assertTrue(DesktopDevMode.summaryLines(info(env = true)).any { it.contains("MUSES_DATA_DIR") })
        assertTrue(DesktopDevMode.summaryLines(info(saved = "D\\MusesData".replace("\\", java.io.File.separator))).none { it.contains("Restart Muses") })
    }
}
