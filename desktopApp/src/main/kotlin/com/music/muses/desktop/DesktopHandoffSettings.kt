package com.music.muses.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.security.MessageDigest
import java.security.SecureRandom

/*
 * HANDOFF H2: the persisted "Cross-device sync (experimental)" settings.
 *
 * Saved: the master switch (off by default: nothing listens while it is off), "pause the phone
 * after a handoff", how long a load usually takes (a single number, used to aim the first seek),
 * and the phones that have been paired. A paired phone is saved as an id, a name and a SHA-256 of
 * its token. The token itself is only ever held by the phone, so a copy of this file cannot be used
 * to talk to Muses. No track, artist or position is ever saved.
 */

internal data class HandoffPairedDevice(val id: String, val name: String, val tokenHash: String)

internal object DesktopHandoffSettings {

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

    /** Pairs a phone: returns the token to hand to it (only its hash is kept here). */
    fun addDevice(deviceId: String, deviceName: String): String {
        val token = newToken()
        val cleanName = clean(deviceName).ifBlank { "Phone" }
        val cleanId = clean(deviceId).ifBlank { "phone" }
        val next = _devices.value.filterNot { it.id == cleanId } + HandoffPairedDevice(cleanId, cleanName, hash(token))
        writeDevices(next)
        return token
    }

    fun deviceForToken(token: String?): HandoffPairedDevice? {
        if (token.isNullOrBlank()) return null
        val wanted = hash(token).toByteArray()
        return _devices.value.firstOrNull { MessageDigest.isEqual(it.tokenHash.toByteArray(), wanted) }
    }

    fun forgetAll() = writeDevices(emptyList())

    fun forget(id: String) = writeDevices(_devices.value.filterNot { it.id == id })

    private fun writeDevices(list: List<HandoffPairedDevice>) {
        persistence.saveString(KEY_DEVICES, list.joinToString("\n") { "${it.id}\t${it.name}\t${it.tokenHash}" })
        _devices.value = list
    }

    private fun readDevices(): List<HandoffPairedDevice> =
        persistence.string(KEY_DEVICES).lineSequence().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size == 3 && parts.all { it.isNotBlank() }) HandoffPairedDevice(parts[0], parts[1], parts[2]) else null
        }.toList()

    private fun clean(text: String): String =
        text.filter { it >= ' ' && it != '\t' && it != '\u007f' }.trim().take(60)

    private fun newToken(): String {
        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        return bytes.joinToString("") { "%02x".format(it) }
    }

    internal fun hash(token: String): String =
        MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }

    private const val KEY_ENABLED = "handoff_enabled"
    private const val KEY_PAUSE_PHONE = "handoff_pause_phone"
    private const val KEY_LOAD_MS = "handoff_load_ms"
    private const val KEY_DEVICES = "handoff_devices"
}
