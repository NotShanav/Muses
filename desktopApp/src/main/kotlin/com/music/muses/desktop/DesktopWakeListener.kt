package com.music.muses.desktop

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.min

/*
 * WAKE W2: the always-on listener. ONE capture line is open while the wake word is switched on. Audio is read in
 * 100 ms chunks, resampled to 16 kHz in memory, fed to a WakeScanner and kept in a 2.5 s ring buffer. Nothing is
 * written to disk and nothing is logged. On a hit the listener hands out a WakeFire and stays quiet until its
 * tail is released; the tail reads the SAME line, so no word is lost.
 */

/** A recording continued from the same open line after a hit. */
internal interface WakeTail {
    /** Keeps recording from the SAME open mic line, so no word is lost. May be called more than once. */
    suspend fun record(maxMillis: Int, endpointSilenceMillis: Int): Result<ShortArray>

    /** Must be called in finally; the listener then resumes. */
    fun release()
}

/** [preRoll] = last ~2.5 s up to the hit (the end of the chunk holding it), includes the wake word. */
internal class WakeFire(val preRoll: ShortArray, val tail: WakeTail)

/** What the listener reads on every chunk, so settings changes apply live. */
internal class WakeListenerConfig(
    val model: () -> WakeModel?,
    val sensitivity: () -> Float,
    val playingMode: () -> WakePlayingMode,
    val isPlaying: () -> Boolean,
)

internal object WakeListenerMath {
    const val STRICTER_FACTOR: Float = 0.85f
    const val RING_MILLIS: Int = 2_500
    const val RETRY_MILLIS: Long = 10_000L
    /** A later tail call with no speech at all gives up after this long. */
    const val NO_SPEECH_GRACE_MILLIS: Int = 4_000
    /**
     * WAKE X2: the first [WakeTail.record] ignores this much audio right after the hit when it decides whether the
     * owner has started the command, so the fading end of the wake word does not count as the command.
     */
    const val TAIL_WARMUP_MILLIS: Int = 300
    const val RELEASE_TIMEOUT_MILLIS: Long = 90_000L

    fun threshold(model: WakeModel, sensitivity: Float, mode: WakePlayingMode, playing: Boolean): Float {
        val base: Float = WakeCalibration.thresholdFor(model, sensitivity)
        return if (mode == WakePlayingMode.STRICTER && playing) base * STRICTER_FACTOR else base
    }

    fun skipScanning(mode: WakePlayingMode, playing: Boolean): Boolean = mode == WakePlayingMode.OFF && playing
}

/** A fixed size ring of the most recent 16 kHz samples. */
internal class WakeRing(private val capacity: Int) {
    private val data = ShortArray(capacity)
    private var head: Int = 0
    private var count: Int = 0

    fun append(pcm: ShortArray) {
        for (s in pcm) {
            data[head] = s
            head = (head + 1) % capacity
            if (count < capacity) count++
        }
    }

    /** Oldest to newest. */
    fun snapshot(): ShortArray {
        val out = ShortArray(count)
        val start: Int = (head - count + capacity) % capacity
        for (i in 0 until count) out[i] = data[(start + i) % capacity]
        return out
    }

    fun clear() {
        data.fill(0)
        head = 0
        count = 0
    }
}

