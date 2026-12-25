package com.music.muses.desktop

import com.music.muses.data.lyrics.LyricLine
import com.music.muses.data.model.Song
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DesktopDownloadLibraryTest {

    private val scratch: Path = Files.createTempDirectory("muses-library")

    @AfterTest
    fun cleanUp() {
        scratch.toFile().deleteRecursively()
    }

    private fun song(id: String): Song = Song(
        videoId = id,
        title = "title $id",
        artist = "artist",
        thumbnailUrl = "https://example.com/$id=w120-h120",
        albumName = "album",
        localPath = scratch.resolve("$id.m4a").toString(),
    )

    @Test
    fun `the index survives a reload`() {
        DesktopDownloadLibrary(scratch).add(song("a"), addedAt = 1L)
        DesktopDownloadLibrary(scratch).add(song("b"), addedAt = 2L)
        val songs: List<Song> = DesktopDownloadLibrary(scratch).songs()
        assertEquals(listOf("b", "a"), songs.map { it.videoId })
        assertEquals("album", songs.last().albumName)
        assertEquals(song("a").localPath, songs.last().localPath)
    }

    @Test
    fun `the old list is imported in order, without a cap or duplicates`() {
        val old: List<Song> = (0 until 250).map { song("s$it") }
        val library = DesktopDownloadLibrary(scratch)
        library.importSongs(old, now = 1_000L)
        library.importSongs(old, now = 2_000L)
        assertEquals(old.map { it.videoId }, library.songs().map { it.videoId })
    }

    @Test
    fun `a cover is found at any size`() {
        val library = DesktopDownloadLibrary(scratch)
        library.add(song("a"))
        Files.createDirectories(scratch.resolve(".muses/covers"))
        Files.write(scratch.resolve(".muses/covers/a.jpg"), ByteArray(20))
        // Written through the index, as fetching would.
        val index: Path = scratch.resolve(".muses/index.json")
        Files.writeString(index, Files.readString(index).replace("\"coverFile\":null", "\"coverFile\":\"a.jpg\""))
        val reloaded = DesktopDownloadLibrary(scratch)
        assertNotNull(reloaded.coverFor("https://example.com/a=w1200-h1200"))
        assertNull(reloaded.coverFor("https://example.com/b=w120-h120"))
    }

    @Test
    fun `lyrics come back as saved`() {
        val library = DesktopDownloadLibrary(scratch)
        library.add(song("a"))
        library.saveLyrics("a", listOf(LyricLine(1_000L, "first"), LyricLine(3_000L, "second")))
        val lines: List<LyricLine> = DesktopDownloadLibrary(scratch).lyrics("a")!!
        assertEquals(listOf(1_000L to "first", 3_000L to "second"), lines.map { it.timeMs to it.text })
        library.remove("a")
        assertNull(library.lyrics("a"))
    }
}
