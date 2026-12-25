/*
 * Mix rendering from AutoMix (https://github.com/heydavidf/automix), Copyright (C) 2026 David Finnegan,
 * AGPL-3.0-only (eq.ts, deck.ts), via BitChord PC 1.12 (GPL-3.0). Kotlin port for Muses.
 */
package com.music.muses.desktop

import com.music.muses.playback.TransitionFilter
import com.music.muses.playback.automix.Lane
import com.music.muses.playback.automix.MixPlan
import com.music.muses.playback.automix.Style
import com.music.muses.playback.automix.laneValue
import com.music.muses.playback.automix.styleOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Plays one [MixPlan] over two decks' interleaved samples. Owned by the audio thread.
 * Positions are counted in interleaved output samples from the start of the blend.
 */
internal class DesktopAutoMixRenderer(val plan: MixPlan, private val sampleRate: Int, channels: Int) {
    private val channelCount: Int = channels.coerceAtLeast(1)
    private val style: Style = styleOf(plan.style)

    val totalSamples: Int = (plan.durationSec * sampleRate).toInt().coerceAtLeast(1) * channelCount
    private val delaySamples: Int = (plan.inStartDelaySec * sampleRate).toInt().coerceAtLeast(0) * channelCount
    private var elapsed: Int = 0

    val remaining: Int get() = (totalSamples - elapsed).coerceAtLeast(0)
    val progress: Float get() = (elapsed.toFloat() / totalSamples).coerceAtMost(1f)

    private val outgoing = Deck(sampleRate, channelCount)
    private val incoming = Deck(sampleRate, channelCount)

    private val echoFrames: Int =
        ((plan.beatSec ?: DEFAULT_ECHO_SECONDS).coerceIn(0.05, 1.0) * sampleRate).roundToInt()
    private val echo: DesktopTransitionEcho? = if (style.out.echo.isEmpty()) {
        null
    } else {
        DesktopTransitionEcho(sampleRate, channelCount).also {
            // Half a sample over, so truncation inside lands on a whole number of frames.
            it.configure((echoFrames + 0.5 / channelCount) / sampleRate)
        }
    }

    /** Keeps the bass out of the repeats. */
    private val echoTone = Biquad(channelCount).apply { highPass(ECHO_HIGH_PASS_HZ, sampleRate) }

    /** How loud the echo's tail still is, for the headroom trim. */
    private var echoLevel: Double = 0.0

    /** Where in a block of [count] samples, mixed from [from], the incoming deck starts to sound. */
    fun incomingBegin(from: Int, count: Int): Int =
        min(count, from + (delaySamples - elapsed).coerceIn(0, count))

    /**
     * Mixes one block into [mixed]. Samples before [from] are the outgoing deck untouched.
     * [other] holds [otherCount] samples of the incoming deck, the first of which lands on [otherBegin].
     */
    fun render(
        block: FloatArray,
        from: Int,
        count: Int,
        other: FloatArray?,
        otherBegin: Int,
        otherCount: Int,
        mixed: FloatArray,
    ) {
        System.arraycopy(block, 0, mixed, 0, from)
        val subBlock: Int = TransitionFilter.GLIDE_FRAMES * channelCount
        var index: Int = from
        while (index < count) {
            val first: Boolean = elapsed == 0
            val at: Double = progress.toDouble()
            val outGain: Float = outgoing.aim(style, true, at, first)
            val inGain: Float = incoming.aim(style, false, at, first)
            val send: Float = if (echo == null) 0f else laneValue(Lane.ECHO, style.out.echo, at).toFloat()
            val stop: Int = min(count, index + subBlock)
            val span: Int = stop - index
            if (echo != null) {
                val decay: Double = ECHO_DECAY.pow(span.toDouble() / channelCount / echoFrames)
                echoLevel = max(send.toDouble(), echoLevel * decay)
            }
            val outLevel: Float = max(outGain, (ECHO_WET * echoLevel).toFloat())
            // The engine's usual trim: two loud masters at full gain would otherwise clip.
            val trim: Float = 1f / sqrt((outLevel + inGain).coerceAtLeast(1f))
            while (index < stop) {
                val channel: Int = index % channelCount
                val dry: Float = outgoing.process(channel, block[index])
                var leaving: Float = dry * outGain
                if (echo != null) {
                    // The return joins after the fader, so the tail rings on once the deck is gone.
                    leaving += echo.process(echoTone.process(channel, dry) * send, 1f, 0f)
                }
                var arriving = 0f
                if (other != null && index >= otherBegin && index - otherBegin < otherCount) {
                    arriving = incoming.process(channel, other[index - otherBegin]) * inGain
                }
                mixed[index] = (leaving + arriving) * trim
                index++
            }
            elapsed += span
        }
    }

