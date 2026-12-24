package com.music.muses.desktop

import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * The app keeps no per-song genre, so Auto style asks the public iTunes Search API. Sends the
 * title and artist only; off with the "Look up genre" switch. Any failure just means Clean.
 */
internal object DeskGenreLookup {
    private val cache = ConcurrentHashMap<String, String>()

    fun genre(title: String, artist: String): String? {
        val key = "$title|$artist"
        cache[key]?.let { return it.ifEmpty { null } }
        val found = runCatching {
            val term = URLEncoder.encode("$artist $title", "UTF-8")
            val country = Locale.getDefault().country.ifBlank { "US" }
            val url = URI("https://itunes.apple.com/search?entity=song&limit=8&country=$country&term=$term").toURL()
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 4_000
            connection.readTimeout = 4_000
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            match(body, title, artist)
        }.getOrNull() ?: return null // a network failure is not cached
        cache[key] = found
        return found.ifEmpty { null }
    }

    private fun plain(text: String): String =
        text.lowercase(Locale.ROOT).replace(Regex("\\(.*?\\)|\\[.*?]"), "").filter { it.isLetterOrDigit() }

    private fun field(entry: String, name: String): String =
        Regex("\"$name\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(entry)?.groupValues?.get(1).orEmpty()

    /** The genre of the first answer that is really this song; "" when none is. */
    fun match(body: String, title: String, artist: String): String {
        val wantTitle = plain(title)
        val wantArtist = plain(artist)
        for (entry in body.split("\"wrapperType\"").drop(1)) {
            val t = plain(field(entry, "trackName"))
            val a = plain(field(entry, "artistName"))
            if (t.isEmpty() || a.isEmpty() || wantTitle.isEmpty() || wantArtist.isEmpty()) continue
            if ((t.contains(wantTitle) || wantTitle.contains(t)) && (a.contains(wantArtist) || wantArtist.contains(a))) {
                return field(entry, "primaryGenreName").replace("\\/", "/")
            }
        }
        return ""
    }
}
