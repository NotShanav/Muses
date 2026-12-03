package com.music.muses.desktop.cast

import java.io.ByteArrayOutputStream

/** A frame that is not valid Cast protobuf, or is too large. The connection should be dropped. */
class CastProtocolException(message: String) : Exception(message)

/** The Cast `CastMessage` protobuf, as a plain class. */
class CastMessage(
    val sourceId: String,
    val destinationId: String,
    val namespace: String,
    val payloadType: Int = CastProtocol.PAYLOAD_STRING,
    val payloadUtf8: String? = null,
    val payloadBinary: ByteArray? = null,
    /** 0 is CASTV2_1_0, the only version that exists. */
    val protocolVersion: Int = 0,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CastMessage) return false
        return sourceId == other.sourceId &&
            destinationId == other.destinationId &&
            namespace == other.namespace &&
            payloadType == other.payloadType &&
            payloadUtf8 == other.payloadUtf8 &&
            protocolVersion == other.protocolVersion &&
            (payloadBinary?.contentEquals(other.payloadBinary ?: return false) ?: (other.payloadBinary == null))
    }

    override fun hashCode(): Int {
        var result: Int = sourceId.hashCode()
        result = 31 * result + destinationId.hashCode()
        result = 31 * result + namespace.hashCode()
        result = 31 * result + payloadType
        result = 31 * result + (payloadUtf8?.hashCode() ?: 0)
        result = 31 * result + (payloadBinary?.contentHashCode() ?: 0)
        result = 31 * result + protocolVersion
        return result
    }

    override fun toString(): String = "CastMessage($sourceId -> $destinationId, $namespace, ${payloadUtf8 ?: "<binary>"})"
}

/** The result of reading one varint: its value and the index just after it. */
class VarintRead(val value: Long, val next: Int)

/**
 * Hand-written protobuf for `CastMessage` and the 4-byte length framing. Pure: no sockets.
 *
 * Fields: protocol_version 1, source_id 2, destination_id 3, namespace 4, payload_type 5,
 * payload_utf8 6, payload_binary 7.
 */
object CastProtocol {

    const val PAYLOAD_STRING: Int = 0
    const val PAYLOAD_BINARY: Int = 1

    /** The Cast limit for one message is 64 KiB. */
    const val MAX_FRAME_BYTES: Int = 65_536

    private const val WIRE_VARINT: Int = 0
    private const val WIRE_FIXED64: Int = 1
    private const val WIRE_LENGTH: Int = 2
    private const val WIRE_FIXED32: Int = 5

    // ── varints ──────────────────────────────────────────────────────────

    /** Unsigned LEB128, as protobuf writes it. Negative values are written as 10 bytes. */
    fun encodeVarint(value: Long): ByteArray {
        val out = ByteArrayOutputStream(10)
        writeVarint(out, value)
        return out.toByteArray()
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: Long) {
        var rest: Long = value
        while (true) {
            val low: Int = (rest and 0x7FL).toInt()
            rest = rest ushr 7
            if (rest == 0L) {
                out.write(low)
                return
            }
            out.write(low or 0x80)
        }
    }

    /** Reads a varint starting at [start]; throws when the bytes end first or it is over 10 bytes. */
    fun decodeVarint(bytes: ByteArray, start: Int, end: Int = bytes.size): VarintRead {
        var result = 0L
        var shift = 0
        var index: Int = start
        while (index < end) {
            if (shift >= 70) throw CastProtocolException("varint too long")
            val b: Int = bytes[index].toInt() and 0xFF
            index++
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return VarintRead(result, index)
            shift += 7
        }
        throw CastProtocolException("truncated varint")
    }

    // ── message ──────────────────────────────────────────────────────────

    /** The protobuf bytes of [message], without the length prefix. */
    fun encode(message: CastMessage): ByteArray {
        val out = ByteArrayOutputStream()
        writeVarintField(out, 1, message.protocolVersion.toLong())
        writeBytesField(out, 2, message.sourceId.toByteArray(Charsets.UTF_8))
        writeBytesField(out, 3, message.destinationId.toByteArray(Charsets.UTF_8))
        writeBytesField(out, 4, message.namespace.toByteArray(Charsets.UTF_8))
        writeVarintField(out, 5, message.payloadType.toLong())
        message.payloadUtf8?.let { writeBytesField(out, 6, it.toByteArray(Charsets.UTF_8)) }
        message.payloadBinary?.let { writeBytesField(out, 7, it) }
        return out.toByteArray()
    }

