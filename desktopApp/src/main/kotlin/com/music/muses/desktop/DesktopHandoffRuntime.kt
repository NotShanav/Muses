package com.music.muses.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.KeyPair
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/*
 * HANDOFF H3: the listener behind "Cross-device sync (experimental)".
 *
 * While the switch is on, this opens (1) a small HTTP server on the local network and (2) a UDP
 * listener the phone uses to find this computer without typing an address. While it is off neither
 * exists. What keeps it safe (protocol version 2):
 *   - only private-network and loopback callers are answered at all;
 *   - nothing but `hello` (computer name) and the pairing steps answers without proof: every other
 *     request is sealed (AES-256-GCM) with the secret of a paired phone, so what is playing is neither
 *     readable nor forgeable by anyone else on the Wi-Fi, and replies are sealed the same way so the
 *     phone can tell the real computer from a stranger answering its search;
 *   - pairing: a one-time key exchange (ECDH, see HandoffCrypto) plus a six digit code that is shown
 *     here, valid for five minutes, used once, and never sent; five wrong tries lock pairing for a
 *     minute and throw the code away;
 *   - a recorded request cannot be replayed (every message has its own random value and a timestamp
 *     that must be recent), and a caller that keeps failing is blocked for a minute;
 *   - bodies are capped at 8 KB, the server has a bounded number of threads, and nothing from the
 *     phone is ever written to disk or to the log.
 *
 * Routes (all under /handoff/v2):
 *   GET  hello      who is this (name and port only)
 *   GET  pairkey    this computer's one-time public key for pairing
 *   POST pair       {deviceId, deviceName, pub, tag} -> {tag, name}
 *   POST s/state    a sealed snapshot from the phone -> sealed {ok, commandsWaiting}
 *   POST s/time     sealed ping -> sealed {wallMs} (the phone measures the clock difference with it)
 *   POST s/commands sealed long-poll (up to 25 s) -> sealed {commands}, e.g. ["pause"]
 */

internal sealed class HandoffStatus {
    object Off : HandoffStatus()
    class Listening(val port: Int, val addresses: List<String>) : HandoffStatus()
    class Failed(val message: String) : HandoffStatus()
}

/** What has reached this computer from phones: tells a blocked firewall apart from a phone that is not trying. */
internal class HandoffContact(
    val searchesHeard: Int = 0,
    /** Searches from an old Muses Handler app (it must be updated). */
    val oldSearchesHeard: Int = 0,
    val requestsHeard: Int = 0,
    val lastFrom: String = "",
    val lastAt: Long = 0L,
)

internal object DesktopHandoffRuntime {

    const val DEFAULT_PORT = 47631
    const val DISCOVERY_PORT = 47632
    private const val PORT_TRIES = 8
    private const val MAX_BODY = 8 * 1024
    private const val LONG_POLL_SECONDS = 25L
    private const val COMMAND_LIFETIME_MS = 20_000L
    private const val DISCOVERY_QUESTION = "MUSES_HANDOFF_DISCOVER_V2"
    private const val DISCOVERY_QUESTION_V1 = "MUSES_HANDOFF_DISCOVER_V1"
    private const val BASE = "/handoff/v2"
    private const val CODE_LIFETIME_MS = 5 * 60_000L
    private const val MAX_SKEW_MS = 5 * 60_000L
    private val ROUTES = setOf("state", "time", "commands")

    private val random = SecureRandom()
    private val json = Json { ignoreUnknownKeys = true }

    private val _status = MutableStateFlow<HandoffStatus>(HandoffStatus.Off)
    val status: StateFlow<HandoffStatus> = _status

    private val _pairingCode = MutableStateFlow(newCode())
    val pairingCode: StateFlow<String> = _pairingCode

    private val _latest = MutableStateFlow<HandoffSnapshot?>(null)
    val latest: StateFlow<HandoffSnapshot?> = _latest

    /** Set when this computer last heard from the phone, wall clock; 0 until it has. */
    private val _lastHeardAt = MutableStateFlow(0L)
    val lastHeardAt: StateFlow<Long> = _lastHeardAt

    private val contactLock = Any()
    private val _contact = MutableStateFlow(HandoffContact())
    val contact: StateFlow<HandoffContact> = _contact

    /** False when the phone's search listener could not start (the port is taken); the link itself still works. */
    private val _discoveryOn = MutableStateFlow(false)
    val discoveryOn: StateFlow<Boolean> = _discoveryOn

