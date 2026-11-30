package com.music.muses.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.prefs.Preferences

/**
 * ONE-TIME MIGRATION from the app's former name.
 *
 * This is the only file that still spells the old name, on purpose: after the rename the app reads
 * `com.music.muses.*` preferences and `muses` folders, so without this copy a first launch would
 * look like a fresh install (login, liquid-glass settings, caches gone). Nothing is deleted from
 * the old locations, so going back to an old build still works. Safe to delete once every device
 * has launched this build once.
 */
internal object DesktopLegacyMigration {

    private const val OLD_ID = "bitchord"
    private const val OLD_DISPLAY_NAME = "BitChord"
    private val PREF_NODES = listOf(
        "com.music.$OLD_ID.desktop" to "com.music.muses.desktop",
        "com.music.$OLD_ID.desktop.stats" to "com.music.muses.desktop.stats",
    )

    /** Keyring attributes the session cookie was stored under before the rename. */
    fun legacyKeyringAttributes(accountId: String): Map<String, String> =
        mapOf("application" to OLD_ID, "account" to accountId)

    /**
     * The Music folder an earlier build already created, or null. The download index stores each
     * file by its full path, so that folder is kept rather than moved.
     */
    fun existingDownloadsDir(music: Path): Path? =
        music.resolve(OLD_DISPLAY_NAME).takeIf { Files.isDirectory(it) }

    /** Call first thing in main, before anything touches preferences or the data folders. */
    fun run() {
        runCatching { PREF_NODES.forEach { (old, new) -> copyPreferences(old, new) } }
        runCatching { migrateFolders() }
    }

    private fun copyPreferences(oldName: String, newName: String) {
        val root = Preferences.userRoot()
        if (!root.nodeExists(oldName)) return
        copyNode(root.node(oldName), root.node(newName))
        root.node(newName).flush()
    }

    /** Copies keys the new node does not have yet; never overwrites, so it is safe to re-run. */
    private fun copyNode(from: Preferences, to: Preferences) {
        for (key in from.keys()) {
            if (to.get(key, null) == null) from.get(key, null)?.let { to.put(key, it) }
        }
        for (child in from.childrenNames()) copyNode(from.node(child), to.node(child))
    }

    private fun migrateFolders() {
        val home = System.getProperty("user.home")
        val state = System.getenv("XDG_STATE_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/state"
        val data = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/share"
        // The media cache is rebuilt on demand, so it is not carried over.
        for (base in listOf(state, data)) {
            copyTree(Path.of(base, OLD_ID), Path.of(base, "muses"))
        }
    }

    private fun copyTree(from: Path, to: Path) {
        if (!Files.isDirectory(from)) return
        Files.walk(from).use { paths ->
            paths.forEach { source ->
                val target = to.resolve(from.relativize(source).toString())
                if (Files.isDirectory(source)) {
                    Files.createDirectories(target)
                } else if (!Files.exists(target)) {
                    Files.createDirectories(target.parent)
                    Files.copy(source, target, StandardCopyOption.COPY_ATTRIBUTES)
                }
            }
        }
    }
}
