package com.music.muses.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/*
 * WAKE W2: starts and stops the always-on listener. It runs only while all three hold: voice is on
 * (DesktopVoiceSettings.enabled), the wake word is on (DesktopWakeSettings.enabled) and a model exists.
 * The fire handler finds the voice controller through DesktopVoiceRuntime.controller.
 */
internal object DesktopWakeRuntime {

    /** Set by the app; true while music plays. Used by the playing mode (STRICTER / OFF). */
    @Volatile
    var isPlaying: () -> Boolean = { false }

    private val lock = Any()
    private var scope: CoroutineScope? = null
    private var job: Job? = null
    private var runningModel: WakeModel? = null

    /** True when all three switches allow the listener to run. Pure given the three values. */
    internal fun shouldRun(voiceEnabled: Boolean, wakeEnabled: Boolean, model: WakeModel?, muted: Boolean = false): Boolean =
        voiceEnabled && wakeEnabled && model != null && !muted // WAKE X1 hook: muted stops the listener

    /** Starts or stops the listener from the three switches. Safe to call often. */
    fun refresh() {
        synchronized(lock) {
            val model: WakeModel? = DesktopWakeSettings.model.value
            val run: Boolean = shouldRun(
                DesktopVoiceSettings.enabled.value,
                DesktopWakeSettings.enabled.value,
                model,
                DesktopWakeSettings.muted.value, // WAKE X1 hook
            )
            if (!run) {
                stopLocked()
                return
            }
            val alive: Boolean = job?.isActive == true
            // A new model (re-enrolled, aliases learned) needs a fresh scanner, so restart.
            if (alive && runningModel === model) return
            stopLocked()
            val s = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            scope = s
            runningModel = model
            job = s.launch {
                val listener = DesktopWakeListener(
                    config = WakeListenerConfig(
                        model = { DesktopWakeSettings.model.value },
                        sensitivity = { DesktopWakeSettings.sensitivity.value },
                        playingMode = { DesktopWakeSettings.playingMode.value },
                        isPlaying = { isPlaying() },
                    ),
                    onFire = { fire -> handleFire(fire) },
                )
                listener.run()
            }
        }
    }

    fun stop() {
        synchronized(lock) { stopLocked() }
    }

    private fun stopLocked() {
        job?.cancel()
        scope?.cancel()
        job = null
        scope = null
        runningModel = null
    }

    /** Hands the fire to the voice controller; without one the tail is released so the listener resumes. */
    private fun handleFire(fire: WakeFire) {
        val controller: DesktopVoiceController? = DesktopVoiceRuntime.controller.value
        if (controller == null) {
            fire.tail.release()
            return
        }
        try {
            // WAKE W4 adds onWake; this call compiles after W4 is merged.
            controller.onWake(fire)
        } catch (e: Exception) {
            fire.tail.release()
        }
    }
}
