package com.music.muses.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.file.Files
import java.nio.file.Path

/*
 * DEV D3: "Developer mode" (Settings > Experimental). Off by default. It changes no behaviour of the
 * player: it shows where Muses keeps the data that is slow to get back (voice model, trained wake word,
 * covers, start-up pictures), whether that folder survives an uninstall, and holds the switch "Keep my
 * data when Muses is uninstalled" (off by default, so everyone else gets a clean uninstall), and lets the
 * folder be moved (for example to another drive, shared by every build you test). See DesktopDataHome.
 */

/** What the developer-mode rows show, read off the disk on a background thread. */
internal class DevDataInfo(
    val root: Path,
    val insideInstall: Boolean,
    val fromEnvironment: Boolean,
    val savedOverride: String?,
    /** The "keep my data when Muses is uninstalled" switch. */
    val keepData: Boolean,
    /** True when an uninstall of Muses leaves this folder alone. */
    val survivesUninstall: Boolean,
    val voiceBytes: Long,
    val voiceModelPresent: Boolean,
    val wakeWordTrained: Boolean,
    val coverFiles: Long,
    val bootPictures: Long,
)

internal object DesktopDevMode {

    private const val KEY_ENABLED = "dev_mode_enabled"

    private val persistence = DesktopPersistence()

    private val _enabled = MutableStateFlow(persistence.boolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled

    private val _keepData = MutableStateFlow(DesktopDataHome.keepData())
    val keepData: StateFlow<Boolean> = _keepData

    /** Off: a normal, clean uninstall. On: the data lives outside the install folder and stays. Applies at the next start. */
    fun setKeepData(value: Boolean) {
        DesktopDataHome.setKeepData(value)
        _keepData.value = value
    }

    fun setEnabled(value: Boolean) {
        persistence.saveBoolean(KEY_ENABLED, value)
        _enabled.value = value
    }

    /** Reads sizes off the disk; call off the UI thread. */
    fun describe(): DevDataInfo {
        val voice = DesktopDataHome.folder("voice")
        val covers = DesktopDataHome.folder("covers")
        val boot = DesktopDataHome.folder("boot-images")
        val (_, voiceBytes) = DesktopDataHome.measure(voice)
        val root = voice.parent ?: DesktopDataHome.root()
        val inside = DesktopDataHome.isInsideInstall(root)
        val fromEnv = DesktopDataHome.envOverride() != null
        val saved = DesktopDataHome.savedOverride()
        val keep = DesktopDataHome.keepData()
        return DevDataInfo(
            root = root,
            insideInstall = inside,
            fromEnvironment = fromEnv,
            savedOverride = saved,
            keepData = keep,
            survivesUninstall = !inside && (keep || fromEnv || saved != null || !DesktopPlatform.isWindows),
            voiceBytes = voiceBytes,
            voiceModelPresent = DesktopDataHome.hasContent(voice.resolve("model")) || DesktopDataHome.hasContent(voice.resolve("program")),
            wakeWordTrained = Files.exists(voice.resolve(DesktopWakeModelStore.FILE_NAME)),
            coverFiles = DesktopDataHome.measure(covers).first,
            bootPictures = DesktopDataHome.measure(boot).first,
        )
    }

    fun formatBytes(bytes: Long): String = when {
        bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
        bytes >= 1L shl 20 -> "%.0f MB".format(bytes / (1L shl 20).toDouble())
        bytes >= 1L shl 10 -> "%.0f KB".format(bytes / (1L shl 10).toDouble())
        else -> "$bytes B"
    }

    /** The lines the screen shows under the folder path. Pure, so the wording is tested. */
    fun summaryLines(info: DevDataInfo): List<String> {
        val lines = ArrayList<String>()
        lines.add(
            when {
                info.insideInstall && (info.keepData || info.savedOverride != null) ->
                    "This folder is INSIDE the install folder: uninstalling or reinstalling Muses will delete it. Pick another folder below."
                info.survivesUninstall ->
                    "Kept outside the install folder: installing, updating or uninstalling Muses (including test builds) does not delete it."
                else ->
                    "Stored with the app (the normal setting): a clean uninstall removes it, like other apps. Turn on \"Keep my data when Muses is uninstalled\" to keep it across installs."
            },
        )
        if (info.fromEnvironment) lines.add("This run is using the folder from the MUSES_DATA_DIR variable.")
        info.savedOverride?.let { saved ->
            if (!info.fromEnvironment && Path.of(saved) != info.root) lines.add("Restart Muses to finish moving your data to: $saved")
        }
        lines.add(
            "Voice model and program: " + (if (info.voiceModelPresent) "installed" else "not installed") +
                " (${formatBytes(info.voiceBytes)}). Wake word: " + (if (info.wakeWordTrained) "trained" else "not trained") +
                ". Covers: ${info.coverFiles} file(s). Start-up pictures: ${info.bootPictures}.",
        )
        return lines
    }
}
