package com.music.muses.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.music.muses.data.model.Song
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * WAKE W5: the "Wake word (experimental)" group of Settings > Experimental.
 * Called from DesktopApp.kt (`// WAKE W5 hook`) with the page's own search filter and toggle row.
 *
 * Nothing here shows or stores audio or transcripts. Enrollment audio lives in a WakeEnrollment (memory only)
 * that is cleared when the dialog is left, however it is left. All wording and gating rules are in
 * WakeSettingsLogic so they can be tested without a window.
 */

// ── Pure rules (tested) ──────────────────────────────────────────────────────────────────────

internal object WakeSettingsLogic {

    /** Same text as DesktopWakeSettings.DEFAULT_LABEL, kept here so the pure rules never touch the settings object. */
    const val DEFAULT_NAME: String = "Hey Muses"

    const val EXPLAIN_COUNTERS: String =
        "Heard: your wake word was detected. Verified: speech recognition agreed it was you saying it. " +
            "Rejected: it did not agree (a false alarm that was ignored). " +
            "Many rejected: lower the sensitivity. Many \"nothing happened\": raise it or re-train."

    /** One plain line about where the wake word stands. */
    fun statusLine(voiceOn: Boolean, model: WakeModel?, label: String, muted: Boolean = false): String {
        if (!voiceOn) {
            return "Voice commands are off, so the wake word is not listening. Turn them on in the Voice commands category."
        }
        if (model == null) return "Not set up yet. Press Set up wake word and say it 6 times."
        // WAKE X1 hook: muted from the tray menu or here.
        if (muted) return "Muted, so it is not listening. Press Unmute, or use the tray menu."
        val name: String = label.trim().ifBlank { DEFAULT_NAME }
        return if (model.aliases.isEmpty()) {
            "Ready. Listening for \"$name\". The speech check is off (no spoken form was learned), " +
                "so false alarms are not filtered. Re-train with voice commands set up to turn it on."
        } else {
            "Ready. Listening for \"$name\". The speech check is on."
        }
    }

    /** Heading of the take step: which take is next, or that all are done. */
    fun takeProgress(accepted: Int, target: Int, recording: Boolean): String {
        if (recording) return "Listening... say it now."
        if (accepted >= target) return "All $target takes recorded."
        return "Take ${accepted + 1} of $target"
    }

    fun acceptedText(accepted: Int, target: Int): String =
        if (accepted >= target) "Good. All $target takes are in." else "Good. $accepted of $target done."

    /** Plain words for the reasons [WakeTakeResult.Rejected] can carry. */
    fun rejectionText(reason: String): String = when (reason) {
        "too short" -> "That was too short. Say the whole phrase once, a little slower."
        "too long" -> "That was too long. Say just the phrase, then stop."
        "too quiet" -> "That was too quiet. Speak a bit louder or move closer to the microphone."
        "too different" -> "That sounded different from your other takes. Say it the same way each time."
        "microphone problem" ->
            "The microphone did not work. Allow desktop apps to use it in Windows Settings > Privacy > Microphone."
        else -> "That take was not accepted. Try again."
    }

    fun doneText(speechCheckOn: Boolean): String = if (speechCheckOn) {
        "Done. Muses learned how the speech recogniser hears your wake word, so the speech check is on. Try saying it now."
    } else {
        "Done, but the speech check is off because the speech recogniser was not available. " +
            "Set up Voice commands, then press Re-train to turn it on. Try saying it now."
    }

    const val BUILD_FAILED_TEXT: String =
        "Those takes were too different from each other to build a wake word. Press Start over and try again."

    const val SAVE_FAILED_TEXT: String = "Could not save the wake word. Press Finish to try again."

    /** Save needs both validation messages to be null. */
    fun canSavePreset(triggerMessage: String?, commandMessage: String?): Boolean =
        triggerMessage == null && commandMessage == null

    /** WAKE X1: with a picked song there is no typed command to check. */
    fun commandMessageFor(hasSong: Boolean, typedMessage: String?): String? = if (hasSong) null else typedMessage

