package com.music.muses.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** WAKE W2: the listener with a fake microphone line and a fake scanner. */
class DesktopWakeListenerTest {

    private val model = WakeModel(listOf(WakeTemplate(arrayOf(FloatArray(WakeFeatures.COEFFS)))), 5f)

    /** 100 ms chunks: the first [loudChunks] are loud, the rest quiet, [totalChunks] in all, then end of line. */
    private class ChunkLine(private val loudChunks: Int, private val totalChunks: Int) : VoiceCaptureLine {
        private val chunksRead = AtomicInteger(0)
        @Volatile var closed: Boolean = false
        val reads: Int get() = chunksRead.get()

        override fun read(buffer: ByteArray, length: Int): Int {
            val k: Int = chunksRead.getAndIncrement()
            if (k >= totalChunks) return -1
            val v: Int = if (k < loudChunks) 3000 else 10
            var i = 0
            while (i + 1 < length) {
                buffer[i] = (v and 0xff).toByte()
                buffer[i + 1] = ((v shr 8) and 0xff).toByte()
                i += 2
            }
            return length
        }

        override fun close() {
            closed = true
        }
    }

    /** Fires on its [fireOnFeed]th chunk, once. */
    private class FakeScanner(private val fireOnFeed: Int) : WakeScanner {
        val feeds = AtomicInteger(0)
        val resets = AtomicInteger(0)
        override fun feed(pcm16k: ShortArray): WakeHit? {
            val n: Int = feeds.incrementAndGet()
            return if (n == fireOnFeed) WakeHit(n.toLong() * pcm16k.size, 1f) else null
        }
        override fun reset() {
            resets.incrementAndGet()
        }
    }

    private fun config(
        mode: () -> WakePlayingMode = { WakePlayingMode.STRICTER },
        playing: () -> Boolean = { false },
    ): WakeListenerConfig = WakeListenerConfig(
        model = { model },
        sensitivity = { 0.5f },
        playingMode = mode,
        isPlaying = playing,
    )

    @Test
    fun firesOnceTheTailContinuesOnTheSameLineAndReleaseResumes() = runBlocking {
        val lines = CopyOnWriteArrayList<ChunkLine>()
        val scanner = FakeScanner(fireOnFeed = 3)
        val fired = AtomicReference<WakeFire?>(null)
        val listener = DesktopWakeListener(
            config = config(),
            onFire = { f -> fired.set(f) },
            scannerFactory = { _, _ -> scanner },
            openLine = {
                val l = ChunkLine(loudChunks = 10, totalChunks = 400)
                lines.add(l)
                l
            },
            retryMillis = 20L,
        )
        val job = CoroutineScope(Dispatchers.Default).launch { listener.run() }
        withTimeout(5_000) { while (fired.get() == null) delay(5) }
        val fire: WakeFire = fired.get()!!
        assertEquals(1, lines.size)
        assertEquals(3 * 1600, fire.preRoll.size)
        // While the tail is out the listener does not read, so the feeds stay at 3.
        val tail: Result<ShortArray> = fire.tail.record(12_000, 900)
        assertTrue(tail.isSuccess)
        // WAKE X2: chunks 4 to 10 are loud (the first three are the warm-up and are not judged), then nine quiet
        // chunks reach 900 ms of silence
        assertEquals(16 * 1600, tail.getOrNull()!!.size)
        assertEquals(3, scanner.feeds.get())
        assertEquals(1, lines.size)
        fire.tail.release()
        withTimeout(5_000) { while (scanner.feeds.get() < 10) delay(5) }
        assertTrue(scanner.resets.get() >= 1)
        assertEquals(1, lines.size)
        job.cancelAndJoin()
        assertTrue(lines.all { l -> l.closed })
    }

    @Test
    fun aWakeWordWithNothingAfterItWaitsTheGraceOnceAndEnds() = runBlocking {
        val fired = AtomicReference<WakeFire?>(null)
        val listener = DesktopWakeListener(
            config = config(),
            onFire = { f -> fired.set(f) },
            scannerFactory = { _, _ -> FakeScanner(fireOnFeed = 3) },
            openLine = { ChunkLine(loudChunks = 3, totalChunks = 400) },
            retryMillis = 20L,
        )
        val job = CoroutineScope(Dispatchers.Default).launch { listener.run() }
        withTimeout(5_000) { while (fired.get() == null) delay(5) }
        val fire: WakeFire = fired.get()!!
        val tail: Result<ShortArray> = fire.tail.record(12_000, 900)
        assertTrue(tail.isSuccess)
        // No speech after the wake word: it ends at the 4 s grace (40 chunks), not after 900 ms of quiet.
        assertEquals(40 * 1600, tail.getOrNull()!!.size)
        fire.tail.release()
        job.cancelAndJoin()
    }

    @Test
    fun theFadingEndOfTheWakeWordIsNotTakenAsTheCommand() = runBlocking {
        val fired = AtomicReference<WakeFire?>(null)
        val listener = DesktopWakeListener(
            config = config(),
            onFire = { f -> fired.set(f) },
            scannerFactory = { _, _ -> FakeScanner(fireOnFeed = 3) },
            // loud through chunk 5: the first two tail chunks are still the wake word fading out
            openLine = { ChunkLine(loudChunks = 5, totalChunks = 400) },
            retryMillis = 20L,
        )
        val job = CoroutineScope(Dispatchers.Default).launch { listener.run() }
        withTimeout(5_000) { while (fired.get() == null) delay(5) }
        val fire: WakeFire = fired.get()!!
        val tail: Result<ShortArray> = fire.tail.record(12_000, 900)
        assertTrue(tail.isSuccess)
        assertEquals(40 * 1600, tail.getOrNull()!!.size)
        fire.tail.release()
        job.cancelAndJoin()
    }

