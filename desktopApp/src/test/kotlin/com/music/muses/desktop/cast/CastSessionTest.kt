package com.music.muses.desktop.cast

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The message order and fields of a full load and a seek, against an in-memory device. */
class CastSessionTest {

    private val receiverNs = CastSession.NS_RECEIVER
    private val mediaNs = CastSession.NS_MEDIA

    /** A device that answers the way a Chromecast does. */
    private fun device(loadStatus: String = "BUFFERING"): (CastMessage) -> List<CastMessage> = { message ->
        val body = FakeCastChannel.body(message)
        val type = body["type"]?.jsonPrimitive?.content
        when {
            message.namespace == receiverNs && type == "GET_STATUS" -> listOf(
                FakeCastChannel.fromDevice(
                    receiverNs,
                    "{\"type\":\"RECEIVER_STATUS\",\"requestId\":${body["requestId"]},\"status\":{\"volume\":{\"level\":0.4,\"muted\":false}}}",
                ),
            )
            message.namespace == receiverNs && type == "LAUNCH" -> listOf(
                FakeCastChannel.fromDevice(
                    receiverNs,
                    "{\"type\":\"RECEIVER_STATUS\",\"requestId\":${body["requestId"]},\"status\":{\"applications\":[" +
                        "{\"appId\":\"CC1AD845\",\"transportId\":\"tp-1\",\"sessionId\":\"sess-1\"}]," +
                        "\"volume\":{\"level\":0.4,\"muted\":false}}}",
                ),
            )
            message.namespace == mediaNs && type == "LOAD" -> listOf(
                FakeCastChannel.fromDevice(
                    mediaNs,
                    "{\"type\":\"MEDIA_STATUS\",\"requestId\":0,\"status\":[{\"mediaSessionId\":7,\"playerState\":\"$loadStatus\"," +
                        "\"currentTime\":0,\"media\":{\"duration\":200.5}}]}",
                    source = "tp-1",
                ),
            )
            else -> emptyList()
        }
    }

    private fun <T> withSession(channel: FakeCastChannel, block: suspend (CastSession) -> T): T {
        val scope = CoroutineScope(Job() + Dispatchers.Default)
        try {
            return runBlocking { block(CastSession(channel, scope, timeoutMs = 2_000L)) }
        } finally {
            scope.cancel()
        }
    }

    private fun CastMessage.summary(): String {
        val b: JsonObject = FakeCastChannel.body(this)
        return "$sourceId>$destinationId ${namespace.substringAfterLast('.')} ${b["type"]?.jsonPrimitive?.content}"
    }

    @Test
    fun connectSendsTheHandshakeInOrder() {
        val channel = FakeCastChannel(device())
        withSession(channel) { it.connect() }
        assertEquals(
            listOf(
                "sender-0>receiver-0 connection CONNECT",
                "sender-0>receiver-0 receiver GET_STATUS",
                "sender-0>receiver-0 receiver LAUNCH",
                "sender-0>tp-1 connection CONNECT",
            ),
            channel.sent.map { it.summary() },
        )
        val getStatus = FakeCastChannel.body(channel.sent[1])
        val launch = FakeCastChannel.body(channel.sent[2])
        assertEquals(1, getStatus["requestId"]!!.jsonPrimitive.int)
        assertEquals(2, launch["requestId"]!!.jsonPrimitive.int)
        assertEquals("CC1AD845", launch["appId"]!!.jsonPrimitive.content)
        assertNull(FakeCastChannel.body(channel.sent[0])["requestId"])
    }

    @Test
    fun fullLoadThenSeek() {
        val channel = FakeCastChannel(device())
        val state = withSession(channel) { session ->
            session.connect()
            session.load(
                url = "http://192.168.1.10:8123/a/abc.mp3",
                contentType = "audio/mpeg",
                title = "Song",
                artist = "Artist",
                artUrl = "http://192.168.1.10:8123/art/abc.jpg",
                positionSec = 12.5,
            )
            session.seek(42.5)
            delay(100)
            session.state.value
        }
        val sent = channel.sent.map { it.summary() }
        assertEquals("sender-0>tp-1 media LOAD", sent[4])
        assertEquals("sender-0>tp-1 media SEEK", sent[5])
        assertEquals(6, sent.size)

        val load = FakeCastChannel.body(channel.sent[4])
        assertEquals(3, load["requestId"]!!.jsonPrimitive.int)
        assertEquals("sess-1", load["sessionId"]!!.jsonPrimitive.content)
        assertEquals(true, load["autoplay"]!!.jsonPrimitive.content.toBoolean())
        assertEquals(12.5, load["currentTime"]!!.jsonPrimitive.double)
        val media = load["media"]!!.jsonObject
        assertEquals("http://192.168.1.10:8123/a/abc.mp3", media["contentId"]!!.jsonPrimitive.content)
        assertEquals("audio/mpeg", media["contentType"]!!.jsonPrimitive.content)
        assertEquals("BUFFERED", media["streamType"]!!.jsonPrimitive.content)
        val metadata = media["metadata"]!!.jsonObject
        assertEquals("Song", metadata["title"]!!.jsonPrimitive.content)
        assertEquals("Artist", metadata["artist"]!!.jsonPrimitive.content)

        val seek = FakeCastChannel.body(channel.sent[5])
        assertEquals(4, seek["requestId"]!!.jsonPrimitive.int)
        assertEquals(7, seek["mediaSessionId"]!!.jsonPrimitive.int)
        assertEquals(42.5, seek["currentTime"]!!.jsonPrimitive.double)

        assertEquals(CastPlayerState.BUFFERING, state.playerState)
        assertEquals(200.5, state.duration)
        assertEquals(0.4, state.volume)
        assertTrue(state.connected)
        assertTrue(state.appRunning)
    }

