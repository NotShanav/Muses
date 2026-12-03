package com.music.muses.desktop.cast

import com.music.muses.desktop.WebRangeResult
import com.music.muses.desktop.WebResponse
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.security.SecureRandom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class CastServeRulesTest {

    private val token = "A".repeat(32)

    @Test
    fun tokensAreLongRandomAndUrlSafe() {
        val random = SecureRandom()
        val a = CastServeRules.newToken(random)
        val b = CastServeRules.newToken(random)
        assertEquals(32, a.length)
        assertTrue(a.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertNotEquals(a, b)
    }

    @Test
    fun tokenCheck() {
        assertTrue(CastServeRules.tokenMatches(token, token))
        assertFalse(CastServeRules.tokenMatches(token, "B".repeat(32)))
        assertFalse(CastServeRules.tokenMatches(token, "A".repeat(31)))
        assertFalse(CastServeRules.tokenMatches(token, ""))
        assertFalse(CastServeRules.tokenMatches("", ""))
        assertFalse(CastServeRules.tokenMatches(token, "A".repeat(31) + "!"))
    }

    @Test
    fun pathParsing() {
        val ok = CastServeRules.parsePath("/cast/$token/dQw4w9WgXcQ")
        assertEquals(token, ok?.token)
        assertEquals("dQw4w9WgXcQ", ok?.videoId)
        assertNull(CastServeRules.parsePath(null))
        assertNull(CastServeRules.parsePath("/cast/$token"))
        assertNull(CastServeRules.parsePath("/cast/$token/dQw4w9WgXcQ/extra"))
        assertNull(CastServeRules.parsePath("/other/$token/dQw4w9WgXcQ"))
        assertNull(CastServeRules.parsePath("/cast/short/dQw4w9WgXcQ"))
        assertNull(CastServeRules.parsePath("/cast/$token/not a video id"))
        assertNull(CastServeRules.parsePath("/cast/$token/dQw4w9W%67XcQ"))
        assertNull(CastServeRules.parsePath("/cast//dQw4w9WgXcQ"))
        assertNull(CastServeRules.parsePath("cast/$token/dQw4w9WgXcQ"))
    }

    @Test
    fun onlyTheDeviceMayFetch() {
        val device = InetAddress.getByAddress(byteArrayOf(192.toByte(), 168.toByte(), 1, 20))
        val other = InetAddress.getByAddress(byteArrayOf(192.toByte(), 168.toByte(), 1, 21))
        val v6 = InetAddress.getByAddress(ByteArray(16).also { it[15] = 1 })
        assertTrue(CastServeRules.isDevice(device, "192.168.1.20"))
        assertFalse(CastServeRules.isDevice(other, "192.168.1.20"))
        assertFalse(CastServeRules.isDevice(v6, "192.168.1.20"))
        assertFalse(CastServeRules.isDevice(null, "192.168.1.20"))
    }

    @Test
    fun rangeIsSanitisedAndEvaluated() {
        assertEquals("bytes=0-99", CastServeRules.sanitizeRange(" bytes=0-99 "))
        assertEquals("bytes=100-", CastServeRules.sanitizeRange("bytes=100-"))
        assertEquals("bytes=-500", CastServeRules.sanitizeRange("bytes=-500"))
        assertNull(CastServeRules.sanitizeRange("bytes=0-1,5-9"))
        assertNull(CastServeRules.sanitizeRange("items=0-1"))
        assertNull(CastServeRules.sanitizeRange("bytes=a-b"))
        assertNull(CastServeRules.sanitizeRange(null))
        val partial = CastServeRules.rangeFor("bytes=10-19", 1000L)
        assertTrue(partial is WebRangeResult.Partial)
        assertEquals(WebRangeResult.Full, CastServeRules.rangeFor("garbage", 1000L))
        assertEquals(WebRangeResult.Unsatisfiable, CastServeRules.rangeFor("bytes=5000-", 1000L))
    }

    @Test
    fun bindAddressMustBePrivateIpv4() {
        fun addr(vararg b: Int) = InetAddress.getByAddress(ByteArray(b.size) { b[it].toByte() })
        assertTrue(CastServeRules.isUsableBindAddress(addr(192, 168, 1, 5)))
        assertTrue(CastServeRules.isUsableBindAddress(addr(10, 0, 0, 5)))
        assertFalse(CastServeRules.isUsableBindAddress(addr(0, 0, 0, 0)))
        assertFalse(CastServeRules.isUsableBindAddress(addr(127, 0, 0, 1)))
        assertFalse(CastServeRules.isUsableBindAddress(addr(8, 8, 8, 8)))
        assertFalse(CastServeRules.isUsableBindAddress(null))
    }

    @Test
    fun aacIsPreferredAndWebmIsTheFallback() = runBlocking {
        val aac = CastStreamChoice.choose("id", aac = { "https://x.googlevideo.com/aac" }, any = { "https://x.googlevideo.com/webm" })
        assertEquals("https://x.googlevideo.com/aac", aac)
        val fallback = CastStreamChoice.choose("id", aac = { null }, any = { "https://x.googlevideo.com/webm" })
        assertEquals("https://x.googlevideo.com/webm", fallback)
    }
}

/** The real server on the loopback interface, with a fake byte source. */
class CastMediaServerTest {

    private val videoId = "dQw4w9WgXcQ"

    private class FakeSource : CastStreamSource {
        var lastRange: String? = null
        override suspend fun stream(videoId: String, rangeHeader: String?): WebResponse {
            lastRange = rangeHeader
            val body = "hello-audio".toByteArray()
            return WebResponse.Stream(
                status = if (rangeHeader != null) 206 else 200,
                headers = mapOf("Content-Type" to "audio/mp4", "Accept-Ranges" to "bytes"),
                contentLength = body.size.toLong(),
            ) { out -> out.write(body) }
        }
    }

    private fun server(source: CastStreamSource, deviceIp: String = "127.0.0.1") = CastMediaServer(
        source = source,
        localAddressFor = { InetAddress.getLoopbackAddress() },
        deviceIpAllowed = { true },
        addressAllowed = { true },
    ).also { assertTrue(it.start(deviceIp).isSuccess) }

    private fun get(url: String, range: String? = null, method: String = "GET"): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        if (range != null) c.setRequestProperty("Range", range)
        c.connectTimeout = 3000
        c.readTimeout = 3000
        return c
    }

    @Test
    fun authorisedRequestIsServedWithCorsAndRange() {
        val source = FakeSource()
        val s = server(source)
        try {
            val url = assertNotNull(s.authorize(videoId))
            val c = get(url, range = "bytes=0-4")
            assertEquals(206, c.responseCode)
            assertEquals("*", c.getHeaderField("Access-Control-Allow-Origin"))
            assertEquals("audio/mp4", c.getHeaderField("Content-Type"))
            assertEquals("hello-audio", c.inputStream.readBytes().decodeToString())
            assertEquals("bytes=0-4", source.lastRange)
        } finally {
            s.stop()
        }
    }

    @Test
    fun unauthorisedRequestsGet403() {
        val s = server(FakeSource())
        try {
            val url = assertNotNull(s.authorize(videoId))
            val prefix = url.substringBefore("/cast/")
            val token = url.substringAfter("/cast/").substringBefore("/")
            assertEquals(403, get("$prefix/cast/${"Z".repeat(32)}/$videoId").responseCode)
            assertEquals(403, get("$prefix/cast/$token/abcdefghijk").responseCode) // valid id, not authorised
            assertEquals(403, get("$prefix/cast/$token/not-a-video-id!").responseCode)
            assertEquals(403, get("$prefix/cast/").responseCode)
            assertEquals(403, get("$prefix/cast/$token").responseCode)
        } finally {
            s.stop()
        }
    }

    @Test
    fun anotherDeviceGets403() {
        val s = server(FakeSource(), deviceIp = "10.9.9.9") // the client here is 127.0.0.1
        try {
            val url = assertNotNull(s.authorize(videoId))
            assertEquals(403, get(url).responseCode)
        } finally {
            s.stop()
        }
    }

    @Test
    fun preflightIsAnsweredForTheDevice() {
        val s = server(FakeSource())
        try {
            val url = assertNotNull(s.authorize(videoId))
            val c = get(url, method = "OPTIONS")
            assertEquals(204, c.responseCode)
            assertEquals("*", c.getHeaderField("Access-Control-Allow-Origin"))
        } finally {
            s.stop()
        }
    }

    @Test
    fun stoppingEndsTheServerAndForgetsTheToken() {
        val s = server(FakeSource())
        val url = assertNotNull(s.authorize(videoId))
        assertTrue(s.isRunning)
        s.stop()
        assertFalse(s.isRunning)
        assertNull(s.authorize(videoId))
        var refused = false
        try {
            get(url).responseCode
        } catch (_: java.io.IOException) {
            refused = true
        }
        assertTrue(refused)
        s.stop() // twice is fine
    }

    @Test
    fun startFailsRatherThanBindingAnUnsafeAddress() {
        val s = CastMediaServer(source = FakeSource(), localAddressFor = { InetAddress.getLoopbackAddress() })
        assertTrue(s.start("192.168.1.20").isFailure)
        assertFalse(s.isRunning)
        val noRoute = CastMediaServer(source = FakeSource(), localAddressFor = { null })
        assertTrue(noRoute.start("192.168.1.20").isFailure)
        assertTrue(CastMediaServer(source = FakeSource()).start("8.8.8.8").isFailure)
    }

    @Test
    fun authoriseIsBounded() {
        val s = server(FakeSource())
        try {
            for (i in 0 until 40) s.authorize("abcdefghi%02d".format(i).take(11))
            assertTrue(s.isRunning)
        } finally {
            s.stop()
        }
    }
}
