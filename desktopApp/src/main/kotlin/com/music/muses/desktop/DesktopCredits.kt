package com.music.muses.desktop

/** The three blocks of the credits list on the Credits and licences page. */
internal enum class DesktopCreditGroup(val titleKey: String, val defaultTitle: String) {
    BUILT_ON("credits_group_built_on", "Built on"),
    LIBRARIES("credits_group_libraries", "Libraries"),
    MODELS("credits_group_models", "Models and runtimes"),
    ;

    fun title(): String = DesktopStrings[titleKey, defaultTitle]
}

/**
 * One credited project. [use] is a short line on what Muses uses it for; [licence] is the licence
 * as it is written in this repository (see [DesktopCredits]); [url] is an https page for the
 * project (or, where the repository names no project page, its licence).
 */
internal data class DesktopCredit(
    val name: String,
    val use: String,
    val licence: String,
    val url: String,
    val group: DesktopCreditGroup,
)

/**
 * Everything Muses uses or was adapted from, for Settings, About, Credits and licences.
 *
 * Where each entry comes from: `NOTICE.md` (BitChord), `docs/third_party/BUDS_CREDITS.md` (earbuds
 * protocol projects), the existing [DesktopLicenses] list (libraries and licences written there),
 * `README.md` (voice model licence, am-lyrics credit), and the Gradle dependency lists of
 * `desktopApp`, `shared` and `sharedUi`.
 *
 * A licence is written here only if some file in this repository states it. For a project whose
 * licence no file here states, [SEE_PROJECT_PAGE] stands in, never a guess. Fill it in once the
 * licence has been read from the project itself.
 */
internal object DesktopCredits {
    /** Used where this repository does not state the project's licence. */
    const val SEE_PROJECT_PAGE: String = "See the project page"

    private const val GPL3_PAGE: String = "https://www.gnu.org/licenses/gpl-3.0.html"

    val entries: List<DesktopCredit> = listOf(
        // ---- Built on: what Muses was adapted from, and the people whose documentation it follows.
        DesktopCredit(
            "BitChord",
            "The program Muses is a modified version of (see NOTICE.md); its copyright notices stay in the source.",
            "GPL-3.0-or-later",
            // NOTICE.md names no project address, so this is the licence page.
            GPL3_PAGE,
            DesktopCreditGroup.BUILT_ON,
        ),
        DesktopCredit(
            "QuickBuds",
            "Earbuds protocol documentation that the experimental Earbuds feature was written from.",
            "GPL-3.0",
            "https://github.com/spizganed/QuickBuds",
            DesktopCreditGroup.BUILT_ON,
        ),
        DesktopCredit(
            "OppoPodsManager",
            "One of the sources QuickBuds credits for the earbuds protocol.",
            "GPL-3.0",
            "https://github.com/Zhaoyi-ya/OppoPodsManager",
            DesktopCreditGroup.BUILT_ON,
        ),
        DesktopCredit(
            "OppoPods",
            "One of the sources QuickBuds credits for the earbuds protocol.",
            "GPL-3.0",
            "https://github.com/Leaf-lsgtky/OppoPods",
            DesktopCreditGroup.BUILT_ON,
        ),
        DesktopCredit(
            "Pods-Protocol-Reverse-Engineering",
            "Earbuds protocol documentation, one of the sources QuickBuds credits.",
            "CC-BY-SA-4.0 (documentation)",
            "https://github.com/Star-ZER0/Pods-Protocol-Reverse-Engineering",
            DesktopCreditGroup.BUILT_ON,
        ),
        DesktopCredit(
            "am-lyrics",
            "The Apple-like lyrics animation (credit as given in the README).",
            SEE_PROJECT_PAGE,
            "https://github.com/binimum/am-lyrics",
            DesktopCreditGroup.BUILT_ON,
        ),

        // ---- Libraries.
        DesktopCredit(
            "Kotlin and kotlinx",
            "The language, coroutines and serialization.",
            "Apache-2.0",
            "https://kotlinlang.org",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "Compose Multiplatform",
            "The user interface, shared with the Android application.",
            "Apache-2.0",
            "https://www.jetbrains.com/lp/compose-multiplatform/",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "Coil",
            "Loads and caches artwork.",
            SEE_PROJECT_PAGE,
            "https://coil-kt.github.io/coil/",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "Haze",
            "The backdrop blur behind the floating bars.",
            "Apache-2.0",
            "https://github.com/chrisbanes/haze",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "Ktor",
            "Network requests and the web server.",
            "Apache-2.0",
            "https://ktor.io",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "SLF4J",
            "Logging facade used by the libraries.",
            "MIT",
            "https://www.slf4j.org",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "NewPipeExtractor",
            "Stream URL deobfuscation, the same component the Android build uses.",
            "GPL-3.0-or-later",
            "https://github.com/TeamNewPipe/NewPipeExtractor",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "InnerTubeX",
            "YouTube stream resolution, as the phone does it.",
            SEE_PROJECT_PAGE,
            "https://github.com/MetrolistGroup/innertubex",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "FFmpeg",
            "Decoding, demuxing and resampling (the LGPL build).",
            "LGPL-2.1-or-later",
            "https://ffmpeg.org",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "JavaCPP / JavaCPP Presets",
            "The bridge from the JVM to FFmpeg.",
            "Apache-2.0",
            "https://github.com/bytedeco/javacpp",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "OpenJFX",
            "Video playback for animated cover art.",
            "GPL-2.0-with-classpath-exception",
            "https://openjfx.io",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "GraalVM JavaScript",
            "Runs source modules in a sandbox.",
            "UPL-1.0",
            "https://www.graalvm.org",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "dbus-java",
            "Media controls and the tray menu on Linux.",
            "MIT",
            "https://github.com/hypfvieh/dbus-java",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "junixsocket",
            "Unix domain sockets for the session bus.",
            "Apache-2.0",
            "https://github.com/kohlschutter/junixsocket",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "JNA",
            "Calls into Windows and system libraries.",
            SEE_PROJECT_PAGE,
            "https://github.com/java-native-access/jna",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "jsoup",
            "Reads HTML pages.",
            SEE_PROJECT_PAGE,
            "https://jsoup.org",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "ZXing",
            "Draws the QR codes.",
            SEE_PROJECT_PAGE,
            "https://github.com/zxing/zxing",
            DesktopCreditGroup.LIBRARIES,
        ),
        DesktopCredit(
            "SQLite JDBC",
            "Reads local databases.",
            SEE_PROJECT_PAGE,
            "https://github.com/xerial/sqlite-jdbc",
            DesktopCreditGroup.LIBRARIES,
        ),

        // ---- Models and runtimes.
        DesktopCredit(
            "ONNX Runtime",
            "Runs the on-device analysis models.",
            SEE_PROJECT_PAGE,
            "https://onnxruntime.ai",
            DesktopCreditGroup.MODELS,
        ),
        DesktopCredit(
            "sherpa-onnx",
            "The offline program that recognizes voice commands.",
            "Apache-2.0",
            "https://github.com/k2-fsa/sherpa-onnx",
            DesktopCreditGroup.MODELS,
        ),
        DesktopCredit(
            "NVIDIA Parakeet unified English 0.6B",
            "The voice recognition model (not bundled; downloaded when you ask).",
            "NVIDIA Open Model License",
            DesktopVoiceModelSpec.LICENCE_URL,
            DesktopCreditGroup.MODELS,
        ),
    )

    fun inGroup(group: DesktopCreditGroup): List<DesktopCredit> = entries.filter { it.group == group }
}
