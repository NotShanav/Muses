package com.music.muses.desktop.cast

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** Something the device or the connection did that stops the cast. The message is fit to show. */
class CastException(message: String, cause: Throwable? = null) : Exception(message, cause)

enum class CastPlayerState { IDLE, BUFFERING, PLAYING, PAUSED }

/** What the device last reported. */
data class CastState(
    val connected: Boolean = false,
    /** The Default Media Receiver is running on the device. */
    val appRunning: Boolean = false,
    val playerState: CastPlayerState = CastPlayerState.IDLE,
    /** Seconds. Updated when the device reports; call [CastSession.refresh] to ask. */
    val currentTime: Double = 0.0,
    /** Seconds; 0 when unknown. */
    val duration: Double = 0.0,
    /** 0..1, the device's own volume. */
    val volume: Double = 1.0,
    val muted: Boolean = false,
    /** CANCELLED, INTERRUPTED, FINISHED or ERROR once the player is IDLE after playing. */
    val idleReason: String? = null,
    val error: String? = null,
)

/**
 * One cast to one device: connect, launch the Default Media Receiver, load a URL, control it.
 *
 * Every call suspends instead of blocking; the socket work is the channel's, on its own threads.
 * Hold one only while casting: [disconnect] closes the socket.
 */
class CastSession(
    private val channel: CastChannel,
    private val scope: CoroutineScope,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
) {
    private val requestIds = AtomicInteger(0)
    private val stateFlow: MutableStateFlow<CastState> = MutableStateFlow(CastState())
    val state: StateFlow<CastState> get() = stateFlow

    private val transportReady: CompletableDeferred<String> = CompletableDeferred()

    @Volatile private var transportId: String? = null
    @Volatile private var sessionId: String? = null
    @Volatile private var mediaSessionId: Int? = null
    @Volatile private var appSeen: Boolean = false
    @Volatile private var pendingLoad: PendingLoad? = null
    private var collector: Job? = null
    private var watcher: Job? = null

    private class PendingLoad(
        val requestId: Int,
        val previousSession: Int?,
        val result: CompletableDeferred<Int> = CompletableDeferred(),
    )

    /**
     * CONNECT, GET_STATUS, LAUNCH the Default Media Receiver, wait for its transport id, CONNECT to
     * it. Throws [CastException] when the device does not answer in time or refuses.
     */
    suspend fun connect() {
        // Subscribe first, so nothing the device says during connect is missed.
        collector = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            channel.messages.collect { handle(it) }
        }
        watcher = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            channel.isConnected.collect { up ->
                if (!up && stateFlow.value.connected) {
                    stateFlow.update { it.copy(connected = false, appRunning = false, playerState = CastPlayerState.IDLE) }
                }
            }
        }
        try {
            channel.connect()
            send(NS_CONNECTION, RECEIVER_ID, buildJsonObject { put("type", "CONNECT") })
            send(NS_RECEIVER, RECEIVER_ID, buildJsonObject {
                put("type", "GET_STATUS")
                put("requestId", nextRequestId())
            })
            send(NS_RECEIVER, RECEIVER_ID, buildJsonObject {
                put("type", "LAUNCH")
                put("appId", APP_ID_DEFAULT_MEDIA_RECEIVER)
                put("requestId", nextRequestId())
            })
            val transport: String = withTimeout(timeoutMs) { transportReady.await() }
            send(NS_CONNECTION, transport, buildJsonObject { put("type", "CONNECT") })
            stateFlow.update { it.copy(connected = true, appRunning = true, error = null) }
        } catch (e: TimeoutCancellationException) {
            abandon()
            throw CastException("The device did not start the player", e)
        } catch (e: CancellationException) {
            abandon()
            throw e
        } catch (e: CastException) {
            abandon()
            throw e
        } catch (e: Exception) {
            abandon()
            throw CastException(e.message ?: "Could not connect to the device", e)
        }
    }

    /**
     * Starts [url] on the device and waits until it reports the item (or says it cannot play it).
     * [contentType] is the audio MIME type, such as `audio/mpeg`.
     */
    suspend fun load(
        url: String,
        contentType: String,
        title: String,
        artist: String,
        artUrl: String?,
        positionSec: Double = 0.0,
    ) {
        val transport: String = transportId ?: throw CastException("Not connected to a player")
        val requestId: Int = nextRequestId()
        val pending = PendingLoad(requestId, mediaSessionId)
        pendingLoad = pending
        val metadata: JsonObject = buildJsonObject {
            put("metadataType", METADATA_MUSIC_TRACK)
            put("title", title)
            put("artist", artist)
            if (!artUrl.isNullOrBlank()) {
                put("images", buildJsonArray {
                    add(buildJsonObject { put("url", artUrl) })
                })
            }
        }
        val media: JsonObject = buildJsonObject {
            put("contentId", url)
            put("contentType", contentType)
            put("streamType", "BUFFERED")
            put("metadata", metadata)
        }
        try {
            send(NS_MEDIA, transport, buildJsonObject {
                put("type", "LOAD")
                put("requestId", requestId)
                sessionId?.let { put("sessionId", it) }
                put("media", media)
                put("autoplay", true)
                put("currentTime", positionSec.coerceAtLeast(0.0))
            })
            withTimeout(timeoutMs) { pending.result.await() }
        } catch (e: TimeoutCancellationException) {
            throw CastException("The device did not confirm the track", e)
        } finally {
            if (pendingLoad === pending) pendingLoad = null
        }
    }

    suspend fun play() = mediaCommand("PLAY")

    suspend fun pause() = mediaCommand("PAUSE")

    suspend fun seek(positionSec: Double) = mediaCommand("SEEK") {
        put("currentTime", positionSec.coerceAtLeast(0.0))
    }

    /** Stops the current item (the player stays up). */
    suspend fun stop() {
        mediaCommand("STOP")
        mediaSessionId = null
    }

    /** The device's volume, 0..1 (receiver-wide, not just this item). */
    suspend fun setVolume(level: Double) {
        send(NS_RECEIVER, RECEIVER_ID, buildJsonObject {
            put("type", "SET_VOLUME")
            put("requestId", nextRequestId())
            put("volume", buildJsonObject { put("level", level.coerceIn(0.0, 1.0)) })
        })
    }

    /** Asks the device for its media status now; the answer updates [state]. */
    suspend fun refresh() {
        val transport: String = transportId ?: return
        send(NS_MEDIA, transport, buildJsonObject {
            put("type", "GET_STATUS")
            put("requestId", nextRequestId())
        })
    }

    /** Leaves politely (stops the player we launched, CLOSE) and closes the socket. Never throws. */
    suspend fun disconnect() {
        try {
            val transport: String? = transportId
            val session: String? = sessionId
            if (session != null) {
                send(NS_RECEIVER, RECEIVER_ID, buildJsonObject {
                    put("type", "STOP")
                    put("requestId", nextRequestId())
                    put("sessionId", session)
                })
            }
            if (transport != null) send(NS_CONNECTION, transport, buildJsonObject { put("type", "CLOSE") })
            send(NS_CONNECTION, RECEIVER_ID, buildJsonObject { put("type", "CLOSE") })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        close()
    }

    /** Drops the connection without saying goodbye. */
    fun close() {
        abandon()
        stateFlow.value = CastState()
    }

    // ── incoming ─────────────────────────────────────────────────────────

    private fun handle(message: CastMessage) {
        val text: String = message.payloadUtf8 ?: return
        val body: JsonObject = try {
            Json.parseToJsonElement(text) as? JsonObject ?: return
        } catch (_: Exception) {
            return
        }
        when (body.str("type")) {
            "RECEIVER_STATUS" -> onReceiverStatus(body)
            "MEDIA_STATUS" -> onMediaStatus(body)
            "LOAD_FAILED", "LOAD_CANCELLED", "INVALID_REQUEST", "INVALID_PLAYER_STATE" -> onFailure(body)
            "CLOSE" -> if (message.namespace == NS_CONNECTION) {
                stateFlow.update { it.copy(connected = false, appRunning = false, playerState = CastPlayerState.IDLE) }
            }
        }
    }

    private fun onReceiverStatus(body: JsonObject) {
        val status: JsonObject = body.obj("status") ?: return
        val volume: JsonObject? = status.obj("volume")
        val app: JsonObject? = status.arr("applications")
            ?.firstOrNull { (it as? JsonObject)?.str("appId") == APP_ID_DEFAULT_MEDIA_RECEIVER } as? JsonObject
        if (app != null) {
            appSeen = true
            sessionId = app.str("sessionId") ?: sessionId
            val transport: String? = app.str("transportId")
            if (transport != null) {
                transportId = transport
                transportReady.complete(transport)
            }
        } else if (appSeen) {
            // Our player is gone (someone else cast, or the device stopped it).
            appSeen = false
            transportId = null
            mediaSessionId = null
            stateFlow.update { it.copy(appRunning = false, playerState = CastPlayerState.IDLE) }
        }
        stateFlow.update {
            it.copy(
                volume = volume?.dbl("level") ?: it.volume,
                muted = volume?.bool("muted") ?: it.muted,
            )
        }
    }

    private fun onMediaStatus(body: JsonObject) {
        val entry: JsonObject = body.arr("status")?.firstOrNull() as? JsonObject ?: return
        val session: Int? = entry.int("mediaSessionId")
        if (session != null) mediaSessionId = session
        val reported: CastPlayerState? = when (entry.str("playerState")) {
            "PLAYING" -> CastPlayerState.PLAYING
            "PAUSED" -> CastPlayerState.PAUSED
            "BUFFERING" -> CastPlayerState.BUFFERING
            "IDLE" -> CastPlayerState.IDLE
            else -> null
        }
        val idleReason: String? = entry.str("idleReason")
        val duration: Double? = entry.obj("media")?.dbl("duration")
        stateFlow.update {
            val nextState: CastPlayerState = reported ?: it.playerState
            it.copy(
                playerState = nextState,
                currentTime = entry.dbl("currentTime") ?: it.currentTime,
                duration = duration ?: it.duration,
                idleReason = if (nextState == CastPlayerState.IDLE) idleReason else null,
                error = null,
            )
        }
        val pending: PendingLoad? = pendingLoad
        if (pending != null && session != null) {
            if (reported == CastPlayerState.IDLE && idleReason == "ERROR") {
                pending.result.completeExceptionally(CastException("The device could not play this track"))
            } else if (reported != null && reported != CastPlayerState.IDLE && session != pending.previousSession) {
                pending.result.complete(session)
            }
        }
    }

    private fun onFailure(body: JsonObject) {
        val reason: String = body.str("reason") ?: body.str("type").orEmpty()
        val requestId: Int? = body.int("requestId")
        val pending: PendingLoad? = pendingLoad
        if (pending != null && (requestId == null || requestId == pending.requestId)) {
            pending.result.completeExceptionally(CastException("The device refused the track ($reason)"))
        }
        stateFlow.update { it.copy(error = reason) }
    }

    // ── outgoing ─────────────────────────────────────────────────────────

    private suspend fun mediaCommand(type: String, extra: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}) {
        val transport: String = transportId ?: throw CastException("Not connected to a player")
        val media: Int = mediaSessionId ?: throw CastException("Nothing is loaded")
        send(NS_MEDIA, transport, buildJsonObject {
            put("type", type)
            put("requestId", nextRequestId())
            put("mediaSessionId", media)
            extra()
        })
    }

    private suspend fun send(namespace: String, destination: String, payload: JsonObject) {
        channel.send(
            CastMessage(
                sourceId = SENDER_ID,
                destinationId = destination,
                namespace = namespace,
                payloadType = CastProtocol.PAYLOAD_STRING,
                payloadUtf8 = payload.toString(),
            ),
        )
    }

    private fun nextRequestId(): Int = requestIds.incrementAndGet()

    private fun abandon() {
        collector?.cancel()
        watcher?.cancel()
        collector = null
        watcher = null
        pendingLoad?.result?.cancel()
        pendingLoad = null
        channel.close()
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.dbl(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

    companion object {
        const val SENDER_ID: String = "sender-0"
        const val RECEIVER_ID: String = "receiver-0"
        const val APP_ID_DEFAULT_MEDIA_RECEIVER: String = "CC1AD845"
        const val NS_CONNECTION: String = "urn:x-cast:com.google.cast.tp.connection"
        const val NS_RECEIVER: String = "urn:x-cast:com.google.cast.receiver"
        const val NS_MEDIA: String = "urn:x-cast:com.google.cast.media"
        const val DEFAULT_TIMEOUT_MS: Long = 10_000L

        /** MusicTrackMediaMetadata. */
        private const val METADATA_MUSIC_TRACK: Int = 3
    }
}
