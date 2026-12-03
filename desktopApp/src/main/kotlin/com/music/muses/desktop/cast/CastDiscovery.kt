package com.music.muses.desktop.cast

import java.net.InetAddress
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
        if (rejectReason(instanceName, host, port, txt) != null) return null
        val address: String = host?.trim().orEmpty()
        val id: String = txt["id"]?.trim()?.takeIf(String::isNotEmpty)
            ?: instanceName.trim().takeIf(String::isNotEmpty)
            ?: return null
        val name: String = txt["fn"]?.trim()?.takeIf(String::isNotEmpty)
            ?: instanceName.trim().takeIf(String::isNotEmpty)
            ?: id
        val model: String = txt["md"]?.trim().orEmpty()
        return CastDevice(id = id, name = name, model = model, host = address, port = port)
    }

    /**
     * Why [parse] would refuse these values, in words, or null when they are fine. The same rules as
     * [parse]; used so the picker's diagnostics can say what was wrong with a device.
     */
    fun rejectReason(instanceName: String, host: String?, port: Int, txt: Map<String, String>): String? {
        val address: String = host?.trim().orEmpty()
        if (address.isEmpty()) return "no address"
        if (!isPrivateIpv4(address)) return "address $address is not a private IPv4 address"
        if (port !in 1..65535) return "port $port is out of range"
        val hasId: Boolean = txt["id"]?.trim()?.isNotEmpty() == true
        val hasName: Boolean = instanceName.trim().isNotEmpty()
        if (!hasId && !hasName) return "no id and no name"
        return null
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

/**
 * JmDNS-backed discovery. All blocking JmDNS calls run on one private thread.
 *
 * Every step is written to [diagnostics]: the adapters tried, whether each `JmDNS.create` worked
 * (and how long it took), every service event, and why a device was not listed. JmDNS's own log
 * output is silenced by the app's slf4j-nop, so without these lines a failure is invisible.
 */
class JmdnsCastDiscovery(
    private val diagnostics: CastDiagnostics = CastDiagnostics(),
    private val adapterSource: () -> List<CastAdapter> = { CastNetworks.list(diagnostics) },
) : CastDiscovery {

    private val state: MutableStateFlow<List<CastDevice>> = MutableStateFlow(emptyList())
    override val devices: StateFlow<List<CastDevice>> get() = state

    private val lock = Any()
    private var wanted: Boolean = false
    private val found: MutableMap<String, CastDevice> = LinkedHashMap()
    private val instances: MutableList<JmDNS> = ArrayList()
    private val listeners: MutableList<ServiceListener> = ArrayList()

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

    private fun makeListener(instance: JmDNS, adapterText: String): ServiceListener {
        return object : ServiceListener {
            override fun serviceAdded(event: ServiceEvent) {
                diagnostics.jmdnsEvents.incrementAndGet()
                diagnostics.refreshSummary()
                diagnostics.lineOnce("JmDNS[" + adapterText + "] serviceAdded: " + event.name + " (" + event.type + ")")
                // The first sighting has no address or TXT yet; ask for them. If JmDNS already has them, use them.
                try {
                    handleInfo(event.name, event.info, "serviceAdded", adapterText)
                    instance.requestServiceInfo(event.type, event.name, true)
                } catch (e: Exception) {
                    diagnostics.line("JmDNS[" + adapterText + "] requestServiceInfo failed: " + e.javaClass.simpleName + " " + e.message)
                }
            }

            override fun serviceRemoved(event: ServiceEvent) {
                diagnostics.jmdnsEvents.incrementAndGet()
                diagnostics.refreshSummary()
                diagnostics.lineOnce("JmDNS[" + adapterText + "] serviceRemoved: " + event.name)
                synchronized(lock) {
                    if (found.remove(event.name) != null) publish()
                }
            }

            override fun serviceResolved(event: ServiceEvent) {
                diagnostics.jmdnsEvents.incrementAndGet()
                diagnostics.refreshSummary()
                diagnostics.lineOnce("JmDNS[" + adapterText + "] serviceResolved: " + event.name)
                handleInfo(event.name, event.info, "serviceResolved", adapterText)
            }
        }
    }

    /** Turns what JmDNS knows about one service into a device, or writes down why not. */
    private fun handleInfo(name: String, info: javax.jmdns.ServiceInfo?, eventName: String, adapterText: String) {
        if (info == null) {
            diagnostics.lineOnce("JmDNS[" + adapterText + "] " + eventName + " for " + name + ": event.info is null")
            return
        }
        val txt: MutableMap<String, String> = HashMap()
        for (key in listOf("id", "fn", "md")) {
            val value: String? = info.getPropertyString(key)
            if (value != null) txt[key] = value
        }
        var host: String? = null
        val all: Array<String> = info.hostAddresses
        for (candidate in info.inet4Addresses) {
            val text: String = candidate.hostAddress.orEmpty()
            if (CastDeviceParser.isPrivateIpv4(text)) {
                host = text
                break
            }
        }
        if (host == null) {
            diagnostics.lineOnce(
                "JmDNS[" + adapterText + "] " + eventName + " " + name + ": no private IPv4 yet (addresses=" +
                    all.joinToString(",") + ", port=" + info.port + ")",
            )
            return
        }
        val reason: String? = CastDeviceParser.rejectReason(name, host, info.port, txt)
        if (reason != null) {
            if (diagnostics.rejectedOnce("JmDNS rejected " + name + ": " + reason + " (host=" + host + ", port=" + info.port + ")")) {
                diagnostics.refreshSummary()
            }
            return
        }
        val device: CastDevice = CastDeviceParser.parse(name, host, info.port, txt) ?: return
        synchronized(lock) {
            if (!wanted) return
            if (found[name] != device) {
                found[name] = device
                diagnostics.line("JmDNS device: " + device.name + " at " + device.host + ":" + device.port)
                publish()
            }
        }
    }

    private fun open() {
        synchronized(lock) { if (!wanted) return }
        // One JmDNS per usable network adapter: a PC often has several (Wi-Fi, VM, virtual audio,
        // VPN) and listening on only the wrong one finds nothing.
        val adapters: List<CastAdapter> = adapterSource()
        val preferred: MutableList<CastAdapter> = ArrayList()
        for (adapter in adapters) {
            if (!adapter.virtual || adapter.defaultRoute) preferred.add(adapter)
        }
        val source: List<CastAdapter> = if (preferred.isEmpty()) adapters else preferred
        val chosen: List<CastAdapter> = if (source.size > MAX_INSTANCES) ArrayList(source.subList(0, MAX_INSTANCES)) else source
        if (chosen.isEmpty()) {
            diagnostics.line("JmDNS: no usable adapter, letting JmDNS pick its own default")
            createOne(null, "default")
        }
        for (adapter in chosen) {
            createOne(adapter.address, adapter.address.hostAddress.orEmpty())
        }
        // stop() may have run while JmDNS was starting.
        val stillWanted: Boolean = synchronized(lock) { wanted }
        if (!stillWanted) close()
    }

    private fun createOne(address: InetAddress?, adapterText: String) {
        val startedAt: Long = System.currentTimeMillis()
        try {
            // The two-argument create names the host itself; JmDNS.create(address) would do a reverse DNS lookup first.
            val instance: JmDNS = if (address != null) JmDNS.create(address, "muses-cast") else JmDNS.create()
            val serviceListener: ServiceListener = makeListener(instance, adapterText)
            instance.addServiceListener(CastDeviceParser.SERVICE_TYPE, serviceListener)
            synchronized(lock) {
                instances.add(instance)
                listeners.add(serviceListener)
            }
            diagnostics.jmdnsStarted.incrementAndGet()
            diagnostics.line("JmDNS[" + adapterText + "] create OK in " + (System.currentTimeMillis() - startedAt) + " ms, listening for " + CastDeviceParser.SERVICE_TYPE)
        } catch (e: Exception) {
            diagnostics.jmdnsFailed.incrementAndGet()
            diagnostics.line("JmDNS[" + adapterText + "] create FAILED after " + (System.currentTimeMillis() - startedAt) + " ms: " + e.javaClass.simpleName + " " + e.message)
        } finally {
            diagnostics.refreshSummary()
        }
    }

    private fun close() {
        val toClose: MutableList<JmDNS> = ArrayList()
        val toUnregister: MutableList<ServiceListener> = ArrayList()
        synchronized(lock) {
            if (wanted) return
            toClose.addAll(instances)
            toUnregister.addAll(listeners)
            instances.clear()
            listeners.clear()
            found.clear()
            publish()
        }
        for (index in toClose.indices) {
            try {
                toClose[index].removeServiceListener(CastDeviceParser.SERVICE_TYPE, toUnregister[index])
            } catch (_: Exception) {
            }
            try {
                toClose[index].close()
            } catch (_: Exception) {
            }
        }
    }

    /** Call with [lock] held. */
    private fun publish() {
        state.value = found.values.sortedBy { it.name.lowercase() }
    }

    private companion object {
        const val MAX_INSTANCES: Int = 4
    }
}
