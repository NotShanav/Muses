package com.music.muses.desktop

import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI

/**
 * Network safety for what a module or addon hands the player, and for what ends up in a copied log.
 *
 *  a. A stream or redirect URL an addon returns must not lead to the listener's own machine or
 *     network: loopback, private (10/8, 172.16/12, 192.168/16), link-local or unique-local addresses.
 *  b. A redirect to a different host drops `Authorization`, `Cookie` and custom credential headers.
 *  c. The WebDAV password goes only to the configured WebDAV host (that rule lives in the shared
 *     `WebDavAuth`; the tests here pin it).
 *  d. Copied logs hide signed links and tokens (ported from the phone's TrackLog redaction).
 *
 * Decision: the addon base URL the listener typed in Settings is trusted even when it is `localhost`
 * or on the LAN, because local addon servers are legitimate. Only what the addon returns is checked,
 * and an address the addon returns on that same origin (its own server) is allowed for the same reason.
 *
 * Known limit: the name is resolved here and again by the player, so a DNS answer that changes
 * between the two is not caught. FFmpeg follows its own redirects for the streams it opens directly.
 */
internal object DesktopNetGuard {

    /** At most this many redirects are followed for one request. */
    const val MAX_REDIRECTS = 5

    sealed interface Verdict {
        data object Allowed : Verdict
        data class Blocked(val reason: String) : Verdict
    }

    /** Raised for a hop that is refused. The message names the host only, never the path or query. */
    class Blocked(message: String) : IOException(message)

    // ---- a. Where a URL may lead -------------------------------------------------------------

    /** Loopback, private, link-local, unique-local, unspecified or multicast: not somewhere an addon may send us. */
    fun isBlockedAddress(address: InetAddress): Boolean {
        if (address.isLoopbackAddress || address.isAnyLocalAddress || address.isSiteLocalAddress ||
            address.isLinkLocalAddress || address.isMulticastAddress
        ) {
            return true
        }
        val bytes = address.address
        return when (address) {
            is Inet4Address -> (bytes[0].toInt() and 0xFF) == 0
            is Inet6Address -> {
                // fc00::/7, unique local.
                if ((bytes[0].toInt() and 0xFE) == 0xFC) return true
                // ::ffff:a.b.c.d (mapped), ::a.b.c.d (compatible) and 64:ff9b::a.b.c.d (NAT64) carry an
                // IPv4 address in their last four bytes: judge that one.
                val leadingZero = bytes.take(10).all { it.toInt() == 0 }
                val mapped = leadingZero && (bytes[10].toInt() and 0xFF) == 0xFF && (bytes[11].toInt() and 0xFF) == 0xFF
                val compatible = bytes.take(12).all { it.toInt() == 0 }
                val nat64 = bytes.take(4) == listOf<Byte>(0x00, 0x64, 0xFF.toByte(), 0x9B.toByte()) && bytes.slice(4..11).all { it.toInt() == 0 }
                if (mapped || compatible || nat64) {
                    isBlockedAddress(InetAddress.getByAddress(bytes.copyOfRange(12, 16)))
                } else {
                    false
                }
            }
            else -> false
        }
    }

    /**
     * Whether [url] may be played or followed. Only absolute http(s) URLs pass, and every address the
     * host resolves to must be public. An address on the same origin as [trustedBase] (the addon's own
     * server, which the listener chose) is allowed whatever it is.
     *
     * [resolve] is the name lookup; tests pass their own. A name that does not resolve is let through.
     */
    fun checkUrl(
        url: String,
        trustedBase: String? = null,
        resolve: (String) -> List<InetAddress> = ::resolveAll,
    ): Verdict {
        val uri = parse(url) ?: return Verdict.Blocked("not an absolute http(s) address")
        if (trustedBase != null) {
            val base = parse(trustedBase)
            if (base != null && sameOrigin(uri, base)) return Verdict.Allowed
        }
        val host = hostOf(uri) ?: return Verdict.Blocked("no host")
        // A name that does not resolve points at nothing (and a DNS hiccup must not silently end
        // playback): it is let through, and the player fails on it by itself.
        val addresses = try {
            resolve(host)
        } catch (e: Exception) {
            return Verdict.Allowed
        }
        if (addresses.isEmpty()) return Verdict.Allowed
        if (addresses.any(::isBlockedAddress)) {
            return Verdict.Blocked("$host points at this computer or its local network")
        }
        return Verdict.Allowed
    }

    private fun resolveAll(host: String): List<InetAddress> = InetAddress.getAllByName(host).toList()

    private fun parse(url: String): URI? = runCatching {
        val uri = URI(url.trim())
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") null else if (hostOf(uri) == null) null else uri
    }.getOrNull()

