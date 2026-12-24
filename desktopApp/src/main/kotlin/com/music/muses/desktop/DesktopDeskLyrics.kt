package com.music.muses.desktop

import com.music.muses.data.lyrics.LyricsTranslation
import com.music.muses.data.model.Song
import com.music.muses.data.model.durationMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.awt.Graphics2D
import java.awt.image.BufferedImage

/**
 * Desktop lyrics (experimental, Windows). Lyrics, timing and pronunciation all come from the
 * app's own code; this only reads them. It runs on its own thread because composition stops
 * while the Muses window is hidden.
 */
object DesktopDeskLyrics {
    private val persistence by lazy { DesktopPersistence() }
    private val state by lazy { MutableStateFlow(load()) }
    internal val config: StateFlow<DeskConfig> get() = state
    private val statusState = MutableStateFlow("")
    internal val status: StateFlow<String> get() = statusState

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var playback: (() -> DesktopPlaybackState)? = null
    private var worker: Thread? = null

    @Volatile private var shared: Pair<String, DesktopLyrics>? = null

    /** The player's own answer for a track, so a provider picked there is used here too. */
    fun share(songId: String, lyrics: DesktopLyrics) {
        shared = songId to lyrics
    }

    fun attach(source: () -> DesktopPlaybackState) {
        if (!DesktopPlatform.isWindows) return
        synchronized(lock) { playback = source }
        publishTray()
        ensureRunning()
    }

    fun detach() {
        val thread = synchronized(lock) {
            playback = null
            worker
        }
        thread?.join(1_000)
        DesktopTrayMenu.setDeskLyrics(null)
        DesktopAwtTray.refreshMenu()
    }

    internal fun update(change: (DeskConfig) -> DeskConfig) {
        synchronized(lock) {
            val next = change(state.value)
            if (next == state.value) return
            state.value = next
            save(next)
        }
        publishTray()
        ensureRunning()
    }

    private inline fun <reified T : Enum<T>> named(key: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == persistence.string(key) } ?: fallback

    private fun load(): DeskConfig {
        val d = DeskConfig()
        val area = persistence.string("desk_lyrics_clock").split(',').mapNotNull { it.toFloatOrNull() }
        return DeskConfig(
            enabled = persistence.boolean("desk_lyrics_enabled", false),
            style = named("desk_lyrics_style", d.style),
            side = named("desk_lyrics_side", d.side),
            pronunciation = named("desk_lyrics_pronunciation", d.pronunciation),
            genreLookup = persistence.boolean("desk_lyrics_genre", true),
            keepClearOfClock = persistence.boolean("desk_lyrics_keep_clock", true),
            clock = if (area.size == 4) DeskClockArea(area[0], area[1], area[2], area[3]) else d.clock,
        )
    }

    private fun save(c: DeskConfig) {
        persistence.saveBoolean("desk_lyrics_enabled", c.enabled)
        persistence.saveString("desk_lyrics_style", c.style.name)
        persistence.saveString("desk_lyrics_side", c.side.name)
        persistence.saveString("desk_lyrics_pronunciation", c.pronunciation.name)
        persistence.saveBoolean("desk_lyrics_genre", c.genreLookup)
        persistence.saveBoolean("desk_lyrics_keep_clock", c.keepClearOfClock)
        persistence.saveString("desk_lyrics_clock", "${c.clock.left},${c.clock.right},${c.clock.top},${c.clock.bottom}")
    }

    private fun publishTray() {
        if (!DesktopPlatform.isWindows || synchronized(lock) { playback } == null) return
        val c = state.value
        val styles = DeskStyle.entries.map { s -> DeskTrayItem(s.label, c.style == s, { update { it.copy(style = s) } }) }
        val sides = DeskSide.entries.map { s -> DeskTrayItem(s.label, c.side == s, { update { it.copy(side = s) } }) }
        val said = DeskPronunciation.entries.map { p ->
            DeskTrayItem(p.label, c.pronunciation == p, { update { it.copy(pronunciation = p) } })
        }
        DesktopTrayMenu.setDeskLyrics(
            DeskTrayItem(
                DesktopStrings["desk_lyrics_title", "Desktop lyrics"],
                children = listOf(
                    DeskTrayItem(if (c.enabled) "On" else "Off", c.enabled, { update { it.copy(enabled = !it.enabled) } }),
                    DeskTrayItem("Style", children = styles),
                    DeskTrayItem("Position", children = sides),
                    DeskTrayItem("Pronunciation", children = said),
                ),
            ),
        )
        DesktopAwtTray.refreshMenu()
    }

