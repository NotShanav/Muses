package com.music.muses.desktop

import java.nio.file.Path
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** WAKE W4: the pure session helpers and the wake flow in the controller, with fakes. No mic, no model, no window. */
class DesktopWakeSessionTest {

    private val aliases: List<String> = listOf("hey muses")
    private val loud: ShortArray = ShortArray(8_000) { 2_000 }

    // ---- pure helpers ----

    @Test
    fun joinClipsKeepsTheWakeWordAndTheTail() {
        val quiet = ShortArray(16_000) { 5 }
        val joined: ShortArray? = WakeSession.joinClips(ShortArray(0) + quiet + loud, loud)
        assertNotNull(joined)
        // leading silence is cut, so the clip is far shorter than 1 s of quiet plus 1 s of speech
        assertTrue(joined.size < 16_000 + 16_000)
        assertTrue(joined.size >= 16_000)
    }

    @Test
    fun joinClipsRejectsAShortOrSilentClip() {
        assertNull(WakeSession.joinClips(ShortArray(0), ShortArray(2_000) { 3_000 }))
        assertNull(WakeSession.joinClips(ShortArray(0), ShortArray(16_000)))
        assertNull(WakeSession.joinClips(ShortArray(8_000) { 4 }, ShortArray(0)))
    }

    @Test
    fun padForRecognizerAddsSilenceOnBothSides() {
        val padded: ShortArray = WakeSession.padForRecognizer(ShortArray(100) { 7 })
        assertEquals(100 + 2 * 4_800, padded.size)
        assertEquals(0, padded[0].toInt())
        assertEquals(7, padded[4_800].toInt())
        assertEquals(0, padded[padded.size - 1].toInt())
    }

    @Test
    fun decideCoversTheFourOutcomes() {
        val presets = listOf(WakePreset("a", "daddy's home", "next song"))
        assertEquals(WakeDecision.Rejected, WakeSession.decide("play bad guy", aliases, presets))
        assertEquals(WakeDecision.NeedMore, WakeSession.decide("hey muses", aliases, presets))
        assertEquals(WakeDecision.Preset(presets[0]), WakeSession.decide("hey muses daddys home", aliases, presets))
        assertEquals(WakeDecision.Normal("play bad guy"), WakeSession.decide("hey muses play bad guy", aliases, presets))
        assertEquals(WakeDecision.Normal("play daddy's home"), WakeSession.decide("hey muses play daddy's home", aliases, presets))
        assertEquals(WakeDecision.NeedMore, WakeSession.decideRest("  ", presets))
        assertEquals(WakeDecision.Preset(presets[0]), WakeSession.decideRest("daddy's home", presets))
    }

    // ---- controller with fakes ----

    private class FakeTail(private val audio: ShortArray, private val blockForever: Boolean = false) : WakeTail {
        val records = AtomicInteger(0)
        val released = AtomicBoolean(false)
        override suspend fun record(maxMillis: Int, endpointSilenceMillis: Int): Result<ShortArray> {
            records.incrementAndGet()
            if (blockForever) awaitCancellation()
            return Result.success(audio)
        }
        override fun release() {
            released.set(true)
        }
    }

    private class Calls {
        val list: MutableList<String> = Collections.synchronizedList(mutableListOf<String>())
        val ducks: MutableList<Boolean> = Collections.synchronizedList(mutableListOf<Boolean>())
        val actions = VoiceActions(
            search = { q -> list.add("search:$q"); emptyList() },
            playSong = { list.add("play:" + it.videoId) },
            pause = { list.add("pause") },
            resume = { list.add("resume") },
            next = { list.add("next") },
            previous = { list.add("previous") },
            volumeStep = { list.add("vol:$it") },
            setShuffle = { list.add("shuffle:$it") },
            likeCurrent = { list.add("like"); true },
            addCurrentToPlaylist = { list.add("add:$it"); VoicePlaylistResult.Done("Gym", VoiceListSource.LOCAL, "Yellow") },
            playPlaylist = { list.add("playlist:$it"); VoicePlaylistResult.Done("Gym", VoiceListSource.LOCAL) },
            nowPlayingText = { null },
            playlistNames = { listOf("Gym") },
            duckPlayback = { ducks.add(it) },
        )
    }

