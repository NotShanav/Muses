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
 * Covers the listener replaced, on this device only.
 *
 * A picture chosen here is copied into the app's own folder and drawn instead of the service's artwork
 * wherever that cover appears (rows, cards, the pill, the player). Nothing is uploaded and the
 * YouTube Music playlist or album is never touched. The cover is identified by its artwork address with
 * the size hint and query removed, so every size of one cover, and every track that shares it, agree.
 */
internal object DesktopCoverOverrides {

    private val sizeHint = Regex("""w\d+-h\d+""")
    private val extensions = setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")

    /** Cover key to file URI. Snapshot state, so a row that asked for a cover redraws when it changes. */
    private val covers = mutableStateMapOf<String, String>()
    private var loaded = false

    internal fun key(url: String): String = url.replace(sizeHint, "").substringBefore('?')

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
                        val file = root().resolve(line.substring(at + 1))
                        if (Files.isRegularFile(file)) covers[line.substring(0, at)] = file.toUri().toString()
                    }
                }
            }
        }
        ArtworkOverrides.resolver = { url -> resolve(url) }
    }

    /** The replacement's file URI for [url], or null. Reads snapshot state, so call it where drawing is tracked. */
    fun resolve(url: String?): String? = if (url.isNullOrBlank()) null else covers[key(url)]

    fun hasOverride(url: String?): Boolean = resolve(url) != null

    /**
     * Opens the system's file chooser (off the UI thread), copies the picture into the covers folder and
     * switches the cover to it. [onDone] gets true when a picture was chosen and kept.
     */
    fun choose(url: String?, onDone: (Boolean) -> Unit = {}) {
        if (url.isNullOrBlank()) {
            onDone(false)
            return
        }
        Thread {
            val kept = runCatching {
                val dialog = FileDialog(null as Frame?, "Choose a cover (this device only)", FileDialog.LOAD)
                dialog.setFilenameFilter { _, name -> name.substringAfterLast('.', "").lowercase() in extensions }
                dialog.isVisible = true
                val name = dialog.file ?: return@runCatching false
                val picked = File(dialog.directory ?: "", name)
                val ext = picked.extension.lowercase()
                if (ext !in extensions || !picked.isFile) return@runCatching false
                set(url, picked.toPath(), ext)
                true
            }.getOrDefault(false)
            onDone(kept)
        }.also { it.isDaemon = true; it.name = "muses-cover-picker" }.start()
    }

    private fun set(url: String, picture: Path, ext: String) {
        val key = key(url)
        Files.createDirectories(root())
        val name = hash(key) + "-" + System.currentTimeMillis() + "." + ext
        val target = root().resolve(name)
        Files.copy(picture, target, StandardCopyOption.REPLACE_EXISTING)
        val old = covers.put(key, target.toUri().toString())
        removeFile(old)
        save()
    }

    /** Back to the service's own cover. */
    fun reset(url: String?) {
        if (url.isNullOrBlank()) return
        val old = covers.remove(key(url)) ?: return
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
