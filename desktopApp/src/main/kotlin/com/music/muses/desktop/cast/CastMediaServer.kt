package com.music.muses.desktop.cast

import com.music.muses.data.innertube.StreamResolver
import com.music.muses.desktop.DesktopWebMedia
import com.music.muses.desktop.WebInputs
import com.music.muses.desktop.WebRange
import com.music.muses.desktop.WebResponse
import com.sun.net.httpserver.Headers
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** A request path that has the shape `/cast/<token>/<videoId>`. The token is not yet checked. */
internal class CastRequestPath(val token: String, val videoId: String)

/** The rules of who may fetch what. Pure: no sockets, no clock, no logging. */
internal object CastServeRules {

    const val TOKEN_BYTES: Int = 24

    /** 24 random bytes as unpadded base64url, which is 32 characters. */
    fun newToken(random: SecureRandom): String {
        val bytes = ByteArray(TOKEN_BYTES)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private val TOKEN_SHAPE = Regex("[A-Za-z0-9_-]{32}")

    /** Compares in constant time, so the answer time says nothing about how much matched. */
    fun tokenMatches(expected: String, given: String): Boolean {
        if (expected.isEmpty() || !TOKEN_SHAPE.matches(given)) return false
        return MessageDigest.isEqual(
            expected.toByteArray(StandardCharsets.UTF_8),
            given.toByteArray(StandardCharsets.UTF_8),
        )
    }

    /**
     * Splits a raw path into token and video id. Exactly three segments, the first `cast`; no
     * escapes (`%`), no empty segments, a 32-character token and a valid video id.
     */
    fun parsePath(rawPath: String?): CastRequestPath? {
        if (rawPath == null || rawPath.indexOf('%') >= 0 || !rawPath.startsWith("/")) return null
        val parts: List<String> = rawPath.substring(1).split('/')
        if (parts.size != 3 || parts[0] != "cast") return null
        val token: String = parts[1]
        val videoId: String = parts[2]
        if (!TOKEN_SHAPE.matches(token)) return null
        if (!WebInputs.isVideoId(videoId)) return null
        return CastRequestPath(token, videoId)
    }

    /** Only the chosen device's own IPv4 address may fetch. */
    fun isDevice(remote: InetAddress?, deviceIp: String): Boolean =
        remote is Inet4Address && remote.hostAddress == deviceIp

    /**
     * The `Range` value to pass on, or null to serve the whole file. Only one simple range
     * (`bytes=a-b`, `bytes=a-`, `bytes=-n`) goes through; anything else is ignored, which RFC 9110
     * allows. The range itself is evaluated by [WebRange] (shared with the Muses Web stream proxy).
     */
    fun sanitizeRange(header: String?): String? {
        val text: String = header?.trim() ?: return null
        return if (RANGE_SHAPE.matches(text)) text else null
    }

    private val RANGE_SHAPE = Regex("bytes=[0-9]{0,15}-[0-9]{0,15}", RegexOption.IGNORE_CASE)

    /** What the range means for a file of [size] bytes (the shared parser). */
    fun rangeFor(header: String?, size: Long) = WebRange.parse(sanitizeRange(header), size)

    /**
     * A bind address is fine only when it is a private IPv4 address that is not loopback or the
     * wildcard: the server must never listen on 0.0.0.0.
     */
    fun isUsableBindAddress(address: InetAddress?): Boolean {
        if (address !is Inet4Address) return false
        if (address.isAnyLocalAddress || address.isLoopbackAddress) return false
        return CastDeviceParser.isPrivateIpv4(address.hostAddress.orEmpty())
    }

    fun url(host: String, port: Int, token: String, videoId: String): String = "http://$host:$port/cast/$token/$videoId"
}

/** Which stream URL a cast serves: AAC in MP4 when there is one, otherwise whatever the player would use. */
internal object CastStreamChoice {

    /** Above any real AAC rung, so the choice is never lowered by the download ceiling. */
    const val AAC_CEILING_KBPS: Int = 1_000

    /** [aac] returns an AAC/MP4 URL or null; [any] is the normal resolve (often WebM/Opus). */
    suspend fun choose(
        videoId: String,
        aac: suspend (String) -> String?,
        any: suspend (String) -> String,
    ): String {
        val preferred: String? = aac(videoId)
        if (preferred != null) return preferred
        return any(videoId)
    }

