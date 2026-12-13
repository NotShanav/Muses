package com.music.muses.desktop

import com.music.muses.data.webdav.WebDavAuth
import java.io.IOException
import java.net.InetAddress
import java.net.URI
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopNetGuardTest {
    private fun ip(text: String) = InetAddress.getByName(text)
    private fun resolver(vararg answers: Pair<String, String>): (String) -> List<InetAddress> {
        val table = answers.toMap()
        return { host -> listOf(ip(table[host] ?: error("does not resolve"))) }
    }

    @AfterTest
    fun tearDown() = WebDavAuth.update(null, null)

    // ---- a ----
    @Test
    fun loopbackPrivateLinkLocalAndUniqueLocalAreBlocked() {
        listOf(
            "127.0.0.1", "127.1.2.3", "10.0.0.5", "172.16.0.1", "172.31.255.255", "192.168.1.1",
            "169.254.169.254", "0.0.0.0", "::1", "fe80::1", "fc00::1", "fd12:3456::1", "::ffff:127.0.0.1", "::ffff:192.168.0.9",
        ).forEach { assertTrue(DesktopNetGuard.isBlockedAddress(ip(it)), "$it should be blocked") }
    }

    @Test
    fun publicAddressesAreAllowed() {
        listOf("8.8.8.8", "142.250.80.46", "172.15.0.1", "172.32.0.1", "2607:f8b0:4004:c1b::64").forEach {
            assertFalse(DesktopNetGuard.isBlockedAddress(ip(it)), "$it should be allowed")
        }
    }

    @Test
    fun aStreamUrlThatResolvesToTheLocalNetworkIsRefused() {
        val resolve = resolver("cdn.example.com" to "93.184.216.34", "evil.example.com" to "192.168.1.1", "rebind.example.com" to "127.0.0.1")
        assertEquals(DesktopNetGuard.Verdict.Allowed, DesktopNetGuard.checkUrl("https://cdn.example.com/a.flac", resolve = resolve))
        assertTrue(DesktopNetGuard.checkUrl("https://evil.example.com/a.flac", resolve = resolve) is DesktopNetGuard.Verdict.Blocked)
        assertTrue(DesktopNetGuard.checkUrl("https://rebind.example.com/a.flac", resolve = resolve) is DesktopNetGuard.Verdict.Blocked)
        assertTrue(DesktopNetGuard.checkUrl("http://[::1]:8080/a", resolve = { listOf(ip("::1")) }) is DesktopNetGuard.Verdict.Blocked)
    }

    @Test
    fun onlyAbsoluteHttpUrlsPassAndAnUnresolvableNameIsLetThrough() {
        val resolve = resolver("ok.example.com" to "93.184.216.34")
        listOf("file:///etc/passwd", "ftp://ok.example.com/a", "/relative/a.flac", "", "http://", "javascript:alert(1)").forEach {
            assertTrue(DesktopNetGuard.checkUrl(it, resolve = resolve) is DesktopNetGuard.Verdict.Blocked, it)
        }
        // Nothing to point at: the player fails on it by itself.
        assertEquals(DesktopNetGuard.Verdict.Allowed, DesktopNetGuard.checkUrl("https://missing.example.com/a", resolve = resolve))
    }

    @Test
    fun theAddonsOwnServerIsTrustedEvenOnLocalhostButNothingElseOnTheLan() {
        val resolve = resolver("localhost" to "127.0.0.1", "nas.local" to "192.168.1.20")
        val base = "http://localhost:8000"
        assertEquals(DesktopNetGuard.Verdict.Allowed, DesktopNetGuard.checkUrl("http://localhost:8000/stream/1", trustedBase = base, resolve = resolve))
        // Another port, another host: not the server the listener chose.
        assertTrue(DesktopNetGuard.checkUrl("http://localhost:9000/stream/1", trustedBase = base, resolve = resolve) is DesktopNetGuard.Verdict.Blocked)
        assertTrue(DesktopNetGuard.checkUrl("http://nas.local/stream/1", trustedBase = base, resolve = resolve) is DesktopNetGuard.Verdict.Blocked)
    }

    // ---- b ----
    @Test
    fun credentialHeadersAreRecognised() {
        listOf("Authorization", "cookie", "Proxy-Authorization", "X-Api-Key", "X-Auth-Token", "x-muses-token", "X-Session-Id")
            .forEach { assertTrue(DesktopNetGuard.isCredentialHeader(it), it) }
        listOf("Range", "Accept", "User-Agent", "Referer", "Accept-Encoding").forEach { assertFalse(DesktopNetGuard.isCredentialHeader(it), it) }
    }

    private val sample = mapOf("Authorization" to "Bearer x", "Cookie" to "a=b", "X-Api-Key" to "k", "Range" to "bytes=0-9", "Referer" to "https://a.example/")

    @Test
    fun aRedirectToAnotherHostDropsCredentialsOnly() {
        val kept = DesktopNetGuard.headersForRedirect(sample, URI("https://a.example/x"), URI("https://b.example/y"))
        assertEquals(setOf("Range", "Referer"), kept.keys)
    }

    @Test
    fun aRedirectWithinTheHostKeepsEverythingButNotOnADowngrade() {
        assertEquals(sample, DesktopNetGuard.headersForRedirect(sample, URI("https://a.example/x"), URI("https://A.example./y")))
        val downgraded = DesktopNetGuard.headersForRedirect(sample, URI("https://a.example/x"), URI("http://a.example/y"))
        assertFalse("Authorization" in downgraded)
    }

    private data class Reply(val status: Int, val location: String? = null)

    private fun follow(chain: Map<String, Reply>, sent: MutableList<Pair<String, Map<String, String>>>, resolve: (String) -> List<InetAddress>) =
        DesktopNetGuard.followRedirects(
            startUrl = "https://a.example/start",
            headers = sample,
            statusOf = { r: Reply -> r.status },
            locationOf = { r: Reply -> r.location },
            resolve = resolve,
        ) { url, headers ->
            sent += url to headers
            chain[url] ?: error("unexpected $url")
        }

    @Test
    fun aCrossHostHopLosesCredentialsAndTheFinalAnswerComesBack() {
        val sent = mutableListOf<Pair<String, Map<String, String>>>()
        val reply = follow(
            mapOf("https://a.example/start" to Reply(302, "https://cdn.example/file"), "https://cdn.example/file" to Reply(200)),
            sent,
            resolver("a.example" to "93.184.216.34", "cdn.example" to "93.184.216.35"),
        )
        assertEquals(200, reply.status)
        assertEquals(sample, sent[0].second)
        assertFalse("Authorization" in sent[1].second)
        assertFalse("Cookie" in sent[1].second)
        assertEquals("bytes=0-9", sent[1].second["Range"])
    }

    @Test
    fun aHopToThePrivateNetworkIsRefusedBeforeItIsSent() {
        val sent = mutableListOf<Pair<String, Map<String, String>>>()
        assertFailsWith<DesktopNetGuard.Blocked> {
            follow(
                mapOf("https://a.example/start" to Reply(307, "http://192.168.0.1/admin")),
                sent,
                resolver("a.example" to "93.184.216.34", "192.168.0.1" to "192.168.0.1"),
            )
        }
        assertEquals(1, sent.size)
    }

    @Test
    fun aRelativeLocationIsResolvedAndARedirectLoopStops() {
        val sent = mutableListOf<Pair<String, Map<String, String>>>()
        assertFailsWith<IOException> {
            follow(
                mapOf("https://a.example/start" to Reply(302, "/start")),
                sent,
                resolver("a.example" to "93.184.216.34"),
            )
        }
        assertEquals(DesktopNetGuard.MAX_REDIRECTS + 1, sent.size)
    }

    // ---- c ----
    @Test
    fun theWebDavPasswordGoesOnlyToTheConfiguredHost() {
        WebDavAuth.update("dav.example.com", "Basic abc")
        assertTrue(WebDavAuth.shouldAuthorize("dav.example.com"))
        assertTrue(WebDavAuth.shouldAuthorize("DAV.Example.com"))
        assertFalse(WebDavAuth.shouldAuthorize("evil.example.com"))
        assertFalse(WebDavAuth.shouldAuthorize("dav.example.com.evil.net"))
        WebDavAuth.update("dav.example.com", "")
        assertFalse(WebDavAuth.shouldAuthorize("dav.example.com"))
        WebDavAuth.update(null, null)
        assertFalse(WebDavAuth.shouldAuthorize("dav.example.com"))
    }

    // ---- d ----
    @Test
    fun signedLinksTokensAndCookiesAreRedacted() {
        val url = DesktopNetGuard.redact("https://rr1.googlevideo.com/a?itag=251&sig=SECRET&pot=TOKEN&lsig=L2&expire=1")
        listOf("SECRET", "TOKEN", "L2").forEach { assertFalse(url.contains(it), url) }
        assertTrue(url.contains("sig=<redacted>"))
        assertEquals("Authorization: Bearer <redacted>", DesktopNetGuard.redact("Authorization: Bearer abc.def"))
        assertEquals("Authorization: Basic <redacted>", DesktopNetGuard.redact("Authorization: Basic dXNlcjpwYXNz"))
        assertEquals("Cookie: <redacted>", DesktopNetGuard.redact("Cookie: SAPISID=abc; SID=def"))
        assertEquals("X-Muses-Token: <redacted>", DesktopNetGuard.redact("X-Muses-Token: durable"))
        assertEquals("Client-Token: <redacted>", DesktopNetGuard.redact("Client-Token: abcdef"))
        assertEquals("cookie sp_dc=<redacted>; path=/", DesktopNetGuard.redact("cookie sp_dc=AQCsecretvalue; path=/"))
    }

    @Test
    fun ordinaryDiagnosticsAreUntouched() {
        assertEquals("resolve: 3 candidates", DesktopNetGuard.redact("resolve: 3 candidates"))
        assertEquals("a?monkey=1&mode=2", DesktopNetGuard.redact("a?monkey=1&mode=2"))
    }
}