    @Test
    fun playPauseStopCarryTheMediaSession() {
        val channel = FakeCastChannel(device())
        withSession(channel) { session ->
            session.connect()
            session.load("http://10.0.0.2/x.mp3", "audio/mpeg", "T", "A", null)
            session.pause()
            session.play()
            session.stop()
        }
        val tail = channel.sent.drop(5)
        assertEquals(listOf("PAUSE", "PLAY", "STOP"), tail.map { FakeCastChannel.body(it)["type"]!!.jsonPrimitive.content })
        for (m in tail) {
            assertEquals("tp-1", m.destinationId)
            assertEquals(7, FakeCastChannel.body(m)["mediaSessionId"]!!.jsonPrimitive.int)
        }
        // requestIds keep climbing: LOAD was 3, so these are 4, 5, 6.
        assertEquals(listOf(4, 5, 6), tail.map { FakeCastChannel.body(it)["requestId"]!!.jsonPrimitive.int })
    }

    @Test
    fun loadWithoutArtOmitsImages() {
        val channel = FakeCastChannel(device())
        withSession(channel) { session ->
            session.connect()
            session.load("http://10.0.0.2/x.mp3", "audio/mpeg", "T", "A", null)
        }
        val metadata = FakeCastChannel.body(channel.sent[4])["media"]!!.jsonObject["metadata"]!!.jsonObject
        assertNull(metadata["images"])
    }

    @Test
    fun volumeIsClampedAndGoesToTheReceiver() {
        val channel = FakeCastChannel(device())
        withSession(channel) { session ->
            session.connect()
            session.setVolume(1.7)
        }
        val last = channel.sent.last()
        assertEquals("receiver-0", last.destinationId)
        assertEquals(receiverNs, last.namespace)
        val body = FakeCastChannel.body(last)
        assertEquals("SET_VOLUME", body["type"]!!.jsonPrimitive.content)
        assertEquals(1.0, body["volume"]!!.jsonObject["level"]!!.jsonPrimitive.double)
    }

    @Test
    fun controlsBeforeLoadFail() {
        val channel = FakeCastChannel(device())
        withSession(channel) { session ->
            session.connect()
            assertFailsWith<CastException> { session.pause() }
        }
    }

    @Test
    fun deviceThatNeverLaunchesTimesOut() {
        val channel = FakeCastChannel { emptyList() }
        withSession(channel) { session ->
            assertFailsWith<CastException> { session.connect() }
        }
        assertTrue(channel.closed)
    }

    @Test
    fun refusedConnectionBecomesACastException() {
        val channel = FakeCastChannel(device()).also { it.failConnect = true }
        withSession(channel) { session ->
            assertFailsWith<CastException> { session.connect() }
        }
        assertTrue(channel.closed)
    }

    @Test
    fun loadFailedIsReported() {
        val failing: (CastMessage) -> List<CastMessage> = { message ->
            val base = device()(message)
            if (message.namespace == mediaNs && FakeCastChannel.body(message)["type"]?.jsonPrimitive?.content == "LOAD") {
                val id = FakeCastChannel.body(message)["requestId"]
                listOf(FakeCastChannel.fromDevice(mediaNs, "{\"type\":\"LOAD_FAILED\",\"requestId\":$id}", source = "tp-1"))
            } else {
                base
            }
        }
        val channel = FakeCastChannel(failing)
        withSession(channel) { session ->
            session.connect()
            assertFailsWith<CastException> { session.load("http://10.0.0.2/x", "audio/mpeg", "T", "A", null) }
        }
    }

    @Test
    fun mediaStatusUpdatesState() {
        val channel = FakeCastChannel(device())
        val state = withSession(channel) { session ->
            session.connect()
            session.load("http://10.0.0.2/x.mp3", "audio/mpeg", "T", "A", null)
            channel.deliver(
                FakeCastChannel.fromDevice(
                    mediaNs,
                    "{\"type\":\"MEDIA_STATUS\",\"status\":[{\"mediaSessionId\":7,\"playerState\":\"PLAYING\",\"currentTime\":31.25}]}",
                    source = "tp-1",
                ),
            )
            delay(100)
            val playing = session.state.value
            channel.deliver(
                FakeCastChannel.fromDevice(
                    mediaNs,
                    "{\"type\":\"MEDIA_STATUS\",\"status\":[{\"mediaSessionId\":7,\"playerState\":\"IDLE\",\"idleReason\":\"FINISHED\",\"currentTime\":200.5}]}",
                    source = "tp-1",
                ),
            )
            delay(100)
            Pair(playing, session.state.value)
        }
        assertEquals(CastPlayerState.PLAYING, state.first.playerState)
        assertEquals(31.25, state.first.currentTime)
        assertEquals(200.5, state.first.duration) // kept from the first report
        assertEquals(CastPlayerState.IDLE, state.second.playerState)
        assertEquals("FINISHED", state.second.idleReason)
    }

    @Test
    fun disconnectStopsThePlayerClosesAndClosesTheChannel() {
        val channel = FakeCastChannel(device())
        withSession(channel) { session ->
            session.connect()
            session.disconnect()
            assertEquals(CastState(), session.state.value)
        }
        val tail = channel.sent.drop(4).map { it.summary() }
        assertEquals(
            listOf(
                "sender-0>receiver-0 receiver STOP",
                "sender-0>tp-1 connection CLOSE",
                "sender-0>receiver-0 connection CLOSE",
            ),
            tail,
        )
        assertEquals("sess-1", FakeCastChannel.body(channel.sent[4])["sessionId"]!!.jsonPrimitive.content)
        assertTrue(channel.closed)
    }
}
