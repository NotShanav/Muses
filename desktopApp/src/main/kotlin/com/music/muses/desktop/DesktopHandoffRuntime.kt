package com.music.muses.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/*
 * HANDOFF H3: the listener behind "Cross-device sync (experimental)".
 *
 * While the switch is on, this opens (1) a small HTTP server on the local network and (2) a UDP
 * listener the phone uses to find this computer without typing an address. While it is off neither
 * exists. Rules the server keeps:
 *   - only private-network and loopback callers are answered at all;
 *   - everything except `hello`, `time` and `pair` needs the bearer token handed out at pairing;
 *   - a pairing code is six digits, single use, and five wrong tries lock pairing for a minute;
 *   - bodies are capped at 8 KB and nothing from the phone is ever written to disk.
 *
 * Routes (all JSON, all under /handoff/v1):
 *   GET  hello      who is this (no token)
 *   GET  time       this computer's wall clock, for the phone's offset ping (no token)
 *   POST pair       {code, deviceId, deviceName} -> {token}
 *   POST state      a snapshot from the phone -> {ok, commands}
 *   GET  commands   long-poll (up to 25 s) for commands for the phone, e.g. "pause"
 */

internal sealed class HandoffStatus {
    object Off : HandoffStatus()
    class Listening(val port: Int, val addresses: List<String>) : HandoffStatus()
    class Failed(val message: String) : HandoffStatus()
}

internal object DesktopHandoffRuntime {

    const val DEFAULT_PORT = 47631
    const val DISCOVERY_PORT = 47632
    private const val PORT_TRIES = 8
    private const val MAX_BODY = 8 * 1024
    private const val LONG_POLL_SECONDS = 25L
    private const val COMMAND_LIFETIME_MS = 20_000L
    private const val DISCOVERY_QUESTION = "MUSES_HANDOFF_DISCOVER_V1"

    private val random = SecureRandom()

    private val _status = MutableStateFlow<HandoffStatus>(HandoffStatus.Off)
    val status: StateFlow<HandoffStatus> = _status

    private val _pairingCode = MutableStateFlow(newCode())
    val pairingCode: StateFlow<String> = _pairingCode

    private val _latest = MutableStateFlow<HandoffSnapshot?>(null)
    val latest: StateFlow<HandoffSnapshot?> = _latest

    /** Set when this computer last heard from the phone, wall clock; 0 until it has. */
    private val _lastHeardAt = MutableStateFlow(0L)
    val lastHeardAt: StateFlow<Long> = _lastHeardAt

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

    @Volatile private var failedAttempts = 0
    @Volatile private var lockedUntil = 0L

    // ---- control -----------------------------------------------------------------------------

    /** Makes the listener match the saved switch. Safe to call at any time. */
    fun refresh() {
        if (DesktopHandoffSettings.enabled.value) start() else stop()
    }

    fun shutdown() = stop()

