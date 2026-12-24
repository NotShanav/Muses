package com.music.muses.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * The desktop lyrics style kept for each song, one "id <tab> STYLE <tab> name" line each, in the
 * data folder (so Developer mode's folder applies to it too).
 */
internal class DeskSongStyles(private val file: () -> Path) {
    private val entries: MutableMap<String, Pair<DeskStyle, String>> by lazy { read() }

    private fun read(): MutableMap<String, Pair<DeskStyle, String>> {
        val found = LinkedHashMap<String, Pair<DeskStyle, String>>()
        runCatching {
            Files.readAllLines(file()).forEach { line ->
                val parts = line.split('\t')
                val style = DeskStyle.entries.firstOrNull { it.name == parts.getOrNull(1) }
                if (style != null) found[parts[0]] = style to parts.getOrElse(2) { "" }
            }
        }
        return found
    }

    @Synchronized
    operator fun get(songId: String): DeskStyle? = entries[songId]?.first

    @Synchronized
    fun put(songId: String, style: DeskStyle, name: String) {
        entries[songId] = style to name.replace(Regex("[\\t\\r\\n]"), " ")
        write()
    }

    @Synchronized
    fun remove(songId: String) {
        if (entries.remove(songId) != null) write()
    }

    private fun write() {
        runCatching {
            val target = file()
            Files.createDirectories(target.parent)
            val temp = target.resolveSibling("${target.fileName}.tmp")
            Files.write(temp, entries.map { (id, kept) -> "$id\t${kept.first.name}\t${kept.second}" })
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
        }.onFailure { DesktopTrackLog.log("desktop lyrics: song style not saved: $it") }
    }

    companion object {
        const val FOLDER = "desk-lyrics"
        const val FILE = "song-styles.tsv"
    }
}
