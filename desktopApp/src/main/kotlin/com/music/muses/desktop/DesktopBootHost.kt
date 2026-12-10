package com.music.muses.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * BOOT B2: process-wide state of the start-up animation. It lives here, not in a composable, because `Main.kt`
 * rebuilds the Window after a display change and the animation must play once per process.
 */
internal object DesktopBootSession {

    /** True once the start-up run is over, or was skipped for good (window hidden, setting off, window rebuilt). */
    @Volatile
    var finished: Boolean = false

    /** True once a start-up run has begun in this process. */
    @Volatile
    var started: Boolean = false

    @Volatile
    private var mainNanos: Long = 0L

    private val previews = MutableSharedFlow<Unit>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** "Preview animation" in Settings: plays the animation over the live UI. */
    val previewRequests: SharedFlow<Unit> = previews

    fun requestPreview() {
        previews.tryEmit(Unit)
    }

    /** Called first thing in `main()`, so the log can say how long init and window creation took. */
    fun markMainStart() {
        if (mainNanos == 0L) mainNanos = System.nanoTime()
    }

    /** Milliseconds since `main()` began, or -1 when it was never marked. */
    fun msSinceMain(): Long {
        val base: Long = mainNanos
        return if (base == 0L) -1L else (System.nanoTime() - base) / 1_000_000L
    }
}

private fun bootLog(line: String) {
    DesktopTrackLog.log("boot[$line")
}

private class BootRun(val id: Int, val preview: Boolean)

/** Decides, once per host composition, whether this is a start-up run. Logs why not. */
private fun decideStartup(shownNow: Boolean): BootRun? {
    val sinceMain: Long = DesktopBootSession.msSinceMain()
    if (DesktopBootSession.finished) {
        bootLog("host] already finished; no animation (first composition ${sinceMain}ms after main)")
        return null
    }
    if (DesktopBootSession.started) {
        DesktopBootSession.finished = true
        bootLog("host] window was rebuilt during the animation; ending it, showing the app")
        return null
    }
    if (!shownNow) {
        DesktopBootSession.finished = true
        bootLog("host] window not visible at start (tray, --web or side panel); no animation")
        return null
    }
    val play: Boolean = runCatching { DesktopBootSettings.shouldPlayNow() }.getOrDefault(false)
    if (!play) {
        DesktopBootSession.finished = true
        bootLog("host] setting says no animation this start (first composition ${sinceMain}ms after main)")
        return null
    }
    DesktopBootSession.started = true
    runCatching { DesktopBootSettings.recordPlayed() }
    bootLog("host] start-up animation begins; first composition ${sinceMain}ms after main()")
    return BootRun(1, false)
}

/**
 * Wraps the app. While a run is on, an opaque boot screen covers it. At start-up the app is composed only after the
 * animation has played, while the finished logo is held (its first composition blocks the UI thread). Without a run the app is composed at once, in the same place in the tree.
 */
