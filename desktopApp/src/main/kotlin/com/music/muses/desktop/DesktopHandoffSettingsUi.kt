package com.music.muses.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/*
 * HANDOFF H4: the "Cross-device sync (experimental)" rows of Settings > Experimental. Same row
 * pattern as the earbuds rows: the caller supplies the search filter and the toggle row.
 */

@Composable
internal fun DesktopHandoffSettingsRows(
    rowVisible: @Composable (title: String, subtitle: String) -> Boolean,
    toggle: @Composable (title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) -> Unit,
) {
    val enabled by DesktopHandoffSettings.enabled.collectAsState()

    toggle(
        "Cross-device sync (experimental)",
        "Continue what is playing on your phone here, at the same second. Needs the separate Muses Handler app on " +
            "your Android phone, on the same Wi-Fi. Off by default: nothing listens on the network until you turn this on.",
        enabled,
        DesktopHandoffSettings::setEnabled,
    )

    if (!enabled) return

    // A code nobody used stops working after five minutes; a new one replaces it.
    LaunchedEffect(Unit) {
        while (true) {
            DesktopHandoffRuntime.rotateIfExpired()
            delay(10_000)
        }
    }

    val status by DesktopHandoffRuntime.status.collectAsState()
    val code by DesktopHandoffRuntime.pairingCode.collectAsState()
    val latest by DesktopHandoffRuntime.latest.collectAsState()
    val devices by DesktopHandoffSettings.devices.collectAsState()
    val pausePhone by DesktopHandoffSettings.pausePhone.collectAsState()
    val contact by DesktopHandoffRuntime.contact.collectAsState()
    val discoveryOn by DesktopHandoffRuntime.discoveryOn.collectAsState()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_000)
            now = System.currentTimeMillis()
        }
    }

    if (rowVisible("Handoff status", "Listening for the Muses Handler app")) {
        HandoffInfoBlock("Handoff status", statusLine(status, latest)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { DesktopHandoffRuntime.requestContinue() }) { Text("Continue from phone now") }
            }
        }
    }

    if (rowVisible("Phone can't find this computer", "Windows Firewall, phone contact")) {
        HandoffInfoBlock("Is the phone reaching this computer?", contactLine(contact, discoveryOn, now)) {
            if (DesktopHandoffFirewall.isWindows()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { DesktopHandoffFirewall.allow(everywhere = false) }) { Text("Allow through Windows Firewall") }
                    OutlinedButton(onClick = { DesktopHandoffFirewall.allow(everywhere = true) }) { Text("Allow on all networks") }
                }
            }
        }
    }

    if (rowVisible("Pairing code", "Type this code into the Muses Handler app")) {
        HandoffInfoBlock(
            "Pairing code: $code",
            "Open Muses Handler on the phone and type this code, at home. It works once, for five minutes. Nothing else can pair. " +
                if (devices.isEmpty()) "No phone is paired yet." else "Paired: ${devices.joinToString { it.name }}.",
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { DesktopHandoffRuntime.newPairingCode() }) { Text("New code") }
                if (devices.isNotEmpty()) {
                    OutlinedButton(onClick = { DesktopHandoffRuntime.forgetAllPhones() }) { Text("Forget all phones") }
                }
            }
        }
    }

    toggle(
        "Pause the phone after handoff",
        "When this computer has picked the song up, ask the phone to pause so it does not play twice.",
        pausePhone,
        DesktopHandoffSettings::setPausePhone,
    )
}

private fun contactLine(contact: HandoffContact, discoveryOn: Boolean, now: Long): String {
    val ago = if (contact.lastAt == 0L) "" else " Last contact: ${contact.lastFrom}, ${((now - contact.lastAt) / 1000).coerceAtLeast(0)} s ago."
    val parts = ArrayList<String>()
    if (contact.oldSearchesHeard > 0) {
        parts.add("A phone with the OLD Muses Handler app is searching for this computer. Install the new Muses Handler on the phone.")
    }
    when {
        contact.searchesHeard == 0 && contact.requestsHeard == 0 && contact.oldSearchesHeard == 0 ->
            parts.add("Nothing from a phone has reached this computer yet. If the phone says it cannot find the laptop: press Allow through Windows Firewall, make sure both are on the same Wi-Fi (not a guest network), and that the phone has the new Muses Handler.")
        else -> parts.add("Heard ${contact.searchesHeard} search(es) and ${contact.requestsHeard} request(s) from phones.$ago")
    }
    if (!discoveryOn) parts.add("The phone's search listener (UDP ${DesktopHandoffRuntime.DISCOVERY_PORT}) is not running, so the phone may need this computer's address typed in.")
    return parts.joinToString(" ")
}

private fun statusLine(status: HandoffStatus, latest: HandoffSnapshot?): String {
    val listening = when (status) {
        is HandoffStatus.Off -> return "Off."
        is HandoffStatus.Failed -> return status.message
        is HandoffStatus.Listening -> {
            val where = status.addresses.takeIf { it.isNotEmpty() }?.joinToString(" or ") { "$it:${status.port}" } ?: "port ${status.port}"
            "Listening on $where."
        }
    }
    val phone = when {
        latest == null -> "No phone has reported yet."
        !latest.hasTrack -> "${latest.deviceName}: nothing playing."
        else -> "${latest.deviceName}: ${if (latest.playing) "playing" else "paused"} ${latest.title}" +
            if (latest.artist.isBlank()) "" else " by ${latest.artist}"
    }
    return "$listening $phone"
}

@Composable
private fun HandoffInfoBlock(
    title: String,
    text: String,
    content: @Composable () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(text, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        content()
    }
}
