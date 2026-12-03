package com.music.muses.desktop.cast

import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What Cast discovery is doing, in words: which adapters were tried, whether each JmDNS instance
 * started, every service event and why a device was rejected. The picker shows [summary] and, on
 * request, [lines]; the same lines are appended to [logFile] so they survive the dialog closing.
 *
 * Thread-safe. Nothing here ever throws.
 */
class CastDiagnostics {

    private val lock = Any()
    private val entries: MutableList<String> = ArrayList()
    private val onceKeys: MutableSet<String> = HashSet()
    private val linesState: MutableStateFlow<List<String>> = MutableStateFlow(emptyList())
    private val summaryState: MutableStateFlow<String> = MutableStateFlow("")
    private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

    /** The most recent lines, oldest first. */
    val lines: StateFlow<List<String>> get() = linesState

    /** One short line of counters for the picker. Empty until discovery has started. */
    val summary: StateFlow<String> get() = summaryState

    /** Where the lines are also written (the system temp folder). */
    val logFile: File = File(System.getProperty("java.io.tmpdir").orEmpty(), "muses-cast-discovery.log")

    val adaptersFound: AtomicInteger = AtomicInteger(0)
    val jmdnsStarted: AtomicInteger = AtomicInteger(0)
    val jmdnsFailed: AtomicInteger = AtomicInteger(0)
    val jmdnsEvents: AtomicInteger = AtomicInteger(0)
    val rawPackets: AtomicInteger = AtomicInteger(0)
    val rawCastPackets: AtomicInteger = AtomicInteger(0)
    val rejected: AtomicInteger = AtomicInteger(0)

    /** Forgets the previous run. Called each time the picker starts discovery. */
    fun clear() {
        synchronized(lock) {
            entries.clear()
            onceKeys.clear()
            linesState.value = emptyList()
        }
        adaptersFound.set(0)
        jmdnsStarted.set(0)
        jmdnsFailed.set(0)
        jmdnsEvents.set(0)
        rawPackets.set(0)
        rawCastPackets.set(0)
        rejected.set(0)
        summaryState.value = ""
        try {
            logFile.writeText("")
        } catch (_: Exception) {
            // The temp folder is not writable: the picker still shows the lines.
        }
    }

    fun line(text: String) {
        val stamped: String = LocalTime.now().format(timeFormat) + "  " + text
        synchronized(lock) {
            entries.add(stamped)
            while (entries.size > MAX_LINES) entries.removeAt(0)
            linesState.value = ArrayList(entries)
        }
        try {
            logFile.appendText(stamped + "\n")
        } catch (_: Exception) {
        }
    }

    /** Like [line], but the same text is only written the first time (for repeating network events). */
    fun lineOnce(text: String) {
        val firstTime: Boolean = synchronized(lock) {
            if (onceKeys.size >= MAX_ONCE_KEYS) false else onceKeys.add(text)
        }
        if (firstTime) line(text)
    }

    /** Writes [text] the first time, counts it as a rejection, and returns whether it was new. */
    fun rejectedOnce(text: String): Boolean {
        val firstTime: Boolean = synchronized(lock) {
            if (onceKeys.size >= MAX_ONCE_KEYS) false else onceKeys.add(text)
        }
        if (firstTime) {
            rejected.incrementAndGet()
            line(text)
        }
        return firstTime
    }

    /** Rebuilds [summary] from the counters. */
    fun refreshSummary() {
        summaryState.value = "Adapters: " + adaptersFound.get() +
            " · JmDNS: " + jmdnsStarted.get() + " started, " + jmdnsFailed.get() + " failed, " +
            jmdnsEvents.get() + " events" +
            " · mDNS replies: " + rawPackets.get() + " (" + rawCastPackets.get() + " Cast)" +
            " · rejected: " + rejected.get()
    }

    /** All lines as one text, for copying. */
    fun asText(): String {
        val snapshot: List<String> = linesState.value
        val builder = StringBuilder()
        builder.append(summaryState.value).append('\n')
        for (entry in snapshot) builder.append(entry).append('\n')
        return builder.toString()
    }

    private companion object {
        const val MAX_LINES: Int = 300
        const val MAX_ONCE_KEYS: Int = 600
    }
}
