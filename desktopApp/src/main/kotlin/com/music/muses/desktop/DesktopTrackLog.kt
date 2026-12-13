package com.music.muses.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** The few lines a resolve has to say about itself. */
internal object DesktopTrackLog {

    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss")

    /** `$XDG_STATE_HOME/muses`, or the usual default under $HOME; where desktop.log lives. */
    // AUDIO FIX: split out so the native audio trace can write beside desktop.log.
    internal val directory: Path? by lazy {
        runCatching {
            val state = System.getenv("XDG_STATE_HOME")?.takeIf { it.isNotBlank() }
                ?: "${System.getProperty("user.home")}/.local/state"
            val directory = Path.of(state, "muses")
            Files.createDirectories(directory)
            directory
        }.getOrNull()
    }

    private val file: Path? by lazy { directory?.resolve("desktop.log") }

    fun log(line: String) {
        val stamped = "${LocalTime.now().format(clock)}  ${DesktopNetGuard.redact(line)}" // NET GUARD P24 hook
        println("Muses: $stamped")
        val target = file ?: return
        runCatching {
            Files.writeString(
                target,
                stamped + System.lineSeparator(),
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND,
            )
        }
    }
}