    /** A message under a field is shown only once something was typed (an empty field is just not saved). */
    fun shownMessage(text: String, message: String?): String? = if (text.isBlank()) null else message

    fun canAddPreset(count: Int): Boolean = count < WakePresetJson.MAX_PRESETS

    fun sensitivityText(v: Float): String = "${(v.coerceIn(0f, 1f) * 100f).roundToInt()}%"

    fun playingLabel(m: WakePlayingMode): String = when (m) {
        WakePlayingMode.SAME -> "Same"
        WakePlayingMode.STRICTER -> "Stricter"
        WakePlayingMode.OFF -> "Off"
    }

    fun playingDetail(m: WakePlayingMode): String = when (m) {
        WakePlayingMode.SAME -> "The same sensitivity while music plays."
        WakePlayingMode.STRICTER -> "Needs a clearer match while music plays, so the music does not set it off."
        WakePlayingMode.OFF -> "Does not listen while music plays. Pause first, or use the voice hotkey."
    }

    /**
     * A copy of [model] that owns its own arrays. WakeEnrollment.clear() zero-fills the feature arrays it kept,
     * and a model built from them shares those arrays, so the model that is saved and kept must be detached first.
     */
    fun detach(model: WakeModel): WakeModel {
        val copies = ArrayList<WakeTemplate>()
        for (t in model.templates) {
            val frames: Array<FloatArray> = Array(t.frames.size) { i -> t.frames[i].copyOf() }
            copies.add(WakeTemplate(frames))
        }
        return WakeModel(copies, model.baseThreshold, ArrayList(model.aliases))
    }
}

// ── The rows ─────────────────────────────────────────────────────────────────────────────────

@Composable
internal fun DesktopWakeSettingsRows(
    rowVisible: @Composable (title: String, subtitle: String) -> Boolean,
    toggle: @Composable (title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) -> Unit,
    /** Library playlist names, so a preset command such as "play my gym playlist" is checked the way voice checks it. */
    playlistNames: () -> List<String> = { emptyList() },
) {
    val enabled by DesktopWakeSettings.enabled.collectAsState()

    toggle(
        "Wake word (experimental)",
        "Say your own wake word, then a command, with no key press. The microphone stays open while this is on, " +
            "but audio is only analysed on this PC, is never saved and nothing is sent anywhere. " +
            "Needs Voice commands to be on. Off by default.",
        enabled,
        DesktopWakeSettings::setEnabled,
    )

    if (!enabled) return

    val voiceOn by DesktopVoiceSettings.enabled.collectAsState()
    val model by DesktopWakeSettings.model.collectAsState()
    val label by DesktopWakeSettings.phraseLabel.collectAsState()
    val muted by DesktopWakeSettings.muted.collectAsState() // WAKE X1 hook
    var showEnroll: Boolean by remember { mutableStateOf(false) }
    var confirmRemove: Boolean by remember { mutableStateOf(false) }

    if (rowVisible("Wake word status", "Set up, re-train or remove your wake word")) {
        WakeBlock("Wake word status", WakeSettingsLogic.statusLine(voiceOn, model, label, muted)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showEnroll = true }) {
                    Text(if (model == null) "Set up wake word" else "Re-train")
                }
                if (model != null) {
                    OutlinedButton(onClick = { DesktopWakeSettings.toggleMuted() }) { // WAKE X1 hook
                        Text(if (muted) "Unmute" else "Mute")
                    }
                    if (confirmRemove) {
                        OutlinedButton(onClick = {
                            DesktopWakeSettings.setModel(null)
                            confirmRemove = false
                        }) { Text("Yes, remove it", color = DesktopDestructive) }
                        TextButton(onClick = { confirmRemove = false }) { Text("Keep it") }
                    } else {
                        OutlinedButton(onClick = { confirmRemove = true }) { Text("Remove wake word") }
                    }
                }
            }
        }
    }

    if (showEnroll) WakeEnrollDialog(onClose = { showEnroll = false })

    WakeNameBlock(rowVisible)
    WakeSensitivityBlock(rowVisible)
    WakePlayingBlock(rowVisible)
    WakeCountersBlock(rowVisible)
    WakePresetsBlock(rowVisible, playlistNames)
}

