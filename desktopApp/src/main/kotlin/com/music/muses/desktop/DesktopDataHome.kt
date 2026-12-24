package com.music.muses.desktop

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/*
 * DEV D1: where Muses keeps what is slow or tedious to get back: the voice model and program, the
 * trained wake word, the playlist covers and the start-up pictures.
 *
 * WHY THIS EXISTS. The Windows installer is a per-user one, and a per-user install goes to
 * `%LOCALAPPDATA%\Muses`. These folders live inside it by default (`%LOCALAPPDATA%\Muses\voice`, ...), so
 * a normal person gets what they expect: removing the app removes its data, a clean uninstall. Someone who
 * builds and tests Muses all day does not want to download the voice model and retrain the wake word after
 * every reinstall, so there is an opt-in switch (Settings > Developer mode > "Keep my data when Muses is
 * uninstalled"). On, the data lives in `%LOCALAPPDATA%\MusesData`, which no installer owns, so an uninstall,
 * a reinstall, an update or a test build leaves it alone. The switch is itself a setting, so it survives
 * the reinstall it exists for.
 *
 * WHERE, in order: the environment variable MUSES_DATA_DIR (a portable test build can point at any
 * folder), then the folder chosen in Settings > Developer mode, then `MusesData` when the keep switch is on,
 * then the default (inside the install folder). Linux is unchanged (`$XDG_DATA_HOME/muses`, which no
 * installer touches).
 *
 * MOVING. On start-up [migrate] moves each folder from where it used to be (the old install-folder
 * location, or the folder used last time) to where it belongs now, once, and never overwrites a folder
 * that already has something in it. A move on one drive is an instant rename; across drives it is a
 * copy that is checked before the original is removed. If anything fails the data is simply left where
 * it was and [folder] keeps pointing at it, so a failed move can never lose or hide a model.
 * With MUSES_DATA_DIR set nothing is moved at all: such a run only reads and writes that folder.
 */
internal object DesktopDataHome {

    const val ENV: String = "MUSES_DATA_DIR"

    /** The folders under the data root that hold durable data. */
    val NAMES: List<String> = listOf("voice", "covers", "boot-images", "desk-lyrics")

    private const val KEY_OVERRIDE = "data_dir_override"
    private const val KEY_KEEP = "keep_data_outside_install"
    private const val KEY_APPLIED = "data_dir_applied"
    private const val KEY_VOICE_MODEL_DIR = "voice_model_dir"

    private val persistence: DesktopPersistence by lazy { DesktopPersistence() }

    // ---- where (pure) -------------------------------------------------------------------------

    private fun localAppData(env: (String) -> String?, home: String): Path =
        env("LOCALAPPDATA")?.takeIf { it.isNotBlank() }?.let(Paths::get) ?: Paths.get(home, "AppData", "Local")

