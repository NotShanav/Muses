package com.music.muses.desktop.cast

import com.music.muses.data.model.Song
import com.music.muses.desktop.DesktopPlaybackEngine
import com.music.muses.desktop.DesktopPlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/** [CastLink] over a real [CastSession]. Every call is the session's own. */
internal class CastSessionLink(private val session: CastSession) : CastLink {
    override val state: StateFlow<CastState> get() = session.state
    override suspend fun connect() = session.connect()
    override suspend fun load(
        url: String,
        contentType: String,
        title: String,
        artist: String,
        artUrl: String?,
        positionSec: Double,
    ) = session.load(url, contentType, title, artist, artUrl, positionSec)
    override suspend fun play() = session.play()
    override suspend fun pause() = session.pause()
    override suspend fun seek(positionSec: Double) = session.seek(positionSec)
    override suspend fun setVolume(level: Double) = session.setVolume(level)
    override suspend fun refresh() = session.refresh()
    override suspend fun disconnect() = session.disconnect()
}

/** [CastAudioHost] over the real [CastMediaServer]. The controller starts and stops it itself. */
internal class CastMediaServerHost(private val server: CastMediaServer = CastMediaServer()) : CastAudioHost {
    override fun start(deviceIp: String): Result<Unit> = server.start(deviceIp)
    override fun authorize(videoId: String): String? = server.authorize(videoId)
    override fun stop() = server.stop()
}

/** [CastPlaybackPort] over the real [DesktopPlaybackEngine], through its `// CAST P20 hook` members. */
internal class EngineCastPort(private val engine: DesktopPlaybackEngine) : CastPlaybackPort {
    override val state: StateFlow<DesktopPlaybackState> get() = engine.state
    override fun pauseLocal() = engine.pause()
    override fun attach(remote: CastRemoteControls) {
        engine.remote = remote
    }
    override fun detach() {
        engine.remote = null
    }
    override fun applyRemote(change: (DesktopPlaybackState) -> DesktopPlaybackState) = engine.applyRemote(change)
    override fun reopenLocalPaused(song: Song, positionMs: Long) =
        engine.load(song, playWhenReady = false, startAtMs = positionMs)
    override fun trackEnded() = engine.notifyRemoteEnded()
}

/** Builds the real controller for [engine]. One per app; P21 holds it. */
internal fun createCastController(engine: DesktopPlaybackEngine, scope: CoroutineScope): CastController =
    CastController(
        playback = EngineCastPort(engine),
        audio = CastMediaServerHost(),
        linkFactory = { device: CastDevice ->
            CastSessionLink(CastSession(TlsCastChannel(device.host, device.port, scope), scope))
        },
        scope = scope,
    )