// ── Name, sensitivity, while music plays ─────────────────────────────────────────────────────

@Composable
private fun WakeNameBlock(rowVisible: @Composable (String, String) -> Boolean) {
    val subtitle = "Only shown in Muses. What you say is matched by how it sounds, not by this text."
    if (!rowVisible("Wake word name", subtitle)) return
    val saved by DesktopWakeSettings.phraseLabel.collectAsState()
    var text: String by remember(saved) { mutableStateOf(saved) }
    WakeBlock("Wake word name", subtitle) {
        OutlinedTextField(
            value = text,
            onValueChange = { v: String -> text = v.take(40) },
            singleLine = true,
            label = { Text("Name") },
            placeholder = { Text("Hey Muses") },
            modifier = Modifier.fillMaxWidth().onFocusChanged { state ->
                if (!state.isFocused && text.trim() != saved) DesktopWakeSettings.setPhraseLabel(text)
            },
        )
    }
}

@Composable
private fun WakeSensitivityBlock(rowVisible: @Composable (String, String) -> Boolean) {
    val subtitle = "Left: fewer false alarms. Right: catches your wake word more often but may trigger by mistake."
    if (!rowVisible("Wake word sensitivity", subtitle)) return
    val saved by DesktopWakeSettings.sensitivity.collectAsState()
    var shown: Float by remember(saved) { mutableStateOf(saved) }
    WakeBlock("Wake word sensitivity", subtitle) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DesktopBareSlider(
                value = shown,
                onValueChange = { v: Float -> shown = v },
                onValueChangeFinished = { DesktopWakeSettings.setSensitivity(shown) },
                modifier = Modifier.weight(1f),
            )
            Text(
                WakeSettingsLogic.sensitivityText(shown),
                color = DesktopSecondary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

@Composable
private fun WakePlayingBlock(rowVisible: @Composable (String, String) -> Boolean) {
    val subtitle = "What the wake word does while a song is playing."
    if (!rowVisible("While music plays", subtitle)) return
    val mode by DesktopWakeSettings.playingMode.collectAsState()
    WakeBlock("While music plays", subtitle) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in WakePlayingMode.values()) {
                FilterChip(
                    colors = desktopChipColors(),
                    selected = mode == m,
                    onClick = { DesktopWakeSettings.setPlayingMode(m) },
                    label = { Text(WakeSettingsLogic.playingLabel(m)) },
                )
            }
        }
        WakeNote(WakeSettingsLogic.playingDetail(mode))
    }
}

// ── Counters ─────────────────────────────────────────────────────────────────────────────────

@Composable
private fun WakeCountersBlock(rowVisible: @Composable (String, String) -> Boolean) {
    val subtitle = "How often the wake word fired, was verified or was rejected. Numbers only."
    if (!rowVisible("Wake word counters", subtitle)) return
    val counts by DesktopWakeStats.counts.collectAsState()
    WakeBlock("Wake word counters", subtitle) {
        Text("Heard: ${counts.fired}", style = MaterialTheme.typography.bodyMedium)
        Text("Verified: ${counts.verified}", style = MaterialTheme.typography.bodyMedium)
        Text("Rejected: ${counts.rejected}", style = MaterialTheme.typography.bodyMedium)
        Text("I said it and nothing happened: ${counts.missed}", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { DesktopWakeStats.recordMissed() }) { Text("I said it and nothing happened") }
            TextButton(onClick = { DesktopWakeStats.reset() }) { Text("Reset") }
        }
        WakeNote(WakeSettingsLogic.EXPLAIN_COUNTERS)
    }
}

