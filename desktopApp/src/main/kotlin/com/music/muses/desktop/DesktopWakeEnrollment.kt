package com.music.muses.desktop

import kotlin.math.max

/*
 * WAKE W2: enrollment. The owner says the wake word several times; each take is recorded with the existing
 * DesktopVoiceRecorder, judged, and kept IN MEMORY ONLY (PCM and features). Nothing is written to disk and
 * nothing is logged. clear() zero-fills every kept array.
 */

internal sealed interface WakeTakeResult {
    object Accepted : WakeTakeResult
    /** [reason] is one of "too short", "too long", "too quiet", "too different" (or "microphone problem"). */
    data class Rejected(val reason: String) : WakeTakeResult
}

/**
 * Decides when a recording is over: speech was heard and then [update] saw enough quiet. The noise floor is the
 * quietest chunk seen so far, so a noisy room needs a louder voice, never a longer silence.
 */
internal class WakeEndpoint(seedSpeech: Boolean = false) {

    var speechSeen: Boolean = seedSpeech
        private set
    var quietMillis: Int = 0
        private set
    // Starts at a typical quiet room level and follows the quietest chunk; it rises slowly, so loud speech
    // at the start can never hide later speech.
    private var floor: Double = INITIAL_FLOOR

    fun update(rms: Double, chunkMillis: Int) {
        val r: Double = if (rms.isNaN() || rms < 0.0) 0.0 else rms
        floor = if (r < floor) r else minOf(r, floor * 1.05 + 1.0)
        val speechLevel: Double = max(MIN_SPEECH_RMS, max(floor, 1.0) * 3.0)
        if (r >= speechLevel) {
            speechSeen = true
            quietMillis = 0
        } else {
            quietMillis += chunkMillis
        }
    }

    fun silentAfterSpeech(endpointMillis: Int): Boolean = speechSeen && quietMillis >= endpointMillis

    companion object {
        const val MIN_SPEECH_RMS: Double = 150.0
        const val INITIAL_FLOOR: Double = 50.0
    }
}

/** Wraps a capture line and reports the RMS of every chunk that was read, so a stop rule can see the audio. */
internal class WakeMonitoredLine(
    private val inner: VoiceCaptureLine,
    private val onChunk: (rms: Double, chunkMillis: Int) -> Unit,
) : VoiceCaptureLine {

    override val sampleRate: Int get() = inner.sampleRate

    override fun flushBufferedAudio() {
        inner.flushBufferedAudio()
    }

    override fun read(buffer: ByteArray, length: Int): Int {
        val n: Int = inner.read(buffer, length)
        if (n > 1) {
            val samples: ShortArray = VoiceAudio.bytesToShorts(buffer, n)
            val millis: Int = (samples.size.toLong() * 1000L / sampleRate.toLong()).toInt()
            onChunk(VoiceAudio.rms(samples, 0, samples.size), millis)
        }
        return n
    }

    override fun close() {
        inner.close()
    }
}

internal class WakeEnrollment(
    private val openLine: () -> VoiceCaptureLine = ::openSystemCaptureLine,
) {

    val targetTakes: Int = TARGET_TAKES

    private val keptPcm = ArrayList<ShortArray>()
    private val keptFeatures = ArrayList<Array<FloatArray>>()

    /** Records one take, judges it, and keeps it when accepted. */
    suspend fun recordTake(): WakeTakeResult {
        val tracker = WakeEndpoint()
        val monitored: () -> VoiceCaptureLine = {
            WakeMonitoredLine(openLine()) { rms, millis -> tracker.update(rms, millis) }
        }
        val recorder = DesktopVoiceRecorder(monitored)
        val result: Result<ShortArray> = recorder.record(
            maxMillis = MAX_RECORD_MILLIS,
            shouldStop = { tracker.silentAfterSpeech(END_SILENCE_MILLIS) },
        )
        val pcm: ShortArray? = result.getOrNull()
        if (pcm == null) {
            val code: String? = (result.exceptionOrNull() as? VoiceException)?.code
            return when (code) {
                VoiceErrors.TOO_SHORT -> WakeTakeResult.Rejected("too short")
                VoiceErrors.MIC_SILENT -> WakeTakeResult.Rejected("too quiet")
                else -> WakeTakeResult.Rejected("microphone problem")
            }
        }
        return judge(pcm)
    }

    /** Judges one recorded clip and keeps it when it is good. Public inside the module so tests can feed audio directly. */
    @Synchronized
    fun judge(recorded: ShortArray): WakeTakeResult {
        // The recorder pads the clip with a quarter second each side; the template should be the word itself.
        val word: ShortArray = VoiceAudio.trimSilence(recorded, padMillis = TIGHT_PAD_MILLIS)
        val millis: Long = VoiceAudio.millis(word.size)
        if (word.isEmpty() || millis < MIN_WORD_MILLIS) return WakeTakeResult.Rejected("too short")
        if (millis > MAX_WORD_MILLIS) return WakeTakeResult.Rejected("too long")
        if (VoiceAudio.peak(word) < MIN_PEAK) return WakeTakeResult.Rejected("too quiet")
        val features: Array<FloatArray> = WakeFeatures.mfcc(word)
        if (features.size < WakeCalibration.MIN_TAKE_FRAMES) return WakeTakeResult.Rejected("too short")
        if (keptFeatures.size >= 2 && isTooDifferent(features)) return WakeTakeResult.Rejected("too different")
        keptPcm.add(word)
        keptFeatures.add(features)
        return WakeTakeResult.Accepted
    }

    /** Mean distance to the accepted takes against twice their typical spread (mean distance between them). */
    private fun isTooDifferent(features: Array<FloatArray>): Boolean {
        var spreadSum = 0f
        var spreadCount = 0
        for (i in 0 until keptFeatures.size) {
            for (j in i + 1 until keptFeatures.size) {
                spreadSum += WakeDtw.distance(keptFeatures[i], keptFeatures[j])
                spreadCount++
            }
        }
        val spread: Float = max(spreadSum / spreadCount.toFloat(), MIN_SPREAD)
        var distSum = 0f
        for (k in keptFeatures) distSum += WakeDtw.distance(features, k)
        val mean: Float = distSum / keptFeatures.size.toFloat()
        return mean > 2f * spread
    }

    @Synchronized
    fun acceptedCount(): Int = keptPcm.size

    /** For the alias step. In memory only; the arrays are the kept ones, so do not modify them. */
    @Synchronized
    fun takePcm(): List<ShortArray> = ArrayList(keptPcm)

    /** Null while fewer than four usable takes are kept. */
    @Synchronized
    fun build(): WakeModel? = WakeCalibration.buildModel(ArrayList(keptFeatures))

    /** Zero-fills every kept array, then forgets them. */
    @Synchronized
    fun clear() {
        for (p in keptPcm) p.fill(0)
        for (f in keptFeatures) for (frame in f) frame.fill(0f)
        keptPcm.clear()
        keptFeatures.clear()
    }

    companion object {
        const val TARGET_TAKES: Int = 6
        const val MAX_RECORD_MILLIS: Int = 3_000
        const val END_SILENCE_MILLIS: Int = 1_200
        const val MIN_WORD_MILLIS: Long = 350L
        const val MAX_WORD_MILLIS: Long = 2_500L
        /** Peak after the recorder's gentle gain (at most 4x): a word that is still this low was far too soft. */
        const val MIN_PEAK: Int = 4_000
        const val TIGHT_PAD_MILLIS: Int = 60
        const val MIN_SPREAD: Float = 0.5f
    }
}
