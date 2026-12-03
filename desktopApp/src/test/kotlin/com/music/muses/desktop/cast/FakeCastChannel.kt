package com.music.muses.desktop.cast

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * An in-memory [CastChannel]. Every message the session sends is recorded; [responder] may answer
 * each one with messages that arrive as if from the device.
 */
class FakeCastChannel(
    private val responder: (CastMessage) -> List<CastMessage> = { emptyList() },
) : CastChannel {

    private val incoming: MutableSharedFlow<CastMessage> = MutableSharedFlow(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val messages: SharedFlow<CastMessage> get() = incoming

    private val connected: MutableStateFlow<Boolean> = MutableStateFlow(false)
    override val isConnected: StateFlow<Boolean> get() = connected

    val sent: MutableList<CastMessage> = java.util.Collections.synchronizedList(ArrayList())
    var closed: Boolean = false
        private set
    var failConnect: Boolean = false

    override suspend fun connect() {
        if (failConnect) throw java.io.IOException("refused")
        connected.value = true
    }

    override suspend fun send(message: CastMessage) {
        sent.add(message)
        for (reply in responder(message)) incoming.emit(reply)
    }

    override fun close() {
        closed = true
        connected.value = false
    }

    /** Test control: a message from the device. */
    suspend fun deliver(message: CastMessage) {
        incoming.emit(message)
    }

    companion object {
        fun body(message: CastMessage): JsonObject = Json.parseToJsonElement(message.payloadUtf8.orEmpty()).jsonObject

        /** A message from the device to the sender. */
        fun fromDevice(namespace: String, json: String, source: String = "receiver-0"): CastMessage =
            CastMessage(sourceId = source, destinationId = "sender-0", namespace = namespace, payloadUtf8 = json)
    }
}
