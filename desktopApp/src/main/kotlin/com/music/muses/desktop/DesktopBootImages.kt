package com.music.muses.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.awt.Desktop
import java.nio.file.Files
import java.nio.file.Path
import kotlin.random.Random

/** BOOT IMG: where the start-up animation takes its pictures from. */
internal enum class BootImageSource(val code: Int) {
    /** The pictures bundled with Muses (default). */
    BUILT_IN(0),

    /** Only the pictures in the user's folder (needs [BootImageRules.MIN_USER_IMAGES] to 80). */
    MINE(1),

    /** The user's pictures and the bundled ones together. */
    BOTH(2),
}

/** Pure rules, no disk and no Compose, so they can be tested. */
internal object BootImageRules {

    const val MIN_USER_IMAGES: Int = 10
    const val MAX_USER_IMAGES: Int = 80

    fun sourceOf(code: Int): BootImageSource = BootImageSource.values().firstOrNull { it.code == code } ?: BootImageSource.BUILT_IN

    /** Whether the user's folder takes part in a run: they asked for it AND there are enough pictures. */
    fun useUser(source: BootImageSource, found: Int): Boolean = source != BootImageSource.BUILT_IN && found >= MIN_USER_IMAGES

    /** Whether the bundled pictures take part: unless the user's own are enough and the only thing asked for. */
    fun useBuiltIn(source: BootImageSource, found: Int): Boolean = !(source == BootImageSource.MINE && found >= MIN_USER_IMAGES)

    /** At most [MAX_USER_IMAGES]; with `shuffle` the 80 are drawn at random from a bigger folder, otherwise the first 80 by name. */
    fun <T> limitUser(all: List<T>, shuffle: Boolean, random: Random): List<T> =
        if (shuffle) all.shuffled(random).take(MAX_USER_IMAGES) else all.take(MAX_USER_IMAGES)

    /** A random order of 0 until `n`. */
    fun permutation(n: Int, random: Random): List<Int> = (0 until maxOf(0, n)).toList().shuffled(random)

    /** File names the animation can show. Skia decodes all of these; AVIF and HEIC are not among them. */
    fun isImageName(name: String): Boolean {
        val lower: String = name.lowercase()
        return IMAGE_EXTENSIONS.any { lower.endsWith(it) }
    }

    val IMAGE_EXTENSIONS: List<String> = listOf(".webp", ".jpg", ".jpeg", ".jfif", ".png", ".bmp", ".gif")

    /** One line for Settings under the folder buttons. */
    fun statusLine(source: BootImageSource, found: Int): String {
        val plural: String = if (found == 1) "picture" else "pictures"
        return when {
            source == BootImageSource.BUILT_IN ->
                "Using the built-in pictures. Your folder has $found $plural (needs $MIN_USER_IMAGES to $MAX_USER_IMAGES to be used)."
            found < MIN_USER_IMAGES ->
                "Your folder has $found $plural, but at least $MIN_USER_IMAGES are needed. Using the built-in pictures for now."
            found > MAX_USER_IMAGES ->
                "Your folder has $found pictures. Only $MAX_USER_IMAGES are used per start."
            else -> "Your folder has $found pictures, all in use."
        }
    }
}

/** Reads the orientation tag of a JPEG so phone photos are not drawn sideways. Pure. */
internal object BootExif {

    private fun u8(b: ByteArray, i: Int): Int = b[i].toInt() and 0xFF

    /** 1..8 as in the EXIF spec; 1 when there is no tag, the file is not a JPEG, or anything looks wrong. */
    fun orientation(bytes: ByteArray): Int = runCatching { read(bytes) }.getOrDefault(1)