    private fun ensureRunning() {
        synchronized(lock) {
            if (!state.value.enabled || playback == null || worker?.isAlive == true) return
            worker = Thread({ Session().run() }, "muses-desk-lyrics").apply {
                isDaemon = true
                start()
            }
        }
    }

    private class Romanized(val of: DesktopLyrics, val lines: List<com.music.muses.data.lyrics.LyricLine>)

    /** Everything one run of the thread owns. */
    private class Session {
        private var songId: String? = null
        @Volatile private var own: Pair<String, DesktopLyrics?>? = null
        @Volatile private var romanized: Romanized? = null
        @Volatile private var genre: Pair<String, String?>? = null
        private var askedLyrics: String? = null
        private var askedGenre: String? = null
        private var askedRomanized: DesktopLyrics? = null
        private var providers = ""

        private var scene: DeskScene? = null
        private var sceneKey: List<Any?> = emptyList()
        private var layers: List<DeskWin.Layer> = emptyList()
        private var images: List<Pair<BufferedImage, BufferedImage>> = emptyList()

        private var screen = DeskScreen(1919, 1079, 0, 1031)
        private var reduced = false
        private var hidden = false
        private var checkedAt = 0L
        private var index = -2
        private var changedAt = 0L
        private var stepped = false
        private var seeks = 0
        private var drawnPosition = -1L

        fun run() {
            var failed = false
            try {
                while (state.value.enabled) {
                    val source = synchronized(lock) { playback } ?: break
                    DeskWin.pump()
                    Thread.sleep(frame(source()))
                }
            } catch (failure: Throwable) {
                failed = true
                statusState.value = "Desktop lyrics stopped: ${failure.message}"
                DesktopTrackLog.log("desktop lyrics stopped: $failure")
            } finally {
                closeLayers()
                synchronized(lock) { if (worker === Thread.currentThread()) worker = null }
                // Switched off and straight back on while this thread was still closing.
                if (!failed) ensureRunning()
            }
        }

        private fun closeLayers() {
            layers.forEach { it.close() }
            layers = emptyList()
            images = emptyList()
            scene = null
            sceneKey = emptyList()
        }

        private fun idle(message: String): Long {
            layers.forEach { it.hide() }
            drawnPosition = -1L
            statusState.value = message
            return 100L
        }

        private fun refreshSystem(now: Long) {
            if (now - checkedAt < 500_000_000L) return
            checkedAt = now
            screen = DeskWin.screen()
            reduced = DesktopAppearanceSettings.reduceAnimation.value || DeskWin.animationsOff()
            val windows = DeskWin.windowRects()
            hidden = DeskWin.fullscreen() || (layers.isNotEmpty() && layers.all { DeskWin.covered(it.pane, windows) })
            // Explorer restarting takes the windows with it.
            if (layers.any { !it.alive() }) closeLayers() else layers.forEach { it.place() }

            val p = DesktopPersistence()
            val signature = "${p.boolean(DesktopLyricsClient.KEY_SYNCED_LYRICS, true)}|" +
                "${p.boolean(DesktopLyricsClient.KEY_PRIORITIZE_SYLLABLES, false)}|" +
                "${p.lyricsSourceOrder()}|${p.lyricsEnabledSources()}"
            if (signature != providers) {
                if (providers.isNotEmpty()) {
                    shared = null
                    own = null
                    askedLyrics = null
                }
                providers = signature
            }
        }

        private fun lyricsFor(song: Song, durationMs: Long): DesktopLyrics? {
            if (!DesktopPersistence().boolean(DesktopLyricsClient.KEY_SYNCED_LYRICS, true)) return null
            shared?.takeIf { it.first == song.videoId }?.let { return it.second }
            own?.takeIf { it.first == song.videoId }?.let { return it.second }
            val length = durationMs.takeIf { it > 0L } ?: song.durationMillis()
            if (length > 0L && askedLyrics != song.videoId) {
                askedLyrics = song.videoId
                scope.launch {
                    val found = DesktopLyricsClient.lookup(song, length).getOrNull()
                    own = song.videoId to found
                }
            }
            return null
        }

