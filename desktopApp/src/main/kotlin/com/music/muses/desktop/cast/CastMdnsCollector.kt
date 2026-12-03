package com.music.muses.desktop.cast

/**
 * Joins the PTR, SRV, TXT and A records that arrive in separate pieces (often in separate packets)
 * into [CastDevice]s, and says why a half-finished or rejected one is not listed. No network and no
 * threads: one caller feeds it packets. Used by the raw mDNS scanner and by the tests.
 */
internal class CastMdnsCollector(private val diagnostics: CastDiagnostics) {

    private val serviceKey: String = CastDeviceParser.SERVICE_TYPE.removeSuffix(".").lowercase()
    private val suffix: String = ".$serviceKey"

    private val instanceNames: MutableMap<String, String> = LinkedHashMap()
    private val srvTarget: MutableMap<String, String> = HashMap()
    private val srvPort: MutableMap<String, Int> = HashMap()
    private val txtByInstance: MutableMap<String, Map<String, String>> = HashMap()
    private val ipv4ByHost: MutableMap<String, String> = HashMap()
    private val ipv6Hosts: MutableSet<String> = HashSet()
    private val sourceByInstance: MutableMap<String, String> = HashMap()
    private val lastAsked: MutableMap<String, Long> = HashMap()
    private val askCount: MutableMap<String, Int> = HashMap()
    private val built: MutableMap<String, CastDevice> = LinkedHashMap()
    private var changedFlag: Boolean = false

    /** True when the list from [devices] changed since the last call. */
    fun takeChanged(): Boolean {
        val result: Boolean = changedFlag
        changedFlag = false
        return result
    }

    fun devices(): List<CastDevice> = built.values.sortedBy { it.name.lowercase() }

    /**
     * Feeds one response. [sourceIp] is the sender's IPv4 address, used as the device address when
     * the response carried no A record. Returns true when the packet had any Cast service record.
     */
    fun accept(message: MdnsMessage, sourceIp: String?): Boolean {
        var castRelated = false
        val touched: MutableSet<String> = LinkedHashSet()
        for (record in message.records) {
            val ownerKey: String = record.name.lowercase()
            if (record.type == MdnsPacket.TYPE_PTR && ownerKey == serviceKey) {
                castRelated = true
                val target: String = record.target.orEmpty()
                val targetKey: String = target.lowercase()
                if (target.isNotEmpty() && targetKey.endsWith(suffix)) {
                    if (record.ttl == 0L) {
                        diagnostics.lineOnce("mDNS goodbye: $target")
                        removeInstance(targetKey)
                    } else {
                        instanceNames[targetKey] = target
                        touched.add(targetKey)
                        diagnostics.lineOnce("mDNS PTR: $target")
                    }
                }
            } else if (record.type == MdnsPacket.TYPE_SRV && ownerKey.endsWith(suffix)) {
                castRelated = true
                srvTarget[ownerKey] = record.target.orEmpty()
                srvPort[ownerKey] = record.port
                if (!instanceNames.containsKey(ownerKey)) instanceNames[ownerKey] = record.name
                touched.add(ownerKey)
                diagnostics.lineOnce("mDNS SRV: " + record.name + " -> " + record.target + ":" + record.port)
            } else if (record.type == MdnsPacket.TYPE_TXT && ownerKey.endsWith(suffix)) {
                castRelated = true
                txtByInstance[ownerKey] = record.txt
                if (!instanceNames.containsKey(ownerKey)) instanceNames[ownerKey] = record.name
                touched.add(ownerKey)
                diagnostics.lineOnce("mDNS TXT: " + record.name + " keys=" + record.txt.keys.joinToString(","))
            } else if (record.type == MdnsPacket.TYPE_A) {
                val text: String = record.address.orEmpty()
                if (text.isNotEmpty()) ipv4ByHost[ownerKey] = text
            } else if (record.type == MdnsPacket.TYPE_AAAA) {
                ipv6Hosts.add(ownerKey)
            }
        }
        if (sourceIp != null && CastDeviceParser.isPrivateIpv4(sourceIp)) {
            for (key in touched) sourceByInstance[key] = sourceIp
        }
        // An A record can finish a device that an earlier packet started, so try all of them.
        for (key in ArrayList(instanceNames.keys)) tryBuild(key)
        return castRelated
    }

    /**
     * Questions for devices that are known but unfinished (no SRV, TXT or address yet), at most
     * every 1.5 seconds and five times per device.
     */
    fun pendingQuestions(nowMs: Long): List<MdnsQuestion> {
        val questions: MutableList<MdnsQuestion> = ArrayList()
        for (entry in instanceNames.entries) {
            val key: String = entry.key
            val full: String = entry.value
            if (built.containsKey(key)) continue
            val last: Long = lastAsked[key] ?: 0L
            val count: Int = askCount[key] ?: 0
            if (count >= 5 || nowMs - last < 1500L) continue
            val needSrv: Boolean = !srvTarget.containsKey(key)
            val needTxt: Boolean = !txtByInstance.containsKey(key)
            val target: String? = srvTarget[key]
            val needAddress: Boolean = target != null && !ipv4ByHost.containsKey(target.lowercase())
            if (!needSrv && !needTxt && !needAddress) continue
            if (needSrv) questions.add(MdnsQuestion(full, MdnsPacket.TYPE_SRV))
            if (needTxt) questions.add(MdnsQuestion(full, MdnsPacket.TYPE_TXT))
            if (needAddress && target != null) questions.add(MdnsQuestion(target, MdnsPacket.TYPE_A))
            lastAsked[key] = nowMs
            askCount[key] = count + 1
            diagnostics.line("mDNS: asking again for the missing parts of $full")
        }
        return questions
    }

    private fun removeInstance(key: String) {
        instanceNames.remove(key)
        srvTarget.remove(key)
        srvPort.remove(key)
        txtByInstance.remove(key)
        sourceByInstance.remove(key)
        if (built.remove(key) != null) changedFlag = true
    }

    private fun tryBuild(key: String) {
        val full: String = instanceNames[key] ?: return
        val target: String = srvTarget[key] ?: return
        val port: Int = srvPort[key] ?: return
        val instanceName: String = full.substring(0, full.length - suffix.length)
        val txt: Map<String, String> = txtByInstance[key] ?: emptyMap()
        var host: String? = ipv4ByHost[target.lowercase()]
        var hostSource = "A record"
        if (host == null) {
            host = sourceByInstance[key]
            hostSource = "packet source"
            if (host == null && ipv6Hosts.contains(target.lowercase())) {
                diagnostics.lineOnce("mDNS: $instanceName resolved only to IPv6 (host $target); no IPv4 to use")
                return
            }
        }
        val reason: String? = CastDeviceParser.rejectReason(instanceName, host, port, txt)
        if (reason != null) {
            if (diagnostics.rejectedOnce("mDNS rejected $instanceName: $reason (host=$host, port=$port)")) {
                diagnostics.refreshSummary()
            }
            return
        }
        val device: CastDevice = CastDeviceParser.parse(instanceName, host, port, txt) ?: return
        if (built[key] != device) {
            built[key] = device
            changedFlag = true
            diagnostics.line("mDNS device: " + device.name + " at " + device.host + ":" + device.port + " (address from " + hostSource + ")")
        }
    }
}