@Composable
internal fun DesktopBootHost(content: @Composable () -> Unit) {
    val windowVisible by DesktopWindowVisibility.visible.collectAsState()
    val edgeFlags by DesktopEdgePanel.flags.collectAsState()
    val hostStartNanos: Long = remember { System.nanoTime() }
    val startup: BootRun? = remember { decideStartup(windowVisible && edgeFlags.shown) }
    var run: BootRun? by remember { mutableStateOf(startup) }
    var appComposed: Boolean by remember { mutableStateOf(startup == null) }
    var previewCount: Int by remember { mutableIntStateOf(1) }
    var appWanted: Boolean by remember { mutableStateOf(false) }

    // The app behind the boot screen: compose it when the animation asks, then say "ready" once it has drawn.
    LaunchedEffect(Unit) {
        if (appComposed) {
            DesktopBootSignal.markReady()
        } else {
            // Nothing of the app is built until the animation has played: building it blocks the UI thread.
            snapshotFlow { appWanted }.first { it }
            val composeStart: Long = System.nanoTime()
            bootLog("compose] app composition starts ${(composeStart - hostStartNanos) / 1_000_000L}ms after the host")
            appComposed = true
            withFrameNanos { it }
            withFrameNanos { it }
            val drawn: Long = System.nanoTime()
            bootLog(
                "ready] app composed and drawn; composition took about ${(drawn - composeStart) / 1_000_000L}ms, " +
                    "${DesktopBootSession.msSinceMain()}ms after main()",
            )
            DesktopBootSignal.markReady()
        }
    }

    // "Preview animation": plays over the live UI. Ignored while another run is on.
    LaunchedEffect(Unit) {
        DesktopBootSession.previewRequests.collect {
            if (run == null && appComposed) {
                previewCount += 1
                bootLog("preview] requested")
                run = BootRun(1 + previewCount, true)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (DesktopBootSession.started && !DesktopBootSession.finished) {
                DesktopBootSession.finished = true
                bootLog("host] host left the composition during the animation; it will not play again")
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (appComposed) content()
        val current: BootRun? = run
        if (current != null) {
            key(current.id) {
                BootOverlay(
                    preview = current.preview,
                    onNeedApp = { appWanted = true },
                    onFinished = {
                        if (run?.id == current.id) run = null
                        if (!current.preview) DesktopBootSession.finished = true
                    },
                )
            }
        }
    }
}

private data class BootWant(val sceneIndex: Int, val width: Int, val height: Int)

private fun smooth(t: Float): Float {
    val x: Float = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

@Composable
private fun BootOverlay(preview: Boolean, onNeedApp: () -> Unit, onFinished: () -> Unit) {
    val reduceState by DesktopAppearanceSettings.reduceAnimation.collectAsState()
    var elapsedMs: Long by remember { mutableLongStateOf(0L) }
    var sceneIndexNow: Int by remember { mutableIntStateOf(0) }
    var readyAtMs: Long? by remember { mutableStateOf(null) }
    var skipAtMs: Long? by remember { mutableStateOf(null) }
    var size: IntSize by remember { mutableStateOf(IntSize.Zero) }
    val focus: FocusRequester = remember { FocusRequester() }
    val sceneCount: Int = remember { runCatching { DesktopBootScenes.beginRun(); DesktopBootScenes.sceneCount() }.getOrDefault(0) } // BOOT IMG hook: pictures and random order are chosen per run
    val loaded: MutableSet<Int> = remember { HashSet<Int>() }
    val state: BootOverlayFlags = remember { BootOverlayFlags() }

    val frame: BootFrame = BootTimeline.frameFor(reduceState, elapsedMs, readyAtMs, skipAtMs)

    val skip: () -> Unit = {
        if (skipAtMs == null && BootTimeline.frameFor(reduceState, elapsedMs, readyAtMs, null).phase == BootPhase.SCENES) {
            skipAtMs = elapsedMs
            bootLog("skip] click or key at +${elapsedMs}ms")
        }
    }

    // The clock: one step per frame. Also notices ready, the timeout and the end.
    LaunchedEffect(Unit) {
        var last: Long = withFrameNanos { it }
        runCatching { focus.requestFocus() }
        var played = 0L
        var appLoaded: Boolean = preview
        var frames = 0
        var maxGap = 0L
        var slow = 0
        while (true) {
            val now: Long = withFrameNanos { it }
            val gap: Long = (now - last) / 1_000_000L
            // A stalled frame pauses the animation instead of jumping over part of it.
            val ms: Long = played + minOf(gap, MAX_STEP_MS)
            last = now
            frames += 1
            if (gap > maxGap) maxGap = gap
            if (gap > 50L) {
                slow += 1
                if (slow <= 8) bootLog("hitch] frame gap ${gap}ms at +${ms}ms (scene ${sceneIndexNow})")
            }
            if (readyAtMs == null) {
                if (reduceState && !preview) {
                    readyAtMs = ms
                } else if (ms >= BootTimeline.PREVIEW_READY_MS) {
                    readyAtMs = BootTimeline.PREVIEW_READY_MS
                }
            }
            val f: BootFrame = BootTimeline.frameFor(reduceState, ms, readyAtMs, skipAtMs)
            if (!appLoaded && (f.phase == BootPhase.EXIT || f.phase == BootPhase.DONE)) {
                // Hold the finished logo while the app is built, then fade to it.
                onNeedApp()
                withTimeoutOrNull(BootTimeline.TIMEOUT_MS) { DesktopBootSignal.ready.first { it } }
                awaitSmoothFrames()
                appLoaded = true
                last = withFrameNanos { it }
                continue
            }
            played = ms
            sceneIndexNow = f.sceneIndex
            elapsedMs = ms
            if (f.phase == BootPhase.DONE) {
                bootLog("end] animation over at +${ms}ms: $frames frames, longest gap ${maxGap}ms, $slow gaps over 50ms (preview=$preview)")
                onFinished()
                break
            }
        }
    }

    // Art and scenes are prepared a little ahead (current + next three), older ones are released.
    LaunchedEffect(Unit) {
        snapshotFlow { BootWant(sceneIndexNow, size.width, size.height) }.collect { want ->
            if (sceneCount <= 0 || want.width <= 0 || want.height <= 0 || state.disposed) return@collect
            val desired: Set<Int> = setOf(
                want.sceneIndex % sceneCount,
                (want.sceneIndex + 1) % sceneCount,
                (want.sceneIndex + 2) % sceneCount,
                (want.sceneIndex + 3) % sceneCount, // BOOT IMG: one more ahead (BootArtLayout.MAX_LIVE = 4)
            )
            val stale: List<Int> = loaded.filter { !desired.contains(it) }
            for (index in stale) {
                loaded.remove(index)
                runCatching { DesktopBootScenes.release(index) }
            }
            for (index in desired) {
                if (loaded.contains(index)) continue
                runCatching { DesktopBootScenes.prepare(index, want.width, want.height) }
                if (state.disposed) {
                    runCatching { DesktopBootScenes.release(index) }
                } else {
                    loaded.add(index)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            state.disposed = true
            for (index in loaded) runCatching { DesktopBootScenes.release(index) }
            loaded.clear()
        }
    }

    val rootAlpha: Float = 1f - smooth(frame.exitT)
    val sceneAlpha: Float = (1f - frame.assemblyT).coerceIn(0f, 1f)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .graphicsLayer { alpha = rootAlpha }
            .background(BootPalette.background)
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) skip()
                true
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        var pressed = false
                        for (change in event.changes) {
                            if (change.pressed && !change.previousPressed) pressed = true
                            change.consume()
                        }
                        if (pressed) skip()
                    }
                }
            },
    ) {
        val reduce: Boolean = reduceState
        if (!reduce) {
            if (sceneAlpha > 0f) {
                Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = sceneAlpha }) {
                    if (sceneCount > 0) {
                        runCatching { DesktopBootScenes.draw(this, frame.sceneIndex, frame.sceneT) }
                        if (frame.wipeT > 0f) {
                            val mask = bootRibbonWipe(this.size, frame.wipeT, frame.sceneIndex)
                            clipPath(mask) {
                                runCatching { DesktopBootScenes.draw(this, frame.sceneIndex + 1, 0f) }
                            }
                        }
                    }
                }
            }
            BootRibbons(
                phase = elapsedMs / 1000f,
                speed = frame.speed,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = sceneAlpha },
            )
        }
        val logoSide: Dp = (minOf(maxWidth, maxHeight) * 0.5f).coerceIn(140.dp, 420.dp)
        val exitScale: Float = 1f + 0.08f * smooth(frame.exitT)
        val logoAlpha: Float = if (reduce) BootTimeline.reducedFadeIn(elapsedMs) else 1f
        if (frame.assemblyT > 0f) {
            BootIconAssembly(
                progress = frame.assemblyT,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(logoSide)
                    .graphicsLayer {
                        scaleX = exitScale
                        scaleY = exitScale
                        alpha = logoAlpha
                    },
            )
        }
    }
}

/** Returns after a run of quick frames in a row, or after a few seconds on a machine that never gets there. */
private suspend fun awaitSmoothFrames() {
    val start: Long = withFrameNanos { it }
    var last: Long = start
    var quick = 0
    while (quick < SMOOTH_FRAMES && last - start < SETTLE_LIMIT_NANOS) {
        val now: Long = withFrameNanos { it }
        quick = if (now - last < SMOOTH_GAP_NANOS) quick + 1 else 0
        last = now
    }
    bootLog("settle] waited ${(last - start) / 1_000_000L}ms for smooth frames")
}

private const val MAX_STEP_MS = 34L
private const val SMOOTH_FRAMES = 20
private const val SMOOTH_GAP_NANOS = 40_000_000L
private const val SETTLE_LIMIT_NANOS = 5_000_000_000L

/** Plain flags shared by the effects of one overlay (not state: nothing draws from them). */
private class BootOverlayFlags {
    var disposed: Boolean = false
}