    private class Rig(
        heard: List<String>,
        presets: List<WakePreset> = emptyList(),
        enabled: Boolean = true,
        programOk: Boolean = true,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val calls = Calls()
        val ticks = AtomicInteger(0)
        private val transcribed = AtomicInteger(0)
        val states: MutableList<DesktopVoiceState> = Collections.synchronizedList(mutableListOf<DesktopVoiceState>())

        private val files = VoiceModelFiles(
            Path.of("model"), Path.of("model/e"), Path.of("model/d"), Path.of("model/j"), Path.of("model/t"),
        )

        val controller = DesktopVoiceController(
            scope = scope,
            actions = calls.actions,
            config = VoiceControllerConfig(
                enabled = { enabled },
                confirmBeforePlay = { true },
                modelDir = { null },
                sidecarExe = { null },
                hotkey = { VoiceHotkey.DEFAULT },
            ),
            record = { _, _, _ -> Result.success(ShortArray(1_600) { 1_000 }) },
            recognizerFactory = { _, _ ->
                object : VoiceRecognizer {
                    override suspend fun transcribe(pcm16kMono: ShortArray): Result<String> {
                        val i: Int = transcribed.getAndIncrement()
                        return Result.success(heard[minOf(i, heard.size - 1)])
                    }
                }
            },
            findProgram = { if (programOk) Path.of("sherpa-onnx-offline.exe") else null },
            findModel = { files },
            warm = { _, _ -> },
            tick = { ticks.incrementAndGet() },
            escapeDown = { false },
            doneMillis = 80L,
            choiceMillis = 200L,
            errorMillis = 80L,
            watchdogMillis = 30_000L,
            escPollMillis = 5L,
            wakeAliases = { listOf("hey muses") },
            wakePresets = { presets },
            wakeLabel = { "" },
        )

        init {
            scope.launch { controller.state.collect { s -> states.add(s) } }
        }

        fun close() = scope.cancel()
    }

    private fun awaitUntil(what: String, timeoutMillis: Long = 4_000L, condition: () -> Boolean) {
        val end = System.nanoTime() + timeoutMillis * 1_000_000L
        while (!condition()) {
            if (System.nanoTime() > end) fail("timed out waiting for: $what")
            Thread.sleep(5)
        }
    }

    private fun awaitIdle(rig: Rig) = awaitUntil("idle") { rig.controller.state.value === DesktopVoiceState.Idle }

    private fun shown(rig: Rig): Boolean =
        rig.states.toList().any { s -> s is DesktopVoiceState.Done || s is DesktopVoiceState.Failed }

    @Test
    fun rejectedTranscriptEndsIdleSilently() {
        val rig = Rig(listOf("play bad guy"))
        try {
            val before: WakeCounts = DesktopWakeStats.counts.value
            val tail = FakeTail(loud)
            rig.controller.onWake(WakeFire(loud, tail))
            awaitUntil("released") { tail.released.get() }
            awaitUntil("rejected counted") { DesktopWakeStats.counts.value.rejected == before.rejected + 1 }
            awaitIdle(rig)
            assertFalse(shown(rig))
            assertTrue(rig.calls.list.isEmpty())
            assertEquals(listOf(true, false), rig.calls.ducks.toList())
            assertEquals(before.verified, DesktopWakeStats.counts.value.verified)
        } finally {
            rig.close()
        }
    }

    @Test
    fun normalCommandRunsAndShowsTheOverlay() {
        val rig = Rig(listOf("hey muses next song"))
        try {
            val before: WakeCounts = DesktopWakeStats.counts.value
            val tail = FakeTail(loud)
            rig.controller.onWake(WakeFire(loud, tail))
            awaitUntil("done shown") { shown(rig) }
            assertEquals(listOf("next"), rig.calls.list.toList())
            assertEquals(0, rig.ticks.get())
            assertTrue(tail.released.get())
            assertTrue(DesktopWakeStats.counts.value.verified >= before.verified + 1)
            awaitIdle(rig)
        } finally {
            rig.close()
        }
    }

    @Test
    fun silentPresetRunsTheCommandAndShowsNothingButATick() {
        val preset = WakePreset("a", "daddy's home", "next song", silent = true)
        val rig = Rig(listOf("hey muses daddys home"), presets = listOf(preset))
        try {
            rig.controller.onWake(WakeFire(loud, FakeTail(loud)))
            awaitUntil("command ran") { rig.calls.list.contains("next") }
            awaitIdle(rig)
            assertFalse(shown(rig))
            assertEquals(1, rig.ticks.get())
        } finally {
            rig.close()
        }
    }

