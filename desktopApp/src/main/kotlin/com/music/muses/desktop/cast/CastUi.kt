package com.music.muses.desktop.cast

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.muses.desktop.DesktopAccent
import com.music.muses.desktop.DesktopPersistence
import com.music.muses.desktop.DesktopPlaybackEngine
import com.music.muses.desktop.DesktopPlayerHost
import com.music.muses.desktop.DesktopSecondary
import com.music.muses.ui.player.CastUi
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the picker says when no device has been found. */
internal const val CAST_EMPTY_TEXT: String =
    "Same Wi-Fi, no VPN, and allow Muses on private networks in Windows Firewall"

/** The one switch for casting (Settings > Experimental). Off by default; off hides every cast control. */
internal object DesktopCastSettings {
    private const val KEY_ENABLED: String = "cast_enabled"
    private val persistence: DesktopPersistence = DesktopPersistence()
    private val flow: MutableStateFlow<Boolean> = MutableStateFlow(persistence.boolean(KEY_ENABLED, false))

    val enabled: StateFlow<Boolean> get() = flow

    /** Turning it off while casting stops the cast first, so the music comes back to this PC. */
    fun setEnabled(value: Boolean) {
        persistence.saveBoolean(KEY_ENABLED, value)
        flow.value = value
        if (!value) DesktopCastHub.stop()
    }
}

/**
 * Holds the discovery and the controller for the whole app. The controller is built once, when the
 * window has its playback engine ([bind]); discovery only runs while a picker is open.
 */
internal object DesktopCastHub {
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // JmDNS plus a hand-written mDNS scanner, with diagnostics (see HybridCastDiscovery).
    val discovery: HybridCastDiscovery by lazy { HybridCastDiscovery() }

    @Volatile private var controller: CastController? = null
    @Volatile private var boundEngine: DesktopPlaybackEngine? = null

    private val statusFlow: MutableStateFlow<CastControllerState> = MutableStateFlow(CastControllerState())
    val status: StateFlow<CastControllerState> get() = statusFlow

    /** What the shared player's output drawer needs: hidden when the switch is off. */
    val castUi: StateFlow<CastUi> = combine(DesktopCastSettings.enabled, statusFlow) { on: Boolean, s: CastControllerState ->
        CastUi(supported = on, connectedName = if (s.casting) s.device?.name else null, connecting = s.connecting)
    }.stateIn(scope, SharingStarted.Eagerly, CastUi())

    /** Safe to call every time the window is composed; it acts once per engine. */
    @Synchronized
    fun bind(engine: DesktopPlaybackEngine) {
        if (boundEngine === engine) return
        controller?.stopCasting()
        val fresh: CastController = createCastController(engine, scope)
        controller = fresh
        boundEngine = engine
        scope.launch { fresh.status.collect { statusFlow.value = it } }
        // A problem is also said once as a short message, so it is seen with the picker closed.
        scope.launch {
            fresh.status.map { it.lastError }.distinctUntilChanged().filterNotNull().collect { text: String ->
                DesktopPlayerHost.showMessage(text)
            }
        }
    }

    @Volatile private var pickerIsOpen: Boolean = false
    private var warmJob: Job? = null

    /**
     * Starts searching a little before the picker opens (the menu that leads to it just opened), so the
     * device is often already listed when the picker appears. Stops by itself after 30 seconds unless
     * the picker is open by then.
     */
    @Synchronized
    fun warmUp() {
        if (!DesktopCastSettings.enabled.value || pickerIsOpen) return
        discovery.start()
        warmJob?.cancel()
        warmJob = scope.launch {
            delay(30_000L)
            if (!pickerIsOpen) discovery.stop()
        }
    }

    @Synchronized
    fun pickerOpened() {
        pickerIsOpen = true
        warmJob?.cancel()
        discovery.start() // does nothing if the warm-up already started it
    }

    @Synchronized
    fun pickerClosed() {
        pickerIsOpen = false
        warmJob?.cancel()
        discovery.stop()
    }

    fun start(device: CastDevice) {
        controller?.startCasting(device)
    }

    fun stop() {
        controller?.stopCasting()
    }
}

