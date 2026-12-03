package com.music.muses.desktop.cast

/** One Cast receiver found on the local network. */
data class CastDevice(
    /** The device's `id` TXT value (stable across restarts); the mDNS instance name when absent. */
    val id: String,
    /** Friendly name (`fn`), the name the owner gave it in the Google Home app. */
    val name: String,
    /** Model (`md`), for example "Chromecast" or "Google Home Mini". Empty when not announced. */
    val model: String,
    /** A private IPv4 address, as text. */
    val host: String,
    /** The control port, 8009 unless the device says otherwise. */
    val port: Int,
)
