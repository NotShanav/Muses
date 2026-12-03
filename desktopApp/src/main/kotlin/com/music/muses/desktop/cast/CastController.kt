package com.music.muses.desktop.cast

import com.music.muses.data.model.Song
import com.music.muses.desktop.DesktopPlaybackState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What the playback engine hands to the cast while casting: its load, play, pause, seek and volume
 * calls arrive here instead of reaching the local audio output. Installed by [CastPlaybackPort.attach].
 */
internal interface CastRemoteControls {
    fun load(song: Song, playWhenReady: Boolean, startAtMs: Long)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setVolume(value: Float)
}

/** The player as the controller needs it. The real one is [EngineCastPort]; tests use a fake. */
internal interface CastPlaybackPort {
    /** What the app shows: song, position, play state, volume. While casting this follows the device. */
    val state: StateFlow<DesktopPlaybackState>

    /** Pauses the local audio output (before [attach], so the call is not routed to the device). */
    fun pauseLocal()

    /** From now on load, play, pause, seek and volume go to [remote] and not to the local output. */
    fun attach(remote: CastRemoteControls)

    /** Local control again. */
    fun detach()

    /** Changes what the app shows without touching the local audio output. */
    fun applyRemote(change: (DesktopPlaybackState) -> DesktopPlaybackState)

    /** Opens [song] on the local output, paused at [positionMs]. Called after [detach]. */
    fun reopenLocalPaused(song: Song, positionMs: Long)

    /** The track on the device finished: do what the app does when a local track ends (queue, repeat). */
    fun trackEnded()
}

/** One connection to one device, as the controller uses it. The real one is [CastSessionLink]. */
internal interface CastLink {
    val state: StateFlow<CastState>
    suspend fun connect()
    suspend fun load(url: String, contentType: String, title: String, artist: String, artUrl: String?, positionSec: Double)
    suspend fun play()
    suspend fun pause()
    suspend fun seek(positionSec: Double)
    suspend fun setVolume(level: Double)
    suspend fun refresh()
    suspend fun disconnect()
}

/** The LAN audio server, as the controller uses it. The real one is [CastMediaServerHost]. */
internal interface CastAudioHost {
    fun start(deviceIp: String): Result<Unit>
    fun authorize(videoId: String): String?
    fun stop()
}

/** What the UI reads. */
data class CastControllerState(
    /** The music is on [device] and the PC output is held. */
    val casting: Boolean = false,
    /** Connecting to [device]; not casting yet. */
    val connecting: Boolean = false,
    val device: CastDevice? = null,
    /** Short text fit to show; null when there is no problem. Cleared by the next [CastController.startCasting]. */
    val lastError: String? = null,
)

/**
 * Moves playback from this PC to a Cast device and keeps both in step.
 *
 * While casting, the player's own calls reach this class through [CastRemoteControls]; the app's
 * position and play state follow the device's [CastState]; a track that ends on the device runs the
 * app's normal "track ended" path, which advances the queue and calls [load] for the next track.
 *
 * Every command runs on one queue, one at a time and in order, so a quick pause then seek cannot swap.
 * The only thing that can cut in is [stopCasting] while a connect is still waiting.
 */
