package com.music.muses.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate

/** BOOT B4: when the start-up animation plays. Default is NEVER until the owner turns it on. */
internal enum class BootPlayMode(val code: Int) {
    ALWAYS(0),
    AFTER_RESTART(1),
    ONCE_A_DAY(2),
    NEVER(3),
}

/** Pure play rules, so they can be tested without a clock, a disk or a PC restart. */
internal object BootPlayRules {

    /** Two readings of the boot time closer than this are the same boot. */
    const val SAME_BOOT_MINUTES: Int = 2

    fun modeOf(code: Int): BootPlayMode = BootPlayMode.values().firstOrNull { it.code == code } ?: BootPlayMode.NEVER

    /**
     * `bootMinute` = when this PC started, in minutes since 1970 (null when unknown); `lastBootMinute` and `lastDay`
     * are what the last played start stored (0 = never played). AFTER_RESTART plays on the first start after the PC
     * itself restarted; when the boot time cannot be read it behaves like ONCE_A_DAY.
     */
    fun shouldPlay(mode: BootPlayMode, bootMinute: Int?, lastBootMinute: Int, today: Int, lastDay: Int): Boolean =
        when (mode) {
            BootPlayMode.ALWAYS -> true
            BootPlayMode.NEVER -> false
            BootPlayMode.ONCE_A_DAY -> lastDay != today
            BootPlayMode.AFTER_RESTART ->
                if (bootMinute == null) lastDay != today
                else lastDay == 0 || kotlin.math.abs(bootMinute - lastBootMinute) > SAME_BOOT_MINUTES
        }
}

internal object DesktopBootSettings {
    private const val KEY_MODE: String = "boot_anim_mode"
    private const val KEY_LAST_DAY: String = "boot_anim_last_day"
    private const val KEY_LAST_BOOT: String = "boot_anim_last_boot_minute"

    private val persistence: DesktopPersistence = DesktopPersistence()
    private val flow: MutableStateFlow<BootPlayMode> =
        MutableStateFlow(BootPlayRules.modeOf(persistence.int(KEY_MODE, BootPlayMode.NEVER.code)))

    val mode: StateFlow<BootPlayMode> get() = flow

    fun setMode(m: BootPlayMode) {
        persistence.saveInt(KEY_MODE, m.code)
        flow.value = m
    }

    /** When this PC started, in minutes since 1970. Windows: the System process (pid 4). Linux: `btime`. */
    private val bootMinute: Int? by lazy {
        runCatching {
            val instantMs: Long? = ProcessHandle.of(4L).flatMap { it.info().startInstant() }.map { it.toEpochMilli() }.orElse(null)
                ?: readLinuxBootSeconds()?.let { it * 1000L }
            instantMs?.let { (it / 60_000L).toInt() }
        }.getOrNull()
    }

    private fun readLinuxBootSeconds(): Long? {
        val stat: Path = Path.of("/proc/stat")
        if (!Files.isReadable(stat)) return null
        return Files.readAllLines(stat).firstOrNull { it.startsWith("btime ") }?.substringAfter(' ')?.trim()?.toLongOrNull()
    }

    private fun today(): Int = LocalDate.now().toEpochDay().toInt()

    fun shouldPlayNow(): Boolean = BootPlayRules.shouldPlay(
        flow.value,
        bootMinute,
        persistence.int(KEY_LAST_BOOT, 0),
        today(),
        persistence.int(KEY_LAST_DAY, 0),
    )

    fun recordPlayed() {
        persistence.saveInt(KEY_LAST_DAY, today())
        persistence.saveInt(KEY_LAST_BOOT, bootMinute ?: 0)
    }
}
