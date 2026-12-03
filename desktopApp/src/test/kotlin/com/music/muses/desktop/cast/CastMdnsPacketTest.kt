package com.music.muses.desktop.cast

import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CastMdnsPacketTest {

    private fun u16(out: ByteArrayOutputStream, value: Int) {
        out.write((value shr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun u32(out: ByteArrayOutputStream, value: Int) {
        u16(out, (value shr 16) and 0xFFFF)
        u16(out, value and 0xFFFF)
    }

    /** Labels only, no terminator: the caller adds a 0 byte or a compression pointer. */
    private fun labels(vararg parts: String): ByteArray {
        val out = ByteArrayOutputStream()
        for (part in parts) {
            val bytes: ByteArray = part.toByteArray(Charsets.UTF_8)
            out.write(bytes.size)
            out.write(bytes, 0, bytes.size)
        }
        return out.toByteArray()
    }

    private fun plainName(vararg parts: String): ByteArray = labels(*parts) + byteArrayOf(0)

    private fun pointer(offset: Int): ByteArray = byteArrayOf((0xC0 or ((offset shr 8) and 0x3F)).toByte(), (offset and 0xFF).toByte())

    private fun record(out: ByteArrayOutputStream, owner: ByteArray, type: Int, ttl: Int, rdata: ByteArray) {
        out.write(owner, 0, owner.size)
        u16(out, type)
        u16(out, 1)
        u32(out, ttl)
        u16(out, rdata.size)
        out.write(rdata, 0, rdata.size)
    }

    private fun txtData(vararg entries: String): ByteArray {
        val out = ByteArrayOutputStream()
        for (entry in entries) {
            val bytes: ByteArray = entry.toByteArray(Charsets.UTF_8)
            out.write(bytes.size)
            out.write(bytes, 0, bytes.size)
        }
        return out.toByteArray()
    }

    /**
     * A response shaped like a Cast device's: PTR, SRV, TXT, A. The PTR's owner name starts at byte 12
     * and the later names point back at it, so name compression is exercised.
     */
    private fun castResponse(includeA: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        u16(out, 0)
        u16(out, 0x8400)
        u16(out, 0)
        u16(out, if (includeA) 4 else 3)
        u16(out, 0)
        u16(out, 0)
        // Offset 12: the PTR owner "_googlecast._tcp.local", written in full.
        record(
            out,
            plainName("_googlecast", "_tcp", "local"),
            MdnsPacket.TYPE_PTR,
            120,
            labels("Chromecast-abc123") + pointer(12),
        )
        val instance: ByteArray = labels("Chromecast-abc123") + pointer(12)
        val srv = ByteArrayOutputStream()
        u16(srv, 0)
        u16(srv, 0)
        u16(srv, 8009)
        srv.write(plainName("abc123", "local"))
        record(out, instance, MdnsPacket.TYPE_SRV, 120, srv.toByteArray())
        record(out, instance, MdnsPacket.TYPE_TXT, 4500, txtData("id=abc123", "FN=Bedroom speaker", "md=Google Home"))
        if (includeA) {
            record(out, plainName("abc123", "local"), MdnsPacket.TYPE_A, 120, byteArrayOf(192.toByte(), 168.toByte(), 1, 50))
        }
        return out.toByteArray()
    }

    @Test
    fun queryHasOneQuestionAndTheQuBit() {
        val bytes: ByteArray = MdnsPacket.buildQuery(
            listOf(MdnsQuestion("_googlecast._tcp.local", MdnsPacket.TYPE_PTR)),
            true,
        )
        assertEquals(0, bytes[2].toInt() and 0xFF) // flags: a query
        assertEquals(1, bytes[5].toInt() and 0xFF) // one question
        val tail: Int = bytes.size
        assertEquals(0x80, bytes[tail - 2].toInt() and 0xFF) // class IN with the unicast-response bit
        assertEquals(0x01, bytes[tail - 1].toInt() and 0xFF)
        assertEquals(0, bytes[tail - 5].toInt() and 0xFF) // end of the name
        assertEquals(12, bytes[tail - 3].toInt() and 0xFF) // type PTR
    }

    @Test
    fun aQueryFromAnotherHostIsNotAResponse() {
        val bytes: ByteArray = MdnsPacket.buildQuery(listOf(MdnsQuestion("_googlecast._tcp.local", MdnsPacket.TYPE_PTR)), false)
        assertNull(MdnsPacket.parseResponse(bytes, bytes.size))
    }

    @Test
    fun parsesAllFourRecordTypesWithCompressedNames() {
        val bytes: ByteArray = castResponse(includeA = true)
        val message: MdnsMessage? = MdnsPacket.parseResponse(bytes, bytes.size)
        assertNotNull(message)
        val records: List<MdnsRecord> = message.records
        assertEquals(4, records.size)
        assertEquals("_googlecast._tcp.local", records[0].name)
        assertEquals("Chromecast-abc123._googlecast._tcp.local", records[0].target)
        assertEquals("Chromecast-abc123._googlecast._tcp.local", records[1].name)
        assertEquals(8009, records[1].port)
        assertEquals("abc123.local", records[1].target)
        assertEquals("abc123", records[2].txt["id"])
        assertEquals("Bedroom speaker", records[2].txt["fn"]) // key "FN" is lower-cased
        assertEquals("192.168.1.50", records[3].address)
    }

    @Test
    fun truncatedAndGarbagePacketsAreNullNotExceptions() {
        val bytes: ByteArray = castResponse(includeA = true)
        assertNull(MdnsPacket.parseResponse(bytes, 20))
        assertNull(MdnsPacket.parseResponse(ByteArray(5), 5))
        val loop: ByteArray = byteArrayOf(0, 0, -124, 0, 0, 0, 0, 1, 0, 0, 0, 0, -64, 12, 0, 1, 0, 1, 0, 0, 0, 1, 0, 0)
        assertNull(MdnsPacket.parseResponse(loop, loop.size)) // a name that points at itself
    }

    @Test
    fun collectorBuildsADeviceFromARecords() {
        val diagnostics = CastDiagnostics()
        val collector = CastMdnsCollector(diagnostics)
        val bytes: ByteArray = castResponse(includeA = true)
        val message: MdnsMessage = MdnsPacket.parseResponse(bytes, bytes.size)!!
        assertTrue(collector.accept(message, "192.168.1.50"))
        assertTrue(collector.takeChanged())
        assertEquals(
            listOf(CastDevice("abc123", "Bedroom speaker", "Google Home", "192.168.1.50", 8009)),
            collector.devices(),
        )
    }

    @Test
    fun collectorFallsBackToThePacketSourceWhenThereIsNoARecord() {
        val collector = CastMdnsCollector(CastDiagnostics())
        val bytes: ByteArray = castResponse(includeA = false)
        val message: MdnsMessage = MdnsPacket.parseResponse(bytes, bytes.size)!!
        collector.accept(message, "192.168.1.77")
        assertEquals("192.168.1.77", collector.devices().single().host)
    }

    @Test
    fun collectorRefusesAPublicSourceAndCountsTheRejection() {
        val diagnostics = CastDiagnostics()
        val collector = CastMdnsCollector(diagnostics)
        val bytes: ByteArray = castResponse(includeA = false)
        val message: MdnsMessage = MdnsPacket.parseResponse(bytes, bytes.size)!!
        collector.accept(message, "8.8.8.8")
        assertTrue(collector.devices().isEmpty())
        assertEquals(1, diagnostics.rejected.get())
    }

    @Test
    fun aGoodbyeRemovesTheDevice() {
        val collector = CastMdnsCollector(CastDiagnostics())
        val hello: ByteArray = castResponse(includeA = true)
        collector.accept(MdnsPacket.parseResponse(hello, hello.size)!!, "192.168.1.50")
        assertEquals(1, collector.devices().size)
        val ptrOnly = ByteArrayOutputStream()
        u16(ptrOnly, 0)
        u16(ptrOnly, 0x8400)
        u16(ptrOnly, 0)
        u16(ptrOnly, 1)
        u16(ptrOnly, 0)
        u16(ptrOnly, 0)
        record(
            ptrOnly,
            plainName("_googlecast", "_tcp", "local"),
            MdnsPacket.TYPE_PTR,
            0,
            labels("Chromecast-abc123") + pointer(12),
        )
        val bytes: ByteArray = ptrOnly.toByteArray()
        collector.accept(MdnsPacket.parseResponse(bytes, bytes.size)!!, "192.168.1.50")
        assertTrue(collector.takeChanged())
        assertTrue(collector.devices().isEmpty())
    }

    @Test
    fun rejectReasonsAreWords() {
        assertNull(CastDeviceParser.rejectReason("n", "192.168.0.2", 8009, emptyMap()))
        assertEquals("no address", CastDeviceParser.rejectReason("n", null, 8009, emptyMap()))
        assertTrue(CastDeviceParser.rejectReason("n", "8.8.8.8", 8009, emptyMap())!!.contains("not a private"))
        assertTrue(CastDeviceParser.rejectReason("n", "10.0.0.2", 0, emptyMap())!!.contains("out of range"))
        assertEquals("no id and no name", CastDeviceParser.rejectReason("", "10.0.0.2", 8009, emptyMap()))
    }
}
