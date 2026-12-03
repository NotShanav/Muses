package com.music.muses.desktop.cast

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import javax.jmdns.JmDNS
import javax.jmdns.ServiceEvent
import javax.jmdns.ServiceListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Finds Cast devices. Started when the device picker opens and stopped when it closes, so the app
 * does not listen to the network the rest of the time.
 */
interface CastDiscovery {
    val devices: StateFlow<List<CastDevice>>

    /** Starts looking. Safe to call twice. Never blocks the caller. */
    fun start()

    /** Stops looking and forgets the devices. Safe to call twice. Never blocks the caller. */
    fun stop()
}

/** The TXT and address rules, apart from the network so they can be tested. */
object CastDeviceParser {

    const val SERVICE_TYPE: String = "_googlecast._tcp.local."
    const val DEFAULT_PORT: Int = 8009

    /**
     * Builds a device from what mDNS said, or null when it is not usable.
     *
     * Refused: a host that is not a private IPv4 address (a Cast device is on the same Wi-Fi, so a
     * public or IPv6 address is wrong or hostile), and a port outside 1..65535.
     * [instanceName] is the mDNS instance name, used only when the TXT carries no `id` or `fn`.
     */
    fun parse(instanceName: String, host: String?, port: Int, txt: Map<String, String>): CastDevice? {
        val address: String = host?.trim().orEmpty()
        if (!isPrivateIpv4(address)) return null
        if (port !in 1..65535) return null
        val id: String = txt["id"]?.trim()?.takeIf(String::isNotEmpty)
            ?: instanceName.trim().takeIf(String::isNotEmpty)
            ?: return null
        val name: String = txt["fn"]?.trim()?.takeIf(String::isNotEmpty)
            ?: instanceName.trim().takeIf(String::isNotEmpty)
            ?: id
        val model: String = txt["md"]?.trim().orEmpty()
        return CastDevice(id = id, name = name, model = model, host = address, port = port)
    }

    /** 10.0.0.0/8, 172.16.0.0/12 or 192.168.0.0/16, written as four decimal numbers. Not a DNS lookup. */
    fun isPrivateIpv4(text: String): Boolean {
        val parts: List<String> = text.split('.')
        if (parts.size != 4) return false
        val octets: MutableList<Int> = ArrayList()
        for (part in parts) {
            if (part.isEmpty() || part.length > 3 || !part.all { it in '0'..'9' }) return false
            val value: Int = part.toInt()
            if (value > 255) return false
            octets.add(value)
        }
        val a: Int = octets[0]
        val b: Int = octets[1]
        return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168)
    }
}

/** JmDNS-backed discovery. All blocking JmDNS calls run on one private thread. */
class JmdnsCastDiscovery : CastDiscovery {

    private val state: MutableStateFlow<List<CastDevice>> = MutableStateFlow(emptyList())
    override val devices: StateFlow<List<CastDevice>> get() = state

    private val lock = Any()
    private var wanted: Boolean = false
    private val found: MutableMap<String, CastDevice> = LinkedHashMap()
    private var jmdns: JmDNS? = null
    private var listener: ServiceListener? = null

    // One thread, so a start and a stop can never overlap: JmDNS.create and close both block.
    private val worker: ExecutorService = Executors.newSingleThreadExecutor { task ->
        Thread(task, "muses-cast-discovery").also { it.isDaemon = true }
    }

    override fun start() {
        synchronized(lock) {
            if (wanted) return
            wanted = true
        }
        worker.execute { open() }
    }

    override fun stop() {
        synchronized(lock) {
            if (!wanted) return
            wanted = false
        }
        worker.execute { close() }
    }

    private fun open() {
        synchronized(lock) { if (!wanted) return }
        try {
            val instance: JmDNS = localPrivateAddress()?.let { JmDNS.create(it) } ?: JmDNS.create()
            val serviceListener = object : ServiceListener {
                override fun serviceAdded(event: ServiceEvent) {
                    // The first sighting has no address or TXT yet; ask for them.
                    instance.requestServiceInfo(event.type, event.name, true)
                }

                override fun serviceRemoved(event: ServiceEvent) {
                    synchronized(lock) {
                        if (found.remove(event.name) != null) publish()
                    }
                }

                override fun serviceResolved(event: ServiceEvent) {
                    val info = event.info ?: return
                    val txt: MutableMap<String, String> = HashMap()
                    for (key in listOf("id", "fn", "md")) {
                        info.getPropertyString(key)?.let { txt[key] = it }
                    }
                    val host: String? = info.inet4Addresses.firstOrNull()?.hostAddress
                    val device: CastDevice = CastDeviceParser.parse(event.name, host, info.port, txt) ?: return
                    synchronized(lock) {
                        if (!wanted) return
                        found[event.name] = device
                        publish()
                    }
                }
            }
            instance.addServiceListener(CastDeviceParser.SERVICE_TYPE, serviceListener)
            synchronized(lock) {
                jmdns = instance
                listener = serviceListener
            }
            // stop() may have run while JmDNS was starting.
            val stillWanted: Boolean = synchronized(lock) { wanted }
            if (!stillWanted) close()
        } catch (_: Exception) {
            // No network or no multicast: the picker simply shows nothing.
        }
    }

    private fun close() {
        var instance: JmDNS? = null
        var serviceListener: ServiceListener? = null
        synchronized(lock) {
            if (wanted) return
            instance = jmdns
            serviceListener = listener
            jmdns = null
            listener = null
            found.clear()
            publish()
        }
        try {
            val mdns: JmDNS? = instance
            val registered: ServiceListener? = serviceListener
            if (mdns != null && registered != null) {
                mdns.removeServiceListener(CastDeviceParser.SERVICE_TYPE, registered)
            }
            mdns?.close()
        } catch (_: Exception) {
        }
    }

    /** Call with [lock] held. */
    private fun publish() {
        state.value = found.values.sortedBy { it.name.lowercase() }
    }

    /** The first up, non-loopback interface with a private IPv4 address, so JmDNS does not bind a VPN or VM adapter. */
    private fun localPrivateAddress(): InetAddress? {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (nic in interfaces) {
                if (!nic.isUp || nic.isLoopback || nic.isVirtual || !nic.supportsMulticast()) continue
                for (address in nic.inetAddresses) {
                    if (address is Inet4Address && CastDeviceParser.isPrivateIpv4(address.hostAddress.orEmpty())) {
                        return address
                    }
                }
            }
        } catch (_: Exception) {
        }
        return null
    }
}
