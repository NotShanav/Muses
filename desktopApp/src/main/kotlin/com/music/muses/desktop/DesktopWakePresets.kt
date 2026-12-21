package com.music.muses.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/*
 * WAKE W3: wake phrase presets, for example "daddy's home" -> "play my party playlist". A preset is only a
 * saved trigger phrase and the command it runs; nothing the owner says is stored. Max 30, saved as one JSON
 * string through DesktopPersistence under the key `wake_presets`.
 */

@Serializable
internal data class WakePreset(
    val id: String,
    val trigger: String,
    val command: String,
    /** True: show nothing but a short tick when it runs. */
    val silent: Boolean = true,
    val enabled: Boolean = true,
    // WAKE X1 hook: a song picked from search or a playlist. When [songId] is set the preset plays exactly this
    // song and never asks "Did you mean...?"; [command] then only holds the readable "play X by Y" text.
    val songId: String? = null,
    val songTitle: String = "",
    val songArtist: String = "",
    val songThumb: String? = null,
)

/** Pure JSON helpers (testable without storage). Bad data is an empty list, never an exception. */
internal object WakePresetJson {

    const val MAX_PRESETS: Int = 30

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(presets: List<WakePreset>): String =
        try {
            json.encodeToString(presets.take(MAX_PRESETS))
        } catch (e: Exception) {
            "[]"
        }

    fun decode(text: String): List<WakePreset> {
        if (text.isBlank()) return emptyList()
        return try {
            val raw: List<WakePreset> = json.decodeFromString<List<WakePreset>>(text)
            val seen = HashSet<String>()
            val out = ArrayList<WakePreset>()
            for (p in raw) {
                if (p.id.isBlank() || p.trigger.isBlank() || p.command.isBlank()) continue
                if (!seen.add(p.id)) continue
                out.add(p)
                if (out.size >= MAX_PRESETS) break
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Replaces the preset with the same id, or appends. A full list ignores a new one. */
    fun upserted(list: List<WakePreset>, p: WakePreset): List<WakePreset> {
        val clean = p.copy(trigger = p.trigger.trim(), command = p.command.trim())
        val index: Int = list.indexOfFirst { x -> x.id == clean.id }
        val out = ArrayList<WakePreset>(list)
        if (index >= 0) {
            out[index] = clean
        } else if (out.size < MAX_PRESETS) {
            out.add(clean)
        }
        return out
    }

    fun removed(list: List<WakePreset>, id: String): List<WakePreset> = list.filter { x -> x.id != id }
}

internal object DesktopWakePresets {

    private val persistence = DesktopPersistence()

    private val _presets = MutableStateFlow(WakePresetJson.decode(persistence.string(KEY_PRESETS, "")))

    val presets: StateFlow<List<WakePreset>> = _presets

    @Synchronized
    fun upsert(p: WakePreset) {
        save(WakePresetJson.upserted(_presets.value, p))
    }

    @Synchronized
    fun remove(id: String) {
        save(WakePresetJson.removed(_presets.value, id))
    }

    /** A fresh id for a new preset. */
    fun newId(): String = UUID.randomUUID().toString()

    private fun save(list: List<WakePreset>) {
        persistence.saveString(KEY_PRESETS, WakePresetJson.encode(list))
        _presets.value = list
    }

    private const val KEY_PRESETS = "wake_presets"
}
