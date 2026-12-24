package com.music.muses.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** DEV D2: where durable data lives, and that moving it out of the install folder can never lose it. */
class DesktopDataHomeTest {

    private fun tmp(): Path = Files.createTempDirectory("muses-data-test")

    private fun write(root: Path, rel: String, text: String) {
        val p = root.resolve(rel)
        Files.createDirectories(p.parent)
        Files.writeString(p, text)
    }

    @Test
    fun byDefaultTheDataStaysWithTheAppSoAnUninstallIsClean() {
        val env = { k: String -> if (k == "LOCALAPPDATA") "L" else null }
        assertEquals(Paths.get("L").resolve("Muses"), DesktopDataHome.rootFor(env, "H", true, null))
        assertEquals(DesktopDataHome.legacyRootFor(env, "H", true), DesktopDataHome.rootFor(env, "H", true, null, keep = false))
        assertEquals(Paths.get("H", "AppData", "Local").resolve("Muses"), DesktopDataHome.rootFor({ null }, "H", true, null))
    }

    @Test
    fun theKeepSwitchMovesItOutsideTheInstallFolder() {
        val env = { k: String -> if (k == "LOCALAPPDATA") "L" else null }
        assertEquals(Paths.get("L").resolve("MusesData"), DesktopDataHome.rootFor(env, "H", true, null, keep = true))
        assertTrue(DesktopDataHome.rootFor(env, "H", true, null, keep = true) != DesktopDataHome.legacyRootFor(env, "H", true))
        assertEquals(Paths.get("H", "AppData", "Local").resolve("MusesData"), DesktopDataHome.rootFor({ null }, "H", true, null, keep = true))
    }

    @Test
    fun linuxKeepsItsUsualFolderSoNothingMoves() {
        val env = { k: String -> if (k == "XDG_DATA_HOME") "X" else null }
        assertEquals(Paths.get("X").resolve("muses"), DesktopDataHome.rootFor(env, "H", false, null))
        assertEquals(DesktopDataHome.rootFor(env, "H", false, null), DesktopDataHome.legacyRootFor(env, "H", false))
        assertEquals(DesktopDataHome.rootFor(env, "H", false, null), DesktopDataHome.rootFor(env, "H", false, null, keep = true))
    }

    @Test
    fun theEnvironmentThenTheSavedFolderOverrideTheDefault() {
        val env = { k: String -> when (k) { DesktopDataHome.ENV -> "E"; "LOCALAPPDATA" -> "L"; else -> null } }
        assertEquals(Paths.get("E"), DesktopDataHome.rootFor(env, "H", true, "S", keep = true))
        assertEquals(Paths.get("S"), DesktopDataHome.rootFor({ null }, "H", true, "S", keep = true))
        assertEquals(Paths.get("H", "AppData", "Local").resolve("Muses"), DesktopDataHome.rootFor({ null }, "H", true, "  "))
    }

    @Test
    fun aSavedPathFollowsTheMoveAndOnlyThen() {
        val from = Paths.get("C:\\Users\\a\\AppData\\Local\\Muses\\voice")
        val to = Paths.get("C:\\Users\\a\\AppData\\Local\\MusesData\\voice")
        assertEquals(
            "C:\\Users\\a\\AppData\\Local\\MusesData\\voice\\model",
            DesktopDataHome.rebase("c:\\users\\a\\appdata\\local\\muses\\voice\\model", from, to, windows = true)
                ?.let { "C:\\Users\\a\\AppData\\Local\\MusesData\\voice" + it.substring(to.toString().length) },
        )
        assertNull(DesktopDataHome.rebase("D:\\models\\parakeet", from, to, windows = true))
        assertNull(DesktopDataHome.rebase("C:\\Users\\a\\AppData\\Local\\Muses\\voice2\\model", from, to, windows = true))
        assertEquals(to.toString(), DesktopDataHome.rebase(from.toString(), from, to, windows = true))
    }

    @Test
    fun aFolderIsMovedWholeAndNothingIsLeftBehind() {
        val root = tmp()
        val old = root.resolve("old"); val new = root.resolve("new")
        write(old, "voice/model/encoder.onnx", "AAAA")
        write(old, "voice/model/tokens.txt", "bb")
        write(old, "voice/wake-model.bin", "wake")
        write(old, "covers/covers.tsv", "x")
        val log = ArrayList<String>()
        val moved = DesktopDataHome.migrateInto(new, listOf(old), DesktopDataHome.NAMES) { log.add(it) }
        assertEquals(setOf("voice", "covers"), moved.keys)
        assertEquals("AAAA", Files.readString(new.resolve("voice/model/encoder.onnx")))
        assertEquals("wake", Files.readString(new.resolve("voice/wake-model.bin")))
        assertTrue(!Files.exists(old.resolve("voice")))
        assertTrue(!DesktopDataHome.hasContent(new.resolve("boot-images")))
    }

    @Test
    fun existingDataIsNeverOverwritten() {
        val root = tmp()
        val old = root.resolve("old"); val new = root.resolve("new")
        write(old, "voice/model/old.onnx", "OLD")
        write(new, "voice/model/new.onnx", "NEW")
        val moved = DesktopDataHome.migrateInto(new, listOf(old), listOf("voice")) { }
        assertTrue(moved.isEmpty())
        assertEquals("NEW", Files.readString(new.resolve("voice/model/new.onnx")))
        assertEquals("OLD", Files.readString(old.resolve("voice/model/old.onnx")))
    }

    @Test
    fun theFirstSourceThatHasTheFolderWins() {
        val root = tmp()
        val a = root.resolve("a"); val b = root.resolve("b"); val new = root.resolve("new")
        write(b, "voice/from-b.txt", "B")
        DesktopDataHome.migrateInto(new, listOf(a, b), listOf("voice")) { }
        assertEquals("B", Files.readString(new.resolve("voice/from-b.txt")))
    }

    @Test
    fun theCopyRouteChecksBeforeItRemovesTheOriginal() {
        val root = tmp()
        val from = root.resolve("from/voice"); val to = root.resolve("to/voice")
        write(from, "model/a.bin", "12345")
        write(from, "model/deep/b.bin", "678")
        write(from, "wake-model.bin", "w")
        assertTrue(DesktopDataHome.moveDirectory(from, to, allowRename = false))
        assertEquals(Pair(3L, 9L), DesktopDataHome.measure(to))
        assertTrue(!Files.exists(from))
    }

    @Test
    fun measureCountsFilesAndBytes() {
        val root = tmp()
        write(root, "x/1.txt", "abc")
        write(root, "x/y/2.txt", "de")
        assertEquals(Pair(2L, 5L), DesktopDataHome.measure(root.resolve("x")))
        assertEquals(Pair(0L, 0L), DesktopDataHome.measure(root.resolve("nope")))
    }
}
