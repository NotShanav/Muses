package com.music.muses.desktop

import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.random.Random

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

    /**
     * BOOT IMG: the same pattern as [build] (a procedural scene first, then two pictures, one procedural, and so on)
     * but with the pictures and the procedural scenes each in a random order, so a start never repeats a fixed
     * queue. `avoidFirstArt` (an art index, or -1) is kept off the first picture slot, so two starts in a row do
     * not open on the same picture.
     */
    fun shuffled(artCount: Int, procCount: Int, random: Random, avoidFirstArt: Int): List<BootSceneRef> {
        val base: List<BootSceneRef> = build(artCount, procCount)
        val artOrder: MutableList<Int> = BootImageRules.permutation(artCount, random).toMutableList()
        if (artOrder.size > 1 && avoidFirstArt >= 0 && artOrder[0] == avoidFirstArt) {
            val other: Int = 1 + random.nextInt(artOrder.size - 1)
            val keep: Int = artOrder[0]
            artOrder[0] = artOrder[other]
            artOrder[other] = keep
        }
        val procOrder: List<Int> = BootImageRules.permutation(procCount, random)
        val out: MutableList<BootSceneRef> = ArrayList()
        for (ref in base) {
            out.add(if (ref.art) BootSceneRef(true, artOrder[ref.id]) else BootSceneRef(false, procOrder[ref.id]))
        }
        return out
    }

    fun at(list: List<BootSceneRef>, index: Int): BootSceneRef? {
        if (list.isEmpty()) return null
        return list[((index % list.size) + list.size) % list.size]
    }
}

/**
 * BOOT B4 / BOOT IMG: the playlist of the start-up animation (art from B3 interleaved with procedural scenes).
 * [beginRun] is called once per run (start-up and preview): it picks the pictures (bundled, the user's folder,
 * or both), and shuffles them unless "Random order" is off.
 */
internal object DesktopBootScenes {

    @Volatile
    private var playlist: List<BootSceneRef> = emptyList()

    @Volatile
    private var prepared: Boolean = false

    /** Key of the first picture of the last run, so the next run does not open on it again. */
    @Volatile
    private var lastFirstKey: String? = null

    fun beginRun() {
        val random: Random = Random.Default
        val entries: List<BootArtEntry> = runCatching { DesktopBootImages.entriesForRun(random) }
            .getOrDefault(DesktopBootArt.builtInEntries())
        DesktopBootArt.configure(entries)
        val shuffle: Boolean = runCatching { DesktopBootImages.shuffle.value }.getOrDefault(true)
        val last: String? = lastFirstKey
        val avoid: Int = if (last == null) -1 else entries.indexOfFirst { it.key == last }
        val list: List<BootSceneRef> = if (shuffle) {
            BootPlaylist.shuffled(entries.size, BootProcedural.COUNT, random, avoid)
        } else {
            BootPlaylist.build(entries.size, BootProcedural.COUNT)
        }
        val firstArt: BootSceneRef? = list.firstOrNull { it.art }
        lastFirstKey = if (firstArt == null) null else entries.getOrNull(firstArt.id)?.key
        playlist = list
        prepared = true
    }

    fun sceneCount(): Int {
        if (!prepared) beginRun()
        return playlist.size
    }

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
            // A picture that is not decoded yet shows a procedural scene instead of an empty dark frame.
            if (!DesktopBootArt.draw(scope, ref.id, t)) BootProcedural.draw(scope, ref.id, t)
        } else {
            BootProcedural.draw(scope, ref.id, t)
        }
    }

    fun release(index: Int) {
        val ref: BootSceneRef = BootPlaylist.at(playlist, index) ?: return
        if (ref.art) DesktopBootArt.release(ref.id)
    }
}
