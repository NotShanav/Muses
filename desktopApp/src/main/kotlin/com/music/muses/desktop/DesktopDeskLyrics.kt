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

    /** Dragged positions as fractions of the screen, one per style and side. */
    private val spots = java.util.concurrent.ConcurrentHashMap<String, Pair<Float, Float>>()

    private fun sideName(pane: DeskPane): String = if (pane.centre) "CENTRE" else if (pane.right) "RIGHT" else "LEFT"

    private fun spotKey(style: DeskStyle, pane: DeskPane): String = "desk_lyrics_pos_${style.name}_${sideName(pane)}"

    private fun spot(key: String): Pair<Float, Float> = spots.getOrPut(key) {
        val saved = persistence.string(key).split(',').mapNotNull { it.toFloatOrNull() }
        if (saved.size == 2) saved[0] to saved[1] else 0f to 0f
    }

    private fun saveSpot(key: String) {
        val (x, y) = spot(key)
        persistence.saveString(key, "$x,$y")
    }

    /** Sizes set with the wheel, one per style and side; 1 is the style's own. */
    private val sizes = java.util.concurrent.ConcurrentHashMap<String, Float>()

    private fun sizeKey(style: DeskStyle, side: String): String = "desk_lyrics_size_${style.name}_$side"

    private fun size(key: String): Float = sizes.getOrPut(key) {
        DeskResize.parse(persistence.string(key))
    }

    private val songStyles by lazy {
        DeskSongStyles { DesktopDataHome.folder(DeskSongStyles.FOLDER).resolve(DeskSongStyles.FILE) }
    }

    private val rememberedState = MutableStateFlow<DeskStyle?>(null)

    /** The style kept for the current song, or null when it follows the general choice. */
    internal val remembered: StateFlow<DeskStyle?> = rememberedState

    private fun currentSong(): Song? = synchronized(lock) { playback }?.invoke()?.song

    /** A style picked by the person: the general choice, and kept for the song that is playing. */
    internal fun pickStyle(style: DeskStyle) {
        currentSong()?.let {
            songStyles.put(it.videoId, style, "${it.title} - ${it.artist}")
            rememberedState.value = style
        }
        update { it.copy(style = style) }
        publishTray()
    }

    internal fun forgetSongStyle() {
        val song = currentSong() ?: return
        songStyles.remove(song.videoId)
        rememberedState.value = null
        publishTray()
    }

    internal fun resetPositions() {
        DeskStyle.entries.forEach { style ->
            listOf("LEFT", "RIGHT", "CENTRE").forEach { side ->
                val key = "desk_lyrics_pos_${style.name}_$side"
                persistence.saveString(key, "")
                spots[key] = 0f to 0f
                val resized = sizeKey(style, side)
                persistence.saveString(resized, "")
                sizes[resized] = 1f
            }
        }
    }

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
            largerPronunciation = persistence.boolean("desk_lyrics_larger_said", false),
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
        persistence.saveBoolean("desk_lyrics_larger_said", c.largerPronunciation)
    }

    private fun publishTray() {
        if (!DesktopPlatform.isWindows || synchronized(lock) { playback } == null) return
        val c = state.value
        val kept = rememberedState.value
        val styles = DeskStyle.entries.map { s -> DeskTrayItem(s.label, (kept ?: c.style) == s, { pickStyle(s) }) } +
            listOfNotNull(kept?.let { DeskTrayItem("Forget this song's style", false, { forgetSongStyle() }) })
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
                    DeskTrayItem(
                        "Larger pronunciation",
                        c.largerPronunciation,
                        { update { it.copy(largerPronunciation = !it.largerPronunciation) } },
                    ),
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

        /** One per layer, since each side can have its own size. */
        private var scenes: List<DeskScene> = emptyList()
        private var sceneKey: List<Any?> = emptyList()
        /** Where each layer's lyrics were last drawn; outlives a rebuild, so a fast scroll is not lost. */
        private var grabs: List<List<java.awt.Rectangle>> = emptyList()
        private var imageKey: List<Any?> = emptyList()
        private val resized = HashSet<String>()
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

        private class Drag(val layer: Int, val key: String, val from: Pair<Int, Int>, val start: Pair<Float, Float>)
        private var drag: Drag? = null
        private var buttonWasDown = false
        private var soft: List<Boolean> = emptyList()

        /** The layer whose lyrics are under [at], if the desktop itself is what is there. */
        private fun hit(at: Pair<Int, Int>): Int {
            val found = layers.indices.indexOfFirst { i ->
                val area = layers[i].area()
                grabs.getOrNull(i).orEmpty().any { it.contains(at.first - area.x, at.second - area.y) }
            }
            return if (found >= 0 && DeskWin.overDesktop(at)) found else -1
        }

        /**
         * Ctrl + Alt + drag on the desktop moves a layer, Ctrl + Alt + wheel resizes it; each
         * side on its own. True while the keys or a drag are held.
         */
        private fun pollDrag(style: DeskStyle): Boolean {
            val armed = DeskWin.keyDown(0x11) && DeskWin.keyDown(0x12)
            val down = DeskWin.keyDown(0x01)
            val held = drag
            DeskWheel.listen(armed)
            if (armed) {
                val over = held?.layer ?: hit(DeskWin.cursor())
                DeskWheel.target = over
                val delta = DeskWheel.take()
                if (delta != 0 && over >= 0 && over < layers.size) {
                    val key = sizeKey(style, sideName(layers[over].pane))
                    sizes[key] = DeskResize.wheel(size(key), delta)
                    resized.add(key)
                }
            } else if (resized.isNotEmpty()) {
                saveSizes()
            }
            if (held == null) {
                if (armed && down && !buttonWasDown) {
                    val at = DeskWin.cursor()
                    val over = hit(at)
                    if (over >= 0) {
                        val key = spotKey(style, layers[over].pane)
                        drag = Drag(over, key, at, spot(key))
                    }
                }
            } else if (!down || held.layer >= layers.size) {
                saveSpot(held.key)
                drag = null
            } else {
                val at = DeskWin.cursor()
                val pane = layers[held.layer].pane
                val (x, width, middle) = scenes[held.layer].textArea(pane)
                val w = screen.width.toFloat()
                val h = screen.height.toFloat()
                // Side text may touch either screen edge; centred and scattered ones keep their middle on screen.
                val loose = pane.centre || style == DeskStyle.VERSE && state.value.side == DeskSide.ALTERNATE
                val across = if (loose) -0.4f..0.4f else -x / w..(w - x - width) / w
                val down2 = 0.1f - middle / h..0.9f - middle / h
                spots[held.key] = (held.start.first + (at.first - held.from.first) / w).coerceIn(across) to
                    (held.start.second + (at.second - held.from.second) / h).coerceIn(down2)
            }
            buttonWasDown = down
            return armed || drag != null
        }

        private fun saveSizes() {
            resized.forEach { persistence.saveString(it, size(it).toString()) }
            resized.clear()
        }

        /** Puts each layer where it was last dragged to, with a backdrop that has no hard edge there. */
        private fun applySpots(style: DeskStyle) {
            val bare = style.isComic
            soft = layers.indices.map { i ->
                val layer = layers[i]
                val pane = layer.pane
                val (fx, fy) = spot(spotKey(style, pane))
                val x = (fx * screen.width).toInt()
                val y = (fy * screen.height).toInt()
                if (x != layer.dx || y != layer.dy) {
                    layer.moveTo(x, y)
                    drawnPosition = -1L
                }
                val pool = !bare && !pane.centre && (y != 0 || if (pane.right) x < 0 else x > 0)
                if (pool != soft.getOrElse(i) { false }) {
                    images = images.mapIndexed { n, pair ->
                        if (n != i) pair
                        else pair.first to DeskDraw.backdrop(pane.width, pane.height, pane.right, pool)
                    }
                    drawnPosition = -1L
                }
                pool
            }
        }

        fun run() {
            var failed = false
            try {
                DeskWin.noGhosting()
                while (state.value.enabled) {
                    val source = synchronized(lock) { playback } ?: break
                    DeskWin.pump()
                    DeskWin.rest(frame(source()))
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
            DeskWheel.listen(false)
            saveSizes()
            drag?.let { saveSpot(it.key) }
            drag = null
            soft = emptyList()
            layers.forEach { it.close() }
            layers = emptyList()
            images = emptyList()
            imageKey = emptyList()
            grabs = emptyList()
            scenes = emptyList()
            sceneKey = emptyList()
        }

        private fun idle(message: String): Long {
            DeskWheel.listen(false)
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
            hidden = DeskWin.fullscreen() || (layers.isNotEmpty() && layers.all { DeskWin.covered(it.area(), windows) })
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
                rememberedState.value = songStyles[song.videoId]
                publishTray()
            }
            if (hidden) {
                DeskWheel.listen(false)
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
            if ((rememberedState.value ?: c.style) == DeskStyle.AUTO && c.genreLookup && askedGenre != song.videoId) {
                askedGenre = song.videoId
                scope.launch { genre = song.videoId to DeskGenreLookup.genre(song.title, song.artist) }
            }

            val playingNow = playing.isPlaying && !playing.awaitingAudio && !playing.isLoading
            val since = if (playingNow) ((now - playing.positionSampledAtNanos) / 1_000_000L).coerceIn(0L, 600L) else 0L
            val position = playing.positionMs + since

            val said = romanized?.takeIf { it.of === lyrics && c.pronunciation != DeskPronunciation.OFF }?.lines
            val found = genre?.takeIf { it.first == song.videoId && c.genreLookup }?.second
            val style = DeskGenre.resolve(rememberedState.value ?: c.style, found, song.title, song.albumName)
            val names = DeskResize.sides(style, c.side)
            val zooms = names.map { size(sizeKey(style, it)) }
            val key = listOf(lyrics, said, style, c, screen, zooms)
            if (scenes.isEmpty() || key != sceneKey) {
                sceneKey = key
                scenes = zooms.map { DeskScene(lyrics.lines, said, style, c, screen, it) }
                drawnPosition = -1L
            }

            val panes = scenes.mapIndexed { i, one -> one.panes()[i] }
            val sameSides = layers.map { it.pane.right to it.pane.centre } == panes.map { it.right to it.centre }
            val fitted = sameSides && layers.indices.all { layers[it].pane == panes[it] || layers[it].resize(panes[it]) }
            if (!fitted) {
                layers.forEach { it.close() }
                layers = panes.mapNotNull { DeskWin.Layer.open(it) }
                if (layers.size != panes.size) {
                    closeLayers()
                    statusState.value = "Could not attach to the desktop"
                    return 2_000L
                }
                imageKey = emptyList()
                drag = null
            }
            // The comic styles are drawn straight on the wallpaper; the rest sit on the dark backdrop.
            val wanted = listOf(panes, style.isComic)
            if (wanted != imageKey) {
                imageKey = wanted
                images = panes.map {
                    DeskDraw.image(it.width, it.height) to
                        if (style.isComic) DeskDraw.image(it.width, it.height)
                        else DeskDraw.backdrop(it.width, it.height, it.right, it.centre)
                }
                soft = emptyList()
                drawnPosition = -1L
            }

            val dragging = pollDrag(style)
            applySpots(style)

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
            // The boiling styles change about eleven times a second, not on every pass.
            val step = DeskComicLook.stepMs(style)
            val at = if (step > 0L) position - position % step else position
            // Paused and settled: the last frame stays on the desktop and nothing is redrawn.
            if (!moving && at == drawnPosition) return if (dragging) 15L else if (step > 0L && playingNow) 30L else 80L
            drawnPosition = at
            val spring = DeskSpring.ease(elapsed / DeskSpring.DURATION_MS)

            layers.forEachIndexed { i, layer ->
                val (image, backdrop) = images[i]
                val g: Graphics2D = DeskDraw.graphics(image)
                g.composite = java.awt.AlphaComposite.Src
                g.drawImage(backdrop, 0, 0, null)
                g.composite = java.awt.AlphaComposite.SrcOver
                scenes[i].draw(g, layer.pane, index, at, spring, stepped, reduced, elapsed)
                g.dispose()
                if (!layer.show(image)) statusState.value = "Windows refused the desktop layer"
                else statusState.value = "Showing on the ${layer.hostName}, ${style.label} style, lyrics from ${lyrics.source}"
            }
            grabs = layers.mapIndexed { i, layer -> scenes[i].hits(layer.pane).toList() }
            return if (moving || dragging) 14L else 30L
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