    private fun noteContact(from: String, search: Boolean = false, oldSearch: Boolean = false, request: Boolean = false) {
        synchronized(contactLock) {
            val c = _contact.value
            _contact.value = HandoffContact(
                searchesHeard = c.searchesHeard + if (search) 1 else 0,
                oldSearchesHeard = c.oldSearchesHeard + if (oldSearch) 1 else 0,
                requestsHeard = c.requestsHeard + if (request) 1 else 0,
                lastFrom = from,
                lastAt = System.currentTimeMillis(),
            )
        }
    }

    /** One tap on "continue" becomes one of these; the app resolves the track and plays it. */
    private val _continueRequests = MutableSharedFlow<HandoffSnapshot>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val continueRequests: SharedFlow<HandoffSnapshot> = _continueRequests

    /** Commands for each phone with the time they were queued; one that nobody collected soon is dropped. */
    private val commands = ConcurrentHashMap<String, LinkedBlockingQueue<Pair<Long, String>>>()

    private val lock = Any()
    private var http: HttpServer? = null
    private var discovery: DatagramSocket? = null
    private var discoveryThread: Thread? = null

    // Pairing state: one throwaway key pair per code. Guarded by [pairLock].
    private val pairLock = Any()
    private var pairKeys: KeyPair = HandoffCrypto.newKeyPair()
    private var codeIssuedAt = System.currentTimeMillis()
    private var failedAttempts = 0
    private var lockedUntil = 0L

    private val limiter = FailureLimiter(maxFailures = 20, windowMs = 60_000L)
    private val replay = ReplayGuard(retentionMs = 2 * MAX_SKEW_MS + 60_000L)

    // ---- control -----------------------------------------------------------------------------

    /** Makes the listener match the saved switch. Safe to call at any time. */
    fun refresh() {
        if (DesktopHandoffSettings.enabled.value) start() else stop()
    }

    fun shutdown() = stop()

    /** A fresh code and a fresh one-time key; the old ones stop working at once. */
    fun newPairingCode() = synchronized(pairLock) {
        pairKeys = HandoffCrypto.newKeyPair()
        _pairingCode.value = newCode()
        codeIssuedAt = System.currentTimeMillis()
        failedAttempts = 0
    }

    /** Called every few seconds by the settings screen so a code nobody used does not stay valid. */
    fun rotateIfExpired() {
        val expired = synchronized(pairLock) { System.currentTimeMillis() - codeIssuedAt > CODE_LIFETIME_MS }
        if (expired) newPairingCode()
    }

    /** The tap: take the phone's latest state and have the app play it here. */
    fun requestContinue() {
        val snapshot = _latest.value
        val problem = HandoffLogic.problemWith(snapshot, System.currentTimeMillis())
        if (problem != null || snapshot == null) {
            runCatching { DesktopPlayerHost.showMessage(problem ?: "Nothing to continue.") }
            return
        }
        _continueRequests.tryEmit(snapshot)
    }

    /** Tells every paired phone to do [command] (only `pause` is defined) when it next polls. */
    fun sendToPhones(command: String) {
        DesktopHandoffSettings.devices.value.forEach { device ->
            commands.computeIfAbsent(device.id) { LinkedBlockingQueue() }.offer(System.currentTimeMillis() to command)
        }
    }

    fun forgetAllPhones() {
        DesktopHandoffSettings.forgetAll()
        commands.clear()
        _latest.value = null
        newPairingCode()
    }

    // ---- start / stop ------------------------------------------------------------------------

    private fun start() = synchronized(lock) {
        if (http != null) return@synchronized
        // Best effort (read once per process): drop connections that dribble a request in very slowly.
        System.setProperty("sun.net.httpserver.maxReqTime", "20")
        var created: HttpServer? = null
        var port = 0
        for (candidate in DEFAULT_PORT until DEFAULT_PORT + PORT_TRIES) {
            val attempt = runCatching { HttpServer.create(InetSocketAddress(candidate), 0) }.getOrNull()
            if (attempt != null) {
                created = attempt
                port = candidate
                break
            }
        }
        if (created == null) {
            _status.value = HandoffStatus.Failed("Could not start: ports $DEFAULT_PORT to ${DEFAULT_PORT + PORT_TRIES - 1} are busy or blocked.")
            return@synchronized
        }
        // A bounded pool: a flood of connections can slow this feature down but not the rest of Muses.
        created.executor = ThreadPoolExecutor(
            2, 16, 30, TimeUnit.SECONDS, LinkedBlockingQueue(64),
        ) { task -> Thread(task, "Muses-Handoff").apply { isDaemon = true } }
        created.createContext(BASE) { exchange ->
            runCatching { handle(exchange, port) }.onFailure {
                runCatching { replyPlain(exchange, 500) }
            }
            exchange.close()
        }
        created.start()
        http = created
        startDiscovery(port)
        _status.value = HandoffStatus.Listening(port, DesktopWebNetwork.lanAddresses())
        runCatching { DesktopTrayMenu.setHandoff { requestContinue() } }
        DesktopTrackLog.log("handoff: listening on port $port")
    }

