package com.music.muses.desktop

/*
 * HANDOFF H8: one button for the most common reason a phone cannot find the laptop: Windows Firewall
 * is silently blocking the inbound connection (the "allow access" prompt was dismissed, or the Wi-Fi
 * is classed as a Public network). It asks Windows for permission (the usual UAC prompt) and adds two
 * inbound rules for exactly the ports the handoff uses, nothing else:
 *   TCP 47631-47638 (the link) and UDP 47632 (the phone's search for the laptop).
 * "Private" limits the rules to networks Windows calls Private (home Wi-Fi). "Everywhere" also covers
 * networks Windows calls Public, for a home Wi-Fi that Windows has wrongly labelled Public; it is safe
 * only because the listener answers private addresses alone and needs the pairing secret for anything
 * but the computer's name. Nothing here runs unless the button is pressed.
 */
internal object DesktopHandoffFirewall {

    fun isWindows(): Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("windows")

    /** Opens the Windows permission prompt and adds the rules. Returns false when this is not Windows. */
    fun allow(everywhere: Boolean): Boolean {
        if (!isWindows()) return false
        val profile = if (everywhere) "private,public,domain" else "private"
        val tcp = "netsh advfirewall firewall add rule name=MusesHandoffTcp dir=in action=allow protocol=TCP localport=${DesktopHandoffRuntime.DEFAULT_PORT}-${DesktopHandoffRuntime.DEFAULT_PORT + 7} profile=$profile"
        val udp = "netsh advfirewall firewall add rule name=MusesHandoffUdp dir=in action=allow protocol=UDP localport=${DesktopHandoffRuntime.DISCOVERY_PORT} profile=$profile"
        val drop = "netsh advfirewall firewall delete rule name=MusesHandoffTcp & netsh advfirewall firewall delete rule name=MusesHandoffUdp"
        // cmd runs the four commands in one elevated window that closes by itself.
        val script = "Start-Process -FilePath cmd.exe -Verb RunAs -WindowStyle Hidden -ArgumentList '/c $drop & $tcp & $udp'"
        return runCatching {
            ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command", script)
                .redirectErrorStream(true)
                .start()
            true
        }.getOrDefault(false)
    }
}
