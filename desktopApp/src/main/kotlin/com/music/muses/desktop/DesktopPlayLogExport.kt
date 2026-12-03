package com.music.muses.desktop

import java.nio.file.Path
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonArray

/**
 * The `events` section of the stats export and import.
 *
 * No desktop stats exporter exists in this repo yet, so this is the whole contract for one: call
 * [section] to fill `"events"` on export, and [importSection] with that array on import.
 */
internal object DesktopPlayLogExport {

    /** Every logged play, oldest first by file order, as a JSON array of the same objects as the log lines. */
    fun section(file: Path = DesktopPlayLog.logFile()): JsonArray {
        val events: MutableList<DesktopPlayEvent> = ArrayList()
        DesktopPlayLog.read(file) { events.add(it) }
        return buildJsonArray {
            for (event in merge(events, emptyList())) {
                add(DesktopPlayLog.encode(event).let { kotlinx.serialization.json.Json.parseToJsonElement(it) })
            }
        }
    }

    /** Union by `t`+`id`; the first copy wins. Sorted by `t` so an export is stable. */
    fun merge(existing: List<DesktopPlayEvent>, incoming: List<DesktopPlayEvent>): List<DesktopPlayEvent> {
        val seen: MutableSet<String> = HashSet()
        val result: MutableList<DesktopPlayEvent> = ArrayList()
        for (event in existing) if (seen.add(event.key)) result.add(event)
        for (event in incoming) if (seen.add(event.key)) result.add(event)
        return result.sortedBy(DesktopPlayEvent::t)
    }

    /**
     * Adds the events of an imported `events` array that the log does not have yet (by `t`+`id`).
     * Appends them, so nothing already logged is rewritten. Returns how many were added.
     */
    fun importSection(events: JsonArray, file: Path = DesktopPlayLog.logFile()): Int {
        val known: MutableSet<String> = HashSet()
        DesktopPlayLog.read(file) { known.add(it.key) }
        var added = 0
        for (element: JsonElement in events) {
            val event: DesktopPlayEvent = DesktopPlayLog.decode(element.toString()) ?: continue
            if (known.add(event.key)) {
                DesktopPlayLog.append(event, file)
                added++
            }
        }
        return added
    }
}
