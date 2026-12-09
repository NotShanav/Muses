package com.music.muses.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** BOOT B2: "the app behind the boot screen has composed and drawn its first frame". Set once per process. */
internal object DesktopBootSignal {

    private val _ready = MutableStateFlow(false)

    val ready: StateFlow<Boolean> = _ready

    fun markReady() {
        _ready.value = true
    }
}
