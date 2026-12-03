package com.music.muses.desktop

import java.nio.file.Path
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking

/**
 * P09: tap once, then speak. Uses the real recorder with a fake microphone line whose reads advance a
 * fake clock by 100 ms each, and the real controller with that same clock. No audio device, no real time.
 */
class DesktopVoiceTapTest {

    private class FakeClock {
        val nanos = AtomicLong(1_000_000_000L)
        fun advanceMillis(ms: Long) { nanos.addAndGet(ms * 1_000_000L) }
        fun now(): Long = nanos.get()
    }

    /** Each read is 100 ms of constant audio; [onRead] runs before the chunk is returned (1-based count). */
    private class FakeMic(
        private val clock: FakeClock,
        private val sample: Short = 3000,
        private val onRead: (Int) -> Unit = {},
    ) : VoiceCaptureLine {
        val reads = AtomicInteger(0)
        override fun read(buffer: ByteArray, length: Int): Int {
            val n = reads.incrementAndGet()
            clock.advanceMillis(100)
            onRead(n)
            var i = 0
            while (i + 1 < length) {
                buffer[i] = (sample.toInt() and 0xff).toByte()
                buffer[i + 1] = ((sample.toInt() shr 8) and 0xff).toByte()
                i += 2
            }
            return length
        }
        override fun close() {}
    }

    private class Rig(val clock: FakeClock, mic: (FakeClock, Rig) -> FakeMic) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val line: FakeMic = mic(clock, this)
        lateinit var controller: DesktopVoiceController

        init {
            val files = VoiceModelFiles(
                Path.of("model"), Path.of("model/e"), Path.of("model/d"), Path.of("model/j"), Path.of("model/t"),
            )
            val actions = VoiceActions(
                search = { emptyList() }, playSong = {}, pause = {}, resume = {}, next = {}, previous = {},
                volumeStep = {}, setShuffle = {}, likeCurrent = { true },
                addCurrentToPlaylist = { _ -> VoicePlaylistResult.Done("Gym", VoiceListSource.LOCAL, "Yellow") },
                playPlaylist = { _ -> VoicePlaylistResult.Done("Gym", VoiceListSource.LOCAL) },
                nowPlayingText = { "Yellow - Coldplay" }, playlistNames = { emptyList() },
                duckPlayback = {}, setVolume = {},
            )
            controller = DesktopVoiceController(
                scope = scope,
                actions = actions,
                config = VoiceControllerConfig(
                    enabled = { true }, confirmBeforePlay = { true }, modelDir = { null },
                    sidecarExe = { null }, hotkey = { VoiceHotkey.DEFAULT },
                ),
                record = { ms, ready, stop -> DesktopVoiceRecorder { line }.record(ms, ready, stop) },
                recognizerFactory = { _, _ ->
                    object : VoiceRecognizer {
                        override suspend fun transcribe(pcm16kMono: ShortArray): Result<String> = Result.success("pause")
                    }
                },
                findProgram = { Path.of("sherpa-onnx-offline.exe") },
                findModel = { files },
                warm = { _, _ -> },
                tick = {},
                escapeDown = { false },
                doneMillis = 80L,
                errorMillis = 80L,
                escPollMillis = 5L,
                clockNanos = { clock.now() },
            )
        }

