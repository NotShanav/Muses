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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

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

    val status by DesktopHandoffRuntime.status.collectAsState()
    val code by DesktopHandoffRuntime.pairingCode.collectAsState()
    val latest by DesktopHandoffRuntime.latest.collectAsState()
    val devices by DesktopHandoffSettings.devices.collectAsState()
    val pausePhone by DesktopHandoffSettings.pausePhone.collectAsState()

    if (rowVisible("Handoff status", "Listening for the Muses Handler app")) {
        HandoffInfoBlock("Handoff status", statusLine(status, latest)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { DesktopHandoffRuntime.requestContinue() }) { Text("Continue from phone now") }
            }
        }
    }

    if (rowVisible("Pairing code", "Type this code into the Muses Handler app")) {
        HandoffInfoBlock(
            "Pairing code: $code",
            "Open Muses Handler on the phone and type this code. It works once, then a new one is made. " +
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

private fun statusLine(status: HandoffStatus, latest: HandoffSnapshot?): String {
    val listening = when (status) {
        is HandoffStatus.Off -> return "Off."
        is HandoffStatus.Failed -> return status.message
        is HandoffStatus.Listening -> {
            val where = status.addresses.firstOrNull()?.let { "$it:${status.port}" } ?: "port ${status.port}"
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
