package com.music.muses.desktop

import com.music.muses.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** HANDOFF H6: the sync maths, snapshot parsing and track picking. No socket, window or player. */
class DesktopHandoffLogicTest {

    private fun snapshot(
        playing: Boolean = true,
        positionMs: Long = 82_000,
        positionAtElapsedMs: Long = 1_000_000,
        offsetMs: Long = 5_000_000_000,
        speed: Float = 1f,
        durationMs: Long = 215_000,
        title: String = "Baby I'm Yours",
        artist: String = "Breakbot",
    ) = HandoffSnapshot(
        deviceId = "p", deviceName = "Phone", title = title, artist = artist, album = "",
        durationMs = durationMs, playing = playing, positionMs = positionMs,
        positionAtElapsedMs = positionAtElapsedMs, speed = speed, sourceApp = "x",
        sentAtElapsedMs = positionAtElapsedMs, offsetMs = offsetMs, receivedAtWallMs = 0, seq = 1,
    )

    @Test
    fun playingPositionAdvancesWithTheClockOffset() {
        val s = snapshot()
        // 3 s after the position was true, on the computer's clock.
        val now = 1_000_000 + 5_000_000_000 + 3_000
        assertEquals(85_000, s.livePositionMs(now))
    }

    @Test
    fun speedScalesTheAdvance() {
        val s = snapshot(speed = 2f)
        assertEquals(88_000, s.livePositionMs(1_000_000 + 5_000_000_000 + 3_000))
    }

    @Test
    fun pausedPositionDoesNotMove() {
        val s = snapshot(playing = false)
        assertEquals(82_000, s.livePositionMs(9_999_999_999_999))
    }

    @Test
    fun positionIsClampedToTheRuntime() {
        val s = snapshot(positionMs = 214_000)
        assertEquals(215_000, s.livePositionMs(1_000_000 + 5_000_000_000 + 60_000))
    }

    @Test
    fun startPositionAimsAheadByTheLoadTime() {
        val s = snapshot()
        val now = 1_000_000 + 5_000_000_000
        assertEquals(82_000 + 1_500, HandoffLogic.startPositionMs(s, now, 1_500))
        assertEquals(82_000, HandoffLogic.startPositionMs(snapshot(playing = false), now, 1_500))
    }

    @Test
    fun correctionOnlyWhenDriftIsAboveTolerance() {
        val s = snapshot()
        val now = 1_000_000 + 5_000_000_000 // phone is at 82_000
        assertNull(HandoffLogic.correctionMs(s, 82_200, now))
        assertEquals(82_000 + HandoffLogic.SEEK_LEAD_MS, HandoffLogic.correctionMs(s, 80_000, now))
        assertNull(HandoffLogic.correctionMs(snapshot(playing = false), 1_000, now))
    }

    @Test
    fun loadEstimateMovesTowardsMeasurementAndStaysInRange() {
        assertEquals(2_000, HandoffLogic.nextLoadEstimateMs(1_500, 3_000))
        val next = HandoffLogic.nextLoadEstimateMs(1_500, 3_000)
        assertTrue(next in 1_500..3_000)
        assertEquals(HandoffLogic.MAX_LOAD_MS, HandoffLogic.nextLoadEstimateMs(HandoffLogic.MAX_LOAD_MS, 999_999))
    }

    @Test
    fun parsesASnapshotAndFallsBackToArrivalTimeForTheOffset() {
        val body = """{"v":2,"deviceId":"d","title":"Song","artist":"A","durationMs":200000,"playing":true,
            "positionMs":5000,"positionAtElapsedMs":900,"speed":1.0,"sentAtElapsedMs":1000,"seq":7}"""
        val s = assertNotNull(HandoffLogic.parseSnapshot(body, receivedAtWallMs = 51_000, deviceName = "Phone"))
        assertEquals(50_000, s.offsetMs)
        assertEquals("Song", s.title)
        assertTrue(s.playing)
    }

