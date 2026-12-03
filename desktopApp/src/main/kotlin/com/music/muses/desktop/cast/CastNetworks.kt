package com.music.muses.desktop.cast

import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.Enumeration

/** One network adapter with one private IPv4 address that Cast discovery can listen on. */
class CastAdapter(
    val nic: NetworkInterface,
    val address: Inet4Address,
    val label: String,
    val virtual: Boolean,
    val defaultRoute: Boolean,
)

/** Finds the adapters to use, and writes down what it decided about every adapter. */
object CastNetworks {

    private val VIRTUAL_MARKERS: List<String> = listOf(
        "vethernet", "virtualbox", "vmware", "hyper-v", "wsl", "docker", "voicemeeter", "vb-audio",
        "vpn", "tap-windows", "wireguard", "tailscale", "zerotier", "bluetooth", "loopback",
        "teredo", "isatap", "npcap", "wan miniport", "virtual",
    )

    /**
     * Every up, non-loopback adapter that has a private IPv4 address. Order: the adapter Windows
     * uses to reach the internet first, then adapters that do not look virtual, then the virtual
     * ones. Virtual adapters are listed (not dropped) because a name match can be wrong.
     */
    fun list(diagnostics: CastDiagnostics): List<CastAdapter> {
        val defaultText: String? = defaultRouteAddress(diagnostics)
        val defaults: MutableList<CastAdapter> = ArrayList()
        val real: MutableList<CastAdapter> = ArrayList()
        val virtualOnes: MutableList<CastAdapter> = ArrayList()

        var interfaces: Enumeration<NetworkInterface>? = null
        try {
            interfaces = NetworkInterface.getNetworkInterfaces()
        } catch (e: Exception) {
            diagnostics.line("adapters: cannot list network interfaces: " + e.javaClass.simpleName + " " + e.message)
        }
        if (interfaces == null) {
            diagnostics.line("adapters: the OS reported no network interfaces")
            return emptyList()
        }

        for (nic in interfaces) {
            val name: String = nic.name.orEmpty()
            val display: String = nic.displayName.orEmpty()
            var up = false
            var multicast = false
            var loopback = false
            try {
                up = nic.isUp
                multicast = nic.supportsMulticast()
                loopback = nic.isLoopback
            } catch (_: Exception) {
            }
            val lowered: String = (display + " " + name).lowercase()
            val virtual: Boolean = VIRTUAL_MARKERS.any { marker: String -> lowered.contains(marker) }
            val addressTexts: MutableList<String> = ArrayList()
            val privateV4: MutableList<Inet4Address> = ArrayList()
            for (address in nic.inetAddresses) {
                addressTexts.add(address.hostAddress.orEmpty())
                if (address is Inet4Address && CastDeviceParser.isPrivateIpv4(address.hostAddress.orEmpty())) {
                    privateV4.add(address)
                }
            }
            val decision: String = when {
                !up -> "skipped: down"
                loopback -> "skipped: loopback"
                privateV4.isEmpty() -> "skipped: no private IPv4 address"
                else -> "usable"
            }
            diagnostics.line(
                "adapter " + display + " [" + name + "] up=" + up + " multicast=" + multicast +
                    " virtual-looking=" + virtual + " addresses=" + addressTexts.joinToString(",") + " -> " + decision,
            )
            if (decision != "usable") continue
            for (v4 in privateV4) {
                val isDefault: Boolean = defaultText != null && v4.hostAddress == defaultText
                val adapter = CastAdapter(nic, v4, "$display [$name]", virtual, isDefault)
                if (isDefault) defaults.add(adapter) else if (virtual) virtualOnes.add(adapter) else real.add(adapter)
            }
        }
        val result: MutableList<CastAdapter> = ArrayList()
        result.addAll(defaults)
        result.addAll(real)
        result.addAll(virtualOnes)
        diagnostics.adaptersFound.set(result.size)
        diagnostics.line("adapters: " + result.size + " usable, order = " + result.joinToString(" > ") { it.address.hostAddress.orEmpty() })
        diagnostics.refreshSummary()
        return result
    }

    /** The local address the OS would use to reach the internet. A UDP connect sends nothing. */
    private fun defaultRouteAddress(diagnostics: CastDiagnostics): String? {
        var found: String? = null
        try {
            val socket = DatagramSocket()
            try {
                socket.connect(InetAddress.getByName("8.8.8.8"), 53)
                val local: InetAddress? = socket.localAddress
                found = local?.hostAddress
            } finally {
                socket.close()
            }
            diagnostics.line("adapters: default route uses " + found)
        } catch (e: Exception) {
            diagnostics.line("adapters: no default route (" + e.javaClass.simpleName + " " + e.message + ")")
        }
        return found
    }
}
