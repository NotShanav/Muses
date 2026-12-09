package com.music.muses.desktop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/**
 * BOOT B3: the pictures of the start-up animation. They are bundled (`boot/art/`, listed in `manifest.txt`), decoded
 * off the UI thread at about window size, and at most [BootArtLayout.MAX_LIVE] are kept at once.
 * Indices are positions in the manifest; out of range indices wrap.
 */
internal object DesktopBootArt {

    private const val RESOURCE_DIR: String = "/boot/art/"

    private class Loaded(val bitmap: ImageBitmap, val entry: BootArtEntry)

    private val lock: Any = Any()

    /** Oldest first. Guarded by [lock]. */
    private val live: LinkedHashMap<Int, Loaded> = LinkedHashMap()

    /** Indices somebody still wants; a load that finishes after `release` throws its result away. Guarded by [lock]. */
    private val wanted: MutableSet<Int> = HashSet()

    private val entries: List<BootArtEntry> by lazy {
        val text: String = runCatching {
            DesktopBootArt::class.java.getResourceAsStream(RESOURCE_DIR + "manifest.txt")
                ?.use { String(it.readBytes(), Charsets.UTF_8) }
        }.getOrNull() ?: ""
        BootArtLayout.parseManifest(text)
    }

    fun count(): Int = entries.size

    private fun wrap(index: Int): Int {
        val n: Int = entries.size
        if (n == 0) return -1
        return ((index % n) + n) % n
    }

    /** Decodes picture `index` for a window of `widthPx` x `heightPx`. Does nothing when it is already there or missing. */
    suspend fun load(index: Int, widthPx: Int, heightPx: Int) {
        val i: Int = wrap(index)
        if (i < 0) return
        synchronized(lock) {
            if (live.containsKey(i)) return
            wanted.add(i)
        }
        val decoded: ImageBitmap? = withContext(Dispatchers.IO) {
            runCatching { decode(entries[i], widthPx, heightPx) }.getOrNull()
        }
        synchronized(lock) {
            if (decoded == null || !wanted.contains(i)) {
                wanted.remove(i)
                return
            }
            live[i] = Loaded(decoded, entries[i])
            while (live.size > BootArtLayout.MAX_LIVE) {
                val oldest: Int = live.keys.first { it != i }
                live.remove(oldest)
                wanted.remove(oldest)
            }
        }
    }

    private fun decode(entry: BootArtEntry, widthPx: Int, heightPx: Int): ImageBitmap? {
        val bytes: ByteArray = DesktopBootArt::class.java.getResourceAsStream(RESOURCE_DIR + entry.file)
            ?.use { it.readBytes() } ?: return null
        val source: org.jetbrains.skia.Image = org.jetbrains.skia.Image.makeFromEncoded(bytes)
        try {
            val size: Pair<Int, Int> = BootArtLayout.decodeSize(source.width, source.height, widthPx, heightPx)
            if (size.first >= source.width && size.second >= source.height) {
                return source.toComposeImageBitmap()
            }
            val surface: Surface = Surface.makeRasterN32Premul(size.first, size.second)
            try {
                surface.canvas.drawImageRect(
                    source,
                    Rect.makeWH(source.width.toFloat(), source.height.toFloat()),
                    Rect.makeWH(size.first.toFloat(), size.second.toFloat()),
                    FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR),
                    null,
                    true,
                )
                return surface.makeImageSnapshot().toComposeImageBitmap()
            } finally {
                surface.close()
            }
        } finally {
            source.close()
        }
    }

    /**
     * Draws picture `index` over the whole scope at scene time `t` (0..1): fitted to the window, slow zoom, a light
     * vignette so the ribbons stay readable. Returns false when it is not loaded (draw the dark base instead).
     */
    fun draw(scope: DrawScope, index: Int, t: Float): Boolean {
        val i: Int = wrap(index)
        if (i < 0) return false
        val item: Loaded = synchronized(lock) { live[i] } ?: return false
        val boxW: Int = scope.size.width.toInt()
        val boxH: Int = scope.size.height.toInt()
        if (boxW <= 0 || boxH <= 0) return false
        val src: BootArtSource = BootArtLayout.source(
            item.bitmap.width,
            item.bitmap.height,
            boxW,
            boxH,
            t,
            item.entry.focalX,
            item.entry.focalY,
            i,
        )
        scope.drawImage(
            image = item.bitmap,
            srcOffset = IntOffset(src.left, src.top),
            srcSize = IntSize(src.width, src.height),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(boxW, boxH),
            filterQuality = FilterQuality.Medium,
        )
        scope.drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)),
                center = Offset(scope.size.width / 2f, scope.size.height / 2f),
                radius = maxOf(scope.size.width, scope.size.height) * 0.75f,
            ),
        )
        return true
    }

    /** Drops picture `index` now (and cancels a load of it that is still running). */
    fun release(index: Int) {
        val i: Int = wrap(index)
        if (i < 0) return
        synchronized(lock) {
            live.remove(i)
            wanted.remove(i)
        }
    }
}
