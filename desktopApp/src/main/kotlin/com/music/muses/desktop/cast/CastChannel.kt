package com.music.muses.desktop.cast

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What [CastSession] needs from a connection. Tests use an in-memory fake; the app uses [TlsCastChannel]. */
interface CastChannel {
    /**
     * Messages received, in order. Heartbeat PING and PONG are handled inside the channel and are
     * not delivered here. Subscribe before [connect] so nothing is missed.
     */
    val messages: SharedFlow<CastMessage>

    /** True from a successful [connect] until the connection is lost or closed. */
    val isConnected: StateFlow<Boolean>

    /** Opens the connection. Throws on failure. */
    suspend fun connect()

    /** Sends one message. Throws when the connection is gone. */
    suspend fun send(message: CastMessage)

    /** Closes the connection. Safe to call twice. */
    fun close()
}

/** The heartbeat timing rules, apart from any socket. */
object CastHeartbeat {
    const val PING_EVERY_MS: Long = 5_000L
    const val SILENCE_LIMIT_MS: Long = 15_000L
    const val NAMESPACE: String = "urn:x-cast:com.google.cast.tp.heartbeat"
    const val PING_JSON: String = "{\"type\":\"PING\"}"
    const val PONG_JSON: String = "{\"type\":\"PONG\"}"

    fun shouldPing(lastPingAt: Long, now: Long): Boolean = now - lastPingAt >= PING_EVERY_MS

    /** 15 s without anything received means the device is gone. */
    fun isSilent(lastReceivedAt: Long, now: Long): Boolean = now - lastReceivedAt >= SILENCE_LIMIT_MS
}

/**
 * The real connection: TLS to port 8009 of a Cast device.
 *
 * The device's certificate is self-signed, so it is trusted without checking, for this one socket
 * only and only when [host] is a private IPv4 address. Every blocking call runs on
 * [Dispatchers.IO]; nothing here blocks the caller's thread.
 */
class TlsCastChannel(
    private val host: String,
    private val port: Int = CastDeviceParser.DEFAULT_PORT,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) : CastChannel {

    private val incoming: MutableSharedFlow<CastMessage> = MutableSharedFlow(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val messages: SharedFlow<CastMessage> get() = incoming

    private val connected: MutableStateFlow<Boolean> = MutableStateFlow(false)
    override val isConnected: StateFlow<Boolean> get() = connected

    private val writeLock = Mutex()
    private val stateLock = Any()
    private var socket: Socket? = null
    private var output: OutputStream? = null
    private var readerJob: Job? = null
    private var heartbeatJob: Job? = null

    @Volatile
    private var lastReceivedAt: Long = 0L

    override suspend fun connect() {
        require(CastDeviceParser.isPrivateIpv4(host)) { "Cast devices are only reached on private IPv4 addresses" }
        withContext(Dispatchers.IO) {
            val raw = Socket()
            try {
                raw.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                val context: SSLContext = SSLContext.getInstance("TLS")
                context.init(null, arrayOf<TrustManager>(TrustPrivateDevice), SecureRandom())
                val tls: SSLSocket = context.socketFactory.createSocket(raw, host, port, true) as SSLSocket
                tls.soTimeout = HANDSHAKE_TIMEOUT_MS
                tls.startHandshake()
                tls.soTimeout = 0
                synchronized(stateLock) {
                    socket = tls
                    output = tls.getOutputStream()
                }
                lastReceivedAt = clock()
                connected.value = true
                startReader(tls)
                startHeartbeat()
            } catch (e: Exception) {
                try {
                    raw.close()
                } catch (_: Exception) {
                }
                throw e
            }
        }
    }

    override suspend fun send(message: CastMessage) {
        val bytes: ByteArray = CastProtocol.frame(message)
        writeLock.withLock {
            withContext(Dispatchers.IO) {
                val stream: OutputStream = synchronized(stateLock) { output } ?: throw IOException("Not connected")
                try {
                    stream.write(bytes)
                    stream.flush()
                } catch (e: IOException) {
                    drop()
                    throw e
                }
            }
        }
    }

    override fun close() {
        drop()
    }

    private fun startReader(tls: Socket) {
        readerJob = scope.launch(Dispatchers.IO) {
            try {
                val input = DataInputStream(BufferedInputStream(tls.getInputStream()))
                val reader = CastFrameReader()
                val chunk = ByteArray(4096)
                while (isActive) {
                    val count: Int = input.read(chunk)
                    if (count < 0) break
                    lastReceivedAt = clock()
                    for (message in reader.feed(chunk, 0, count)) route(message)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A closed socket or a bad frame both end the connection.
            } finally {
                drop()
            }
        }
    }

    private suspend fun route(message: CastMessage) {
        if (message.namespace == CastHeartbeat.NAMESPACE) {
            val text: String = message.payloadUtf8.orEmpty()
            if (text.contains("\"PING\"")) {
                send(
                    CastMessage(
                        sourceId = message.destinationId,
                        destinationId = message.sourceId,
                        namespace = CastHeartbeat.NAMESPACE,
                        payloadUtf8 = CastHeartbeat.PONG_JSON,
                    ),
                )
            }
            return
        }
        incoming.emit(message)
    }

    private fun startHeartbeat() {
        heartbeatJob = scope.launch(Dispatchers.IO) {
            var lastPingAt = 0L
            while (isActive && connected.value) {
                delay(TICK_MS)
                val now: Long = clock()
                if (CastHeartbeat.isSilent(lastReceivedAt, now)) {
                    drop()
                    break
                }
                if (CastHeartbeat.shouldPing(lastPingAt, now)) {
                    lastPingAt = now
                    try {
                        send(
                            CastMessage(
                                sourceId = CastSession.SENDER_ID,
                                destinationId = CastSession.RECEIVER_ID,
                                namespace = CastHeartbeat.NAMESPACE,
                                payloadUtf8 = CastHeartbeat.PING_JSON,
                            ),
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        }
    }

    /** Ends the connection: closes the socket (which unblocks the reader) and stops the jobs. */
    private fun drop() {
        var toClose: Socket? = null
        synchronized(stateLock) {
            toClose = socket
            socket = null
            output = null
        }
        connected.value = false
        try {
            toClose?.close()
        } catch (_: Exception) {
        }
        // The reader ends itself when the socket closes; the heartbeat is cancelled here. Neither
        // is cancelled from inside itself, which would cut off the other's cleanup.
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    /** Accepts any certificate. Only ever installed by [connect], after the private-address check. */
    private object TrustPrivateDevice : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS: Int = 5_000
        const val HANDSHAKE_TIMEOUT_MS: Int = 5_000
        const val TICK_MS: Long = 1_000L
    }
}
