package com.music.muses.desktop

import com.music.muses.data.lyrics.LrcLib
import com.music.muses.data.lyrics.LyricLine
import com.music.muses.data.lyrics.toEnhancedLrc
import com.music.muses.data.lyrics.toLrc
import com.music.muses.data.lyrics.withBackgroundVocals
import com.music.muses.data.model.Song
import com.music.muses.data.model.artworkAt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * The single source of truth for downloads.
 *
 * Lives beside the audio: `.muses/index.json`, `.muses/covers/`, `.muses/lyrics/`.
 */
class DesktopDownloadLibrary(private val root: Path) {

    @Serializable
    data class Entry(
        val videoId: String,
        val title: String,
        val artist: String,
        val thumbnailUrl: String? = null,
        val durationText: String? = null,
        val artistId: String? = null,
        val albumId: String? = null,
        val albumName: String? = null,
        val localUri: String? = null,
        val audioPath: String? = null,
        val isVideo: Boolean = false,
        val isVideoOrigin: Boolean = false,
        val setVideoId: String? = null,
        val fromAutoplay: Boolean = false,
        val localDateAddedSeconds: Long? = null,
        val localDateModifiedSeconds: Long? = null,
        val sourceQuality: String? = null,
        val isExplicit: Boolean? = null,
        val coverFile: String? = null,
        val lyricsFile: String? = null,
        val addedAt: Long = 0L,
        val lyricsAttemptAt: Long = 0L,
    )

    @Serializable
    private data class Index(val entries: List<Entry> = emptyList())

    private val data: Path = root.resolve(".muses")
    private val indexFile: Path = data.resolve("index.json")
    private val covers: Path = data.resolve("covers")
    private val lyricsDir: Path = data.resolve("lyrics")
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val lock = Any()

    /** Set only once the index has really been read or written. */
    private var cache: LinkedHashMap<String, Entry>? = null
    private var coverIndex: Map<String, String>? = null

    /** Null when the index is there but cannot be read, so nothing may overwrite it. */
    private fun read(): LinkedHashMap<String, Entry>? {
        cache?.let { return it }
        // Not cached: a folder that is away now may come back with its index.
        if (!Files.exists(indexFile)) return if (Files.notExists(indexFile)) LinkedHashMap() else null
        val text: String = runCatching { Files.readString(indexFile) }.getOrNull() ?: return null
        val index: Index = runCatching { json.decodeFromString(Index.serializer(), text) }.getOrElse {
            // Damaged: keep a copy for recovery and start again.
            val kept: Boolean = runCatching {
                Files.move(indexFile, data.resolve("index.json.bad-${System.currentTimeMillis()}"))
            }.isSuccess
            return if (kept) LinkedHashMap() else null
        }
        val map = LinkedHashMap<String, Entry>()
        index.entries.forEach { map[it.videoId] = it }
        cache = map
        return map
    }

    private fun change(edit: (LinkedHashMap<String, Entry>) -> Unit): Boolean = synchronized(lock) {
        val current: LinkedHashMap<String, Entry> = read() ?: return@synchronized false
        val next = LinkedHashMap<String, Entry>(current)
        edit(next)
        if (next == current) return@synchronized true
        runCatching {
            val text: String = json.encodeToString(Index.serializer(), Index(next.values.toList()))
            write(indexFile, text.toByteArray(Charsets.UTF_8))
            cache = next
            coverIndex = null
        }.onFailure { DesktopTrackLog.log("downloads: could not write the index: ${it.message}") }.isSuccess
    }

