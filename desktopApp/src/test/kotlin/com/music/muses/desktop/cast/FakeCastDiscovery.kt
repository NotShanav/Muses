package com.music.muses.desktop.cast

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A discovery for tests: devices appear when the test says so. */
class FakeCastDiscovery(initial: List<CastDevice> = emptyList()) : CastDiscovery {
    private val state: MutableStateFlow<List<CastDevice>> = MutableStateFlow(initial)
    override val devices: StateFlow<List<CastDevice>> get() = state

    var running: Boolean = false
        private set
    var startCount: Int = 0
        private set
    var stopCount: Int = 0
        private set

    override fun start() {
        running = true
        startCount++
    }

    override fun stop() {
        running = false
        stopCount++
        state.value = emptyList()
    }

    /** Test control: replace what is "found". */
    fun emit(list: List<CastDevice>) {
        state.value = list
    }
}
