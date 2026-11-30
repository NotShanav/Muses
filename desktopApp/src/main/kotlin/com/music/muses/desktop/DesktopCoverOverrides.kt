package com.music.muses.desktop

import androidx.compose.runtime.mutableStateMapOf
import com.music.muses.data.model.ArtworkOverrides
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Playlist covers the listener replaced, on this device only.
 *
 * A picture chosen here is copied into the app's own folder and drawn instead of the playlist's own
 * cover (Library cards, shelves, search results and the playlist page). Songs are never affected, even
 * when a playlist's cover is one of its tracks' artwork. Nothing is uploaded and the YouTube Music
 * playlist is never touched. A cover is identified by the playlist id.
 */
internal object DesktopCoverOverrides {

    private val extensions = setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")

    /** Cover key to file URI. Snapshot state, so a row that asked for a cover redraws when it changes. */
    private val covers = mutableStateMapOf<String, String>()
    private var loaded = false

    internal fun key(playlistId: String): String = "playlist:" + playlistId.removePrefix("VL")

    private fun root(): Path {
        val base = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
            ?: System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
            ?: "${System.getProperty("user.home")}/.local/share"
        return Path.of(base, "muses", "covers")
    }

    private fun indexFile(): Path = root().resolve("covers.tsv")

    /** Installs the resolver and reads the saved list. Safe to call more than once. */
    fun install() {
        if (!loaded) {
            loaded = true
            runCatching {
                val index = indexFile()
                if (Files.isRegularFile(index)) {
                    Files.readAllLines(index).forEach { line ->
                        val at = line.indexOf('\t')
                        if (at <= 0) return@forEach
                        val key = line.substring(0, at)
                        if (!key.startsWith("playlist:")) return@forEach // an older, per-song entry: no longer used
                        val file = root().resolve(line.substring(at + 1))
                        if (Files.isRegularFile(file)) covers[key] = file.toUri().toString()
                    }
                }
            }
        }
        ArtworkOverrides.playlistResolver = { id -> resolve(id) }
    }

    /** The replacement's file URI for playlist [id], or null. Reads snapshot state, so call it where drawing is tracked. */
    fun resolve(id: String?): String? = if (id.isNullOrBlank()) null else covers[key(id)]

    fun hasOverride(id: String?): Boolean = resolve(id) != null

    /**
     * Opens the system's file chooser (off the UI thread), copies the picture into the covers folder and
     * switches the cover to it. [onDone] gets true when a picture was chosen and kept.
     */
    fun choose(id: String?, onDone: (Boolean) -> Unit = {}) {
        if (id.isNullOrBlank()) {
            onDone(false)
            return
        }
        Thread {
            val kept = runCatching {
                val dialog = FileDialog(null as Frame?, "Choose a playlist cover (this device only)", FileDialog.LOAD)
                dialog.setFilenameFilter { _, name -> name.substringAfterLast('.', "").lowercase() in extensions }
                dialog.isVisible = true
                val name = dialog.file ?: return@runCatching false
                val picked = File(dialog.directory ?: "", name)
                val ext = picked.extension.lowercase()
                if (ext !in extensions || !picked.isFile) return@runCatching false
                set(id, picked.toPath(), ext)
                true
            }.getOrDefault(false)
            onDone(kept)
        }.also { it.isDaemon = true; it.name = "muses-cover-picker" }.start()
    }

    private fun set(id: String, picture: Path, ext: String) {
        val key = key(id)
        Files.createDirectories(root())
        val name = hash(key) + "-" + System.currentTimeMillis() + "." + ext
        val target = root().resolve(name)
        Files.copy(picture, target, StandardCopyOption.REPLACE_EXISTING)
        val old = covers.put(key, target.toUri().toString())
        removeFile(old)
        save()
    }

    /** Back to the playlist's own cover. */
    fun reset(id: String?) {
        if (id.isNullOrBlank()) return
        val old = covers.remove(key(id)) ?: return
        removeFile(old)
        save()
    }

    private fun removeFile(uri: String?) {
        if (uri == null) return
        runCatching { Files.deleteIfExists(Path.of(java.net.URI(uri))) }
    }

    private fun save() {
        runCatching {
            Files.createDirectories(root())
            val lines = covers.entries.map { (k, v) -> k + "\t" + Path.of(java.net.URI(v)).fileName.toString() }
            Files.write(indexFile(), lines)
        }
    }

    private fun hash(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
}
