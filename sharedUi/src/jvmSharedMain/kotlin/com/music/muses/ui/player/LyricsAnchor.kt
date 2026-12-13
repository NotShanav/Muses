package com.music.muses.ui.player

/**
 * Where the line being sung sits in the lyrics panel.
 *
 * [TOP] is how the panel has always behaved and is the default. [CENTER] keeps the current line in
 * the middle of the panel, with the lines already sung above it and the ones to come below.
 */
enum class LyricsAnchor {
    TOP,
    CENTER,
    ;

    companion object {
        /** A saved name back to the setting; anything unknown or missing is [TOP]. */
        fun fromName(name: String?): LyricsAnchor =
            entries.firstOrNull { it.name.equals(name?.trim(), ignoreCase = true) } ?: TOP
    }
}