// ── Phrase presets ───────────────────────────────────────────────────────────────────────────

@Composable
private fun WakePresetsBlock(
    rowVisible: @Composable (String, String) -> Boolean,
    playlistNames: () -> List<String>,
) {
    val subtitle = "Say the wake word, then a phrase, and Muses runs a command you chose. For example \"Daddy's home\" plays a song."
    if (!rowVisible("Wake word phrases", subtitle)) return
    val presets: List<WakePreset> by DesktopWakePresets.presets.collectAsState()
    var editorOpen: Boolean by remember { mutableStateOf(false) }
    var editing: WakePreset? by remember { mutableStateOf<WakePreset?>(null) }

    WakeBlock("Wake word phrases", subtitle) {
        if (presets.isEmpty()) WakeNote("No phrases yet.")
        for (p in presets) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(p.trigger, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        WakeSongPick.summary(p), // WAKE X1 hook: a picked song reads "plays Title - Artist"
                        color = DesktopSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = p.enabled,
                    onCheckedChange = { on: Boolean -> DesktopWakePresets.upsert(p.copy(enabled = on)) },
                    colors = desktopSwitchColors(),
                )
                TextButton(onClick = {
                    editing = p
                    editorOpen = true
                }) { Text("Edit") }
                TextButton(onClick = { DesktopWakePresets.remove(p.id) }) { Text("Delete", color = DesktopDestructive) }
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(
            enabled = WakeSettingsLogic.canAddPreset(presets.size),
            onClick = {
                editing = null
                editorOpen = true
            },
        ) { Text("Add phrase") }
        if (!WakeSettingsLogic.canAddPreset(presets.size)) {
            WakeNote("You have reached the limit of ${WakePresetJson.MAX_PRESETS} phrases. Delete one to add another.")
        }
    }

    if (editorOpen) {
        WakePresetDialog(
            existing = editing,
            all = presets,
            playlistNames = playlistNames,
            onClose = { editorOpen = false },
        )
    }
}