        val state get() = controller.state.value
        fun close() = scope.cancel()
    }

    private fun awaitUntil(what: String, timeoutMillis: Long = 4_000L, condition: () -> Boolean) {
        val end = System.nanoTime() + timeoutMillis * 1_000_000L
        while (!condition()) {
            if (System.nanoTime() > end) fail("timed out waiting for: $what")
            Thread.sleep(5)
        }
    }

    private fun awaitFinished(rig: Rig) = awaitUntil("done or failed") {
        rig.state is DesktopVoiceState.Done || rig.state is DesktopVoiceState.Failed
    }

    @Test
    fun oneTapRecordsTheFullWindow() {
        val rig = Rig(FakeClock()) { c, _ -> FakeMic(c) }
        try {
            rig.controller.onKeyDown(2_000L)
            rig.controller.onReleased() // key-up never ends a tap recording
            awaitFinished(rig)
            assertTrue(rig.state is DesktopVoiceState.Done, "state=${rig.state}")
            assertEquals(20, rig.line.reads.get()) // 2 s window at 100 ms per read
        } finally {
            rig.close()
        }
    }

    @Test
    fun autoRepeatKeyDownsDoNotEndTheRecording() {
        val rig = Rig(FakeClock()) { c, holder ->
            // The key stays held: repeated key-downs arrive while recording, with no key-up.
            FakeMic(c) { n -> if (n == 3 || n == 6 || n == 9 || n == 12) holder.controller.onKeyDown(2_000L) }
        }
        try {
            rig.controller.onKeyDown(2_000L)
            awaitFinished(rig)
            assertTrue(rig.state is DesktopVoiceState.Done, "state=${rig.state}")
            assertEquals(20, rig.line.reads.get())
        } finally {
            rig.close()
        }
    }

    @Test
    fun aSecondRealTapEndsTheRecordingEarly() {
        val rig = Rig(FakeClock()) { c, holder ->
            FakeMic(c) { n ->
                if (n == 8) {
                    holder.controller.onReleased() // first tap went up long ago
                    holder.controller.onKeyDown(2_000L) // second, real tap
                }
            }
        }
        try {
            rig.controller.onKeyDown(2_000L)
            rig.controller.onReleased()
            awaitFinished(rig)
            assertTrue(rig.state is DesktopVoiceState.Done, "state=${rig.state}")
            assertEquals(8, rig.line.reads.get())
        } finally {
            rig.close()
        }
    }

    @Test
    fun aBounceRightAfterTheStartIsIgnored() {
        val rig = Rig(FakeClock()) { c, holder ->
            FakeMic(c) { n ->
                if (n == 1) {
                    holder.controller.onReleased()
                    holder.controller.onKeyDown(2_000L) // 100 ms after listening began
                }
            }
        }
        try {
            rig.controller.onKeyDown(2_000L)
            awaitFinished(rig)
            assertTrue(rig.state is DesktopVoiceState.Done, "state=${rig.state}")
            assertEquals(20, rig.line.reads.get())
        } finally {
            rig.close()
        }
    }

    @Test
    fun aLostKeyUpDoesNotBlockTheSecondTapForever() {
        val rig = Rig(FakeClock()) { c, holder ->
            // No key-up ever arrives (focus moved to the overlay). 3 s later the key-down counts again.
            FakeMic(c) { n -> if (n == 30) holder.controller.onKeyDown(6_000L) }
        }
        try {
            rig.controller.onKeyDown(6_000L)
            awaitFinished(rig)
            assertTrue(rig.state is DesktopVoiceState.Done, "state=${rig.state}")
            assertEquals(30, rig.line.reads.get())
        } finally {
            rig.close()
        }
    }

    @Test
    fun aHundredMillisecondClipReportsTooShort() {
        // Silent or loud, a 100 ms clip is "too short", never "the microphone is silent".
        for (sample in listOf<Short>(0, 3000)) {
            val clock = FakeClock()
            val line = FakeMic(clock, sample = sample) // one read, then stop
            val result = runBlocking { DesktopVoiceRecorder { line }.record(shouldStop = { true }) }
            assertEquals(1, line.reads.get())
            assertEquals(VoiceErrors.TOO_SHORT, (result.exceptionOrNull() as VoiceException).code, "sample=$sample")
        }
    }

    @Test
    fun aLongSilentClipStillReportsNoSound() {
        val line = FakeMic(FakeClock(), sample = 0)
        val result = runBlocking { DesktopVoiceRecorder { line }.record(maxMillis = 1_000, shouldStop = { false }) }
        assertEquals(VoiceErrors.MIC_SILENT, (result.exceptionOrNull() as VoiceException).code)
    }

    @Test
    fun onlyAnUnopenableMicrophoneGetsThePrivacyHint() {
        val hint = "Privacy > Microphone"
        assertTrue(VoiceMessages.forCode(VoiceErrors.NO_MICROPHONE).contains(hint))
        assertFalse(VoiceMessages.forCode(VoiceErrors.MIC_SILENT).contains(hint))
        assertFalse(VoiceMessages.forCode(VoiceErrors.TOO_SHORT).contains(hint))
    }
}
