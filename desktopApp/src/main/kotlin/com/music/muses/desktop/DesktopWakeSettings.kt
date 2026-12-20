package com.music.muses.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/*
 * WAKE W2: persisted wake word settings and counters. Only switches, numbers and a display label are
 * saved here. The enrolled model (features only, never audio) lives in the model file, see WakeModelStore.
 */

/** What the detector does while music plays. */
internal enum class WakePlayingMode { SAME, STRICTER, OFF }

/** Display counters for the Settings page. Never contain audio or text. */
internal data class WakeCounts(val fired: Int, val verified: Int, val rejected: Int, val missed: Int)

internal object DesktopWakeSettings {

    private val persistence = DesktopPersistence()

    private val _enabled = MutableStateFlow(persistence.boolean(KEY_ENABLED, false))
    private val _sensitivity = MutableStateFlow(
        (persistence.string(KEY_SENSITIVITY, "0.5").toFloatOrNull() ?: 0.5f).let { v -> clamp01(v) },
    )
    private val _playingMode = MutableStateFlow(parseMode(persistence.string(KEY_PLAYING_MODE, "")))
    private val _phraseLabel = MutableStateFlow(persistence.string(KEY_PHRASE_LABEL, DEFAULT_LABEL).ifBlank { DEFAULT_LABEL })
    private val _model = MutableStateFlow<WakeModel?>(WakeModelStore.load())

    val enabled: StateFlow<Boolean> = _enabled
    val sensitivity: StateFlow<Float> = _sensitivity
    val playingMode: StateFlow<WakePlayingMode> = _playingMode
    /** Display only, for example "Hey Muses". Never used for matching. */
    val phraseLabel: StateFlow<String> = _phraseLabel
    /** Loaded from the model file; null = not enrolled. */
    val model: StateFlow<WakeModel?> = _model

    fun setEnabled(v: Boolean) {
        persistence.saveBoolean(KEY_ENABLED, v)
        _enabled.value = v
        refreshRuntime()
    }

    fun setSensitivity(v: Float) {
        val c: Float = clamp01(v)
        persistence.saveString(KEY_SENSITIVITY, c.toString())
        _sensitivity.value = c
    }

    fun setPlayingMode(m: WakePlayingMode) {
        persistence.saveString(KEY_PLAYING_MODE, m.name)
        _playingMode.value = m
    }

    fun setPhraseLabel(s: String) {
        val clean: String = s.trim().take(MAX_LABEL).ifBlank { DEFAULT_LABEL }
        persistence.saveString(KEY_PHRASE_LABEL, clean)
        _phraseLabel.value = clean
    }

    /** null deletes the model file. */
    fun setModel(m: WakeModel?) {
        if (m == null) {
            WakeModelStore.delete()
            _model.value = null
        } else {
            WakeModelStore.save(m)
            _model.value = m
        }
        refreshRuntime()
    }

    private fun refreshRuntime() {
        runCatching { DesktopWakeRuntime.refresh() }
    }

    internal fun clamp01(v: Float): Float = if (v.isNaN()) 0.5f else v.coerceIn(0f, 1f)

    internal fun parseMode(s: String): WakePlayingMode =
        WakePlayingMode.values().firstOrNull { m -> m.name == s } ?: WakePlayingMode.STRICTER

    internal const val DEFAULT_LABEL: String = "Hey Muses"
    private const val MAX_LABEL: Int = 40
    private const val KEY_ENABLED = "wake_enabled"
    private const val KEY_SENSITIVITY = "wake_sensitivity"
    private const val KEY_PLAYING_MODE = "wake_playing_mode"
    private const val KEY_PHRASE_LABEL = "wake_phrase_label"
}

/** Fired = the detector heard it. Verified = Parakeet agreed. Rejected = Parakeet disagreed. Missed = owner said it was missed. */
internal object DesktopWakeStats {

    private val persistence = DesktopPersistence()

    private val _counts = MutableStateFlow(
        WakeCounts(
            fired = persistence.int(KEY_FIRED, 0),
            verified = persistence.int(KEY_VERIFIED, 0),
            rejected = persistence.int(KEY_REJECTED, 0),
            missed = persistence.int(KEY_MISSED, 0),
        ),
    )

    val counts: StateFlow<WakeCounts> = _counts

    fun recordFired() = update { c -> c.copy(fired = bump(c.fired)) }
    fun recordVerified() = update { c -> c.copy(verified = bump(c.verified)) }
    fun recordRejected() = update { c -> c.copy(rejected = bump(c.rejected)) }
    fun recordMissed() = update { c -> c.copy(missed = bump(c.missed)) }
    fun reset() = update { WakeCounts(0, 0, 0, 0) }

    @Synchronized
    private fun update(change: (WakeCounts) -> WakeCounts) {
        val next: WakeCounts = change(_counts.value)
        persistence.saveInt(KEY_FIRED, next.fired)
        persistence.saveInt(KEY_VERIFIED, next.verified)
        persistence.saveInt(KEY_REJECTED, next.rejected)
        persistence.saveInt(KEY_MISSED, next.missed)
        _counts.value = next
    }

    private fun bump(v: Int): Int = if (v >= Int.MAX_VALUE - 1) v else v + 1

    private const val KEY_FIRED = "wake_stat_fired"
    private const val KEY_VERIFIED = "wake_stat_verified"
    private const val KEY_REJECTED = "wake_stat_rejected"
    private const val KEY_MISSED = "wake_stat_missed"
}