    private fun read(b: ByteArray): Int {
        if (b.size < 12 || u8(b, 0) != 0xFF || u8(b, 1) != 0xD8) return 1
        var pos = 2
        while (pos + 4 <= b.size) {
            if (u8(b, pos) != 0xFF) return 1
            val marker: Int = u8(b, pos + 1)
            if (marker == 0xFF) {
                pos += 1
                continue
            }
            if (marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7) {
                pos += 2
                continue
            }
            if (marker == 0xDA || marker == 0xD9) return 1
            val len: Int = (u8(b, pos + 2) shl 8) or u8(b, pos + 3)
            if (len < 2) return 1
            val isExif: Boolean = marker == 0xE1 && pos + 10 <= b.size &&
                u8(b, pos + 4) == 'E'.code && u8(b, pos + 5) == 'x'.code && u8(b, pos + 6) == 'i'.code &&
                u8(b, pos + 7) == 'f'.code && u8(b, pos + 8) == 0 && u8(b, pos + 9) == 0
            if (isExif) return tiff(b, pos + 10, minOf(b.size, pos + 2 + len))
            pos += 2 + len
        }
        return 1
    }

    private fun tiff(b: ByteArray, start: Int, end: Int): Int {
        if (start + 8 > end) return 1
        val little: Boolean = u8(b, start) == 'I'.code && u8(b, start + 1) == 'I'.code
        val big: Boolean = u8(b, start) == 'M'.code && u8(b, start + 1) == 'M'.code
        if (!little && !big) return 1
        fun r16(o: Int): Int = if (little) u8(b, o) or (u8(b, o + 1) shl 8) else (u8(b, o) shl 8) or u8(b, o + 1)
        fun r32(o: Int): Int =
            if (little) u8(b, o) or (u8(b, o + 1) shl 8) or (u8(b, o + 2) shl 16) or (u8(b, o + 3) shl 24)
            else (u8(b, o) shl 24) or (u8(b, o + 1) shl 16) or (u8(b, o + 2) shl 8) or u8(b, o + 3)
        if (r16(start + 2) != 42) return 1
        val ifd: Int = start + r32(start + 4)
        if (ifd < start || ifd + 2 > end) return 1
        val count: Int = minOf(r16(ifd), 64)
        var i = 0
        while (i < count) {
            val entry: Int = ifd + 2 + 12 * i
            if (entry + 12 > end) return 1
            if (r16(entry) == 0x0112) {
                val value: Int = r16(entry + 8)
                return if (value in 1..8) value else 1
            }
            i += 1
        }
        return 1
    }

    /** Size of the picture after the rotation: 5..8 swap width and height. */
    fun orientedSize(orientation: Int, w: Int, h: Int): Pair<Int, Int> =
        if (orientation in 5..8) Pair(h, w) else Pair(w, h)

    /**
     * Affine matrix `[a, b, c, d, e, f]` (x' = a x + b y + c, y' = d x + e y + f) taking a pixel of the stored
     * `w` x `h` picture to its place in the upright picture.
     */
    fun matrix(orientation: Int, w: Int, h: Int): FloatArray {
        val fw: Float = w.toFloat()
        val fh: Float = h.toFloat()
        return when (orientation) {
            2 -> floatArrayOf(-1f, 0f, fw, 0f, 1f, 0f)
            3 -> floatArrayOf(-1f, 0f, fw, 0f, -1f, fh)
            4 -> floatArrayOf(1f, 0f, 0f, 0f, -1f, fh)
            5 -> floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f)
            6 -> floatArrayOf(0f, -1f, fh, 1f, 0f, 0f)
            7 -> floatArrayOf(0f, -1f, fh, -1f, 0f, fw)
            8 -> floatArrayOf(0f, 1f, 0f, -1f, 0f, fw)
            else -> floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f)
        }
    }
}

/** What Settings shows about the folder. */
internal data class BootFolderScan(val folder: String, val count: Int)

/**
 * The user's own pictures for the start-up animation: the setting (source, random order) and the folder.
 * The folder is `%LOCALAPPDATA%\Muses\boot-images` (Linux: `$XDG_DATA_HOME/muses/boot-images`).
 */
internal object DesktopBootImages {

    private const val KEY_SOURCE: String = "boot_art_source"
    private const val KEY_SHUFFLE: String = "boot_art_shuffle"

    /** A file bigger than this is skipped (it would take seconds to read at start-up). */
    const val MAX_FILE_BYTES: Long = 64L * 1024L * 1024L