    suspend fun resolve(videoId: String): String = choose(
        videoId,
        aac = { id ->
            try {
                val stream = StreamResolver.resolveForDownload(id, AAC_CEILING_KBPS, requireM4a = true)
                if (stream.downloadExtension == "m4a") stream.url else null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        },
        any = { id -> StreamResolver.resolve(id) },
    )
}

/** Where the bytes come from. The real one is [DesktopWebMedia]; tests use a fake. */
internal interface CastStreamSource {
    suspend fun stream(videoId: String, rangeHeader: String?): WebResponse
}

internal class WebMediaStreamSource(
    private val media: DesktopWebMedia = DesktopWebMedia(resolve = { id -> CastStreamChoice.resolve(id) }),
) : CastStreamSource {
    override suspend fun stream(videoId: String, rangeHeader: String?): WebResponse = media.stream(videoId, rangeHeader)
}

/**
 * A tiny HTTP server that exists only while a cast is active.
 *
 * The Cast device fetches the audio itself, so the PC serves it: bound to the one LAN address that
 * faces the device (never 0.0.0.0), on a random port, under `/cast/<token>/<videoId>` with a random
 * per-session token. Only the device's own IP may fetch, and only video ids passed to [authorize].
 * Everything else gets 403. Nothing here logs a URL, a token or a video id.
 *
 * The Muses Web server is separate and sends no CORS headers; this one answers
 * `Access-Control-Allow-Origin: *` because the Cast receiver page fetches cross-origin.
 */
internal class CastMediaServer(
    private val source: CastStreamSource = WebMediaStreamSource(),
    private val localAddressFor: (String) -> InetAddress? = ::routeAddressTo,
    private val random: SecureRandom = SecureRandom(),
    private val deviceIpAllowed: (String) -> Boolean = CastDeviceParser::isPrivateIpv4,
    private val addressAllowed: (InetAddress?) -> Boolean = CastServeRules::isUsableBindAddress,
) {
    private class Active(
        val server: HttpServer,
        val pool: ThreadPoolExecutor,
        val scope: CoroutineScope,
        val token: String,
        val deviceIp: String,
        val host: String,
        val port: Int,
    ) {
        val authorised: LinkedHashSet<String> = LinkedHashSet()
    }

    @Volatile
    private var active: Active? = null

    val isRunning: Boolean get() = active != null

    /** The port in use, or -1 when stopped. */
    val port: Int get() = active?.port ?: -1

    /**
     * Starts for one device. Binds to the local address the OS would use to reach [deviceIp]; fails
     * (and starts nothing) when that is not a private IPv4 address.
     */
    @Synchronized
    fun start(deviceIp: String): Result<Unit> {
        stop()
        if (!deviceIpAllowed(deviceIp)) return Result.failure(IOException("Not a local device address"))
        val local: InetAddress = localAddressFor(deviceIp)
            ?: return Result.failure(IOException("No network address faces the device"))
        if (!addressAllowed(local)) return Result.failure(IOException("The network address is not a private IPv4 address"))
        val server: HttpServer = try {
            HttpServer.create(InetSocketAddress(local, 0), 0)
        } catch (e: IOException) {
            return Result.failure(e)
        }
        val counter = AtomicInteger()
        val pool = ThreadPoolExecutor(
            2,
            4,
            30L,
            TimeUnit.SECONDS,
            LinkedBlockingQueue<Runnable>(32),
            ThreadFactory { task -> Thread(task, "Muses-Cast-${counter.incrementAndGet()}").apply { isDaemon = true } },
            ThreadPoolExecutor.CallerRunsPolicy(),
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineName("Muses-Cast"))
        val state = Active(
            server = server,
            pool = pool,
            scope = scope,
            token = CastServeRules.newToken(random),
            deviceIp = deviceIp,
            host = local.hostAddress.orEmpty(),
            port = server.address.port,
        )
        server.executor = pool
        server.createContext("/") { exchange -> dispatch(state, exchange) }
        active = state
        try {
            server.start()
        } catch (e: Exception) {
            active = null
            scope.cancel()
            pool.shutdownNow()
            return Result.failure(e)
        }
        return Result.success(Unit)
    }

    /** Lets the device fetch [videoId] and returns the URL to give it, or null when not running or the id is invalid. */
    fun authorize(videoId: String): String? {
        val state: Active = active ?: return null
        if (!WebInputs.isVideoId(videoId)) return null
        synchronized(state) {
            state.authorised.remove(videoId)
            state.authorised.add(videoId)
            while (state.authorised.size > MAX_AUTHORISED) {
                val eldest: String = state.authorised.first()
                state.authorised.remove(eldest)
            }
        }
        return CastServeRules.url(state.host, state.port, state.token, videoId)
    }

    /** Stops listening, cancels every running transfer and forgets the token. Safe to call twice. */
    @Synchronized
    fun stop() {
        val state: Active = active ?: return
        active = null
        state.scope.cancel()
        try {
            state.server.stop(0)
        } catch (_: Exception) {
        }
        state.pool.shutdownNow()
    }

    /**
     * Ties the server to a session: once the session has been connected and then is not, the
     * server stops. If the session never connects (a failed [CastSession.connect]) the caller
     * must call [stop] itself.
     */
    fun stopWhenDisconnected(session: CastSession, scope: CoroutineScope): Job = scope.launch {
        var seenConnected = false
        session.state.collect { current ->
            if (current.connected) {
                seenConnected = true
            } else if (seenConnected) {
                stop()
                throw CancellationException("session ended")
            }
        }
    }

    // ── requests ─────────────────────────────────────────────────────────

    private fun dispatch(state: Active, exchange: HttpExchange) {
        try {
            state.scope.launch {
                try {
                    respond(state, exchange)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    // A device that went away mid-answer is normal. Nothing is logged.
                } finally {
                    try {
                        exchange.close()
                    } catch (_: Exception) {
                    }
                }
            }
        } catch (_: Throwable) {
            try {
                exchange.close()
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun respond(state: Active, exchange: HttpExchange) {
        if (active !== state) return forbid(exchange)
        if (!CastServeRules.isDevice(exchange.remoteAddress?.address, state.deviceIp)) return forbid(exchange)
        val parsed: CastRequestPath = CastServeRules.parsePath(exchange.requestURI.rawPath) ?: return forbid(exchange)
        if (!CastServeRules.tokenMatches(state.token, parsed.token)) return forbid(exchange)
        val allowed: Boolean = synchronized(state) { parsed.videoId in state.authorised }
        if (!allowed) return forbid(exchange)

        when (exchange.requestMethod.uppercase()) {
            "OPTIONS" -> {
                cors(exchange.responseHeaders)
                exchange.sendResponseHeaders(204, -1L)
            }
            "GET", "HEAD" -> {
                val head: Boolean = exchange.requestMethod.equals("HEAD", ignoreCase = true)
                val range: String? = CastServeRules.sanitizeRange(exchange.requestHeaders.getFirst("Range"))
                write(exchange, source.stream(parsed.videoId, range), head)
            }
            else -> {
                cors(exchange.responseHeaders)
                exchange.responseHeaders.set("Allow", "GET, HEAD, OPTIONS")
                exchange.sendResponseHeaders(405, -1L)
            }
        }
    }

    private fun forbid(exchange: HttpExchange) {
        cors(exchange.responseHeaders)
        exchange.sendResponseHeaders(403, -1L)
    }

    private fun cors(headers: Headers) {
        headers.set("Access-Control-Allow-Origin", "*")
        headers.set("Access-Control-Allow-Methods", "GET, HEAD, OPTIONS")
        headers.set("Access-Control-Allow-Headers", "Range")
        headers.set("Access-Control-Expose-Headers", "Content-Length, Content-Range, Accept-Ranges, Content-Type")
        headers.set("Access-Control-Max-Age", "600")
    }

    private suspend fun write(exchange: HttpExchange, response: WebResponse, head: Boolean) {
        val out: Headers = exchange.responseHeaders
        cors(out)
        out.set("X-Content-Type-Options", "nosniff")
        when (response) {
            is WebResponse.Bytes -> {
                for ((name, value) in response.headers) out.set(name, value)
                out.set("Content-Type", response.contentType)
                if (head || response.body.isEmpty()) {
                    exchange.sendResponseHeaders(response.status, -1L)
                } else {
                    exchange.sendResponseHeaders(response.status, response.body.size.toLong())
                    exchange.responseBody.write(response.body)
                }
            }
            is WebResponse.Stream -> {
                try {
                    for ((name, value) in response.headers) out.set(name, value)
                    val length: Long = when {
                        head || response.contentLength == 0L -> -1L
                        response.contentLength > 0L -> response.contentLength
                        else -> 0L
                    }
                    exchange.sendResponseHeaders(response.status, length)
                    if (!head && response.contentLength != 0L) response.writer(exchange.responseBody)
                } finally {
                    response.onFinish?.invoke()
                }
            }
        }
    }

    companion object {
        /** The current track and the few after it; older ones are dropped. */
        const val MAX_AUTHORISED: Int = 16
    }
}

/**
 * The local address the OS would use to reach [deviceIp]. A UDP "connect" only picks a route and
 * sends nothing.
 */
internal fun routeAddressTo(deviceIp: String): InetAddress? {
    return try {
        DatagramSocket().use { socket ->
            socket.connect(InetAddress.getByName(deviceIp), 9)
            socket.localAddress
        }
    } catch (_: Exception) {
        null
    }
}