    private fun stop() = synchronized(lock) {
        runCatching { http?.stop(0) }
        http = null
        runCatching { discovery?.close() }
        discovery = null
        discoveryThread = null
        _discoveryOn.value = false
        runCatching { DesktopTrayMenu.setHandoff(null) }
        _status.value = HandoffStatus.Off
    }

    private fun startDiscovery(httpPort: Int) {
        val socket = runCatching { DatagramSocket(null).apply { reuseAddress = true; bind(InetSocketAddress(DISCOVERY_PORT)) } }
            .getOrNull() ?: return // discovery is a convenience; the phone can still use the address shown here
        discovery = socket
        _discoveryOn.value = true
        discoveryThread = Thread({
            val buffer = ByteArray(256)
            while (!socket.isClosed) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: Exception) {
                    break
                }
                val text = String(packet.data, 0, packet.length).trim()
                if (!callerAllowed(packet.address)) continue
                if (text == DISCOVERY_QUESTION_V1) {
                    // An old Muses Handler app is searching. It is not answered (version 1 is gone), but noted.
                    noteContact(packet.address.hostAddress.orEmpty(), oldSearch = true)
                    continue
                }
                if (text != DISCOVERY_QUESTION) continue
                noteContact(packet.address.hostAddress.orEmpty(), search = true)
                val answer = buildJsonObject {
                    put("app", "muses-handoff")
                    put("v", HandoffLogic.PROTOCOL)
                    put("name", computerName())
                    put("port", httpPort)
                }.toString().toByteArray()
                runCatching { socket.send(DatagramPacket(answer, answer.size, packet.address, packet.port)) }
            }
        }, "Muses-Handoff-Discovery").apply { isDaemon = true; start() }
    }

    // ---- request handling --------------------------------------------------------------------

    private fun handle(exchange: HttpExchange, port: Int) {
        if (!callerAllowed(exchange.remoteAddress.address)) {
            replyPlain(exchange, 403)
            return
        }
        noteContact(exchange.remoteAddress.address?.hostAddress.orEmpty(), request = true)
        val route = exchange.requestURI.path.removePrefix(BASE).trim('/')
        val method = exchange.requestMethod.uppercase()
        when {
            method == "GET" && route == "hello" -> replyJson(exchange, buildJsonObject {
                put("app", "muses-handoff")
                put("v", HandoffLogic.PROTOCOL)
                put("name", computerName())
                put("port", port)
            })
            method == "GET" && route == "pairkey" -> {
                rotateIfExpired()
                val pub = synchronized(pairLock) { pairKeys.public.encoded }
                replyJson(exchange, buildJsonObject { put("pub", HandoffCrypto.encode(pub)) })
            }
            method == "POST" && route == "pair" -> handlePair(exchange)
            method == "POST" && route.startsWith("s/") && route.removePrefix("s/") in ROUTES ->
                handleSecure(exchange, route.removePrefix("s/"))
            else -> replyPlain(exchange, 404)
        }
    }

    private fun handlePair(exchange: HttpExchange) {
        val ip = exchange.remoteAddress.address?.hostAddress.orEmpty()
        if (limiter.isBlocked(ip)) return replyPlain(exchange, 429)
        val now = System.currentTimeMillis()
        val body = readBody(exchange) ?: return replyPlain(exchange, 413)
        val parsed = runCatching { json.parseToJsonElement(body) as JsonObject }.getOrNull() ?: return replyPlain(exchange, 400)
        fun field(key: String) = (parsed[key] as? JsonPrimitive)?.content.orEmpty()

        // Everything that touches the one-time key and code happens under one lock, so a rotation
        // cannot slip in between reading them and checking the proof.
        val outcome: PairOutcome = synchronized(pairLock) {
            when {
                now < lockedUntil -> PairOutcome.Locked
                now - codeIssuedAt > CODE_LIFETIME_MS -> PairOutcome.Expired
                else -> {
                    val phonePub = HandoffCrypto.decode(field("pub"))
                    val theirTag = HandoffCrypto.decode(field("tag"))
                    val z = runCatching { HandoffCrypto.agree(pairKeys.private, HandoffCrypto.decodePublic(phonePub!!)) }.getOrNull()
                    if (phonePub == null || theirTag == null || z == null) {
                        PairOutcome.Bad
                    } else {
                        val desktopPub = pairKeys.public.encoded
                        val pairKey = HandoffCrypto.pairKey(z, _pairingCode.value)
                        val expected = HandoffCrypto.pairTag(pairKey, "phone", phonePub, desktopPub)
                        if (!HandoffCrypto.equal(expected, theirTag)) {
                            failedAttempts += 1
                            if (failedAttempts >= 5) lockedUntil = now + 60_000L
                            PairOutcome.WrongCode(burn = failedAttempts >= 5)
                        } else {
                            PairOutcome.Paired(
                                secret = HandoffCrypto.deviceSecret(z, phonePub, desktopPub),
                                desktopTag = HandoffCrypto.pairTag(pairKey, "desktop", phonePub, desktopPub),
                            )
                        }
                    }
                }
            }
        }
        when (outcome) {
            PairOutcome.Locked -> replyPlain(exchange, 429)
            PairOutcome.Expired -> { newPairingCode(); replyPlain(exchange, 410) }
            PairOutcome.Bad -> { limiter.fail(ip); replyPlain(exchange, 400) }
            is PairOutcome.WrongCode -> {
                limiter.fail(ip)
                if (outcome.burn) newPairingCode()
                replyPlain(exchange, 403)
            }
            is PairOutcome.Paired -> {
                DesktopHandoffSettings.addDevice(field("deviceId"), field("deviceName"), outcome.secret)
                newPairingCode() // single use
                replyJson(exchange, buildJsonObject {
                    put("tag", HandoffCrypto.encode(outcome.desktopTag))
                    put("name", computerName())
                })
            }
        }
    }

    private sealed class PairOutcome {
        object Locked : PairOutcome()
        object Expired : PairOutcome()
        object Bad : PairOutcome()
        class WrongCode(val burn: Boolean) : PairOutcome()
        class Paired(val secret: ByteArray, val desktopTag: ByteArray) : PairOutcome()
    }

    /** One sealed request from a paired phone. Anything that does not open is answered with a bare 401. */
    private fun handleSecure(exchange: HttpExchange, route: String) {
        val ip = exchange.remoteAddress.address?.hostAddress.orEmpty()
        if (limiter.isBlocked(ip)) return replyPlain(exchange, 429)
        val device = DesktopHandoffSettings.deviceById(exchange.requestHeaders.getFirst("X-Muses-Device")?.take(80))
        val sealed = readBody(exchange) ?: return replyPlain(exchange, 413)
        val plain = device?.let { HandoffCrypto.open(it.secret, "req|$route|${it.id}", sealed) }
        if (device == null || plain == null) {
            limiter.fail(ip)
            return replyPlain(exchange, 401)
        }
        val request = runCatching { json.parseToJsonElement(String(plain, Charsets.UTF_8)) as? JsonObject }.getOrNull()
            ?: return replyPlain(exchange, 400)
        val ts = (request["ts"] as? JsonPrimitive)?.longOrNull ?: return replyPlain(exchange, 400)
        val now = System.currentTimeMillis()
        if (abs(now - ts) > MAX_SKEW_MS) return replyPlain(exchange, 409)
        val iv = HandoffCrypto.ivOf(sealed) ?: return replyPlain(exchange, 400)
        if (!replay.firstSight(iv, now)) {
            limiter.fail(ip)
            return replyPlain(exchange, 401)
        }
        val result: JsonObject = when (route) {
            "state" -> {
                val snapshot = HandoffLogic.parseSnapshot(request.toString(), now, device.name)
                    ?: return replyPlain(exchange, 400)
                // The last one to arrive wins: the phone's clock restarts at every reboot, so "newer"
                // cannot be judged from the snapshot itself.
                _latest.value = snapshot.copy(deviceId = device.id)
                _lastHeardAt.value = now
                DesktopTrackLog.log("handoff: update #${snapshot.seq} ${if (snapshot.playing) "playing" else "not playing"}")
                val waiting = commands[device.id]?.any { now - it.first < COMMAND_LIFETIME_MS } == true
                buildJsonObject {
                    put("ok", true)
                    put("commandsWaiting", waiting)
                }
            }
            "time" -> buildJsonObject { put("wallMs", System.currentTimeMillis()) }
            else -> commandsFor(device)
        }
        replySealed(exchange, device, route, ts, result)
    }

    private fun commandsFor(device: HandoffPairedDevice): JsonObject {
        val queue = commands.computeIfAbsent(device.id) { LinkedBlockingQueue() }
        val first = queue.poll(LONG_POLL_SECONDS, TimeUnit.SECONDS)
        val drained = ArrayList<Pair<Long, String>>()
        if (first != null) {
            drained.add(first)
            queue.drainTo(drained)
        }
        val now = System.currentTimeMillis()
        _lastHeardAt.value = now
        // A "pause" that waited while the phone was not playing must not hit the next song someone starts.
        val fresh = drained.filter { now - it.first < COMMAND_LIFETIME_MS }.map { it.second }.distinct()
        return JsonObject(mapOf("commands" to JsonArray(fresh.map { JsonPrimitive(it) })))
    }

    // ---- helpers -----------------------------------------------------------------------------

    private fun readBody(exchange: HttpExchange): String? {
        val bytes = exchange.requestBody.use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(1024)
            while (true) {
                val read = stream.read(chunk)
                if (read < 0) break
                out.write(chunk, 0, read)
                if (out.size() > MAX_BODY) return null
            }
            out.toByteArray()
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun replyPlain(exchange: HttpExchange, code: Int) {
        exchange.responseHeaders.add("Cache-Control", "no-store")
        exchange.sendResponseHeaders(code, -1)
    }

    private fun replyJson(exchange: HttpExchange, body: JsonObject) = replyBytes(exchange, "application/json; charset=utf-8", body.toString())

    /** The reply is sealed under the phone's secret and carries the request's own timestamp back. */
    private fun replySealed(exchange: HttpExchange, device: HandoffPairedDevice, route: String, echo: Long, body: JsonObject) {
        val withEcho = JsonObject(body.toMutableMap().apply { put("echo", JsonPrimitive(echo)) })
        val sealed = HandoffCrypto.seal(device.secret, "res|$route|${device.id}", withEcho.toString().toByteArray(Charsets.UTF_8))
        replyBytes(exchange, "text/plain; charset=utf-8", sealed)
    }

    private fun replyBytes(exchange: HttpExchange, type: String, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", type)
        exchange.responseHeaders.add("Cache-Control", "no-store")
        exchange.sendResponseHeaders(200, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    /** Loopback and private-network callers only; the listener is never meant for the internet. */
    internal fun callerAllowed(address: InetAddress?): Boolean =
        address != null && (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress)

    private fun computerName(): String =
        runCatching { InetAddress.getLocalHost().hostName }.getOrNull()?.takeIf { it.isNotBlank() }?.take(60) ?: "Computer"

    private fun newCode(): String = "%06d".format(random.nextInt(1_000_000))

    /** Counts failures per caller; a caller over the limit is refused until its minute is up. */
    internal class FailureLimiter(private val maxFailures: Int, private val windowMs: Long) {
        private val entries = HashMap<String, Pair<Int, Long>>()

        @Synchronized
        fun fail(key: String, now: Long = System.currentTimeMillis()) {
            if (entries.size > 512) entries.entries.removeIf { now - it.value.second > windowMs }
            val current = entries[key]
            entries[key] = if (current == null || now - current.second > windowMs) 1 to now else (current.first + 1) to current.second
        }

        @Synchronized
        fun isBlocked(key: String, now: Long = System.currentTimeMillis()): Boolean {
            val current = entries[key] ?: return false
            if (now - current.second > windowMs) { entries.remove(key); return false }
            return current.first >= maxFailures
        }
    }

    /** Remembers the random value of every message that was accepted, so a recorded one cannot be sent again. */
    internal class ReplayGuard(private val retentionMs: Long) {
        private val seen = ConcurrentHashMap<String, Long>()

        /** True the first time a value is shown, false afterwards. Only genuine messages ever get in here. */
        fun firstSight(iv: String, now: Long): Boolean {
            if (seen.size > 2_000) seen.entries.removeIf { now - it.value > retentionMs }
            return seen.putIfAbsent(iv, now) == null
        }
    }
}
