package com.music.muses.desktop

import kotlin.math.max
import kotlin.math.min

/** BOOT B3: one line of `boot/art/manifest.txt`. Focal point is 0..1 inside the picture (where the zoom aims). */
internal data class BootArtEntry(
    val file: String,
    val title: String,
    val focalX: Float,
    val focalY: Float,
    /** Null = bundled resource `boot/art/<file>`; otherwise a picture the user put in their own folder (BOOT IMG). */
    val path: java.nio.file.Path? = null,
) {
    /** Same picture, same key (a bundled name or the full path of a user picture). */
    val key: String get() = path?.toString() ?: file
}

/** The part of the picture to show, in picture pixels. */
internal data class BootArtSource(val left: Int, val top: Int, val width: Int, val height: Int)

/** Pure rules for the art scenes: manifest parsing, decode size, slow zoom. No Compose, no Skia. */
internal object BootArtLayout {

    /** How far the slow zoom goes (1.0 = fitted to the window, 1.10 = 10% closer). */
    const val ZOOM: Float = 0.10f

    /** Decode a little larger than the window so the zoom stays sharp. */
    const val DECODE_HEADROOM: Float = 1.12f

    /** Current scene plus three ahead (BOOT IMG: was 3), so fast beats near the end never meet an undecoded picture. */
    const val MAX_LIVE: Int = 4

    /**
     * Format: `file|title|credit|licence|page|focalX|focalY`. Only the first column is required.
     * Blank lines and lines starting with `#` are skipped; so are file names with a path in them.
     */
    fun parseManifest(text: String): List<BootArtEntry> {
        val out: MutableList<BootArtEntry> = ArrayList()
        for (raw in text.lines()) {
            val line: String = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val cells: List<String> = line.split("|").map { it.trim() }
            val file: String = cells[0]
            if (file.isEmpty() || file.contains("/") || file.contains("\\") || file.contains("..")) continue
            if (!BootImageRules.isImageName(file)) continue
            val title: String = if (cells.size > 1 && cells[1].isNotEmpty()) cells[1] else file
            val fx: Float = cells.getOrNull(5)?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f
            val fy: Float = cells.getOrNull(6)?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f
            out.add(BootArtEntry(file, title, fx, fy))
        }
        return out
    }

    /**
     * Size to decode a `srcW` x `srcH` picture to so that it covers a `boxW` x `boxH` window with a little to spare.
     * Never larger than the picture itself; always at least 1 x 1.
     */
    fun decodeSize(srcW: Int, srcH: Int, boxW: Int, boxH: Int): Pair<Int, Int> {
        if (srcW <= 0 || srcH <= 0) return Pair(1, 1)
        if (boxW <= 0 || boxH <= 0) return Pair(srcW, srcH)
        val cover: Float = max(boxW.toFloat() / srcW.toFloat(), boxH.toFloat() / srcH.toFloat())
        val scale: Float = min(1f, cover * DECODE_HEADROOM)
        val w: Int = max(1, (srcW * scale).toInt())
        val h: Int = max(1, (srcH * scale).toInt())
        return Pair(w, h)
    }

    /**
     * The window onto the picture at time `t` (0..1) of the scene: it covers the box with no bars, and zooms in
     * (even `variant`) or out (odd) towards the focal point. Always inside the picture.
     */
    fun source(
        imgW: Int,
        imgH: Int,
        boxW: Int,
        boxH: Int,
        t: Float,
        focalX: Float,
        focalY: Float,
        variant: Int,
    ): BootArtSource {
        if (imgW <= 0 || imgH <= 0 || boxW <= 0 || boxH <= 0) return BootArtSource(0, 0, max(1, imgW), max(1, imgH))
        val tt: Float = if (t.isNaN()) 0f else t.coerceIn(0f, 1f)
        val along: Float = if (variant % 2 == 0) tt else 1f - tt
        val zoom: Float = 1f + ZOOM * along
        // Largest box-shaped region of the picture, then shrunk by the zoom.
        val boxAspect: Float = boxW.toFloat() / boxH.toFloat()
        val imgAspect: Float = imgW.toFloat() / imgH.toFloat()
        val fullW: Float = if (imgAspect >= boxAspect) imgH * boxAspect else imgW.toFloat()
        val fullH: Float = if (imgAspect >= boxAspect) imgH.toFloat() else imgW / boxAspect
        val w: Int = max(1, min(imgW, (fullW / zoom).toInt()))
        val h: Int = max(1, min(imgH, (fullH / zoom).toInt()))
        val fx: Float = if (focalX.isNaN()) 0.5f else focalX.coerceIn(0f, 1f)
        val fy: Float = if (focalY.isNaN()) 0.5f else focalY.coerceIn(0f, 1f)
        val left: Int = (fx * imgW - w / 2f).toInt().coerceIn(0, imgW - w)
        val top: Int = (fy * imgH - h / 2f).toInt().coerceIn(0, imgH - h)
        return BootArtSource(left, top, w, h)
    }
}
