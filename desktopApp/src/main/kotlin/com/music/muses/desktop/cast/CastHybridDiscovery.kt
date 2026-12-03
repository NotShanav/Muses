package com.music.muses.desktop.cast

import java.util.concurrent.Executors
import java.util.concurrent.ExecutorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * What the picker uses: JmDNS and the hand-written mDNS scanner side by side, their devices merged.
 * Either one finding a device is enough, and the shared [diagnostics] say what each one did.
 *
 * Both are given the same adapter list (read once per [start]) so the adapters are described once.
 */
class HybridCastDiscovery : CastDiscovery {

    /** Shown in the picker; also written to a log file. */
    val diagnostics: CastDiagnostics = CastDiagnostics()

    private val adapterLock = Any()
    private var adapterSnapshot: List<CastAdapter>? = null

    private val jmdns: JmdnsCastDiscovery = JmdnsCastDiscovery(diagnostics, adapterSource = { sharedAdapters() })
    private val raw: RawMdnsCastDiscovery = RawMdnsCastDiscovery(diagnostics, adapterSource = { sharedAdapters() })

    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val devices: StateFlow<List<CastDevice>> = combine(jmdns.devices, raw.devices) { first: List<CastDevice>, second: List<CastDevice> ->
        merge(first, second)
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    // Listing adapters touches the OS, so start() hands it to a worker and returns at once.
    private val starter: ExecutorService = Executors.newSingleThreadExecutor { task ->
        Thread(task, "muses-cast-start").also { it.isDaemon = true }
    }

    private val stateLock = Any()
    private var running: Boolean = false

    override fun start() {
        synchronized(stateLock) {
            if (running) return
            running = true
        }
        synchronized(adapterLock) { adapterSnapshot = null }
        diagnostics.clear()
        diagnostics.line(
            "Cast discovery start: " + System.getProperty("os.name") + " " + System.getProperty("os.version") +
                ", Java " + System.getProperty("java.version") +
                ", java.net.preferIPv4Stack=" + System.getProperty("java.net.preferIPv4Stack") +
                ", JmDNS 3.5.9, log file " + diagnostics.logFile.absolutePath,
        )
        // Not a blocking call: both start() only queue work. The adapter list is read on their own threads.
        starter.execute {
            jmdns.start()
            raw.start()
        }
    }

    override fun stop() {
        synchronized(stateLock) {
            if (!running) return
            running = false
        }
        starter.execute {
            jmdns.stop()
            raw.stop()
        }
    }

    private fun sharedAdapters(): List<CastAdapter> {
        synchronized(adapterLock) {
            val existing: List<CastAdapter>? = adapterSnapshot
            if (existing != null) return existing
            val fresh: List<CastAdapter> = CastNetworks.list(diagnostics)
            adapterSnapshot = fresh
            return fresh
        }
    }

    /** Same address and port means the same device; the first list wins. Ids stay unique for the list in the UI. */
    private fun merge(first: List<CastDevice>, second: List<CastDevice>): List<CastDevice> {
        val byEndpoint: MutableMap<String, CastDevice> = LinkedHashMap()
        for (device in first) byEndpoint[device.host + ":" + device.port] = device
        for (device in second) {
            val key: String = device.host + ":" + device.port
            if (!byEndpoint.containsKey(key)) byEndpoint[key] = device
        }
        val usedIds: MutableSet<String> = HashSet()
        val result: MutableList<CastDevice> = ArrayList()
        for (device in byEndpoint.values) {
            if (usedIds.add(device.id)) result.add(device)
        }
        return result.sortedBy { it.name.lowercase() }
    }
}