    @Test
    fun phoneMeasuredOffsetWins() {
        val body = """{"v":2,"title":"S","sentAtElapsedMs":1000,"offsetMs":123}"""
        assertEquals(123, HandoffLogic.parseSnapshot(body, 51_000, "P")!!.offsetMs)
    }

    @Test
    fun rejectsBadOrForeignSnapshots() {
        assertNull(HandoffLogic.parseSnapshot("not json", 0, "P"))
        assertNull(HandoffLogic.parseSnapshot("""{"v":1,"sentAtElapsedMs":1}""", 0, "P"))
        assertNull(HandoffLogic.parseSnapshot("""{"v":3,"sentAtElapsedMs":1}""", 0, "P"))
        assertNull(HandoffLogic.parseSnapshot("""{"v":2}""", 0, "P"))
    }

    @Test
    fun problemsAreReportedInPlainWords() {
        val now = 10_000_000_000L
        assertNotNull(HandoffLogic.problemWith(null, now))
        assertNotNull(HandoffLogic.problemWith(snapshot(title = ""), now))
        assertNotNull(HandoffLogic.problemWith(snapshot().copy(receivedAtWallMs = 0), now))
        assertNull(HandoffLogic.problemWith(snapshot().copy(receivedAtWallMs = now - 1_000), now))
    }

    private fun song(id: String, title: String, artist: String, duration: String) =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null, durationText = duration)

    @Test
    fun picksTheSameRecordingAndNotTheLiveOrWrongArtistOne() {
        val s = snapshot()
        val candidates = listOf(
            song("a", "Baby I'm Yours (Live)", "Breakbot", "4:10"),
            song("b", "Baby I'm Yours", "Someone Else", "3:35"),
            song("c", "Baby I'm Yours", "Breakbot", "3:35"),
        )
        assertEquals("c", HandoffLogic.pick(candidates, s)?.videoId)
    }

    @Test
    fun noCandidatesMeansNoPick() {
        assertNull(HandoffLogic.pick(emptyList(), snapshot()))
    }

    @Test
    fun durationTextFormats() {
        assertEquals("3:35", HandoffLogic.durationText(215_000))
        assertEquals("1:02:03", HandoffLogic.durationText(3_723_000))
        assertNull(HandoffLogic.durationText(0))
    }

    @Test
    fun pairingCodeKeepsOnlyDigits() {
        assertEquals("123456", HandoffLogic.normalizeCode(" 123 456 "))
    }

    @Test
    fun failureLimiterBlocksOnlyAfterTooManyFailuresAndForgivesLater() {
        val limiter = DesktopHandoffRuntime.FailureLimiter(maxFailures = 3, windowMs = 1_000)
        repeat(2) { limiter.fail("1.2.3.4", now = 0) }
        assertTrue(!limiter.isBlocked("1.2.3.4", now = 10))
        limiter.fail("1.2.3.4", now = 20)
        assertTrue(limiter.isBlocked("1.2.3.4", now = 30))
        assertTrue(!limiter.isBlocked("5.6.7.8", now = 30))
        assertTrue(!limiter.isBlocked("1.2.3.4", now = 5_000))
    }

    @Test
    fun replayGuardAcceptsAValueOnlyOnce() {
        val guard = DesktopHandoffRuntime.ReplayGuard(retentionMs = 1_000)
        assertTrue(guard.firstSight("a", 0))
        assertTrue(!guard.firstSight("a", 10))
        assertTrue(guard.firstSight("b", 10))
    }

    @Test
    fun onlyPrivateAndLoopbackCallersAreAnswered() {
        fun ok(ip: String) = DesktopHandoffRuntime.callerAllowed(java.net.InetAddress.getByName(ip))
        assertTrue(ok("192.168.1.5"))
        assertTrue(ok("10.0.0.7"))
        assertTrue(ok("172.16.3.3"))
        assertTrue(ok("127.0.0.1"))
        assertTrue(!ok("8.8.8.8"))
        assertTrue(!ok("203.0.113.9"))
    }
}