        /** Draws at most one frame and says how long to sleep. */
        private fun frame(playing: DesktopPlaybackState): Long {
            val now = System.nanoTime()
            refreshSystem(now)
            val c = state.value
            val song = playing.song ?: return idle("Waiting for a song")
            if (song.videoId != songId) {
                songId = song.videoId
                index = -2
                closeLayers()
            }
            if (hidden) {
                statusState.value = "Paused: desktop is covered"
                return 200L
            }
            val length = if (playing.isLoading) 0L else playing.durationMs
            val lyrics = lyricsFor(song, length) ?: return idle("No synced lyrics for this song yet")
            if (!DeskTiming.isSynced(lyrics.lines)) return idle("These lyrics are not synced")

            if (c.pronunciation != DeskPronunciation.OFF && askedRomanized !== lyrics) {
                askedRomanized = lyrics
                scope.launch {
                    val answer = LyricsTranslation.romanize(song.videoId, lyrics.lines, "en")
                    if (answer is LyricsTranslation.RomanizationResult.Romanized) romanized = Romanized(lyrics, answer.lines)
                }
            }
            if (c.style == DeskStyle.AUTO && c.genreLookup && askedGenre != song.videoId) {
                askedGenre = song.videoId
                scope.launch { genre = song.videoId to DeskGenreLookup.genre(song.title, song.artist) }
            }

            val playingNow = playing.isPlaying && !playing.awaitingAudio && !playing.isLoading
            val since = if (playingNow) ((now - playing.positionSampledAtNanos) / 1_000_000L).coerceIn(0L, 600L) else 0L
            val position = playing.positionMs + since

            val said = romanized?.takeIf { it.of === lyrics && c.pronunciation != DeskPronunciation.OFF }?.lines
            val found = genre?.takeIf { it.first == song.videoId && c.genreLookup }?.second
            val style = DeskGenre.resolve(c.style, found, song.title, song.albumName)
            val key = listOf(lyrics, said, style, c, screen)
            if (scene == null || key != sceneKey) {
                sceneKey = key
                scene = DeskScene(lyrics.lines, said, style, c, screen)
                drawnPosition = -1L
            }
            val current = scene ?: return 100L

            val panes = current.panes()
            if (layers.map { it.pane } != panes) {
                layers.forEach { it.close() }
                layers = panes.mapNotNull { DeskWin.Layer.open(it) }
                if (layers.size != panes.size) {
                    closeLayers()
                    statusState.value = "Could not attach to the desktop"
                    return 2_000L
                }
                images = panes.map { DeskDraw.image(it.width, it.height) to DeskDraw.backdrop(it.width, it.height, it.right, it.centre) }
                drawnPosition = -1L
            }

            val line = DeskTiming.lineAt(lyrics.lines, position)
            if (line != index) {
                stepped = index >= -1 && line - index in 1..2 && playing.seeks == seeks
                index = line
                changedAt = now
                drawnPosition = -1L
            }
            seeks = playing.seeks

            val elapsed = (now - changedAt) / 1_000_000f
            val moving = stepped && !reduced && elapsed < DeskSpring.DURATION_MS + 50f
            // Paused and settled: the last frame stays on the desktop and nothing is redrawn.
            if (!moving && position == drawnPosition) return 80L
            drawnPosition = position
            val spring = DeskSpring.ease(elapsed / DeskSpring.DURATION_MS)

            layers.forEachIndexed { i, layer ->
                val (image, backdrop) = images[i]
                val g: Graphics2D = DeskDraw.graphics(image)
                g.composite = java.awt.AlphaComposite.Src
                g.drawImage(backdrop, 0, 0, null)
                g.composite = java.awt.AlphaComposite.SrcOver
                current.draw(g, layer.pane, index, position, spring, stepped, reduced)
                g.dispose()
                if (!layer.show(image)) statusState.value = "Windows refused the desktop layer"
                else statusState.value = "Showing on the ${layer.hostName}, ${style.label} style, lyrics from ${lyrics.source}"
            }
            return if (moving) 14L else 30L
        }
    }
}

/** One line of the tray submenu. */
internal class DeskTrayItem(
    val label: String,
    val checked: Boolean = false,
    val action: (() -> Unit)? = null,
    val children: List<DeskTrayItem> = emptyList(),
)