    private val persistence: DesktopPersistence = DesktopPersistence()
    private val sourceFlow: MutableStateFlow<BootImageSource> =
        MutableStateFlow(BootImageRules.sourceOf(persistence.int(KEY_SOURCE, BootImageSource.BUILT_IN.code)))
    private val shuffleFlow: MutableStateFlow<Boolean> = MutableStateFlow(persistence.boolean(KEY_SHUFFLE, true))

    val source: StateFlow<BootImageSource> get() = sourceFlow
    val shuffle: StateFlow<Boolean> get() = shuffleFlow

    fun setSource(value: BootImageSource) {
        persistence.saveInt(KEY_SOURCE, value.code)
        sourceFlow.value = value
    }

    fun setShuffle(value: Boolean) {
        persistence.saveBoolean(KEY_SHUFFLE, value)
        shuffleFlow.value = value
    }

    fun folder(): Path {
        val base: String = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
            ?: System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
            ?: "${System.getProperty("user.home")}/.local/share"
        return Path.of(base, "muses", "boot-images")
    }

    /** Creates the folder (and a short note inside it) when it is missing. Null when that is not possible. */
    fun ensureFolder(): Path? = runCatching {
        val dir: Path = folder()
        Files.createDirectories(dir)
        val note: Path = dir.resolve("README.txt")
        if (!Files.exists(note)) {
            Files.writeString(
                note,
                "Put 10 to 80 pictures here (JPG, PNG, WebP, BMP or GIF, any size or shape).\r\n" +
                    "Then open Muses > Settings > Experimental > Startup animation and choose \"My images\".\r\n",
            )
        }
        dir
    }.getOrNull()

    /** Every usable picture in the folder, sorted by name. Not recursive. */
    fun scan(): List<Path> {
        val dir: Path = folder()
        if (!Files.isDirectory(dir)) return emptyList()
        val out: MutableList<Path> = ArrayList()
        Files.newDirectoryStream(dir).use { stream ->
            for (p in stream) {
                val name: String = p.fileName?.toString() ?: continue
                if (name.startsWith(".")) continue
                if (!BootImageRules.isImageName(name)) continue
                if (!Files.isRegularFile(p)) continue
                val size: Long = runCatching { Files.size(p) }.getOrDefault(0L)
                if (size <= 0L || size > MAX_FILE_BYTES) continue
                out.add(p)
            }
        }
        out.sortBy { it.fileName.toString().lowercase() }
        return out
    }

    fun scanSummary(): BootFolderScan = BootFolderScan(folder().toString(), scan().size)

    /** Opens the folder in Explorer (file manager), creating it first. */
    fun openFolder(): Boolean {
        val dir: Path = ensureFolder() ?: return false
        val viaAwt: Boolean = runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(dir.toFile())
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (viaAwt) return true
        return runCatching {
            val os: String = System.getProperty("os.name").orEmpty().lowercase()
            val command: String = if (os.contains("win")) "explorer.exe" else "xdg-open"
            ProcessBuilder(command, dir.toString()).start()
            true
        }.getOrDefault(false)
    }

    /** The pictures for one run, as the setting says. Falls back to the bundled ones whenever the folder is not usable. */
    fun entriesForRun(random: Random): List<BootArtEntry> {
        val builtIn: List<BootArtEntry> = DesktopBootArt.builtInEntries()
        val mode: BootImageSource = sourceFlow.value
        if (mode == BootImageSource.BUILT_IN) return builtIn
        val files: List<Path> = scan()
        if (!BootImageRules.useUser(mode, files.size)) return builtIn
        val chosen: List<Path> = BootImageRules.limitUser(files, shuffleFlow.value, random)
        val mine: MutableList<BootArtEntry> = ArrayList()
        for (p in chosen) {
            val name: String = p.fileName.toString()
            mine.add(BootArtEntry(file = name, title = name, focalX = 0.5f, focalY = 0.5f, path = p))
        }
        if (BootImageRules.useBuiltIn(mode, files.size)) mine.addAll(builtIn)
        return mine
    }
}