internal class DesktopWakeListener(
    private val config: WakeListenerConfig,
    private val onFire: (WakeFire) -> Unit,
    private val scannerFactory: (WakeModel, () -> Float) -> WakeScanner = { m, t -> WakeDetector(m, t) },
    private val openLine: () -> VoiceCaptureLine = ::openSystemCaptureLine,
    private val retryMillis: Long = WakeListenerMath.RETRY_MILLIS,
    private val releaseTimeoutMillis: Long = WakeListenerMath.RELEASE_TIMEOUT_MILLIS,
) {

    /** Last error code (never text from audio); null when the last attempt was fine. */
    @Volatile
    var lastError: String? = null
        private set

    /** Runs until cancelled, or until there is no model. The microphone line is always closed in finally. */
    suspend fun run() {
        while (currentCoroutineContext().isActive) {
            val model: WakeModel = config.model() ?: return
            scanOnce(model)
            // Mic busy, missing or stopped: back off, then try again. Never a crash.
            delay(retryMillis)
        }
    }

    private suspend fun scanOnce(model: WakeModel) {
        var line: VoiceCaptureLine? = null
        try {
            val active: VoiceCaptureLine = withContext(Dispatchers.IO) { openLine() }
            line = active
            lastError = null
            val rate: Int = active.sampleRate
            if (rate < VoiceAudio.SAMPLE_RATE) {
                lastError = VoiceErrors.RECORD_FAILED
                return
            }
            val chunk = ByteArray(VoiceRecorderMath.chunkBytes(rate))
            val threshold: () -> Float = {
                WakeListenerMath.threshold(model, config.sensitivity(), config.playingMode(), config.isPlaying())
            }
            val scanner: WakeScanner = scannerFactory(model, threshold)
            val ring = WakeRing(VoiceAudio.SAMPLE_RATE * WakeListenerMath.RING_MILLIS / 1000)
            var skipping = false
            while (true) {
                currentCoroutineContext().ensureActive()
                val n: Int = withContext(Dispatchers.IO) { active.read(chunk, chunk.size) }
                if (n <= 0) {
                    lastError = VoiceErrors.RECORD_FAILED
                    return
                }
                if (WakeListenerMath.skipScanning(config.playingMode(), config.isPlaying())) {
                    // Music is playing and the owner chose OFF: keep draining the line, scan nothing.
                    if (!skipping) {
                        scanner.reset()
                        ring.clear()
                        skipping = true
                    }
                    continue
                }
                skipping = false
                val pcm: ShortArray = VoiceAudio.resampleTo16k(VoiceAudio.bytesToShorts(chunk, n), rate)
                ring.append(pcm)
                if (scanner.feed(pcm) == null) continue
                fire(active, rate, ring)
                scanner.reset()
                ring.clear()
                runCatching { active.flushBufferedAudio() }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: VoiceException) {
            lastError = e.code
        } catch (e: Exception) {
            lastError = VoiceErrors.RECORD_FAILED
        } finally {
            runCatching { line?.close() }
        }
    }

    /** Hands out the fire and waits (bounded) until its tail is released. */
    private suspend fun fire(line: VoiceCaptureLine, rate: Int, ring: WakeRing) {
        val released = CompletableDeferred<Unit>()
        val tail = LineTail(line, rate, released)
        val fire = WakeFire(ring.snapshot(), tail)
        try {
            onFire(fire)
        } catch (cancelled: CancellationException) {
            tail.release()
            throw cancelled
        } catch (e: Exception) {
            tail.release()
        }
        withTimeoutOrNull(releaseTimeoutMillis) { released.await() }
        tail.release()
    }

    /** The tail of one fire. It reads the same line as the listener, which waits while this is in use. */
    private class LineTail(
        private val line: VoiceCaptureLine,
        private val rate: Int,
        private val released: CompletableDeferred<Unit>,
    ) : WakeTail {

        @Volatile
        private var closed: Boolean = false
        private var calls: Int = 0

        override suspend fun record(maxMillis: Int, endpointSilenceMillis: Int): Result<ShortArray> =
            withContext(Dispatchers.IO) {
                if (closed) return@withContext Result.failure(VoiceException(VoiceErrors.RECORD_FAILED, "released"))
                // WAKE X2: no speech is taken as heard. The first call waits for the command itself (up to the grace),
                // then ends after the quiet that follows it, so "hey muses" + a pause + the command is ONE listen.
                val warmup: Int = if (calls == 0) WakeListenerMath.TAIL_WARMUP_MILLIS else 0
                val tracker = WakeEndpoint(seedSpeech = false)
                calls++
                try {
                    val parts = ArrayList<ShortArray>()
                    var total = 0
                    var elapsed = 0
                    val chunk = ByteArray(VoiceRecorderMath.chunkBytes(rate))
                    val grace: Int = min(maxMillis, WakeListenerMath.NO_SPEECH_GRACE_MILLIS)
                    while (elapsed < maxMillis && !closed) {
                        ensureActive()
                        val n: Int = line.read(chunk, chunk.size)
                        if (n <= 0) break
                        val native: ShortArray = VoiceAudio.bytesToShorts(chunk, n)
                        val millis: Int = (native.size.toLong() * 1000L / rate.toLong()).toInt()
                        if (elapsed >= warmup) tracker.update(VoiceAudio.rms(native, 0, native.size), millis)
                        val pcm: ShortArray = VoiceAudio.resampleTo16k(native, rate)
                        parts.add(pcm)
                        total += pcm.size
                        elapsed += millis
                        if (tracker.silentAfterSpeech(endpointSilenceMillis)) break
                        if (!tracker.speechSeen && elapsed >= grace) break
                    }
                    if (total == 0) {
                        Result.failure(VoiceException(VoiceErrors.RECORD_FAILED, "no audio"))
                    } else {
                        val out = ShortArray(total)
                        var at = 0
                        for (p in parts) {
                            System.arraycopy(p, 0, out, at, p.size)
                            at += p.size
                        }
                        Result.success(out)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    Result.failure(VoiceException(VoiceErrors.RECORD_FAILED, e.javaClass.simpleName))
                }
            }

        override fun release() {
            closed = true
            released.complete(Unit)
        }
    }
}
