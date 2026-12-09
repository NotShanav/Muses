package com.music.muses.desktop

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/** BOOT B2: where the start-up animation is. */
internal enum class BootPhase { SCENES, ASSEMBLY, HOLD, EXIT, DONE }

/**
 * One instant of the animation.
 * - `sceneIndex` / `sceneT`: the scene on screen and how far through it (0..1).
 * - `wipeT`: 0 while the scene stands alone; 0..1 while the ribbon wipe reveals scene `sceneIndex + 1` over it.
 * - `speed`: 0..1, for the streaming ribbons.
 * - `assemblyT`: 0..1 for the icon assembly. `exitT`: 0..1 for the fade out.
 */
internal data class BootFrame(
    val phase: BootPhase,
    val sceneIndex: Int,
    val sceneT: Float,
    val wipeT: Float,
    val speed: Float,
    val assemblyT: Float,
    val exitT: Float,
)

/** Pure timing of the start-up animation. No Compose, no clock: the host passes the elapsed time. */
internal object BootTimeline {

    const val FIRST_SCENE_MS: Double = 950.0
    const val SCENE_DECAY: Double = 0.80
    const val MIN_SCENE_MS: Long = 280L
    /** The last part of every scene is the wipe into the next one. */
    const val WIPE_FRACTION: Float = 0.35f
    const val MAX_BEAT_MS: Long = 450L

    const val ASSEMBLY_MS: Long = 900L
    const val HOLD_MS: Long = 300L
    const val EXIT_MS: Long = 350L

    const val QUICK_ASSEMBLY_MS: Long = 650L
    const val QUICK_HOLD_MS: Long = 150L
    const val QUICK_EXIT_MS: Long = 300L

    /** Ready within this long of the first frame plays the quick version. */
    const val QUICK_WINDOW_MS: Long = 150L
    /** Without a ready signal the host treats the app as ready after this long. */
    const val TIMEOUT_MS: Long = 9_000L
    /** A preview starts over a ready app; it still shows this much of the scenes first. */
    const val PREVIEW_READY_MS: Long = 4_500L

    /** Reduced animation: the logo stays at least this long, then fades. */
    const val REDUCED_MIN_MS: Long = 500L
    const val REDUCED_FADE_IN_MS: Long = 200L
    const val REDUCED_EXIT_MS: Long = 300L

    fun sceneDurationMs(index: Int): Long {
        val i: Int = max(0, index)
        val raw: Double = FIRST_SCENE_MS * SCENE_DECAY.pow(i.toDouble())
        return max(MIN_SCENE_MS, raw.roundToLong())
    }

    /** First scene index whose duration is the floor; every scene from here on lasts [MIN_SCENE_MS]. */
    private fun floorIndex(): Int {
        var i = 0
        while (sceneDurationMs(i) > MIN_SCENE_MS) i += 1
        return i
    }

    fun sceneStartMs(index: Int): Long {
        val n: Int = max(0, index)
        val f: Int = floorIndex()
        var total = 0L
        var i = 0
        while (i < n && i < f) {
            total += sceneDurationMs(i)
            i += 1
        }
        if (n > f) total += (n - f).toLong() * MIN_SCENE_MS
        return total
    }

    /** The scene playing at `elapsedMs` (negative counts as 0). */
    fun sceneIndexAt(elapsedMs: Long): Int {
        val e: Long = max(0L, elapsedMs)
        val f: Int = floorIndex()
        var start = 0L
        var i = 0
        while (i < f) {
            val d: Long = sceneDurationMs(i)
            if (e < start + d) return i
            start += d
            i += 1
        }
        return f + ((e - start) / MIN_SCENE_MS).toInt()
    }

    /** 0..1 progress of the ribbons: slow at first, faster as scenes shorten. */
    fun speedOf(sceneIndex: Int): Float {
        val d: Long = sceneDurationMs(sceneIndex)
        return (1.0 - d.toDouble() / FIRST_SCENE_MS).toFloat().coerceIn(0f, 1f)
    }

    private fun scenesFrame(elapsedMs: Long): BootFrame {
        val e: Long = max(0L, elapsedMs)
        val index: Int = sceneIndexAt(e)
        val start: Long = sceneStartMs(index)
        val d: Long = sceneDurationMs(index)
        val t: Float = ((e - start).toFloat() / d.toFloat()).coerceIn(0f, 1f)
        val wipe: Float = ((t - (1f - WIPE_FRACTION)) / WIPE_FRACTION).coerceIn(0f, 1f)
        return BootFrame(BootPhase.SCENES, index, t, wipe, speedOf(index), 0f, 0f)
    }

