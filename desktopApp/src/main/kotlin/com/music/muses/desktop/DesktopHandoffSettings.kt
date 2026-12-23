package com.music.muses.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/*
 * HANDOFF H2: the persisted "Cross-device sync (experimental)" settings.
 *
 * Saved: the master switch (off by default: nothing listens while it is off), "pause the phone
 * after a handoff", how long a load usually takes (a single number, used to aim the first seek),
 * and the phones that have been paired. A paired phone is saved as an id, a name and the device
 * secret made at pairing (it is needed to open the phone's sealed messages, so it cannot be a hash).
 * It lives in this app's own settings file, like the other saved credentials of Muses; anyone who can
 * read that file as you could pair as your phone, which is the same trust the rest of Muses already
 * places in your user account. "Forget all phones" deletes them. No track, artist or position is
 * ever saved.
 */

internal class HandoffPairedDevice(val id: String, val name: String, val secret: ByteArray)

internal object DesktopHandoffSettings {

    private const val KEY_ENABLED = "handoff_enabled"
    private const val KEY_PAUSE_PHONE = "handoff_pause_phone"
    private const val KEY_LOAD_MS = "handoff_load_ms"
    private const val KEY_DEVICES = "handoff_devices"

    private val persistence = DesktopPersistence()

    private val _enabled = MutableStateFlow(persistence.boolean(KEY_ENABLED, false))
    private val _pausePhone = MutableStateFlow(persistence.boolean(KEY_PAUSE_PHONE, true))
    private val _devices = MutableStateFlow(readDevices())

    val enabled: StateFlow<Boolean> = _enabled
    val pausePhone: StateFlow<Boolean> = _pausePhone
    val devices: StateFlow<List<HandoffPairedDevice>> = _devices

    fun setEnabled(value: Boolean) {
        persistence.saveBoolean(KEY_ENABLED, value)
        _enabled.value = value
        runCatching { DesktopHandoffRuntime.refresh() }
    }

    fun setPausePhone(value: Boolean) {
        persistence.saveBoolean(KEY_PAUSE_PHONE, value)
        _pausePhone.value = value
    }

    fun loadEstimateMs(): Long =
        persistence.string(KEY_LOAD_MS, HandoffLogic.DEFAULT_LOAD_MS.toString()).toLongOrNull()
            ?.coerceIn(HandoffLogic.MIN_LOAD_MS, HandoffLogic.MAX_LOAD_MS) ?: HandoffLogic.DEFAULT_LOAD_MS

    fun saveLoadEstimateMs(value: Long) = persistence.saveString(KEY_LOAD_MS, value.toString())

    /** Saves a phone that has just paired, with the secret both sides derived. */
    fun addDevice(deviceId: String, deviceName: String, secret: ByteArray) {
        val cleanName = clean(deviceName).ifBlank { "Phone" }
        val cleanId = clean(deviceId).ifBlank { "phone" }
        writeDevices(_devices.value.filterNot { it.id == cleanId } + HandoffPairedDevice(cleanId, cleanName, secret))
    }

    fun deviceById(id: String?): HandoffPairedDevice? {
        if (id.isNullOrBlank()) return null
        return _devices.value.firstOrNull { it.id == id }
    }

    fun forgetAll() = writeDevices(emptyList())

    fun forget(id: String) = writeDevices(_devices.value.filterNot { it.id == id })

    private fun writeDevices(list: List<HandoffPairedDevice>) {
        persistence.saveString(KEY_DEVICES, list.joinToString("\n") { "${it.id}\t${it.name}\t${HandoffCrypto.encode(it.secret)}" })
        _devices.value = list
    }

    private fun readDevices(): List<HandoffPairedDevice> =
        persistence.string(KEY_DEVICES).lineSequence().mapNotNull { line ->
            val parts = line.split('\t')
            val secret = parts.getOrNull(2)?.let { HandoffCrypto.decode(it) }
            // Entries from the first (unencrypted) version are not 32-byte secrets and are dropped: pair again.
            if (parts.size == 3 && parts[0].isNotBlank() && secret != null && secret.size == HandoffCrypto.SECRET_BYTES) {
                HandoffPairedDevice(parts[0], parts[1], secret)
            } else null
        }.toList()

    private fun clean(text: String): String =
        text.filter { it >= ' ' && it != '\t' && it != '\u007f' }.trim().take(60)

}
