package com.music.muses.desktop.cast

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CastDeviceParserTest {

    private val txt: Map<String, String> = mapOf("id" to "abc123", "fn" to "Kitchen", "md" to "Google Home Mini")

    @Test
    fun parsesFullTxt() {
        val d = CastDeviceParser.parse("Google-Home-Mini-abc", "192.168.1.20", 8009, txt)
        assertEquals(CastDevice("abc123", "Kitchen", "Google Home Mini", "192.168.1.20", 8009), d)
    }

    @Test
    fun fallsBackToInstanceNameWhenTxtIsThin() {
        val d = CastDeviceParser.parse("Chromecast-xyz", "10.0.0.5", 8009, emptyMap())
        assertEquals("Chromecast-xyz", d?.id)
        assertEquals("Chromecast-xyz", d?.name)
        assertEquals("", d?.model)
    }

    @Test
    fun blankTxtValuesAreIgnored() {
        val d = CastDeviceParser.parse("inst", "172.16.4.4", 8009, mapOf("id" to " ", "fn" to "", "md" to " "))
        assertEquals("inst", d?.id)
        assertEquals("inst", d?.name)
    }

    @Test
    fun refusesPublicLoopbackAndMissingHosts() {
        assertNull(CastDeviceParser.parse("n", "8.8.8.8", 8009, txt))
        assertNull(CastDeviceParser.parse("n", "127.0.0.1", 8009, txt))
        assertNull(CastDeviceParser.parse("n", "169.254.1.1", 8009, txt))
        assertNull(CastDeviceParser.parse("n", null, 8009, txt))
        assertNull(CastDeviceParser.parse("n", "fe80::1", 8009, txt))
    }

    @Test
    fun refusesBadPorts() {
        assertNull(CastDeviceParser.parse("n", "192.168.0.2", 0, txt))
        assertNull(CastDeviceParser.parse("n", "192.168.0.2", 70000, txt))
    }

    @Test
    fun noIdentityAtAllIsRefused() {
        assertNull(CastDeviceParser.parse("", "192.168.0.2", 8009, emptyMap()))
    }

    @Test
    fun privateRanges() {
        assertTrue(CastDeviceParser.isPrivateIpv4("10.255.255.255"))
        assertTrue(CastDeviceParser.isPrivateIpv4("172.16.0.1"))
        assertTrue(CastDeviceParser.isPrivateIpv4("172.31.255.1"))
        assertFalse(CastDeviceParser.isPrivateIpv4("172.15.0.1"))
        assertFalse(CastDeviceParser.isPrivateIpv4("172.32.0.1"))
        assertTrue(CastDeviceParser.isPrivateIpv4("192.168.100.100"))
        assertFalse(CastDeviceParser.isPrivateIpv4("192.169.0.1"))
        assertFalse(CastDeviceParser.isPrivateIpv4("10.0.0"))
        assertFalse(CastDeviceParser.isPrivateIpv4("10.0.0.256"))
        assertFalse(CastDeviceParser.isPrivateIpv4("10.0.0.1.1"))
        assertFalse(CastDeviceParser.isPrivateIpv4("a.b.c.d"))
        assertFalse(CastDeviceParser.isPrivateIpv4(""))
    }

    @Test
    fun fakeDiscoveryFollowsStartAndStop() {
        val fake = FakeCastDiscovery()
        fake.start()
        fake.emit(listOf(CastDevice("a", "A", "", "10.0.0.1", 8009)))
        assertEquals(1, fake.devices.value.size)
        fake.stop()
        assertTrue(fake.devices.value.isEmpty())
        assertFalse(fake.running)
    }
}
