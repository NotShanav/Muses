package com.music.muses.desktop

import androidx.compose.ui.graphics.drawscope.DrawScope

/** One entry of the playlist: a bundled picture (B3) or a procedural scene (B4). */
internal data class BootSceneRef(val art: Boolean, val id: Int)

/** Pure playlist rules. */
internal object BootPlaylist {

    /**
     * One cycle: a procedural scene first (it needs no loading, so the first frame is never an empty picture),
     * then two pictures, one procedural scene, and so on; procedural scenes left over are appended.
     */
    fun build(artCount: Int, procCount: Int): List<BootSceneRef> {
        val art: Int = maxOf(0, artCount)
        val proc: Int = maxOf(0, procCount)
        val out: MutableList<BootSceneRef> = ArrayList()
        var nextArt = 0
        var nextProc = 0
        if (proc > 0) {
            out.add(BootSceneRef(false, nextProc))
            nextProc += 1
        }
        while (nextArt < art || nextProc < proc) {
            var k = 0
            while (k < 2 && nextArt < art) {
                out.add(BootSceneRef(true, nextArt))
                nextArt += 1
                k += 1
            }
            if (nextProc < proc) {
                out.add(BootSceneRef(false, nextProc))
                nextProc += 1
            }
        }
        return out
    }

    fun at(list: List<BootSceneRef>, index: Int): BootSceneRef? {
        if (list.isEmpty()) return null
        return list[((index % list.size) + list.size) % list.size]
    }
}

/** BOOT B4: the playlist of the start-up animation (art from B3 interleaved with procedural scenes). */
internal object DesktopBootScenes {

    private val playlist: List<BootSceneRef> by lazy {
        BootPlaylist.build(runCatching { DesktopBootArt.count() }.getOrDefault(0), BootProcedural.COUNT)
    }

    fun sceneCount(): Int = playlist.size

    suspend fun prepare(index: Int, widthPx: Int, heightPx: Int) {
        val ref: BootSceneRef = BootPlaylist.at(playlist, index) ?: return
        if (ref.art) DesktopBootArt.load(ref.id, widthPx, heightPx)
    }

    fun draw(scope: DrawScope, index: Int, t: Float) {
        val ref: BootSceneRef? = BootPlaylist.at(playlist, index)
        if (ref == null) {
            BootProcedural.drawBase(scope)
            return
        }
        if (ref.art) {
            if (!DesktopBootArt.draw(scope, ref.id, t)) BootProcedural.drawBase(scope)
        } else {
            BootProcedural.draw(scope, ref.id, t)
        }
    }

    fun release(index: Int) {
        val ref: BootSceneRef = BootPlaylist.at(playlist, index) ?: return
        if (ref.art) DesktopBootArt.release(ref.id)
    }
}