@Composable
private fun WakePresetDialog(
    existing: WakePreset?,
    all: List<WakePreset>,
    playlistNames: () -> List<String>,
    onClose: () -> Unit,
) {
    var trigger: String by remember { mutableStateOf(existing?.trigger.orEmpty()) }
    var command: String by remember { mutableStateOf(existing?.command.orEmpty()) }
    var silent: Boolean by remember { mutableStateOf(existing?.silent ?: true) }
    // WAKE X1 hook: a picked song replaces the typed command.
    var song: Song? by remember { mutableStateOf<Song?>(existing?.let { WakeSongPick.songOf(it) }) }
    var picking: Boolean by remember { mutableStateOf(false) }

    val triggerMessage: String? = WakePresetValidation.trigger(trigger, all, existing?.id)
    val commandMessage: String? =
        WakeSettingsLogic.commandMessageFor(song != null, WakePresetValidation.command(command, playlistNames()))
    val canSave: Boolean = WakeSettingsLogic.canSavePreset(triggerMessage, commandMessage)
    val triggerShown: String? = WakeSettingsLogic.shownMessage(trigger, triggerMessage)
    val commandShown: String? = WakeSettingsLogic.shownMessage(command, commandMessage)

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (existing == null) "Add phrase" else "Edit phrase") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = trigger,
                    onValueChange = { v: String -> trigger = v.take(80) },
                    singleLine = true,
                    label = { Text("Trigger") },
                    placeholder = { Text("Daddy's home") },
                    isError = triggerShown != null,
                    supportingText = { if (triggerShown != null) Text(triggerShown) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                val picked: Song? = song
                if (picked != null) {
                    Text("Plays this song", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        WakeSongPick.rowLabel(picked),
                        color = DesktopSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { picking = true }) { Text("Change song") }
                        TextButton(onClick = { song = null }) { Text("Type a command instead") }
                    }
                } else {
                    OutlinedTextField(
                        value = command,
                        onValueChange = { v: String -> command = v.take(200) },
                        singleLine = true,
                        label = { Text("Command text") },
                        placeholder = { Text("play Back in Black by AC/DC") },
                        isError = commandShown != null,
                        supportingText = { if (commandShown != null) Text(commandShown) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = { picking = true }) { Text("Pick a song") }
                    WakeNote("Picking a song plays exactly that song, with no \"Did you mean\" question.")
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Silent (show nothing)", style = MaterialTheme.typography.bodyLarge)
                        WakeNote("No overlay, only a short tick when it is done.")
                    }
                    Switch(
                        checked = silent,
                        onCheckedChange = { on: Boolean -> silent = on },
                        colors = desktopSwitchColors(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    val base = WakePreset(
                        id = existing?.id ?: DesktopWakePresets.newId(),
                        trigger = trigger.trim(),
                        command = command.trim(),
                        silent = silent,
                        enabled = existing?.enabled ?: true,
                    )
                    DesktopWakePresets.upsert(WakeSongPick.withSong(base, song, command))
                    onClose()
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )

    if (picking) {
        WakeSongPickerDialog(
            onPick = { chosen: Song ->
                song = chosen
                picking = false
            },
            onClose = { picking = false },
        )
    }
}

// ── Enroll dialog ────────────────────────────────────────────────────────────────────────────

private enum class WakeEnrollPhase { LABEL, TAKES, LEARNING, DONE }

@Composable
private fun WakeEnrollDialog(onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val enrollment: WakeEnrollment = remember { WakeEnrollment() }
    val closed: AtomicBoolean = remember { AtomicBoolean(false) }
    val target: Int = enrollment.targetTakes

    var phase: WakeEnrollPhase by remember { mutableStateOf(WakeEnrollPhase.LABEL) }
    var label: String by remember { mutableStateOf(DesktopWakeSettings.phraseLabel.value) }
    var accepted: Int by remember { mutableStateOf(0) }
    var recording: Boolean by remember { mutableStateOf(false) }
    var message: String? by remember { mutableStateOf<String?>(null) }
    var doneText: String by remember { mutableStateOf("") }

    // The always-on listener is paused while takes are recorded (it would fire on every take and share the
    // microphone). Leaving the dialog, however it happens, wipes the kept audio and lets the listener resume.
    DisposableEffect(Unit) {
        DesktopWakeRuntime.stop()
        onDispose {
            closed.set(true)
            enrollment.clear()
            runCatching { DesktopWakeRuntime.refresh() }
        }
    }

    fun recordOne() {
        if (recording || accepted >= target) return
        recording = true
        message = null
        scope.launch {
            try {
                DesktopWakeRuntime.stop()
                delay(150)
                val result: WakeTakeResult = withContext(Dispatchers.IO) { enrollment.recordTake() }
                if (closed.get()) return@launch
                when (result) {
                    WakeTakeResult.Accepted -> {
                        accepted = enrollment.acceptedCount()
                        message = WakeSettingsLogic.acceptedText(accepted, target)
                    }
                    is WakeTakeResult.Rejected -> message = WakeSettingsLogic.rejectionText(result.reason)
                }
            } finally {
                recording = false
                if (closed.get()) enrollment.clear()
            }
        }
    }

    fun startOver() {
        enrollment.clear()
        accepted = 0
        message = null
    }

    fun finish() {
        if (phase != WakeEnrollPhase.TAKES || accepted < target) return
        phase = WakeEnrollPhase.LEARNING
        scope.launch {
            try {
                val built: WakeModel? = withContext(Dispatchers.Default) { enrollment.build() }
                if (built == null) {
                    message = WakeSettingsLogic.BUILD_FAILED_TEXT
                    phase = WakeEnrollPhase.TAKES
                    return@launch
                }
                // Without the controller or the speech model there are no aliases: the wake word still works,
                // only the speech check is off, and the last screen says so.
                val controller: DesktopVoiceController? = DesktopVoiceRuntime.controller.value
                val aliases: List<String> = if (controller == null) {
                    emptyList()
                } else {
                    controller.learnWakeAliases(enrollment.takePcm())
                }
                val withAliases: WakeModel =
                    if (aliases.isEmpty()) built else WakeCalibration.withAliases(built, aliases)
                // Detach before clearing: the built model shares its arrays with the kept takes.
                val finalModel: WakeModel = WakeSettingsLogic.detach(withAliases)
                if (closed.get()) return@launch
                DesktopWakeSettings.setPhraseLabel(label)
                DesktopWakeSettings.setModel(finalModel)
                doneText = WakeSettingsLogic.doneText(aliases.isNotEmpty())
                phase = WakeEnrollPhase.DONE
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                // Never show the exception text: it could carry a path. The takes are kept so the owner can press Finish again.
                message = WakeSettingsLogic.SAVE_FAILED_TEXT
                phase = WakeEnrollPhase.TAKES
            } finally {
                if (phase == WakeEnrollPhase.DONE || closed.get()) enrollment.clear()
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (phase != WakeEnrollPhase.LEARNING) onClose() },
        title = { Text(if (phase == WakeEnrollPhase.DONE) "Wake word ready" else "Set up wake word") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                when (phase) {
                    WakeEnrollPhase.LABEL -> {
                        Text(
                            "Type the name you will use, then say it 6 times in your normal voice. " +
                                "Muses matches the sound of your voice, so pick a phrase of two or three syllables or more.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = label,
                            onValueChange = { v: String -> label = v.take(40) },
                            singleLine = true,
                            label = { Text("Name") },
                            placeholder = { Text("Hey Muses") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    WakeEnrollPhase.TAKES -> {
                        Text(
                            WakeSettingsLogic.takeProgress(accepted, target, recording),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { accepted.toFloat() / target.toFloat() },
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = DesktopAccent,
                            trackColor = Color.White.copy(alpha = 0.15f),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Say \"${label.trim().ifBlank { WakeSettingsLogic.DEFAULT_NAME }}\" after pressing the button, then stop talking.",
                            color = DesktopSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        message?.let { text: String ->
                            Spacer(Modifier.height(8.dp))
                            Text(text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    WakeEnrollPhase.LEARNING -> {
                        Text("Learning how I hear it...", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = DesktopAccent,
                            trackColor = Color.White.copy(alpha = 0.15f),
                        )
                    }
                    WakeEnrollPhase.DONE -> Text(doneText, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            when (phase) {
                WakeEnrollPhase.LABEL -> TextButton(onClick = { phase = WakeEnrollPhase.TAKES }) { Text("Continue") }
                WakeEnrollPhase.TAKES -> {
                    if (accepted >= target) {
                        TextButton(enabled = !recording, onClick = { finish() }) { Text("Finish") }
                    } else {
                        TextButton(enabled = !recording, onClick = { recordOne() }) {
                            Text(if (recording) "Listening..." else "Say it now")
                        }
                    }
                }
                WakeEnrollPhase.LEARNING -> TextButton(enabled = false, onClick = {}) { Text("Please wait") }
                WakeEnrollPhase.DONE -> TextButton(onClick = onClose) { Text("Close") }
            }
        },
        dismissButton = {
            when (phase) {
                WakeEnrollPhase.LABEL -> TextButton(onClick = onClose) { Text("Cancel") }
                WakeEnrollPhase.TAKES -> Row {
                    if (accepted > 0) TextButton(enabled = !recording, onClick = { startOver() }) { Text("Start over") }
                    TextButton(onClick = onClose) { Text("Cancel") }
                }
                WakeEnrollPhase.LEARNING -> TextButton(onClick = onClose) { Text("Cancel") }
                WakeEnrollPhase.DONE -> {}
            }
        },
    )
}

// ── Small pieces ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun WakeBlock(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun WakeNote(text: String) {
    Text(
        text,
        color = DesktopSecondary,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 4.dp),
    )
}