    /** When the assembly starts: the current scene beat is finished first, but never waits longer than `maxBeatMs`. */
    fun assemblyStartMs(readyAtMs: Long, quick: Boolean, maxBeatMs: Long = MAX_BEAT_MS): Long {
        val ready: Long = max(0L, readyAtMs)
        if (quick) return ready
        val index: Int = sceneIndexAt(ready)
        val sceneEnd: Long = sceneStartMs(index) + sceneDurationMs(index)
        return min(sceneEnd, ready + max(0L, maxBeatMs))
    }

    /** Time from the first frame until the animation is over (the overlay can go). */
    fun totalMs(readyAtMs: Long, quick: Boolean, maxBeatMs: Long = MAX_BEAT_MS): Long {
        val a: Long = assemblyStartMs(readyAtMs, quick, maxBeatMs)
        return if (quick) a + QUICK_ASSEMBLY_MS + QUICK_HOLD_MS + QUICK_EXIT_MS
        else a + ASSEMBLY_MS + HOLD_MS + EXIT_MS
    }

    /**
     * The frame at `elapsedMs` since the first frame. `readyAtMs` is when the app became ready (null: not yet, the
     * scenes keep going); `quick` picks the short ending; `maxBeatMs` is how long the last scene may run on (0 after a skip).
     */
    fun frame(elapsedMs: Long, readyAtMs: Long?, quick: Boolean, maxBeatMs: Long = MAX_BEAT_MS): BootFrame {
        val e: Long = max(0L, elapsedMs)
        if (readyAtMs == null) return scenesFrame(e)
        val a: Long = assemblyStartMs(readyAtMs, quick, maxBeatMs)
        if (e < a) return scenesFrame(e)
        val frozen: BootFrame = scenesFrame(a)
        val asm: Long = if (quick) QUICK_ASSEMBLY_MS else ASSEMBLY_MS
        val hold: Long = if (quick) QUICK_HOLD_MS else HOLD_MS
        val exit: Long = if (quick) QUICK_EXIT_MS else EXIT_MS
        val t: Long = e - a
        return when {
            t < asm -> frozen.copy(phase = BootPhase.ASSEMBLY, assemblyT = t.toFloat() / asm.toFloat())
            t < asm + hold -> frozen.copy(phase = BootPhase.HOLD, assemblyT = 1f)
            t < asm + hold + exit -> frozen.copy(
                phase = BootPhase.EXIT,
                assemblyT = 1f,
                exitT = (t - asm - hold).toFloat() / exit.toFloat(),
            )
            else -> frozen.copy(phase = BootPhase.DONE, assemblyT = 1f, exitT = 1f)
        }
    }

    /** "Reduce animation": no scenes, no ribbons; the finished logo fades in, waits for the app, fades out. */
    fun reducedFrame(elapsedMs: Long, readyAtMs: Long?): BootFrame {
        val e: Long = max(0L, elapsedMs)
        val exitStart: Long = if (readyAtMs == null) Long.MAX_VALUE else max(readyAtMs, REDUCED_MIN_MS)
        if (e < exitStart) return BootFrame(BootPhase.HOLD, 0, 0f, 0f, 0f, 1f, 0f)
        val t: Long = e - exitStart
        if (t < REDUCED_EXIT_MS) {
            return BootFrame(BootPhase.EXIT, 0, 0f, 0f, 0f, 1f, t.toFloat() / REDUCED_EXIT_MS.toFloat())
        }
        return BootFrame(BootPhase.DONE, 0, 0f, 0f, 0f, 1f, 1f)
    }

    fun reducedFadeIn(elapsedMs: Long): Float =
        (max(0L, elapsedMs).toFloat() / REDUCED_FADE_IN_MS.toFloat()).coerceIn(0f, 1f)

    /**
     * What the host draws: the reduced logo fade, or the full timeline. A click or key (`skipAtMs`) cuts the last
     * scene beat to nothing; one before the app is ready waits for the app and then goes straight to the assembly.
     */
    fun frameFor(reduce: Boolean, elapsedMs: Long, readyAtMs: Long?, skipAtMs: Long?): BootFrame {
        if (reduce) return reducedFrame(elapsedMs, readyAtMs)
        if (readyAtMs == null) return frame(elapsedMs, null, false)
        val quick: Boolean = readyAtMs <= QUICK_WINDOW_MS
        val effective: Long = if (skipAtMs == null) readyAtMs else max(readyAtMs, skipAtMs)
        val beat: Long = if (skipAtMs == null) MAX_BEAT_MS else 0L
        return frame(elapsedMs, effective, quick, beat)
    }
}
