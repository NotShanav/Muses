package com.music.muses.desktop.cast

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketAddress
import java.net.StandardProtocolFamily
import java.net.StandardSocketOptions
import java.nio.ByteBuffer
import java.nio.channels.DatagramChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Cast discovery that does not use JmDNS: it asks for `_googlecast._tcp.local.` with a plain
 * multicast DNS query and reads the answers by hand ([MdnsPacket], [CastMdnsCollector]).
 *
 * How it differs from JmDNS, on purpose:
 *  - One query socket per adapter, bound to an ephemeral port, never to 5353. A query from a port
 *    other than 5353 is a "legacy unicast" query (RFC 6762 section 6.7): the device answers straight
 *    to that port, so nothing depends on who else owns UDP 5353 on the PC (Windows' DNS client,
 *    Chrome, Bonjour).
 *  - The sockets are NIO channels opened with the IPv4 protocol family, so they are IPv4 sockets
 *    whatever `java.net.preferIPv4Stack` says (the app's own launcher does not set it).
 *  - The outgoing adapter is set per socket (IP_MULTICAST_IF); nothing is left to the OS routing table.
 *  - A best-effort extra listener on 5353 joins the group on every adapter to catch multicast
 *    answers and announcements. If 5353 cannot be bound, that is logged and the rest still works.
 *
 * One daemon thread does all the work (non-blocking channels polled every 40 ms), so there is no
 * locking between sockets. Everything is stopped by [stop].
 */
class RawMdnsCastDiscovery(
    private val diagnostics: CastDiagnostics = CastDiagnostics(),
    private val adapterSource: () -> List<CastAdapter> = { CastNetworks.list(diagnostics) },
) : CastDiscovery {

    private val state: MutableStateFlow<List<CastDevice>> = MutableStateFlow(emptyList())
    override val devices: StateFlow<List<CastDevice>> get() = state

    private val lock = Any()
    private var wanted: Boolean = false
    private var generation: Int = 0

    private val group: InetAddress = InetAddress.getByName("224.0.0.251")

    private class Sender(val adapter: CastAdapter, val channel: DatagramChannel)

    override fun start() {
        val gen: Int = synchronized(lock) {
            if (wanted) return
            wanted = true
            generation += 1
            generation
        }
        val thread = Thread(Runnable { scanLoop(gen) }, "muses-cast-mdns")
        thread.isDaemon = true
        thread.start()
    }

    override fun stop() {
        synchronized(lock) {
            if (!wanted) return
            wanted = false
            generation += 1
            state.value = emptyList()
        }
    }

    private fun isCurrent(gen: Int): Boolean = synchronized(lock) { wanted && generation == gen }

    private fun publish(gen: Int, list: List<CastDevice>) {
        synchronized(lock) {
            if (wanted && generation == gen) state.value = list
        }
    }

    private fun scanLoop(gen: Int) {
        val senders: MutableList<Sender> = ArrayList()
        var listener: DatagramChannel? = null
        try {
            val all: List<CastAdapter> = adapterSource()
            val chosen: List<CastAdapter> = if (all.size > MAX_ADAPTERS) ArrayList(all.subList(0, MAX_ADAPTERS)) else all
            if (chosen.isEmpty()) {
                diagnostics.line("raw mDNS: no usable adapter (needs up + a private IPv4 address)")
                return
            }
            for (adapter in chosen) {
                var channel: DatagramChannel? = null
                try {
                    channel = DatagramChannel.open(StandardProtocolFamily.INET)
                    channel.setOption(StandardSocketOptions.SO_REUSEADDR, true)
                    channel.setOption(StandardSocketOptions.IP_MULTICAST_IF, adapter.nic)
                    channel.setOption(StandardSocketOptions.IP_MULTICAST_TTL, 255)
                    channel.bind(InetSocketAddress(adapter.address, 0))
                    channel.configureBlocking(false)
                    senders.add(Sender(adapter, channel))
                    val local: SocketAddress? = channel.localAddress
                    diagnostics.line("raw mDNS: query socket ready on " + adapter.address.hostAddress + " (" + adapter.label + "), " + local)
                } catch (e: Exception) {
                    closeQuietly(channel)
                    diagnostics.line("raw mDNS: query socket FAILED on " + adapter.address.hostAddress + ": " + describe(e))
                }
            }
            if (senders.isEmpty()) {
                diagnostics.line("raw mDNS: no query socket could be opened")
                return
            }

            // Best effort: also listen on 5353 for multicast answers and announcements.
            try {
                val opened: DatagramChannel = DatagramChannel.open(StandardProtocolFamily.INET)
                listener = opened
                opened.setOption(StandardSocketOptions.SO_REUSEADDR, true)
                opened.bind(InetSocketAddress(MDNS_PORT))
                opened.configureBlocking(false)
                var joined = 0
                for (sender in senders) {
                    try {
                        opened.join(group, sender.adapter.nic)
                        joined++
                    } catch (e: Exception) {
                        diagnostics.line("raw mDNS: could not join 224.0.0.251 on " + sender.adapter.address.hostAddress + ": " + describe(e))
                    }
                }
                diagnostics.line("raw mDNS: listening on UDP 5353, joined the mDNS group on $joined adapter(s)")
            } catch (e: Exception) {
                closeQuietly(listener)
                listener = null
                diagnostics.line("raw mDNS: could not bind UDP 5353 (" + describe(e) + "); relying on unicast replies to the query sockets")
            }

            val activeListener: DatagramChannel? = listener
            val collector = CastMdnsCollector(diagnostics)
            val buffer: ByteBuffer = ByteBuffer.allocate(9000)
            val startedAt: Long = System.currentTimeMillis()
            var round = 0
            while (isCurrent(gen)) {
                val now: Long = System.currentTimeMillis()
                if (now - startedAt >= queryTime(round)) {
                    sendMainQueries(senders, activeListener, round)
                    round++
                }
                var changed = false
                for (sender in senders) {
                    if (drain(sender.channel, buffer, collector, sender.adapter.address.hostAddress.orEmpty())) changed = true
                }
                if (activeListener != null) {
                    if (drain(activeListener, buffer, collector, "5353 listener")) changed = true
                }
                val questions: List<MdnsQuestion> = collector.pendingQuestions(now)
                if (questions.isNotEmpty()) {
                    sendToAll(senders, MdnsPacket.buildQuery(questions, false))
                }
                if (changed || collector.takeChanged()) {
                    diagnostics.refreshSummary()
                    publish(gen, collector.devices())
                }
                Thread.sleep(POLL_MS)
            }
        } catch (e: Exception) {
            diagnostics.line("raw mDNS: scanner stopped by " + describe(e))
        } finally {
            for (sender in senders) closeQuietly(sender.channel)
            closeQuietly(listener)
            diagnostics.line("raw mDNS: stopped")
        }
    }

    /**
     * When round [round] is due, in milliseconds after the start. Dense at first (Wi-Fi adapters often
     * miss a multicast packet or two while they save power), then every 5 seconds.
     */
    private fun queryTime(round: Int): Long {
        val early: LongArray = longArrayOf(0L, 400L, 900L, 1700L, 2800L, 4200L, 6000L, 8500L, 12000L, 16000L)
        if (round < early.size) return early[round]
        return early[early.size - 1] + (round - early.size + 1).toLong() * 5000L
    }

    private fun sendMainQueries(senders: List<Sender>, listener: DatagramChannel?, round: Int) {
        val questions: List<MdnsQuestion> = listOf(MdnsQuestion(CastDeviceParser.SERVICE_TYPE.removeSuffix("."), MdnsPacket.TYPE_PTR))
        // From the ephemeral sockets: the answer comes back to that socket's own port.
        sendToAll(senders, MdnsPacket.buildQuery(questions, false))
        // From 5353 (plain multicast question, so answers go to the group, not to port 5353 of one process).
        if (listener != null) {
            val packet: ByteArray = MdnsPacket.buildQuery(questions, false)
            for (sender in senders) {
                try {
                    listener.setOption(StandardSocketOptions.IP_MULTICAST_IF, sender.adapter.nic)
                    listener.send(ByteBuffer.wrap(packet), InetSocketAddress(group, MDNS_PORT))
                } catch (e: Exception) {
                    diagnostics.lineOnce("raw mDNS: 5353 send failed on " + sender.adapter.address.hostAddress + ": " + describe(e))
                }
            }
        }
        diagnostics.line("raw mDNS: query round " + (round + 1) + " sent on " + senders.size + " adapter(s)")
    }

    private fun sendToAll(senders: List<Sender>, packet: ByteArray) {
        for (sender in senders) {
            try {
                sender.channel.send(ByteBuffer.wrap(packet), InetSocketAddress(group, MDNS_PORT))
            } catch (e: Exception) {
                diagnostics.lineOnce("raw mDNS: send failed on " + sender.adapter.address.hostAddress + ": " + describe(e))
            }
        }
    }

    /** Reads every waiting packet. True when any Cast record was seen. */
    private fun drain(channel: DatagramChannel, buffer: ByteBuffer, collector: CastMdnsCollector, via: String): Boolean {
        var sawCast = false
        var guard = 0
        while (guard < 64) {
            guard++
            buffer.clear()
            val source: SocketAddress = channel.receive(buffer) ?: break
            buffer.flip()
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            val message: MdnsMessage = MdnsPacket.parseResponse(bytes, bytes.size) ?: continue
            diagnostics.rawPackets.incrementAndGet()
            var sourceIp: String? = null
            if (source is InetSocketAddress) sourceIp = source.address?.hostAddress
            val cast: Boolean = collector.accept(message, sourceIp)
            if (cast) {
                diagnostics.rawCastPackets.incrementAndGet()
                diagnostics.lineOnce("raw mDNS: Cast answer from $sourceIp via $via")
                sawCast = true
            }
        }
        return sawCast
    }

    private fun closeQuietly(channel: DatagramChannel?) {
        if (channel == null) return
        try {
            channel.close()
        } catch (_: Exception) {
        }
    }

    private fun describe(e: Exception): String = e.javaClass.simpleName + ": " + e.message

    private companion object {
        const val MDNS_PORT: Int = 5353
        const val MAX_ADAPTERS: Int = 8
        const val POLL_MS: Long = 40L
    }
}
