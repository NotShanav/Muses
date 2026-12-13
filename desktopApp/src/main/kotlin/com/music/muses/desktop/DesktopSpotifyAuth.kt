package com.music.muses.desktop

import com.music.muses.data.spotify.SpotifyLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Signs the Spotify library calls in with what the desktop already has: the `sp_dc` cookie that
 * Spotify Canvas uses, turned into a web-player bearer (and client token) by [DesktopSpotifyToken].
 *
 * No cookie, or one Spotify no longer accepts, gives null tokens, which the library reports as
 * signed out. Nothing here logs or returns the cookie or a token anywhere but to the caller.
 */
internal object DesktopSpotifyAuth : SpotifyLibrary.Auth {

    /** Installed once at start-up (Main.kt). */
    fun install() {
        SpotifyLibrary.auth = this
    }

    /** Whether a cookie is saved at all; false means the Spotify area asks for one without any request. */
    val hasCookie: Boolean get() = DesktopSpotifyToken.cookie().isNotBlank()

    override suspend fun tokens(): SpotifyLibrary.Tokens? = withContext(Dispatchers.IO) {
        val bearer: String = DesktopSpotifyToken.accessToken() ?: return@withContext null
        SpotifyLibrary.Tokens(bearer = bearer, clientToken = DesktopSpotifyToken.clientToken())
    }

    /** Forgets the cookie (sign-out). The token cache goes with it, so nothing keeps working on the old one. */
    fun clear() {
        DesktopSpotifyToken.setCookie("")
    }
}
