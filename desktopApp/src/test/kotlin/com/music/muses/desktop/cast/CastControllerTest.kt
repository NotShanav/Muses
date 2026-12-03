package com.music.muses.desktop.cast

import com.music.muses.data.model.Song
import com.music.muses.desktop.DesktopPlaybackState
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class FakeCastLink(
    private val connectFails: Boolean = false,
) : CastLink {
    val calls: CopyOnWriteArrayList<String> = CopyOnWriteArrayList()
    val loadedUrls: CopyOnWriteArrayList<String> = CopyOnWriteArrayList()
    val loadedPositions: CopyOnWriteArrayList<Double> = CopyOnWriteArrayList()
    private val flow: MutableStateFlow<CastState> = MutableStateFlow(CastState())
    override val state: StateFlow<CastState> get() = flow

    override suspend fun connect() {
        calls.add("connect")
        if (connectFails) throw CastException("no answer")
        flow.value = CastState(connected = true, appRunning = true)
    }

    override suspend fun load(url: String, contentType: String, title: String, artist: String, artUrl: String?, positionSec: Double) {
        calls.add("load")
        loadedUrls.add(url)
        loadedPositions.add(positionSec)
        flow.update { it.copy(playerState = CastPlayerState.PLAYING, currentTime = positionSec, duration = 200.0, idleReason = null) }
    }

    // Like a real device, each control changes what the device then reports.
    override suspend fun play() {
        flow.update { it.copy(playerState = CastPlayerState.PLAYING) }
        calls.add("play")
    }
    override suspend fun pause() {
        flow.update { it.copy(playerState = CastPlayerState.PAUSED) }
        calls.add("pause")
    }
    override suspend fun seek(positionSec: Double) {
        flow.update { it.copy(currentTime = positionSec) }
        calls.add("seek:$positionSec")
    }
    override suspend fun setVolume(level: Double) {
        flow.update { it.copy(volume = level) }
        calls.add("volume:$level")
    }
    override suspend fun refresh() { calls.add("refresh") }
    override suspend fun disconnect() {
        calls.add("disconnect")
        flow.value = CastState()
    }

    /** Test control: what the device reports. */
    fun emit(change: (CastState) -> CastState) {
        flow.update(change)
    }
}

internal class FakeAudioHost(private val startFails: Boolean = false) : CastAudioHost {
    var started: Int = 0
    var stopped: Int = 0
    var deviceIp: String? = null
    override fun start(deviceIp: String): Result<Unit> {
        started++
        this.deviceIp = deviceIp
        return if (startFails) Result.failure(java.io.IOException("No network address faces the device")) else Result.success(Unit)
    }
    override fun authorize(videoId: String): String? = "http://192.168.1.5:9999/cast/tok/$videoId"
    override fun stop() { stopped++ }
}

internal class FakePlaybackPort(initial: DesktopPlaybackState) : CastPlaybackPort {
    private val flow: MutableStateFlow<DesktopPlaybackState> = MutableStateFlow(initial)
    override val state: StateFlow<DesktopPlaybackState> get() = flow
    @Volatile var remote: CastRemoteControls? = null
    val events: CopyOnWriteArrayList<String> = CopyOnWriteArrayList()
    /** What the app's "track ended" path does; tests set it to play the next song. */
    @Volatile var onEnded: () -> Unit = {}
    @Volatile var endedCount: Int = 0

    override fun pauseLocal() { events.add("pauseLocal") }
    override fun attach(remote: CastRemoteControls) {
        this.remote = remote
        events.add("attach")
    }
    override fun detach() {
        remote = null
        events.add("detach")
    }
    override fun applyRemote(change: (DesktopPlaybackState) -> DesktopPlaybackState) {
        flow.update(change)
    }
    override fun reopenLocalPaused(song: Song, positionMs: Long) {
        events.add("reopen:${song.videoId}:$positionMs")
        flow.value = DesktopPlaybackState(song = song, positionMs = positionMs, isPlaying = false)
    }
    override fun trackEnded() {
        endedCount++
        onEnded()
    }
}

internal class CastControllerTest {
    private val device = CastDevice(id = "d1", name = "Kitchen", model = "Google Home Mini", host = "192.168.1.20", port = 8009)
    private val songA = Song(videoId = "aaaaaaaaaaa", title = "A", artist = "Artist", thumbnailUrl = "https://art/a.jpg")
    private val songB = Song(videoId = "bbbbbbbbbbb", title = "B", artist = "Artist", thumbnailUrl = null)

    private fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun playingA(positionMs: Long = 42_000L, playing: Boolean = true): FakePlaybackPort =
        FakePlaybackPort(DesktopPlaybackState(song = songA, isPlaying = playing, positionMs = positionMs))

