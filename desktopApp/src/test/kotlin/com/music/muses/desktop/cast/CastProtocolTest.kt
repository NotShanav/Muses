package com.music.muses.desktop.cast

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CastProtocolTest {

    private fun hex(text: String): ByteArray = ByteArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private val ping = CastMessage(
        sourceId = "sender-0",
        destinationId = "receiver-0",
        namespace = "urn:x-cast:com.google.cast.tp.heartbeat",
        payloadUtf8 = "{\"type\":\"PING\"}",
    )

    private fun text(n: Int): CastMessage = ping.copyWithPayload("{\"type\":\"X\",\"n\":$n}")

    private fun CastMessage.copyWithPayload(json: String) = CastMessage(sourceId, destinationId, namespace, payloadType, json)

    @Test
    fun framedBytesMatchAKnownGoodEncoding() {
        val expected = hex(
            "000000540800120873656e6465722d301a0a72656365697665722d30222775726e3a782d636173743a" +
                "636f6d2e676f6f676c652e636173742e74702e6865617274626561742800320f7b2274797065223a2250494e47227d",
        )
        assertContentEquals(expected, CastProtocol.frame(ping))
    }

    @Test
    fun roundTrip() {
        assertEquals(ping, CastProtocol.decode(CastProtocol.encode(ping)))
    }

    @Test
    fun binaryPayloadRoundTrips() {
        val m = CastMessage("a", "b", "ns", CastProtocol.PAYLOAD_BINARY, null, byteArrayOf(0, 1, 2, -1))
        assertEquals(m, CastProtocol.decode(CastProtocol.encode(m)))
    }

    @Test
    fun unicodePayloadRoundTrips() {
        val m = ping.copyWithPayload("{\"title\":\"夜に駆ける\"}")
        assertEquals(m, CastProtocol.decode(CastProtocol.encode(m)))
    }

    @Test
    fun varints() {
        assertContentEquals(byteArrayOf(0x00), CastProtocol.encodeVarint(0))
        assertContentEquals(byteArrayOf(0x01), CastProtocol.encodeVarint(1))
        assertContentEquals(byteArrayOf(0x7F), CastProtocol.encodeVarint(127))
        assertContentEquals(byteArrayOf(0x80.toByte(), 0x01), CastProtocol.encodeVarint(128))
        assertContentEquals(byteArrayOf(0xAC.toByte(), 0x02), CastProtocol.encodeVarint(300))
        for (value in listOf(0L, 1L, 127L, 128L, 300L, 65_535L, 1L shl 31, Long.MAX_VALUE)) {
            val bytes = CastProtocol.encodeVarint(value)
            val read = CastProtocol.decodeVarint(bytes, 0)
            assertEquals(value, read.value)
            assertEquals(bytes.size, read.next)
        }
    }

    @Test
    fun truncatedVarintThrows() {
        assertFailsWith<CastProtocolException> { CastProtocol.decodeVarint(byteArrayOf(0x80.toByte()), 0) }
    }

    @Test
    fun unknownFieldsAreSkipped() {
        val known = CastProtocol.encode(ping)
        // field 15, varint, value 5
        val withExtra = known + byteArrayOf(0x78, 0x05)
        assertEquals(ping, CastProtocol.decode(withExtra))
    }

    @Test
    fun fieldLongerThanFrameThrows() {
        assertFailsWith<CastProtocolException> { CastProtocol.decode(byteArrayOf(0x12, 0x7F, 0x41)) }
    }

    @Test
    fun missingNamespaceThrows() {
        // source and destination only
        val bytes = byteArrayOf(0x12, 1, 'a'.code.toByte(), 0x1A, 1, 'b'.code.toByte())
        assertFailsWith<CastProtocolException> { CastProtocol.decode(bytes) }
    }

    @Test
    fun framesSplitAcrossReadsAreJoined() {
        val bytes = CastProtocol.frame(ping)
        val reader = CastFrameReader()
        val out = ArrayList<CastMessage>()
        for (b in bytes) out.addAll(reader.feed(byteArrayOf(b)))
        assertEquals(listOf(ping), out)
    }

    @Test
    fun splitInsideTheLengthPrefix() {
        val bytes = CastProtocol.frame(ping)
        val reader = CastFrameReader()
        assertTrue(reader.feed(bytes, 0, 2).isEmpty())
        assertEquals(listOf(ping), reader.feed(bytes, 2, bytes.size - 2))
    }

    @Test
    fun twoFramesInOneBuffer() {
        val a = text(1)
        val b = text(2)
        val joined = CastProtocol.frame(a) + CastProtocol.frame(b)
        assertEquals(listOf(a, b), CastFrameReader().feed(joined))
    }

    @Test
    fun oneAndAHalfFrames() {
        val a = text(1)
        val b = text(2)
        val fb = CastProtocol.frame(b)
        val reader = CastFrameReader()
        assertEquals(listOf(a), reader.feed(CastProtocol.frame(a) + fb.copyOfRange(0, 10)))
        assertEquals(listOf(b), reader.feed(fb.copyOfRange(10, fb.size)))
    }

    @Test
    fun oversizeFrameThrows() {
        val reader = CastFrameReader(maxFrameBytes = 100)
        assertFailsWith<CastProtocolException> { reader.feed(byteArrayOf(0, 0, 1, 0)) }
    }

    @Test
    fun heartbeatTiming() {
        assertTrue(!CastHeartbeat.shouldPing(1_000L, 5_999L))
        assertTrue(CastHeartbeat.shouldPing(1_000L, 6_000L))
        assertTrue(!CastHeartbeat.isSilent(0L, 14_999L))
        assertTrue(CastHeartbeat.isSilent(0L, 15_000L))
    }
}
