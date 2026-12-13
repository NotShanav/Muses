package com.music.muses.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Runs a timed sleep timer: fades the volume over its last 30 seconds, pauses at the deadline and
 * then gives the volume back.
 *
 * It only exists while a timed timer does ("after this track" never fades). The volume is applied
 * straight to the engine rather than through app state, so a 10 Hz fade does not recompose the app.
 *
 * Every way out puts the user's own volume back: the deadline, cancelling the timer, and the effect
 * restarting on a new track (the next tick fades again if the deadline is still inside the window,
 * because the fade is a function of the time left, not of the track).
 *
 * @param userVolume the volume the user would be hearing with no timer: their slider times any
 *   voice ducking. Read on every tick, so a slider moved mid-fade is honoured.
 */
@Composable
internal fun DesktopSleepFadeEffect(
    engine: DesktopPlaybackEngine,
    trackKey: String?,
    userVolume: () -> Float,
) {
    val minutes: Int? by DesktopSleepTimer.minutes.collectAsState()
    val currentUserVolume: () -> Float by rememberUpdatedState(userVolume)
    LaunchedEffect(minutes, trackKey) {
        if (minutes == null) return@LaunchedEffect
        var changedVolume = false
        try {
            while (isActive) {
                val remaining: Long? = DesktopSleepTimer.remainingMs()
                val step: DesktopSleepFade.Step = DesktopSleepFade.step(remaining)
                if (remaining == null) break
                if (step.expired) {
                    DesktopSleepTimer.cancel()
                    engine.pause()
                    changedVolume = true
                    // The pause is a queued command: wait until it has landed (bounded), so the
                    // restored volume is never heard as a burst before it takes effect.
                    withTimeoutOrNull(2_000L) { engine.state.first { !it.isPlaying } }
                    break
                }
                if (step.fade < 1f) {
                    engine.setVolume(currentUserVolume().coerceIn(0f, 1f) * step.fade)
                    changedVolume = true
                }
                delay(DesktopSleepFade.tickDelayMs(remaining))
            }
        } finally {
            // Never leave the volume low: cancel, a new track, or the app closing all end here.
            if (changedVolume) engine.setVolume(currentUserVolume().coerceIn(0f, 1f))
        }
    }
}
