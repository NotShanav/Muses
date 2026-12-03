package com.music.muses.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/*
 * Voice commands, P08: the recognizer program (sherpa-onnx-offline, Apache-2.0) ships inside the
 * installer, so nothing has to be downloaded for it. The packager copies `desktopApp/runtime/windows-x64/`
 * (or `linux-x64/`) into the app's resources folder, whose location the runtime gives us in the
 * system property `compose.application.resources.dir`. Nothing here downloads or runs anything.
 */

/** The system property Compose Desktop sets to the packaged resources folder. */
internal const val VOICE_RESOURCES_PROPERTY: String = "compose.application.resources.dir"

/** The folder under the resources folder that holds the program (and any files it needs). */
internal const val VOICE_BUNDLED_FOLDER: String = "sherpa"

/**
 * The bundled recognizer under [resourcesDir] (`sherpa/sherpa-onnx-offline(.exe)`), or null when
 * [resourcesDir] is null or the file is not there. Only the file name of the running platform is
 * looked for. Pure: reads the file system but no property or environment.
 */
internal fun bundledRecognizer(resourcesDir: Path?, windows: Boolean): Path? {
    if (resourcesDir == null) return null
    val name: String = if (windows) DesktopVoiceSidecarSpec.EXE_NAME else DesktopVoiceSidecarSpec.EXE_NAME_POSIX
    val file: Path = resourcesDir.resolve(VOICE_BUNDLED_FOLDER).resolve(name)
    return if (Files.isRegularFile(file)) file else null
}

internal object DesktopVoiceBundledRuntime {

    /** The resources folder from the system property, or null when it is unset, blank or not a path. */
    fun resourcesDir(property: String? = System.getProperty(VOICE_RESOURCES_PROPERTY)): Path? {
        val value: String = property?.trim().orEmpty()
        if (value.isEmpty()) return null
        return runCatching { Paths.get(value) }.getOrNull()
    }

    /** The bundled recognizer of this installation, or null (a development run without the folder). */
    fun current(): Path? = bundledRecognizer(resourcesDir(), DesktopPlatform.isWindows)
}

/** The words shown when the program download fails. Pure. */
internal object VoiceProgramFailure {

    /**
     * One honest message for a failed program download: what happened, every address that was tried
     * with the status it answered ([detail], one line each, as the downloader writes it), where to get
     * the program by hand, and what to do with it. Nothing is retried behind the owner's back.
     */
    fun text(code: String, detail: String?, releasesPage: String = DesktopVoiceSidecarSpec.RELEASES_PAGE): String {
        val lines = ArrayList<String>()
        lines.add(VoiceSettingsLogic.downloadErrorText(code))
        val tried: String? = detail?.takeIf { it.isNotBlank() && it != code }
        if (tried != null) {
            lines.add("Tried:")
            for (line in tried.split("\n")) if (line.isNotBlank()) lines.add(line.trim())
        }
        lines.add("Get ${DesktopVoiceSidecarSpec.EXE_NAME} from $releasesPage and choose it yourself.")
        return lines.joinToString("\n")
    }

    /** One line for one failed address: `<url> -> HTTP 404`, `<url> -> network`, or the raw code. */
    fun attempt(url: String, code: String): String {
        val status: String = when {
            code.startsWith("http_") -> "HTTP ${code.removePrefix("http_")}"
            else -> code
        }
        return "$url -> $status"
    }
}