    fun newPairingCode() {
        _pairingCode.value = newCode()
        failedAttempts = 0
        lockedUntil = 0L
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
        created.executor = Executors.newCachedThreadPool { task ->
            Thread(task, "Muses-Handoff").apply { isDaemon = true }
        }
        created.createContext("/handoff/v1") { exchange ->
            runCatching { handle(exchange, port) }.onFailure {
                runCatching { reply(exchange, 500, buildJsonObject { put("error", "server error") }) }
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
        runCatching { DesktopTrayMenu.setHandoff(null) }
        _status.value = HandoffStatus.Off
    }

    private fun startDiscovery(httpPort: Int) {
        val socket = runCatching { DatagramSocket(null).apply { reuseAddress = true; bind(InetSocketAddress(DISCOVERY_PORT)) } }
            .getOrNull() ?: return // discovery is a convenience; the phone can still use the address shown here
        discovery = socket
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
                if (text != DISCOVERY_QUESTION || !callerAllowed(packet.address)) continue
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
            reply(exchange, 403, buildJsonObject { put("error", "private network only") })
            return
        }
        val route = exchange.requestURI.path.removePrefix("/handoff/v1").trim('/')
        val method = exchange.requestMethod.uppercase()
        when {
            method == "GET" && route == "hello" -> reply(exchange, 200, buildJsonObject {
                put("app", "muses-handoff")
                put("v", HandoffLogic.PROTOCOL)
                put("name", computerName())
                put("port", port)
            })
            method == "GET" && route == "time" -> reply(exchange, 200, buildJsonObject {
                put("wallMs", System.currentTimeMillis())
            })
            method == "POST" && route == "pair" -> handlePair(exchange)
            method == "POST" && route == "state" -> withDevice(exchange) { device -> handleState(exchange, device) }
            method == "GET" && route == "commands" -> withDevice(exchange) { device -> handleCommands(exchange, device) }
            else -> reply(exchange, 404, buildJsonObject { put("error", "not found") })
        }
    }

    private fun handlePair(exchange: HttpExchange) {
        val now = System.currentTimeMillis()
        if (now < lockedUntil) {
            reply(exchange, 429, buildJsonObject { put("error", "too many tries, wait a minute") })
            return
        }
        val body = readBody(exchange) ?: return reply(exchange, 413, buildJsonObject { put("error", "too large") })
        val parsed = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(body) as JsonObject }.getOrNull()
            ?: return reply(exchange, 400, buildJsonObject { put("error", "bad json") })
        fun field(key: String) = (parsed[key] as? JsonPrimitive)?.content.orEmpty()
        val given = HandoffLogic.normalizeCode(field("code"))
        if (given.isEmpty() || !constantTimeEquals(given, _pairingCode.value)) {
            failedAttempts += 1
            if (failedAttempts >= 5) {
                lockedUntil = now + 60_000L
                failedAttempts = 0
            }
            reply(exchange, 403, buildJsonObject { put("error", "wrong code") })
            return
        }
        failedAttempts = 0
        val token = DesktopHandoffSettings.addDevice(field("deviceId"), field("deviceName"))
        newPairingCode() // single use
        reply(exchange, 200, buildJsonObject {
            put("token", token)
            put("name", computerName())
        })
    }

    private fun handleState(exchange: HttpExchange, device: HandoffPairedDevice) {
        val body = readBody(exchange) ?: return reply(exchange, 413, buildJsonObject { put("error", "too large") })
        val now = System.currentTimeMillis()
        val snapshot = HandoffLogic.parseSnapshot(body, now, device.name)
            ?: return reply(exchange, 400, buildJsonObject { put("error", "bad snapshot") })
        // The phone's clock restarts at every reboot, so "newer" cannot be judged from it: the last one to arrive wins.
        _latest.value = snapshot.copy(deviceId = device.id)
        _lastHeardAt.value = now
        DesktopTrackLog.log("handoff: update #${snapshot.seq} ${if (snapshot.playing) "playing" else "not playing"} \"${snapshot.title.take(60)}\"")
        val waiting = commands[device.id]?.any { now - it.first < COMMAND_LIFETIME_MS } == true
        reply(exchange, 200, buildJsonObject {
            put("ok", true)
            put("commandsWaiting", waiting)
        })
    }

    private fun handleCommands(exchange: HttpExchange, device: HandoffPairedDevice) {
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
        reply(exchange, 200, JsonObject(mapOf("commands" to JsonArray(fresh.map { JsonPrimitive(it) }))))
    }

    private inline fun withDevice(exchange: HttpExchange, block: (HandoffPairedDevice) -> Unit) {
        val header = exchange.requestHeaders.getFirst("Authorization").orEmpty()
        val token = header.removePrefix("Bearer ").trim().takeIf { header.startsWith("Bearer ") }
        val device = DesktopHandoffSettings.deviceForToken(token)
        if (device == null) {
            reply(exchange, 401, buildJsonObject { put("error", "not paired") })
            return
        }
        block(device)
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

    private fun reply(exchange: HttpExchange, code: Int, body: JsonObject) {
        val bytes = body.toString().toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        exchange.responseHeaders.add("Cache-Control", "no-store")
        exchange.sendResponseHeaders(code, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    /** Loopback and private-network callers only; the listener is never meant for the internet. */
    internal fun callerAllowed(address: InetAddress?): Boolean =
        address != null && (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress)

    private fun constantTimeEquals(a: String, b: String): Boolean =
        java.security.MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    private fun computerName(): String =
        runCatching { InetAddress.getLocalHost().hostName }.getOrNull()?.takeIf { it.isNotBlank() }?.take(60) ?: "Computer"

    private fun newCode(): String = "%06d".format(random.nextInt(1_000_000))
}