internal class CastController(
    private val playback: CastPlaybackPort,
    private val audio: CastAudioHost,
    private val linkFactory: (CastDevice) -> CastLink,
    private val scope: CoroutineScope,
    /** The MIME type to announce for a song. The server prefers AAC in MP4. */
    private val contentTypeFor: (Song) -> String = { CONTENT_TYPE_AAC },
    private val reconnectDelayMs: Long = RECONNECT_DELAY_MS,
    private val pollMs: Long = POLL_MS,
    private val nanoClock: () -> Long = System::nanoTime,
) : CastRemoteControls {

    private val stateFlow: MutableStateFlow<CastControllerState> = MutableStateFlow(CastControllerState())
    val status: StateFlow<CastControllerState> get() = stateFlow

    private val commands: Channel<suspend () -> Unit> = Channel(Channel.UNLIMITED)

    @Volatile private var running: Job? = null
    @Volatile private var starting: Boolean = false

    // Touched only from commands (one at a time) and from the observer jobs below.
    @Volatile private var link: CastLink? = null
    private var device: CastDevice? = null
    private var observer: Job? = null
    private var poller: Job? = null
    @Volatile private var endedHandled: Boolean = false
    @Volatile private var reconnecting: Boolean = false

    init {
        scope.launch {
            for (command in commands) {
                val job: Job = scope.launch {
                    try {
                        command()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reportError(e.message ?: "Casting failed")
                    }
                }
                running = job
                job.join()
            }
        }
    }

    // ── public ───────────────────────────────────────────────────────────

    /** Starts the audio server, connects, holds the local output and loads the current track where it is. */
    fun startCasting(device: CastDevice) {
        starting = true
        submit {
            try {
                startLocked(device)
            } finally {
                starting = false
            }
        }
    }

    /** Stops the server, closes the connection and leaves local playback paused at the last position. */
    fun stopCasting() {
        // A connect can wait up to ten seconds; do not queue behind it.
        if (starting) running?.cancel()
        submit { stopLocked(null) }
    }

    // ── what the player calls while casting (CastRemoteControls) ─────────

    override fun load(song: Song, playWhenReady: Boolean, startAtMs: Long) {
        submit { loadOnDevice(song, startAtMs.coerceAtLeast(0L), playWhenReady) }
    }

    override fun play() {
        playback.applyRemote { it.copy(isPlaying = true) }
        submit { control { it.play() } }
    }

    override fun pause() {
        playback.applyRemote { it.copy(isPlaying = false) }
        submit { control { it.pause() } }
    }

    override fun seekTo(positionMs: Long) {
        val ms: Long = positionMs.coerceAtLeast(0L)
        playback.applyRemote {
            it.copy(positionMs = ms, positionSampledAtNanos = nanoClock(), seeks = it.seeks + 1)
        }
        submit { control { it.seek(ms / 1000.0) } }
    }

    override fun setVolume(value: Float) {
        val level: Float = value.coerceIn(0f, 1f)
        playback.applyRemote { it.copy(volume = level) }
        submit { control { it.setVolume(level.toDouble()) } }
    }

    // ── commands ─────────────────────────────────────────────────────────

    private fun submit(command: suspend () -> Unit) {
        commands.trySend(command)
    }

    private suspend fun startLocked(target: CastDevice) {
        // Read first: stopping an earlier cast reopens the local player paused, which would change these.
        val before: DesktopPlaybackState = playback.state.value
        if (stateFlow.value.casting || link != null) stopLocked(null)
        stateFlow.value = CastControllerState(connecting = true, device = target)
        val song: Song? = before.song
        if (song == null) {
            stateFlow.value = CastControllerState(lastError = "Nothing is playing to cast")
            return
        }
        val started: Result<Unit> = audio.start(target.host)
        if (started.isFailure) {
            stateFlow.value = CastControllerState(
                lastError = started.exceptionOrNull()?.message ?: "Could not start sharing audio on this network",
            )
            return
        }
        val fresh: CastLink = linkFactory(target)
        try {
            fresh.connect()
        } catch (e: CancellationException) {
            audio.stop()
            stateFlow.value = CastControllerState()
            throw e
        } catch (e: Exception) {
            audio.stop()
            stateFlow.value = CastControllerState(lastError = e.message ?: "Could not connect to ${target.name}")
            return
        }
        link = fresh
        device = target
        endedHandled = false
        playback.pauseLocal()
        playback.attach(this)
        stateFlow.value = CastControllerState(casting = true, device = target)
        watch(fresh)
        loadOnDevice(song, before.positionMs, before.isPlaying)
    }

    private suspend fun loadOnDevice(song: Song, positionMs: Long, playWhenReady: Boolean) {
        val active: CastLink = link ?: return
        endedHandled = false
        playback.applyRemote {
            it.copy(
                song = song,
                isLoading = true,
                isPlaying = false,
                positionMs = positionMs,
                positionSampledAtNanos = nanoClock(),
                seeks = it.seeks + 1,
                durationMs = 0L,
                error = null,
            )
        }
        try {
            val url: String = audio.authorize(song.videoId) ?: throw CastException("Audio sharing is not running")
            active.load(url, contentTypeFor(song), song.title, song.artist, song.thumbnailUrl, positionMs / 1000.0)
            if (!playWhenReady) active.pause()
            playback.applyRemote { it.copy(isLoading = false, isPlaying = playWhenReady) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val text: String = e.message ?: "The device could not play this track"
            playback.applyRemote { it.copy(isLoading = false, isPlaying = false, error = text) }
            reportError(text)
        }
    }

    private suspend fun control(action: suspend (CastLink) -> Unit) {
        val active: CastLink = link ?: return
        try {
            action(active)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            reportError(e.message ?: "The device did not answer")
        }
    }

    private suspend fun stopLocked(error: String?) {
        val wasCasting: Boolean = stateFlow.value.casting || link != null
        val shown: DesktopPlaybackState = playback.state.value
        observer?.cancel()
        poller?.cancel()
        observer = null
        poller = null
        reconnecting = false
        // Control goes back first, so the reopen below reaches the local output and not the device.
        playback.detach()
        val old: CastLink? = link
        link = null
        device = null
        if (old != null) withTimeoutOrNull(DISCONNECT_TIMEOUT_MS) { old.disconnect() }
        audio.stop()
        val song: Song? = shown.song
        if (wasCasting && song != null) playback.reopenLocalPaused(song, shown.positionMs)
        stateFlow.value = CastControllerState(lastError = error)
    }

    // ── what the device says ─────────────────────────────────────────────

    private fun watch(forLink: CastLink) {
        observer?.cancel()
        poller?.cancel()
        observer = scope.launch {
            forLink.state.collect { onDeviceState(forLink, it) }
        }
        poller = scope.launch {
            while (isActive) {
                delay(pollMs)
                val s: CastState = forLink.state.value
                if (s.playerState == CastPlayerState.PLAYING || s.playerState == CastPlayerState.BUFFERING) {
                    try {
                        forLink.refresh()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // A dead connection shows up in the state; nothing to say here.
                    }
                }
            }
        }
    }

    private fun onDeviceState(forLink: CastLink, cast: CastState) {
        if (link !== forLink || !stateFlow.value.casting) return
        if (!cast.connected) {
            lostConnection()
            return
        }
        if (!cast.appRunning) {
            submit { stopLocked("Another app took over the device") }
            return
        }
        if (cast.playerState != CastPlayerState.IDLE) endedHandled = false
        val playing: Boolean = cast.playerState == CastPlayerState.PLAYING || cast.playerState == CastPlayerState.BUFFERING
        playback.applyRemote {
            // A load in flight owns the song, the duration and the play state until it answers.
            if (it.isLoading && cast.playerState == CastPlayerState.IDLE) it
            else it.copy(
                isPlaying = playing,
                isLoading = cast.playerState == CastPlayerState.BUFFERING,
                positionMs = (cast.currentTime * 1000.0).toLong(),
                positionSampledAtNanos = nanoClock(),
                durationMs = if (cast.duration > 0.0) (cast.duration * 1000.0).toLong() else it.durationMs,
                volume = cast.volume.toFloat(),
            )
        }
        if (cast.playerState == CastPlayerState.IDLE && !endedHandled) {
            when (cast.idleReason) {
                "FINISHED" -> {
                    endedHandled = true
                    // The app's own end-of-track path: scrobble, repeat, advance the queue. That calls
                    // [load] for the next track, which lands on the command queue.
                    playback.trackEnded()
                }
                "ERROR" -> {
                    endedHandled = true
                    reportError("The device could not play this track")
                }
            }
        }
    }

    /** One automatic try; a second loss, or a failed try, stops casting. */
    private fun lostConnection() {
        if (reconnecting) return
        reconnecting = true
        submit { reconnectLocked() }
    }

    private suspend fun reconnectLocked() {
        val target: CastDevice? = device
        if (target == null || link == null) {
            reconnecting = false
            return
        }
        val shown: DesktopPlaybackState = playback.state.value
        val song: Song? = shown.song
        val wasPlaying: Boolean = shown.isPlaying
        val name: String = target.name
        observer?.cancel()
        poller?.cancel()
        val dead: CastLink? = link
        link = null
        withTimeoutOrNull(DISCONNECT_TIMEOUT_MS) { dead?.disconnect() }
        delay(reconnectDelayMs)
        val fresh: CastLink = linkFactory(target)
        try {
            fresh.connect()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            stopLocked("Lost the connection to $name")
            return
        }
        link = fresh
        endedHandled = false
        reconnecting = false
        watch(fresh)
        if (song != null) loadOnDevice(song, shown.positionMs, wasPlaying)
    }

    private fun reportError(text: String) {
        stateFlow.update { it.copy(lastError = text) }
    }

    companion object {
        const val CONTENT_TYPE_AAC: String = "audio/mp4"
        const val RECONNECT_DELAY_MS: Long = 1_500L
        const val POLL_MS: Long = 1_000L
        private const val DISCONNECT_TIMEOUT_MS: Long = 2_000L
    }
}