    /** Reads one message from protobuf bytes. Unknown fields are skipped. */
    fun decode(bytes: ByteArray): CastMessage {
        var protocolVersion = 0
        var source: String? = null
        var destination: String? = null
        var namespace: String? = null
        var payloadType: Int = PAYLOAD_STRING
        var utf8: String? = null
        var binary: ByteArray? = null
        var index = 0
        while (index < bytes.size) {
            val tag: VarintRead = decodeVarint(bytes, index)
            index = tag.next
            val field: Int = (tag.value ushr 3).toInt()
            val wire: Int = (tag.value and 7L).toInt()
            when (wire) {
                WIRE_VARINT -> {
                    val v: VarintRead = decodeVarint(bytes, index)
                    index = v.next
                    if (field == 1) protocolVersion = v.value.toInt()
                    if (field == 5) payloadType = v.value.toInt()
                }
                WIRE_LENGTH -> {
                    val len: VarintRead = decodeVarint(bytes, index)
                    index = len.next
                    if (len.value < 0L || len.value > (bytes.size - index).toLong()) {
                        throw CastProtocolException("field longer than the frame")
                    }
                    val size: Int = len.value.toInt()
                    val chunk: ByteArray = bytes.copyOfRange(index, index + size)
                    index += size
                    when (field) {
                        2 -> source = String(chunk, Charsets.UTF_8)
                        3 -> destination = String(chunk, Charsets.UTF_8)
                        4 -> namespace = String(chunk, Charsets.UTF_8)
                        6 -> utf8 = String(chunk, Charsets.UTF_8)
                        7 -> binary = chunk
                    }
                }
                WIRE_FIXED64 -> index = skip(bytes, index, 8)
                WIRE_FIXED32 -> index = skip(bytes, index, 4)
                else -> throw CastProtocolException("unsupported wire type $wire")
            }
        }
        return CastMessage(
            sourceId = source ?: throw CastProtocolException("no source_id"),
            destinationId = destination ?: throw CastProtocolException("no destination_id"),
            namespace = namespace ?: throw CastProtocolException("no namespace"),
            payloadType = payloadType,
            payloadUtf8 = utf8,
            payloadBinary = binary,
            protocolVersion = protocolVersion,
        )
    }

    // ── framing ──────────────────────────────────────────────────────────

    /** 4-byte big-endian length, then the protobuf bytes. */
    fun frame(message: CastMessage): ByteArray {
        val body: ByteArray = encode(message)
        if (body.size > MAX_FRAME_BYTES) throw CastProtocolException("message over ${MAX_FRAME_BYTES} bytes")
        val out = ByteArray(4 + body.size)
        out[0] = (body.size ushr 24).toByte()
        out[1] = (body.size ushr 16).toByte()
        out[2] = (body.size ushr 8).toByte()
        out[3] = body.size.toByte()
        System.arraycopy(body, 0, out, 4, body.size)
        return out
    }

    private fun skip(bytes: ByteArray, index: Int, count: Int): Int {
        if (bytes.size - index < count) throw CastProtocolException("truncated fixed field")
        return index + count
    }

    private fun writeVarintField(out: ByteArrayOutputStream, field: Int, value: Long) {
        writeVarint(out, ((field shl 3) or WIRE_VARINT).toLong())
        writeVarint(out, value)
    }

    private fun writeBytesField(out: ByteArrayOutputStream, field: Int, value: ByteArray) {
        writeVarint(out, ((field shl 3) or WIRE_LENGTH).toLong())
        writeVarint(out, value.size.toLong())
        out.write(value, 0, value.size)
    }
}

/**
 * Turns the bytes of a stream into messages. Feed it whatever the socket returned: half a frame,
 * a whole one, or several at once.
 */
class CastFrameReader(private val maxFrameBytes: Int = CastProtocol.MAX_FRAME_BYTES) {

    private var buffer: ByteArray = ByteArray(4096)
    private var size: Int = 0

    /** Adds bytes and returns every message that is now complete, in order. */
    fun feed(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset): List<CastMessage> {
        if (length > 0) {
            if (size + length > buffer.size) {
                buffer = buffer.copyOf(maxOf(buffer.size * 2, size + length))
            }
            System.arraycopy(bytes, offset, buffer, size, length)
            size += length
        }
        val messages: MutableList<CastMessage> = ArrayList()
        while (size >= 4) {
            val frameLength: Int = ((buffer[0].toInt() and 0xFF) shl 24) or
                ((buffer[1].toInt() and 0xFF) shl 16) or
                ((buffer[2].toInt() and 0xFF) shl 8) or
                (buffer[3].toInt() and 0xFF)
            if (frameLength < 0 || frameLength > maxFrameBytes) {
                throw CastProtocolException("frame length $frameLength")
            }
            if (size < 4 + frameLength) break
            val body: ByteArray = buffer.copyOfRange(4, 4 + frameLength)
            val rest: Int = size - (4 + frameLength)
            System.arraycopy(buffer, 4 + frameLength, buffer, 0, rest)
            size = rest
            messages.add(CastProtocol.decode(body))
        }
        return messages
    }
}