    @Test
    fun loudPresetShowsTheOverlay() {
        val preset = WakePreset("a", "daddy's home", "next song", silent = false)
        val rig = Rig(listOf("hey muses daddys home"), presets = listOf(preset))
        try {
            rig.controller.onWake(WakeFire(loud, FakeTail(loud)))
            awaitUntil("done shown") { shown(rig) }
            assertEquals(listOf("next"), rig.calls.list.toList())
            assertEquals(0, rig.ticks.get())
        } finally {
            rig.close()
        }
    }

    // WAKE X1: a preset with a picked song plays exactly that song and never asks which one.
    @Test
    fun pinnedSongPresetPlaysThatSongWithoutAsking() {
        val preset = WakePreset(
            "a", "daddy's home", "play Back in Black by AC/DC", silent = true,
            songId = "abcdefghijk", songTitle = "Back in Black", songArtist = "AC/DC",
        )
        val rig = Rig(listOf("hey muses daddys home"), presets = listOf(preset))
        try {
            rig.controller.onWake(WakeFire(loud, FakeTail(loud)))
            awaitUntil("song played") { rig.calls.list.contains("play:abcdefghijk") }
            awaitIdle(rig)
            assertEquals(listOf("play:abcdefghijk"), rig.calls.list.toList())
            assertFalse(shown(rig))
            assertEquals(1, rig.ticks.get())
        } finally {
            rig.close()
        }
    }

    @Test
    fun loudPinnedSongPresetShowsWhatIsPlaying() {
        val preset = WakePreset(
            "a", "daddy's home", "play Back in Black by AC/DC", silent = false,
            songId = "abcdefghijk", songTitle = "Back in Black", songArtist = "AC/DC",
        )
        val rig = Rig(listOf("hey muses daddys home"), presets = listOf(preset))
        try {
            rig.controller.onWake(WakeFire(loud, FakeTail(loud)))
            awaitUntil("done shown") { shown(rig) }
            assertEquals(listOf("play:abcdefghijk"), rig.calls.list.toList())
            assertEquals(0, rig.ticks.get())
        } finally {
            rig.close()
        }
    }

    @Test
    fun wakeWordAloneEndsQuietlyAfterOneListenWithNoSecondListenAndNoTick() {
        val rig = Rig(listOf("hey muses", "next song"))
        try {
            val tail = FakeTail(loud)
            rig.controller.onWake(WakeFire(loud, tail))
            awaitUntil("released") { tail.released.get() }
            awaitIdle(rig)
            assertEquals(1, tail.records.get())
            assertEquals(0, rig.ticks.get())
            assertFalse(shown(rig))
            assertTrue(rig.calls.list.isEmpty())
            assertEquals(listOf(true, false), rig.calls.ducks.toList())
        } finally {
            rig.close()
        }
    }

    @Test
    fun aBusyOrDisabledFireIsReleasedAtOnce() {
        val rig = Rig(listOf("hey muses next song"))
        try {
            val first = FakeTail(loud, blockForever = true)
            rig.controller.onWake(WakeFire(loud, first))
            awaitUntil("first recording") { first.records.get() == 1 }
            val second = FakeTail(loud)
            rig.controller.onWake(WakeFire(loud, second))
            assertTrue(second.released.get())
            assertEquals(0, second.records.get())
            rig.controller.cancel()
            awaitUntil("first released") { first.released.get() }
            awaitIdle(rig)
        } finally {
            rig.close()
        }
        val off = Rig(listOf("x"), enabled = false)
        try {
            val tail = FakeTail(loud)
            off.controller.onWake(WakeFire(loud, tail))
            assertTrue(tail.released.get())
            assertEquals(0, tail.records.get())
            assertTrue(off.controller.state.value === DesktopVoiceState.Idle)
        } finally {
            off.close()
        }
    }

    @Test
    fun learnWakeAliasesTranscribesEveryTake() = runBlocking {
        val rig = Rig(listOf("hey muses", "hey muses", "hey musis"))
        try {
            val learned: List<String> = rig.controller.learnWakeAliases(listOf(loud, loud, loud))
            assertEquals(listOf("hey muses", "hey musis"), learned)
        } finally {
            rig.close()
        }
        val noProgram = Rig(listOf("hey muses"), programOk = false)
        try {
            assertTrue(noProgram.controller.learnWakeAliases(listOf(loud)).isEmpty())
        } finally {
            noProgram.close()
        }
    }
}