    /** One deck's three-band EQ and sweep filters. */
    private class Deck(private val sampleRate: Int, channels: Int) {
        private val low = Biquad(channels)
        private val mid = Biquad(channels)
        private val high = Biquad(channels)
        private val sweep = TransitionFilter().apply { configure(channels, sampleRate) }

        /** Sets the lanes for [progress] and returns the deck's gain. */
        fun aim(style: Style, leaving: Boolean, progress: Double, first: Boolean): Float {
            val lanes = if (leaving) style.out else style.into
            low.lowShelf(LOW_HZ, laneValue(Lane.LOW, lanes.low, progress), sampleRate)
            mid.peaking(MID_HZ, MID_Q, laneValue(Lane.MID, lanes.mid, progress), sampleRate)
            high.highShelf(HIGH_HZ, laneValue(Lane.HIGH, lanes.high, progress), sampleRate)
            sweep.setCutoffs(
                laneValue(Lane.LP, lanes.lp, progress).toFloat(),
                laneValue(Lane.HP, lanes.hp, progress).toFloat(),
            )
            // The first sub-block starts where the style says, not gliding there from open.
            if (first) sweep.flush()
            sweep.advance()
            return laneValue(Lane.GAIN, lanes.gain, progress).toFloat()
        }

        fun process(channel: Int, input: Float): Float =
            sweep.filter(channel, high.process(channel, mid.process(channel, low.process(channel, input))))
    }

    /** RBJ biquads with the Web Audio parameters eq.ts uses; 0 dB is an exact pass-through. */
    private class Biquad(channels: Int) {
        private val z1 = DoubleArray(channels)
        private val z2 = DoubleArray(channels)
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var gainDb = 0.0

        fun process(channel: Int, input: Float): Float {
            val x: Double = input.toDouble()
            val y: Double = b0 * x + z1[channel]
            z1[channel] = b1 * x - a1 * y + z2[channel]
            z2[channel] = b2 * x - a2 * y
            return y.toFloat()
        }

        fun lowShelf(hz: Double, db: Double, sampleRate: Int) = shelf(hz, db, sampleRate, 1.0)

        fun highShelf(hz: Double, db: Double, sampleRate: Int) = shelf(hz, db, sampleRate, -1.0)

        /** Shelf slope 1. [side] is 1 for a low shelf and -1 for a high shelf. */
        private fun shelf(hz: Double, db: Double, sampleRate: Int, side: Double) {
            if (abs(db - gainDb) < STEP_DB) return
            gainDb = db
            val a: Double = 10.0.pow(db / 40)
            val w: Double = 2 * PI * hz / sampleRate
            val c: Double = cos(w) * side
            val k: Double = 2 * sqrt(a) * sin(w) / 2 * sqrt(2.0)
            set(
                a * ((a + 1) - (a - 1) * c + k),
                side * 2 * a * ((a - 1) - (a + 1) * c),
                a * ((a + 1) - (a - 1) * c - k),
                (a + 1) + (a - 1) * c + k,
                side * -2 * ((a - 1) + (a + 1) * c),
                (a + 1) + (a - 1) * c - k,
            )
        }

        fun peaking(hz: Double, q: Double, db: Double, sampleRate: Int) {
            if (abs(db - gainDb) < STEP_DB) return
            gainDb = db
            val a: Double = 10.0.pow(db / 40)
            val w: Double = 2 * PI * hz / sampleRate
            val alpha: Double = sin(w) / (2 * q)
            set(1 + alpha * a, -2 * cos(w), 1 - alpha * a, 1 + alpha / a, -2 * cos(w), 1 - alpha / a)
        }

        fun highPass(hz: Double, sampleRate: Int) {
            val w: Double = 2 * PI * hz / sampleRate
            val alpha: Double = sin(w) / (2 * sqrt(0.5))
            val c: Double = cos(w)
            set((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha)
        }

        private fun set(n0: Double, n1: Double, n2: Double, d0: Double, d1: Double, d2: Double) {
            b0 = n0 / d0
            b1 = n1 / d0
            b2 = n2 / d0
            a1 = d1 / d0
            a2 = d2 / d0
        }

        private companion object {
            const val STEP_DB = 0.01
        }
    }

    private companion object {
        const val LOW_HZ = 250.0
        const val MID_HZ = 1_000.0
        const val MID_Q = 0.6
        const val HIGH_HZ = 4_000.0
        const val ECHO_HIGH_PASS_HZ = 300.0
        const val DEFAULT_ECHO_SECONDS = 0.5
        /** [DesktopTransitionEcho]'s own wet level and feedback. */
        const val ECHO_WET = 0.5
        const val ECHO_DECAY = 0.4
    }
}
