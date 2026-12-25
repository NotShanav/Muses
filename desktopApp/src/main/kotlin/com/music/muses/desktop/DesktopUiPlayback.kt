package com.music.muses.desktop

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

private const val UI_POSITION_STEP_MS = 200L

/**
 * Playback state at the rate the window needs it. The engine publishes the position after every
 * audio block; any other change still comes through at once.
 */
internal fun Flow<DesktopPlaybackState>.atUiRate(): Flow<DesktopPlaybackState> =
    distinctUntilChanged { old, new ->
        old.positionMs / UI_POSITION_STEP_MS == new.positionMs / UI_POSITION_STEP_MS &&
            old.copy(positionMs = new.positionMs, positionSampledAtNanos = new.positionSampledAtNanos) == new
    }
