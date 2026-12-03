package com.music.muses.desktop.cast

import java.io.ByteArrayOutputStream
import java.net.InetAddress

/** One question in an mDNS query. [name] is dotted text such as "_googlecast._tcp.local". */
internal class MdnsQuestion(val name: String, val type: Int)

/** One answer record. Only the fields that belong to [type] are filled. */
internal class MdnsRecord(
    val name: String,
    val type: Int,
    val ttl: Long,
    /** PTR: the instance name. SRV: the host name. */
    val target: String?,
    /** SRV only. */
    val port: Int,
    /** A and AAAA only, as text. */
    val address: String?,
    /** TXT only, keys lower-cased. */
    val txt: Map<String, String>,
)

/** A parsed mDNS response: every answer, authority and additional record, flattened. */
internal class MdnsMessage(val records: List<MdnsRecord>)

/** Hand-written DNS wire format, just enough for mDNS service discovery. No network in here. */
internal object MdnsPacket {

    const val TYPE_A: Int = 1
    const val TYPE_PTR: Int = 12
    const val TYPE_TXT: Int = 16
    const val TYPE_AAAA: Int = 28
    const val TYPE_SRV: Int = 33

    private const val MAX_RECORDS: Int = 200

    /**
     * A query with [questions]. With [unicastResponse] the "QU" bit is set, which asks the device to
     * answer straight back to the sender instead of to the multicast group.
     */
    fun buildQuery(questions: List<MdnsQuestion>, unicastResponse: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        writeShort(out, 0) // id: mDNS uses 0
        writeShort(out, 0) // flags: a query
        writeShort(out, questions.size)
        writeShort(out, 0)
        writeShort(out, 0)
        writeShort(out, 0)
        for (question in questions) {
            writeName(out, question.name)
            writeShort(out, question.type)
            writeShort(out, if (unicastResponse) 0x8001 else 0x0001)
        }
        return out.toByteArray()
    }

    /** Null when [data] is not a well-formed mDNS response (queries from other hosts are null too). */
    fun parseResponse(data: ByteArray, length: Int): MdnsMessage? {
        try {
            if (length < 12 || length > data.size) return null
            val flags: Int = readShort(data, 2)
            if ((flags and 0x8000) == 0) return null // not a response
            val questionCount: Int = readShort(data, 4)
            val answerCount: Int = readShort(data, 6)
            val authorityCount: Int = readShort(data, 8)
            val additionalCount: Int = readShort(data, 10)
            var position = 12
            for (index in 0 until questionCount) {
                val skipped: NameResult = readName(data, position, length) ?: return null
                position = skipped.next + 4
                if (position > length) return null
            }
            val total: Int = answerCount + authorityCount + additionalCount
            val records: MutableList<MdnsRecord> = ArrayList()
            var count = 0
            while (count < total && count < MAX_RECORDS) {
                val owner: NameResult = readName(data, position, length) ?: return null
                position = owner.next
                if (position + 10 > length) return null
                val type: Int = readShort(data, position)
                val ttl: Long = readInt(data, position + 4)
                val dataLength: Int = readShort(data, position + 8)
                val dataStart: Int = position + 10
                if (dataStart + dataLength > length) return null
                records.add(readRecord(data, length, owner.name, type, ttl, dataStart, dataLength))
                position = dataStart + dataLength
                count++
            }
            return MdnsMessage(records)
        } catch (_: Exception) {
            return null
        }
    }

    private fun readRecord(
        data: ByteArray,
        length: Int,
        owner: String,
        type: Int,
        ttl: Long,
        dataStart: Int,
        dataLength: Int,
    ): MdnsRecord {
        var target: String? = null
        var port = 0
        var address: String? = null
        val txt: MutableMap<String, String> = LinkedHashMap()
        if (type == TYPE_PTR) {
            target = readName(data, dataStart, length)?.name
        } else if (type == TYPE_SRV) {
            if (dataLength >= 7) {
                port = readShort(data, dataStart + 4)
                target = readName(data, dataStart + 6, length)?.name
            }
        } else if (type == TYPE_A) {
            if (dataLength == 4) {
                address = (data[dataStart].toInt() and 0xFF).toString() + "." +
                    (data[dataStart + 1].toInt() and 0xFF) + "." +
                    (data[dataStart + 2].toInt() and 0xFF) + "." +
                    (data[dataStart + 3].toInt() and 0xFF)
            }
        } else if (type == TYPE_AAAA) {
            if (dataLength == 16) {
                // Built from bytes: no DNS lookup happens here.
                address = InetAddress.getByAddress(data.copyOfRange(dataStart, dataStart + 16)).hostAddress
            }
        } else if (type == TYPE_TXT) {
            var cursor: Int = dataStart
            val end: Int = dataStart + dataLength
            while (cursor < end) {
                val size: Int = data[cursor].toInt() and 0xFF
                cursor += 1
                if (size == 0) continue
                if (cursor + size > end) break
                val text = String(data, cursor, size, Charsets.UTF_8)
                cursor += size
                val equals: Int = text.indexOf('=')
                if (equals > 0) {
                    txt[text.substring(0, equals).lowercase()] = text.substring(equals + 1)
                } else if (equals < 0) {
                    txt[text.lowercase()] = ""
                }
            }
        }
        return MdnsRecord(owner, type, ttl, target, port, address, txt)
    }

    private class NameResult(val name: String, val next: Int)

    /** Reads a possibly compressed name at [start]. [NameResult.next] is the byte after the name as written there. */
    private fun readName(data: ByteArray, start: Int, length: Int): NameResult? {
        val labels: MutableList<String> = ArrayList()
        var position: Int = start
        var next: Int = -1
        var jumps = 0
        while (true) {
            if (position >= length) return null
            val size: Int = data[position].toInt() and 0xFF
            if (size == 0) {
                if (next < 0) next = position + 1
                break
            }
            if ((size and 0xC0) == 0xC0) {
                if (position + 1 >= length) return null
                val pointer: Int = ((size and 0x3F) shl 8) or (data[position + 1].toInt() and 0xFF)
                if (next < 0) next = position + 2
                jumps++
                if (jumps > 20 || pointer >= length) return null
                position = pointer
                continue
            }
            if ((size and 0xC0) != 0) return null
            if (position + 1 + size > length) return null
            labels.add(String(data, position + 1, size, Charsets.UTF_8))
            position += 1 + size
        }
        return NameResult(labels.joinToString("."), next)
    }

    private fun writeName(out: ByteArrayOutputStream, name: String) {
        for (label in name.split('.')) {
            if (label.isEmpty()) continue
            val bytes: ByteArray = label.toByteArray(Charsets.UTF_8)
            val size: Int = if (bytes.size > 63) 63 else bytes.size
            out.write(size)
            out.write(bytes, 0, size)
        }
        out.write(0)
    }

    private fun writeShort(out: ByteArrayOutputStream, value: Int) {
        out.write((value shr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun readShort(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

    private fun readInt(data: ByteArray, offset: Int): Long =
        ((data[offset].toLong() and 0xFF) shl 24) or
            ((data[offset + 1].toLong() and 0xFF) shl 16) or
            ((data[offset + 2].toLong() and 0xFF) shl 8) or
            (data[offset + 3].toLong() and 0xFF)
}