    /** The host without IPv6 brackets or a trailing dot, lower-cased; null when there is none. */
    private fun hostOf(uri: URI): String? =
        uri.host?.trim('[', ']')?.trimEnd('.')?.lowercase()?.takeIf { it.isNotBlank() }

    private fun portOf(uri: URI): Int =
        if (uri.port != -1) uri.port else if (uri.scheme.equals("https", ignoreCase = true)) 443 else 80

    /** Same scheme, host and port. */
    fun sameOrigin(a: URI, b: URI): Boolean =
        a.scheme.equals(b.scheme, ignoreCase = true) && hostOf(a) == hostOf(b) && portOf(a) == portOf(b)

    // ---- b. Redirects ------------------------------------------------------------------------

    private val CREDENTIAL_WORDS = listOf(
        "auth", "cookie", "token", "secret", "password", "passwd", "credential", "api-key", "apikey",
        "x-api", "session", "signature", "bearer", "proof",
    )

    /** Authorization, Cookie and the custom headers an addon uses to carry a credential. */
    fun isCredentialHeader(name: String): Boolean {
        val lower = name.trim().lowercase()
        return CREDENTIAL_WORDS.any { lower.contains(it) }
    }

    /** The headers to send on to [to] after a redirect from [from]: all of them within a host, none of the credentials otherwise. */
    fun headersForRedirect(headers: Map<String, String>, from: URI, to: URI): Map<String, String> {
        val sameHost = hostOf(from) == hostOf(to)
        val downgrade = from.scheme.equals("https", ignoreCase = true) && to.scheme.equals("http", ignoreCase = true)
        return if (sameHost && !downgrade) headers else headers.filterKeys { !isCredentialHeader(it) }
    }

    /** A `Location` against the address it answered, or null when it is not a usable http(s) address. */
    fun resolveLocation(current: URI, location: String): URI? = runCatching {
        val next = current.resolve(location.trim())
        val scheme = next.scheme?.lowercase()
        if (scheme == "http" || scheme == "https") next else null
    }.getOrNull()

    private val REDIRECTS = setOf(301, 302, 303, 307, 308)

    /**
     * Sends a request and follows its redirects by hand, a hop at a time. [send] makes ONE request and
     * must not follow redirects itself. The start URL was checked where it was accepted; each hop must
     * be public or on the same origin as the start (a local addon server redirecting within itself),
     * and credentials are dropped when a hop changes host.
     *
     * Throws [Blocked] for a refused hop and [IOException] past [MAX_REDIRECTS].
     */
    fun <R> followRedirects(
        startUrl: String,
        headers: Map<String, String>,
        statusOf: (R) -> Int,
        locationOf: (R) -> String?,
        resolve: (String) -> List<InetAddress> = ::resolveAll,
        send: (url: String, headers: Map<String, String>) -> R,
    ): R {
        val start = URI(startUrl)
        var current = start
        var currentHeaders = headers
        var hops = 0
        while (true) {
            val response = send(current.toString(), currentHeaders)
            if (statusOf(response) !in REDIRECTS) return response
            val location = locationOf(response) ?: return response
            val next = resolveLocation(current, location) ?: throw Blocked("a redirect to an address that is not http(s)")
            if (++hops > MAX_REDIRECTS) throw IOException("too many redirects")
            val verdict = checkUrl(next.toString(), trustedBase = start.toString(), resolve = resolve)
            if (verdict is Verdict.Blocked) throw Blocked("refused a redirect: ${verdict.reason}")
            currentHeaders = headersForRedirect(currentHeaders, current, next)
            current = next
        }
    }

    // ---- d. Logs -----------------------------------------------------------------------------

    /**
     * A log line with the secrets in it hidden. Copy Log is pasted into issue reports and sent to
     * maintainers: signed media URLs, auth headers, cookies and Spotify's `sp_dc` must not travel with it.
     */
    fun redact(message: String): String {
        var out = message
        for (pattern in REDACTIONS) out = pattern.replace(out, "$1<redacted>")
        return out
    }

    /** Compiled once: every log line runs through these, playback included. `lsig` is googlevideo's second signature. */
    private val REDACTIONS = listOf(
        Regex(
            """(?i)([?&](?:access_token|token|sig|lsig|signature|api_?key|key|auth|proof|cookie|pot|session|secret|code|password|sp_dc)=)[^&\s]+""",
        ),
        Regex("""(?i)(authorization:\s*(?:bearer|token|basic)\s+)[^\s,]+"""),
        Regex("""(?i)(x-muses-(?:token|proof):\s*)[^\s,]+"""),
        Regex("""(?i)(client-token:\s*)[^\s,]+"""),
        Regex("""(?i)((?:set-)?cookie:\s*)[^\r\n]+"""),
        Regex("""(?i)(\bsp_dc=)[^;\s&]+"""),
    )
}