    @Test
    fun releasedTailRefusesFurtherRecording() = runBlocking {
        val fired = AtomicReference<WakeFire?>(null)
        val listener = DesktopWakeListener(
            config = config(),
            onFire = { f -> fired.set(f) },
            scannerFactory = { _, _ -> FakeScanner(fireOnFeed = 1) },
            openLine = { ChunkLine(loudChunks = 3, totalChunks = 400) },
            retryMillis = 20L,
        )
        val job = CoroutineScope(Dispatchers.Default).launch { listener.run() }
        withTimeout(5_000) { while (fired.get() == null) delay(5) }
        val fire: WakeFire = fired.get()!!
        fire.tail.release()
        assertTrue(fire.tail.record(1000, 300).isFailure)
        job.cancelAndJoin()
    }

    @Test
    fun aHandlerThatThrowsStillReleasesSoScanningResumes() = runBlocking {
        val scanner = FakeScanner(fireOnFeed = 2)
        val listener = DesktopWakeListener(
            config = config(),
            onFire = { _ -> throw IllegalStateException("handler failed") },
            scannerFactory = { _, _ -> scanner },
            openLine = { ChunkLine(loudChunks = 3, totalChunks = 400) },
            retryMillis = 20L,
        )
        val job = CoroutineScope(Dispatchers.Default).launch { listener.run() }
        withTimeout(5_000) { while (scanner.feeds.get() < 8) delay(5) }
        job.cancelAndJoin()
    }

    @Test
    fun stricterWhilePlayingLowersTheThreshold() = runBlocking {
        val playing = java.util.concurrent.atomic.AtomicBoolean(false)
        val captured = AtomicReference<(() -> Float)?>(null)
        val scanner = FakeScanner(fireOnFeed = Int.MAX_VALUE)
        val listener = DesktopWakeListener(
            config = config(playing = { playing.get() }),
            onFire = { f -> f.tail.release() },
            scannerFactory = { _, t ->
                captured.set(t)
                scanner
            },
            openLine = { ChunkLine(loudChunks = 3, totalChunks = 100_000) },
            retryMillis = 20L,
        )
        val job = CoroutineScope(Dispatchers.Default).launch { listener.run() }
        withTimeout(5_000) { while (captured.get() == null) delay(5) }
        val threshold: () -> Float = captured.get()!!
        assertEquals(5f, threshold(), 0.001f)
        playing.set(true)
        assertEquals(5f * 0.85f, threshold(), 0.001f)
        job.cancelAndJoin()
    }

    @Test
    fun thresholdMathPerMode() {
        assertEquals(5f, WakeListenerMath.threshold(model, 0.5f, WakePlayingMode.SAME, true), 0.001f)
        assertEquals(5f, WakeListenerMath.threshold(model, 0.5f, WakePlayingMode.STRICTER, false), 0.001f)
        assertEquals(4.25f, WakeListenerMath.threshold(model, 0.5f, WakePlayingMode.STRICTER, true), 0.001f)
        assertTrue(WakeListenerMath.skipScanning(WakePlayingMode.OFF, true))
        assertFalse(WakeListenerMath.skipScanning(WakePlayingMode.OFF, false))
        assertFalse(WakeListenerMath.skipScanning(WakePlayingMode.STRICTER, true))
    }

    @Test
    fun offWhilePlayingScansNothing() = runBlocking {
        val scanner = FakeScanner(fireOnFeed = 1)
        val listener = DesktopWakeListener(
            config = config(mode = { WakePlayingMode.OFF }, playing = { true }),
            onFire = { f -> f.tail.release() },
            scannerFactory = { _, _ -> scanner },
            openLine = { ChunkLine(loudChunks = 3, totalChunks = 50) },
            retryMillis = 20L,
        )
        val job = CoroutineScope(Dispatchers.Default).launch { listener.run() }
        delay(300)
        job.cancelAndJoin()
        assertEquals(0, scanner.feeds.get())
    }

    @Test
    fun microphoneFailureBacksOffAndRetriesWithoutCrashing() = runBlocking {
        val opens = AtomicInteger(0)
        val listener = DesktopWakeListener(
            config = config(),
            onFire = { f -> f.tail.release() },
            scannerFactory = { _, _ -> FakeScanner(fireOnFeed = 1) },
            openLine = {
                opens.incrementAndGet()
                throw VoiceException(VoiceErrors.NO_MICROPHONE)
            },
            retryMillis = 20L,
        )
        val job = CoroutineScope(Dispatchers.Default).launch { listener.run() }
        withTimeout(5_000) { while (opens.get() < 3) delay(5) }
        assertEquals(VoiceErrors.NO_MICROPHONE, listener.lastError)
        job.cancelAndJoin()
    }

    @Test
    fun noModelMeansTheListenerReturnsAtOnce() = runBlocking {
        val opens = AtomicInteger(0)
        val listener = DesktopWakeListener(
            config = WakeListenerConfig({ null }, { 0.5f }, { WakePlayingMode.STRICTER }, { false }),
            onFire = { f -> f.tail.release() },
            openLine = {
                opens.incrementAndGet()
                ChunkLine(1, 10)
            },
        )
        listener.run()
        assertEquals(0, opens.get())
        assertNull(listener.lastError)
    }

    @Test
    fun ringKeepsTheNewestSamplesInOrder() {
        val ring = WakeRing(5)
        ring.append(shortArrayOf(1, 2, 3))
        assertEquals(listOf<Short>(1, 2, 3), ring.snapshot().toList())
        ring.append(shortArrayOf(4, 5, 6, 7))
        assertEquals(listOf<Short>(3, 4, 5, 6, 7), ring.snapshot().toList())
        ring.clear()
        assertEquals(0, ring.snapshot().size)
    }
}
