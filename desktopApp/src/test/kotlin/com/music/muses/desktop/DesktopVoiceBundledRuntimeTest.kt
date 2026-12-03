package com.music.muses.desktop

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Voice P08: the bundled recognizer locator, the locate order and the failure message. Temp folders only. */
class DesktopVoiceBundledRuntimeTest {

    private fun withTemp(block: (Path) -> Unit) {
        val root: Path = Files.createTempDirectory("muses-voice-bundled-test")
        try {
            block(root)
        } finally {
            DesktopVoiceSidecar.deleteTree(root)
        }
    }

    private fun touch(path: Path): Path {
        Files.createDirectories(path.parent)
        Files.write(path, ByteArray(0))
        return path
    }

    @Test
    fun findsTheWindowsProgramUnderTheSherpaFolder() {
        withTemp { root ->
            val exe: Path = touch(root.resolve("sherpa/sherpa-onnx-offline.exe"))
            assertEquals(exe, bundledRecognizer(root, windows = true))
        }
    }

    @Test
    fun findsThePosixProgramOnLinux() {
        withTemp { root ->
            val bin: Path = touch(root.resolve("sherpa/sherpa-onnx-offline"))
            assertEquals(bin, bundledRecognizer(root, windows = false))
        }
    }

    @Test
    fun looksOnlyForTheNameOfTheRunningPlatform() {
        withTemp { root ->
            touch(root.resolve("sherpa/sherpa-onnx-offline.exe"))
            assertNull(bundledRecognizer(root, windows = false))
            val other: Path = Files.createTempDirectory(root, "linux")
            touch(other.resolve("sherpa/sherpa-onnx-offline"))
            assertNull(bundledRecognizer(other, windows = true))
        }
    }

    @Test
    fun nullFolderMissingFolderAndMissingFileGiveNull() {
        withTemp { root ->
            assertNull(bundledRecognizer(null, windows = true))
            assertNull(bundledRecognizer(root.resolve("nothing"), windows = true))
            Files.createDirectories(root.resolve("sherpa"))
            assertNull(bundledRecognizer(root, windows = true))
        }
    }

    @Test
    fun aFolderCalledLikeTheProgramIsNotTheProgram() {
        withTemp { root ->
            Files.createDirectories(root.resolve("sherpa/sherpa-onnx-offline.exe"))
            assertNull(bundledRecognizer(root, windows = true))
        }
    }

    @Test
    fun resourcesDirReadsTheProperty() {
        assertNull(DesktopVoiceBundledRuntime.resourcesDir(null))
        assertNull(DesktopVoiceBundledRuntime.resourcesDir("   "))
        assertEquals(java.nio.file.Paths.get("res"), DesktopVoiceBundledRuntime.resourcesDir(" res "))
    }

    @Test
    fun theBundledCopyComesBeforeEveryOtherPlace() {
        withTemp { root ->
            val none: Path = root.resolve("nothing")
            val bundled: Path = touch(root.resolve("res/sherpa/sherpa-onnx-offline.exe"))
            val chosen: Path = touch(root.resolve("chosen/sherpa-onnx-offline.exe"))
            val data: Path = touch(root.resolve("data/program/sherpa-onnx-offline.exe"))
            val app: Path = touch(root.resolve("app/sherpa-onnx-offline.exe"))
            val found: Path? = DesktopVoiceSidecar.findExisting(
                chosen.toString(), listOf(root.resolve("app")), root.resolve("data"), null, ":", bundled,
            )
            assertEquals(bundled, found)
            // Without the bundled copy the owner's choice wins, then the downloaded copy, then the app folder.
            assertEquals(chosen, DesktopVoiceSidecar.findExisting(chosen.toString(), listOf(root.resolve("app")), root.resolve("data"), null, ":", null))
            assertEquals(data, DesktopVoiceSidecar.findExisting(null, listOf(root.resolve("app")), root.resolve("data"), null, ":", null))
            assertEquals(app, DesktopVoiceSidecar.findExisting(null, listOf(root.resolve("app")), none, null, ":", null))
        }
    }

    @Test
    fun aBundledPathThatIsNotThereIsIgnored() {
        withTemp { root ->
            val none: Path = root.resolve("nothing")
            val missing: Path = root.resolve("res/sherpa/sherpa-onnx-offline.exe")
            assertNull(DesktopVoiceSidecar.findExisting(null, emptyList(), none, null, ":", missing))
        }
    }

    @Test
    fun failureTextNamesEveryAddressItsStatusAndTheReleasesPage() {
        val detail: String = listOf(
            VoiceProgramFailure.attempt("https://example.invalid/a.tar.bz2", "http_404"),
            VoiceProgramFailure.attempt("https://example.invalid/b.tar.bz2", "network"),
        ).joinToString("\n")
        val text: String = VoiceProgramFailure.text("network", detail)
        assertTrue(text.contains("https://example.invalid/a.tar.bz2 -> HTTP 404"))
        assertTrue(text.contains("https://example.invalid/b.tar.bz2 -> network"))
        assertTrue(text.contains(DesktopVoiceSidecarSpec.RELEASES_PAGE))
        assertTrue(text.contains("choose it yourself"))
    }

    @Test
    fun failureTextWithoutDetailStillHasTheLinkAndNoTriedList() {
        val text: String = VoiceProgramFailure.text("http_404", null)
        assertTrue(text.contains("404"))
        assertTrue(text.contains(DesktopVoiceSidecarSpec.RELEASES_PAGE))
        assertFalse(text.contains("Tried:"))
        assertFalse(VoiceProgramFailure.text("http_404", "http_404").contains("Tried:"))
    }

    @Test
    fun detailOfIsTheMessageBeyondTheCode() {
        assertNull(VoiceSettingsLogic.detailOf(null))
        assertNull(VoiceSettingsLogic.detailOf(VoiceException("network")))
        assertEquals("x -> HTTP 404", VoiceSettingsLogic.detailOf(VoiceException("http_404", "x -> HTTP 404")))
        assertNull(VoiceSettingsLogic.detailOf(IllegalStateException("boom")))
    }
}