    private fun waitUntil(what: String, check: () -> Boolean) {
        val deadline: Long = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            if (check()) return
            Thread.sleep(5)
        }
        throw AssertionError("Timed out waiting for: $what")
    }

    private class Rig(
        val controller: CastController,
        val playback: FakePlaybackPort,
        val audio: FakeAudioHost,
        val links: CopyOnWriteArrayList<FakeCastLink>,
        val scope: CoroutineScope,
    )

    private fun rig(
        playback: FakePlaybackPort,
        audio: FakeAudioHost = FakeAudioHost(),
        linkBuilder: (Int) -> FakeCastLink = { FakeCastLink() },
    ): Rig {
        val scope: CoroutineScope = scope()
        val links: CopyOnWriteArrayList<FakeCastLink> = CopyOnWriteArrayList()
        val controller = CastController(
            playback = playback,
            audio = audio,
            linkFactory = { _: CastDevice ->
                val link: FakeCastLink = linkBuilder(links.size)
                links.add(link)
                link
            },
            scope = scope,
            reconnectDelayMs = 10L,
            pollMs = 20L,
        )
        return Rig(controller, playback, audio, links, scope)
    }

    private fun startAndWait(r: Rig) {
        r.controller.startCasting(device)
        waitUntil("first load") { r.links.firstOrNull()?.loadedUrls?.isNotEmpty() == true }
        waitUntil("casting") { r.controller.status.value.casting }
    }

    @Test
    fun startCastingLoadsTheCurrentTrackWhereItIs() {
        val r: Rig = rig(playingA(positionMs = 42_000L))
        try {
            startAndWait(r)
            assertEquals("192.168.1.20", r.audio.deviceIp)
            assertEquals(listOf("pauseLocal", "attach"), r.playback.events.toList())
            val link: FakeCastLink = r.links[0]
            assertEquals(listOf("http://192.168.1.5:9999/cast/tok/aaaaaaaaaaa"), link.loadedUrls.toList())
            assertEquals(42.0, link.loadedPositions[0], 0.0001)
            assertFalse(link.calls.contains("pause"))
            assertEquals(device, r.controller.status.value.device)
            assertNull(r.controller.status.value.lastError)
        } finally {
            r.scope.cancel()
        }
    }

    @Test
    fun aPausedPlayerStaysPausedOnTheDevice() {
        val r: Rig = rig(playingA(playing = false))
        try {
            startAndWait(r)
            waitUntil("pause sent") { r.links[0].calls.contains("pause") }
            waitUntil("shown paused") { !r.playback.state.value.isPlaying }
        } finally {
            r.scope.cancel()
        }
    }

    @Test
    fun controlsGoToTheDeviceInOrder() {
        val r: Rig = rig(playingA())
        try {
            startAndWait(r)
            val remote: CastRemoteControls = assertNotNull(r.playback.remote)
            remote.pause()
            remote.seekTo(90_000L)
            remote.play()
            remote.setVolume(0.25f)
            waitUntil("volume sent") { r.links[0].calls.contains("volume:0.25") }
            val calls: List<String> = r.links[0].calls.toList().dropWhile { it != "pause" }
            assertEquals(listOf("pause", "seek:90.0", "play", "volume:0.25"), calls.filter { it != "refresh" })
            waitUntil("volume shown") { r.playback.state.value.volume == 0.25f }
        } finally {
            r.scope.cancel()
        }
    }

    @Test
    fun theAppFollowsTheDevice() {
        val r: Rig = rig(playingA())
        try {
            startAndWait(r)
            r.links[0].emit { it.copy(playerState = CastPlayerState.PAUSED, currentTime = 12.5, duration = 200.0, volume = 0.5) }
            waitUntil("mirrored") { r.playback.state.value.positionMs == 12_500L }
            val shown: DesktopPlaybackState = r.playback.state.value
            assertFalse(shown.isPlaying)
            assertEquals(200_000L, shown.durationMs)
            assertEquals(0.5f, shown.volume)
        } finally {
            r.scope.cancel()
        }
    }

    @Test
    fun theQueueAdvancesWhenTheTrackFinishes() {
        val playback: FakePlaybackPort = playingA()
        val r: Rig = rig(playback)
        // The app's end-of-track path: the next song is loaded through the player, which is the device now.
        playback.onEnded = { playback.remote?.load(songB, true, 0L) }
        try {
            startAndWait(r)
            r.links[0].emit { it.copy(playerState = CastPlayerState.IDLE, idleReason = "FINISHED", currentTime = 200.0) }
            waitUntil("second load") { r.links[0].loadedUrls.size == 2 }
            assertEquals("http://192.168.1.5:9999/cast/tok/bbbbbbbbbbb", r.links[0].loadedUrls[1])
            assertEquals(0.0, r.links[0].loadedPositions[1], 0.0001)
            assertEquals(1, playback.endedCount)
            assertEquals("B", playback.state.value.song?.title)
        } finally {
            r.scope.cancel()
        }
    }

    @Test
    fun aFinishedTrackIsReportedOnceEvenWhenTheStateRepeats() {
        val playback: FakePlaybackPort = playingA()
        val r: Rig = rig(playback)
        try {
            startAndWait(r)
            repeat(3) { round: Int ->
                // A different time each round, so the state really changes and is delivered again.
                r.links[0].emit { it.copy(playerState = CastPlayerState.IDLE, idleReason = "FINISHED", currentTime = 200.0 + round) }
                Thread.sleep(40)
            }
            r.links[0].emit { it.copy(volume = 0.4) }
            Thread.sleep(80)
            assertEquals(1, playback.endedCount)
        } finally {
            r.scope.cancel()
        }
    }

    @Test
    fun stopCastingReturnsControlToThePcPausedAtTheLastPosition() {
        val r: Rig = rig(playingA())
        try {
            startAndWait(r)
            r.links[0].emit { it.copy(playerState = CastPlayerState.PLAYING, currentTime = 77.0) }
            waitUntil("mirrored") { r.playback.state.value.positionMs == 77_000L }
            r.controller.stopCasting()
            waitUntil("stopped") { !r.controller.status.value.casting && r.audio.stopped >= 1 }
            assertNull(r.playback.remote)
            assertTrue(r.links[0].calls.contains("disconnect"))
            assertEquals("reopen:aaaaaaaaaaa:77000", r.playback.events.last())
            assertFalse(r.playback.state.value.isPlaying)
            assertNull(r.controller.status.value.lastError)
        } finally {
            r.scope.cancel()
        }
    }

    @Test
    fun aLostConnectionGetsOneAutomaticTry() {
        val r: Rig = rig(playingA())
        try {
            startAndWait(r)
            r.links[0].emit { it.copy(playerState = CastPlayerState.PLAYING, currentTime = 30.0) }
            waitUntil("mirrored") { r.playback.state.value.positionMs == 30_000L }
            r.links[0].emit { CastState() }
            waitUntil("second link loaded") { r.links.size == 2 && r.links[1].loadedUrls.isNotEmpty() }
            assertEquals(30.0, r.links[1].loadedPositions[0], 0.0001)
            assertTrue(r.controller.status.value.casting)
            assertEquals(2, r.links.size)
            assertEquals(0, r.audio.stopped)
        } finally {
            r.scope.cancel()
        }
    }

    @Test
    fun aFailedReconnectStopsCastingAndSaysWhy() {
        val r: Rig = rig(playingA(), linkBuilder = { index -> if (index == 0) FakeCastLink() else FakeCastLink(connectFails = true) })
        try {
            startAndWait(r)
            r.links[0].emit { it.copy(playerState = CastPlayerState.PLAYING, currentTime = 30.0) }
            waitUntil("mirrored") { r.playback.state.value.positionMs == 30_000L }
            r.links[0].emit { CastState() }
            waitUntil("stopped") { !r.controller.status.value.casting && r.audio.stopped >= 1 }
            val text: String? = r.controller.status.value.lastError
            assertTrue(!text.isNullOrBlank())
            assertNull(r.playback.remote)
            assertEquals("reopen:aaaaaaaaaaa:30000", r.playback.events.last())
            assertEquals(2, r.links.size)
        } finally {
            r.scope.cancel()
        }
    }

    @Test
    fun aServerThatCannotStartMeansNothingIsAttached() {
        val r: Rig = rig(playingA(), audio = FakeAudioHost(startFails = true))
        try {
            r.controller.startCasting(device)
            waitUntil("error shown") { r.controller.status.value.lastError != null }
            assertTrue(r.playback.events.isEmpty())
            assertEquals(0, r.links.size)
            assertFalse(r.controller.status.value.casting)
            assertFalse(r.controller.status.value.connecting)
        } finally {
            r.scope.cancel()
        }
    }

    @Test
    fun aDeviceThatWillNotConnectLeavesThePcPlaying() {
        val r: Rig = rig(playingA(), linkBuilder = { FakeCastLink(connectFails = true) })
        try {
            r.controller.startCasting(device)
            waitUntil("error shown") { r.controller.status.value.lastError != null }
            assertTrue(r.playback.events.isEmpty())
            assertEquals("no answer", r.controller.status.value.lastError)
            assertTrue(r.audio.stopped >= 1)
        } finally {
            r.scope.cancel()
        }
    }

    @Test
    fun anotherAppTakingTheDeviceStopsCasting() {
        val r: Rig = rig(playingA())
        try {
            startAndWait(r)
            r.links[0].emit { it.copy(appRunning = false) }
            waitUntil("stopped") { !r.controller.status.value.casting }
            assertEquals("Another app took over the device", r.controller.status.value.lastError)
            assertNull(r.playback.remote)
        } finally {
            r.scope.cancel()
        }
    }

    @Test
    fun nothingPlayingMeansNothingToCast() {
        val r: Rig = rig(FakePlaybackPort(DesktopPlaybackState()))
        try {
            r.controller.startCasting(device)
            waitUntil("error shown") { r.controller.status.value.lastError != null }
            assertEquals(0, r.audio.started)
            assertTrue(r.playback.events.isEmpty())
        } finally {
            r.scope.cancel()
        }
    }
}