    private fun write(target: Path, bytes: ByteArray) {
        Files.createDirectories(target.parent)
        val temporary: Path = Files.createTempFile(target.parent, "write", ".tmp")
        try {
            Files.write(temporary, bytes)
            runCatching {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            }.getOrElse { Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING) }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun entry(videoId: String): Entry? = synchronized(lock) { read()?.get(videoId) }

    private fun entries(): List<Entry> = synchronized(lock) { read()?.values?.toList().orEmpty() }

    /** Newest first. */
    fun songs(): List<Song> = entries().sortedByDescending { it.addedAt }.map { it.toSong() }

    fun add(song: Song, addedAt: Long = System.currentTimeMillis()): Boolean = change { map ->
        val old: Entry? = map[song.videoId]
        map[song.videoId] = entryOf(song, addedAt).copy(
            coverFile = old?.coverFile,
            lyricsFile = old?.lyricsFile,
            lyricsAttemptAt = old?.lyricsAttemptAt ?: 0L,
        )
    }

    /** Takes the old newest-first list. Existing entries are left alone. */
    fun importSongs(songs: List<Song>, now: Long = System.currentTimeMillis()): Boolean = change { map ->
        songs.forEachIndexed { position, song -> map.putIfAbsent(song.videoId, entryOf(song, now - position)) }
    }

    /** The list the app starts with; imports the Preferences list the first time. */
    fun load(persistence: DesktopPersistence): List<Song> {
        if (!persistence.boolean(KEY_IMPORTED, false)) {
            val old: List<Song> = persistence.downloads()
            if (old.isNotEmpty() && !importSongs(old)) return old
            persistence.saveBoolean(KEY_IMPORTED, true)
        }
        return songs()
    }

    /** Forgets only files that are certainly gone: their folder is there and they are not. */
    fun prune() {
        change { map ->
            val gone: List<String> = map.values.filter { item ->
                val path: Path? = pathOf(item.audioPath)
                path != null && path.parent?.let { Files.isDirectory(it) } == true && Files.notExists(path)
            }.map { it.videoId }
            gone.forEach { id -> map.remove(id)?.let(::deleteExtras) }
            if (gone.isNotEmpty()) DesktopTrackLog.log("downloads: forgetting ${gone.size} deleted file(s)")
        }
    }

    fun audioPath(videoId: String): Path? = pathOf(entry(videoId)?.audioPath)?.takeIf(::hasBytes)

    /** The saved cover for this artwork at any size. */
    fun coverFor(url: String): Path? {
        val name: String = synchronized(lock) {
            val map: Map<String, String> = coverIndex ?: read()?.values?.mapNotNull { item ->
                val key: String = item.thumbnailUrl.artworkAt(1) ?: return@mapNotNull null
                val file: String = item.coverFile ?: return@mapNotNull null
                key to file
            }?.toMap().orEmpty().also { if (cache != null) coverIndex = it }
            map[url.artworkAt(1) ?: url]
        } ?: return null
        return covers.resolve(name).takeIf(::hasBytes)
    }

    fun lyrics(videoId: String): List<LyricLine>? {
        val name: String = entry(videoId)?.lyricsFile ?: return null
        val raw: String = runCatching { Files.readString(lyricsDir.resolve(name)) }.getOrNull() ?: return null
        val timed: List<LyricLine> = LrcLib.parseLrc(raw)
        // Unsynced lyrics are saved as bare rows, which the LRC parser skips.
        val lines: List<LyricLine> = timed.ifEmpty { raw.lines().map { LyricLine(0L, it.trim()) } }
        return lines.takeIf { all -> all.any { it.text.isNotBlank() } }?.withBackgroundVocals()
    }

    fun saveLyrics(videoId: String, lines: List<LyricLine>) {
        val text: String = lines.toEnhancedLrc().ifBlank { lines.toLrc() }
        if (text.isBlank()) return
        saveExtra(videoId, lyricsDir, "${key(videoId)}.lrc", text.toByteArray(Charsets.UTF_8)) { item, name ->
            item.copy(lyricsFile = name)
        }
    }

    private fun saveExtra(videoId: String, folder: Path, name: String, bytes: ByteArray, set: (Entry, String) -> Entry) {
        synchronized(lock) {
            // Deleted while its extras were being fetched: write nothing.
            if (read()?.containsKey(videoId) != true) return
            write(folder.resolve(name), bytes)
            change { map -> map[videoId]?.let { map[videoId] = set(it, name) } }
        }
    }

    /** Removes the record with its cover and lyrics. The audio is the download manager's to delete. */
    fun remove(videoId: String) {
        var removed: Entry? = null
        if (change { map -> removed = map.remove(videoId) }) removed?.let(::deleteExtras)
    }

    private fun deleteExtras(item: Entry) {
        runCatching { item.coverFile?.let { Files.deleteIfExists(covers.resolve(it)) } }
        runCatching { item.lyricsFile?.let { Files.deleteIfExists(lyricsDir.resolve(it)) } }
    }

    /** Cover and lyrics for one download. Never throws except to cancel. */
    suspend fun fetchExtras(videoId: String) {
        try {
            val item: Entry = entry(videoId) ?: return
            if (audioPath(videoId) == null) return
            fetchCover(item)
            fetchLyrics(item)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            DesktopTrackLog.log("downloads: extras failed for $videoId: ${failure.message}")
        }
    }

    private fun fetchCover(item: Entry) {
        if (item.coverFile != null && hasBytes(covers.resolve(item.coverFile))) return
        val original: String = item.thumbnailUrl?.takeIf { it.isNotBlank() } ?: return
        val bytes: ByteArray = listOfNotNull(original.artworkAt(1200), original).distinct()
            .firstNotNullOfOrNull { url -> runCatching { fetchImage(url) }.getOrNull() } ?: return
        val extension: String = if (bytes[0] == 0x89.toByte()) "png" else "jpg"
        saveExtra(item.videoId, covers, "${key(item.videoId)}.$extension", bytes) { old, name ->
            old.copy(coverFile = name)
        }
    }

    private fun fetchImage(url: String): ByteArray? {
        val connection = URI(url).toURL().openConnection()
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        val bytes: ByteArray = connection.getInputStream().use { it.readBytes() }
        return bytes.takeIf { it.size > 12 }
    }

    private suspend fun fetchLyrics(item: Entry) {
        if (item.lyricsFile != null && hasBytes(lyricsDir.resolve(item.lyricsFile))) return
        if (System.currentTimeMillis() - item.lyricsAttemptAt < RETRY_MS) return
        val result: Result<DesktopLyrics>? = withTimeoutOrNull(30_000L) { DesktopLyricsClient.lookup(item.toSong()) }
        val found: DesktopLyrics? = result?.getOrNull()
        if (found != null) {
            saveLyrics(item.videoId, found.lines)
        } else if (result?.exceptionOrNull()?.message == "Lyrics unavailable" && online()) {
            change { map ->
                map[item.videoId]?.let { map[item.videoId] = it.copy(lyricsAttemptAt = System.currentTimeMillis()) }
            }
        } else {
            // Offline or switched off: do not leave a cached miss for the player to find.
            DesktopLyricsClient.forget(item.videoId)
        }
    }

    private fun online(): Boolean = runCatching {
        val connection = URI("https://lrclib.net").toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 5_000
        connection.readTimeout = 5_000
        try {
            connection.responseCode > 0
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var backfilling: Boolean = false

    fun fetchExtrasLater(videoId: String) {
        scope.launch { fetchExtras(videoId) }
    }

    /** Once per run, one song at a time. */
    fun startBackfill() {
        synchronized(lock) {
            if (backfilling) return
            backfilling = true
        }
        scope.launch { entries().sortedByDescending { it.addedAt }.forEach { fetchExtras(it.videoId) } }
    }

    private fun entryOf(song: Song, addedAt: Long): Entry = Entry(
        videoId = song.videoId,
        title = song.title,
        artist = song.artist,
        thumbnailUrl = song.thumbnailUrl,
        durationText = song.durationText,
        artistId = song.artistId,
        albumId = song.albumId,
        albumName = song.albumName,
        localUri = song.localUri,
        audioPath = song.localPath,
        isVideo = song.isVideo,
        isVideoOrigin = song.isVideoOrigin,
        setVideoId = song.setVideoId,
        fromAutoplay = song.fromAutoplay,
        localDateAddedSeconds = song.localDateAddedSeconds,
        localDateModifiedSeconds = song.localDateModifiedSeconds,
        sourceQuality = song.sourceQuality,
        isExplicit = song.isExplicit,
        addedAt = addedAt,
    )

    private fun Entry.toSong(): Song = Song(
        videoId = videoId,
        title = title,
        artist = artist,
        thumbnailUrl = thumbnailUrl,
        durationText = durationText,
        artistId = artistId,
        albumId = albumId,
        albumName = albumName,
        localUri = localUri,
        localPath = audioPath,
        isVideo = isVideo,
        isVideoOrigin = isVideoOrigin,
        setVideoId = setVideoId,
        fromAutoplay = fromAutoplay,
        localDateAddedSeconds = localDateAddedSeconds,
        localDateModifiedSeconds = localDateModifiedSeconds,
        sourceQuality = sourceQuality,
        isExplicit = isExplicit,
    )

    private fun pathOf(value: String?): Path? = value?.let { runCatching { Path.of(it) }.getOrNull() }

    private fun hasBytes(path: Path): Boolean =
        Files.isRegularFile(path) && runCatching { Files.size(path) > 0L }.getOrDefault(false)

    private fun key(videoId: String): String = MessageDigest.getInstance("SHA-256")
        .digest(videoId.toByteArray(Charsets.UTF_8))
        .take(16)
        .joinToString("") { "%02x".format(it) }

    companion object {
        private const val KEY_IMPORTED = "downloads_imported_to_library"
        private const val RETRY_MS = 7L * 24L * 60L * 60L * 1_000L

        /** Music/Muses, or the folder an earlier build already made. */
        fun folder(): Path {
            val music: Path = Path.of(System.getProperty("user.home"), "Music")
            return DesktopLegacyMigration.existingDownloadsDir(music) ?: music.resolve("Muses")
        }

        val shared: DesktopDownloadLibrary by lazy { DesktopDownloadLibrary(folder()) }
    }
}