    private fun xdgData(env: (String) -> String?, home: String): Path =
        env("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }?.let(Paths::get) ?: Paths.get(home, ".local", "share")

    /**
     * Where durable data lives now. [saved] is the folder chosen in Settings, if any; [keep] is the
     * "keep my data when Muses is uninstalled" switch. Off (the default) is the folder the app is
     * installed in, so uninstalling removes it, as people expect.
     */
    fun rootFor(env: (String) -> String?, home: String, windows: Boolean, saved: String?, keep: Boolean = false): Path {
        env(ENV)?.takeIf { it.isNotBlank() }?.let { return Paths.get(it) }
        saved?.takeIf { it.isNotBlank() }?.let { return Paths.get(it) }
        if (windows && keep) return localAppData(env, home).resolve("MusesData")
        return legacyRootFor(env, home, windows)
    }

    /** The default home of the data: inside the per-user install folder on Windows. */
    fun legacyRootFor(env: (String) -> String?, home: String, windows: Boolean): Path =
        if (windows) localAppData(env, home).resolve("Muses") else xdgData(env, home).resolve("muses")

    /**
     * What a saved path becomes when its folder moved from [from] to [to]; null when it was not inside
     * [from]. Windows paths ignore letter case.
     */
    fun rebase(saved: String, from: Path, to: Path, windows: Boolean): String? {
        val fromText = from.toString().trimEnd('\\', '/')
        val savedText = saved.trim()
        val same = if (windows) savedText.startsWith(fromText, ignoreCase = true) else savedText.startsWith(fromText)
        if (!same) return null
        val rest = savedText.substring(fromText.length)
        if (rest.isNotEmpty() && rest[0] != '\\' && rest[0] != '/') return null
        return to.toString().trimEnd('\\', '/') + rest
    }

    // ---- where (live) -------------------------------------------------------------------------

    private val home: String get() = System.getProperty("user.home").orEmpty()

    /** The folder chosen in Settings > Developer mode; null when the default is in use. */
    fun savedOverride(): String? = runCatching { persistence.string(KEY_OVERRIDE, "").ifBlank { null } }.getOrNull()

    /** Takes effect at the next start; the data moves then. Null goes back to the default. */
    fun setOverride(path: String?) = persistence.saveString(KEY_OVERRIDE, path.orEmpty())

    fun envOverride(): String? = System.getenv(ENV)?.takeIf { it.isNotBlank() }

    /** The "keep my data when Muses is uninstalled" switch. Off by default; it is saved, so it outlives a reinstall. */
    fun keepData(): Boolean = runCatching { persistence.boolean(KEY_KEEP, false) }.getOrDefault(false)

    /** Takes effect at the next start; the data moves then. */
    fun setKeepData(value: Boolean) = persistence.saveBoolean(KEY_KEEP, value)

    fun root(): Path = rootFor(System::getenv, home, DesktopPlatform.isWindows, savedOverride(), keepData())

    fun legacyRoot(): Path = legacyRootFor(System::getenv, home, DesktopPlatform.isWindows)

    /** The folders data might still be in from an earlier build or an earlier chosen folder. */
    private fun sources(): List<Path> {
        if (envOverride() != null) return emptyList() // an env-pointed run never takes anything from anywhere
        val target = root()
        val applied = runCatching { persistence.string(KEY_APPLIED, "").ifBlank { null } }.getOrNull()?.let(Paths::get)
        return listOfNotNull(applied, legacyRoot()).filter { it != target }.distinct()
    }

    /**
     * The folder to read and write for [name] (one of [NAMES]). Normally under [root]; if the data has
     * not been moved yet (or a move failed) it is wherever the data still is, so nothing ever looks lost.
     */
    fun folder(name: String): Path {
        val target = root().resolve(name)
        if (hasContent(target)) return target
        for (source in sources()) {
            val from = source.resolve(name)
            if (hasContent(from)) return from
        }
        return target
    }

    /** True when [dir] is inside the folder the installed app lives in (so an uninstall would delete it). */
    fun isInsideInstall(dir: Path = root()): Boolean {
        val install = installDir() ?: return false
        return runCatching { dir.toAbsolutePath().normalize().startsWith(install.toAbsolutePath().normalize()) }.getOrDefault(false)
    }

    /** The folder of the installed app, from the launcher the packager sets; null when run from a build tree. */
    fun installDir(): Path? =
        System.getProperty("jpackage.app-path")?.takeIf { it.isNotBlank() }?.let { runCatching { Paths.get(it).parent }.getOrNull() }

    // ---- moving -------------------------------------------------------------------------------

    /** Call once, first thing in `main` (after the settings migration). Returns what it did, for the log. */
    fun migrate(): List<String> {
        val notes = ArrayList<String>()
        runCatching {
            val target = root()
            val srcs = sources()
            if (srcs.isNotEmpty()) {
                val moved = migrateInto(target, srcs, NAMES) { notes.add(it) }
                // A voice model folder saved as an absolute path inside the old folder must follow the move.
                if ("voice" in moved) {
                    val saved = persistence.string(KEY_VOICE_MODEL_DIR, "")
                    val from = moved.getValue("voice")
                    if (saved.isNotBlank()) {
                        rebase(saved, from, target.resolve("voice"), DesktopPlatform.isWindows)?.let {
                            persistence.saveString(KEY_VOICE_MODEL_DIR, it)
                            notes.add("voice model folder setting updated")
                        }
                    }
                }
            }
            if (envOverride() == null) persistence.saveString(KEY_APPLIED, target.toString())
        }.onFailure { notes.add("data folder migration failed: ${it.javaClass.simpleName}") }
        return notes
    }

    /**
     * Moves every folder in [names] that [target] lacks from the first of [sources] that has it.
     * Returns, for each folder moved, the folder it came from. Never overwrites, never deletes
     * anything unless it was copied completely first.
     */
    internal fun migrateInto(target: Path, sources: List<Path>, names: List<String>, log: (String) -> Unit): Map<String, Path> {
        val moved = LinkedHashMap<String, Path>()
        for (name in names) {
            val to = target.resolve(name)
            if (hasContent(to)) continue
            val from = sources.map { it.resolve(name) }.firstOrNull { hasContent(it) } ?: continue
            if (moveDirectory(from, to)) {
                moved[name] = from
                log("moved $name to ${to.parent}")
            } else {
                log("could not move $name; it stays in ${from.parent}")
            }
        }
        return moved
    }

    /** [allowRename] false forces the copy-and-check route (what happens across drives); tests use it. */
    internal fun moveDirectory(from: Path, to: Path, allowRename: Boolean = true): Boolean {
        return try {
            Files.createDirectories(to.parent)
            if (Files.exists(to)) deleteRecursively(to) // an empty leftover folder
            if (allowRename) {
                try {
                    Files.move(from, to)
                    return true
                } catch (_: Exception) {
                    // another drive, or something holds a file open: copy, check, then remove the original
                }
            }
            copyRecursively(from, to)
            if (sameTree(from, to)) {
                deleteRecursively(from)
                true
            } else {
                deleteRecursively(to)
                false
            }
        } catch (_: Exception) {
            runCatching { if (Files.exists(from)) deleteRecursively(to) }
            false
        }
    }

    // ---- small file helpers ---------------------------------------------------------------------

    fun hasContent(dir: Path): Boolean =
        Files.isDirectory(dir) && runCatching { Files.list(dir).use { it.findFirst().isPresent } }.getOrDefault(false)

    private fun copyRecursively(from: Path, to: Path) {
        Files.walk(from).use { paths ->
            paths.forEach { p ->
                val dest = to.resolve(from.relativize(p).toString())
                if (Files.isDirectory(p)) Files.createDirectories(dest) else Files.copy(p, dest)
            }
        }
    }

    private fun deleteRecursively(dir: Path) {
        if (!Files.exists(dir)) return
        Files.walk(dir).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) } }
    }

    /** Same number of files and same total size: enough to catch a copy that stopped half way. */
    private fun sameTree(a: Path, b: Path): Boolean = measure(a) == measure(b)

    /** (files, bytes) of everything under [dir]. */
    fun measure(dir: Path): Pair<Long, Long> {
        if (!Files.isDirectory(dir)) return 0L to 0L
        var files = 0L
        var bytes = 0L
        runCatching {
            Files.walk(dir).use { paths ->
                paths.filter(Files::isRegularFile).forEach { p ->
                    files += 1
                    bytes += runCatching { Files.size(p) }.getOrDefault(0L)
                }
            }
        }
        return files to bytes
    }
}