/** The settings rows for the group "Cast (experimental)". [toggle] is the settings screen's own switch row. */
@Composable
internal fun DesktopCastSettingsRows(
    toggle: @Composable (title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) -> Unit,
) {
    val enabled: Boolean by DesktopCastSettings.enabled.collectAsState()
    toggle(
        "Cast to devices (experimental)",
        "Play on a Chromecast or Google speaker on the same Wi-Fi. Adds a Cast option to the player's output list and " +
            "the mini-player menu. While casting, this PC serves the audio on your local network only, to that one device. " +
            "Off by default: nothing is shared or searched for until you turn this on.",
        enabled,
        DesktopCastSettings::setEnabled,
    )
}

/** The mini-player menu entry. Draws nothing while casting is switched off. */
@Composable
internal fun DesktopCastMenuItem(onOpen: () -> Unit) {
    val enabled: Boolean by DesktopCastSettings.enabled.collectAsState()
    if (!enabled) return
    val status: CastControllerState by DesktopCastHub.status.collectAsState()
    val casting: Boolean = status.casting
    LaunchedEffect(Unit) { DesktopCastHub.warmUp() }
    DropdownMenuItem(
        text = { Text(if (casting) "Casting to ${status.device?.name ?: "device"}" else "Cast to device…") },
        leadingIcon = {
            Icon(
                imageVector = if (casting) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                contentDescription = null,
                tint = if (casting) DesktopAccent else DesktopSecondary,
                modifier = Modifier.size(20.dp),
            )
        },
        onClick = onOpen,
    )
}

/**
 * The device picker: devices found on the network (name and model), a scanning indicator, the empty
 * state, the device being cast to, "Stop casting" and the last error. Searching runs only while this
 * is on screen.
 */
@Composable
internal fun CastPickerDialog(onDismiss: () -> Unit) {
    DisposableEffect(Unit) {
        DesktopCastHub.pickerOpened()
        onDispose { DesktopCastHub.pickerClosed() }
    }
    val devices: List<CastDevice> by DesktopCastHub.discovery.devices.collectAsState()
    val status: CastControllerState by DesktopCastHub.status.collectAsState()
    val diagnostics: CastDiagnostics = DesktopCastHub.discovery.diagnostics
    val diagnosticSummary: String by diagnostics.summary.collectAsState()
    val diagnosticLines: List<String> by diagnostics.lines.collectAsState()
    var showDetails: Boolean by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cast to a device") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val error: String? = status.lastError
                if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (status.casting) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CastConnected, contentDescription = null, tint = DesktopAccent, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Casting to ${status.device?.name ?: "device"}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { DesktopCastHub.stop() }) { Text("Stop casting") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (status.connecting) "Connecting…" else "Devices on this network",
                        style = MaterialTheme.typography.labelMedium,
                        color = DesktopSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = DesktopSecondary)
                }
                if (devices.isEmpty()) {
                    Text(CAST_EMPTY_TEXT, style = MaterialTheme.typography.bodySmall, color = DesktopSecondary)
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                        items(devices, key = { it.id }) { device: CastDevice ->
                            val current: Boolean = status.casting && status.device?.id == device.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !current && !status.connecting) {
                                        DesktopCastHub.start(device)
                                        onDismiss()
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (current) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                                    contentDescription = null,
                                    tint = if (current) DesktopAccent else DesktopSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(device.name, style = MaterialTheme.typography.bodyMedium)
                                    if (device.model.isNotBlank()) {
                                        Text(device.model, style = MaterialTheme.typography.bodySmall, color = DesktopSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
                // Why nothing is listed, when nothing is: what was tried and what came back.
                if (devices.isEmpty() && diagnosticSummary.isNotEmpty()) {
                    Text(diagnosticSummary, style = MaterialTheme.typography.labelSmall, color = DesktopSecondary)
                }
                if (diagnosticSummary.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { showDetails = !showDetails }) {
                            Text(if (showDetails) "Hide details" else "Details")
                        }
                        TextButton(
                            onClick = {
                                try {
                                    Toolkit.getDefaultToolkit().systemClipboard
                                        .setContents(StringSelection(diagnostics.asText()), null)
                                } catch (_: Exception) {
                                    // No clipboard available: the lines are also in the log file.
                                }
                            },
                        ) { Text("Copy") }
                    }
                }
                if (showDetails) {
                    Column(modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                        for (entry in diagnosticLines) {
                            Text(entry, style = MaterialTheme.typography.labelSmall, color = DesktopSecondary)
                        }
                        Text(
                            "Log file: " + diagnostics.logFile.absolutePath,
                            style = MaterialTheme.typography.labelSmall,
                            color = DesktopSecondary,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
