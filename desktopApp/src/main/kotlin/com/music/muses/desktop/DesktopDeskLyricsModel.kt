package com.music.muses.desktop

import com.music.muses.data.lyrics.LyricLine
import java.util.Locale

/** Desktop lyrics: pure rules (styles, timing, genre). No Windows, AWT or Compose here. */

internal enum class DeskStyle(val label: String) {
    AUTO("Auto (by genre)"),
    CLEAN("Clean"),
    POSTER("Poster"),
    TYPEWRITER("Typewriter"),
    ROOFTOP("Rooftop"),
    REFLECTION("Reflection"),
    FOCUS("Soft focus"),
    MAGAZINE("Magazine"),
    TEXTS("Text messages"),
    WINDOWS("Window lights"),
    COMIC("Comic bubbles"),
    BUBBLES("Animated text bubbles"),
    VERSE("Verse captions"),
}

internal enum class DeskSide(val label: String) { LEFT("Left"), RIGHT("Right"), ALTERNATE("Alternate each line") }

internal enum class DeskPronunciation(val label: String) {
    UNDER("Under the line"),
    REPLACE("Instead of the original"),
    OFF("Off"),
}

/** The centre clock widget, as fractions of the screen. */
internal data class DeskClockArea(
    val left: Float = 0.31f,
    val right: Float = 0.71f,
    val top: Float = 0.35f,
    val bottom: Float = 0.53f,
)

internal data class DeskConfig(
    val enabled: Boolean = false,
    val style: DeskStyle = DeskStyle.AUTO,
    val side: DeskSide = DeskSide.LEFT,
    val pronunciation: DeskPronunciation = DeskPronunciation.UNDER,
    val genreLookup: Boolean = true,
    val keepClearOfClock: Boolean = true,
    val clock: DeskClockArea = DeskClockArea(),
    /** Swaps the line and its reading, when the reading is shown under it. */
    val largerPronunciation: Boolean = false,
)

/** One word on screen. [start] and [end] are its characters in the line's text. */
internal class DeskWord(
    val text: String,
    val start: Int,
    val end: Int,
    val startMs: Long,
    val endMs: Long,
    /** Whether a space follows; false between CJK characters and syllable-less joins. */
    val spaceAfter: Boolean,
    private val line: LyricLine?,
) {
    /** 0..1. With provider word timings this is the app's own syllable sweep. */
    fun progress(positionMs: Long): Float {
        if (line != null) return ((line.revealedChars(positionMs) - start) / (end - start)).coerceIn(0f, 1f)
        return ((positionMs - startMs).toFloat() / (endMs - startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
    }
}

internal object DeskTiming {

    /** Plain lyrics carry no real stamps; they are not "synced" and are never shown. */
    fun isSynced(lines: List<LyricLine>): Boolean =
        lines.filter { !it.isGap }.map { it.timeMs }.distinct().size > 1

    /** The last line that has started, or -1 before the first. */
    fun lineAt(lines: List<LyricLine>, positionMs: Long): Int {
        var low = 0
        var high = lines.size - 1
        var found = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                found = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return found
    }

    /** The nearest line with words in it, walking [step] from [from]; -1 when there is none. */
    fun neighbour(lines: List<LyricLine>, from: Int, step: Int): Int {
        var i = from + step
        while (i >= 0 && i < lines.size) {
            if (!lines[i].isGap) return i
            i += step
        }
        return -1
    }

    private fun isCjk(c: Char): Boolean =
        c in '\u3040'..'\u30FF' || c in '\u3400'..'\u9FFF' || c in '\uF900'..'\uFAFF'

    private fun spans(text: String): List<IntRange> {
        val out = ArrayList<IntRange>()
        var from = -1
        for (i in text.indices) {
            val c = text[i]
            if (c.isWhitespace() || isCjk(c)) {
                if (from >= 0) out.add(from until i)
                from = -1
                if (isCjk(c)) out.add(i..i)
            } else if (from < 0) {
                from = i
            }
        }
        if (from >= 0) out.add(from until text.length)
        return out
    }

    /**
     * The words of [line]. A word-synced line keeps the provider's timing. A romanized line
     * (one long "word" plus timingSource) borrows the original's word timings when the counts
     * match, and the app's proportional sweep when they do not. A line-synced line spreads its
     * words over the line by length, without dragging across a long instrumental.
     */
    fun words(line: LyricLine, nextMs: Long?): List<DeskWord> {
        val text = line.text
        val spans = spans(text)
        if (spans.isEmpty()) return emptyList()
        val spaced = spans.map { it.last + 1 < text.length && text[it.last + 1].isWhitespace() }
        val source = line.timingSource
        if (source != null && source.words.size == spans.size) {
            return spans.mapIndexed { i, s ->
                val w = source.words[i]
                DeskWord(text.substring(s), s.first, s.last + 1, w.startMs, w.endMs, spaced[i], null)
            }
        }
        if (line.words.isNotEmpty()) {
            return spans.mapIndexed { i, s ->
                DeskWord(
                    text.substring(s), s.first, s.last + 1,
                    timeOf(line, s.first.toFloat()), timeOf(line, s.last + 1f), spaced[i], line,
                )
            }
        }
        val length = text.length
        val natural = line.timeMs + 1_500L + length * 180L
        val end = (line.sungUntilMs ?: minOf(nextMs ?: natural, natural)).coerceAtLeast(line.timeMs + 300L)
        val total = spans.sumOf { it.last - it.first + 1 }.coerceAtLeast(1)
        var done = 0
        return spans.mapIndexed { i, s ->
            val a = line.timeMs + (end - line.timeMs) * done / total
            done += s.last - s.first + 1
            val b = line.timeMs + (end - line.timeMs) * done / total
            DeskWord(text.substring(s), s.first, s.last + 1, a, b, spaced[i], null)
        }
    }

    /** When the app's sweep reaches character [chars]; found by bisection, since it only rises. */
    private fun timeOf(line: LyricLine, chars: Float): Long {
        val timing = line.timingSource ?: line
        var low = minOf(line.timeMs, timing.words.firstOrNull()?.startMs ?: line.timeMs)
        var high = maxOf(line.endMs, low + 1L)
        while (high - low > 4L) {
            val mid = (low + high) / 2
            val reached = line.revealedChars(mid)
            if (if (chars <= 0f) reached > 0f else reached >= chars - 0.01f) high = mid else low = mid
        }
        return high
    }
}

/** CSS cubic-bezier(.22, 1.35, .36, 1): the soft spring lines move on. */
internal object DeskSpring {
    const val DURATION_MS = 550f

    private fun curve(t: Float, a: Float, b: Float): Float {
        val u = 1f - t
        return 3f * u * u * t * a + 3f * u * t * t * b + t * t * t
    }

    fun ease(x: Float): Float {
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        var low = 0f
        var high = 1f
        repeat(18) {
            val mid = (low + high) / 2f
            if (curve(mid, 0.22f, 0.36f) < x) low = mid else high = mid
        }
        return curve((low + high) / 2f, 1.35f, 1f)
    }

    /** Poster's slam: 1.45 down to 0.96 and back to 1 over 170 ms. */
    fun slam(sinceMs: Long): Float = when {
        sinceMs < 0L || sinceMs >= 170L -> 1f
        sinceMs < 110L -> 1.45f + (0.96f - 1.45f) * (sinceMs / 110f)
        else -> 0.96f + 0.04f * ((sinceMs - 110L) / 60f)
    }
}

internal object DeskGenre {
    private fun has(text: String, vararg words: String): Boolean =
        words.any { Regex("(^|[^a-z])" + Regex.escape(it) + "($|[^a-z])").containsMatchIn(text) }

    /**
     * Auto style from the catalogue genre plus the title and album. A catalogue genre rarely
     * says "romantic" or "lo-fi", so those two also read the names. Anything unsure is Clean.
     */
    fun styleFor(genre: String?, title: String, album: String?): DeskStyle {
        val names = (title + " " + album.orEmpty()).lowercase(Locale.ROOT)
        val g = genre.orEmpty().lowercase(Locale.ROOT)
        return when {
            has(names, "lofi", "lo-fi", "lo fi") || has(g, "lo-fi", "lofi") -> DeskStyle.TYPEWRITER
            has(g, "hip-hop", "hip hop", "rap", "rock", "metal", "punk", "grunge") -> DeskStyle.POSTER
            has(g, "singer/songwriter", "singer-songwriter", "folk", "country", "acoustic") -> DeskStyle.ROOFTOP
            has(g, "romance", "romantic", "r&b", "soul") ||
                has(names, "love", "romantic", "romance", "pyaar", "pyar", "ishq", "kadhal", "prema") -> DeskStyle.REFLECTION
            else -> DeskStyle.CLEAN
        }
    }

    /** A style the listener picked always wins. */
    fun resolve(picked: DeskStyle, genre: String?, title: String, album: String?): DeskStyle =
        if (picked != DeskStyle.AUTO) picked else styleFor(genre, title, album)
}

/** Ctrl + Alt + wheel: how big each side is drawn. */
internal object DeskResize {
    const val MIN = 0.5f
    const val MAX = 2f

    /** The names positions and sizes are saved under, one per pane, left first. */
    fun sides(style: DeskStyle, side: DeskSide): List<String> = when {
        style == DeskStyle.REFLECTION -> listOf("CENTRE")
        side == DeskSide.ALTERNATE -> listOf("LEFT", "RIGHT")
        else -> listOf(side.name)
    }

    /** [delta] is raw wheel movement, 120 to a notch; each notch is 6 %. */
    fun wheel(size: Float, delta: Int): Float =
        (size * Math.pow(1.06, delta / 120.0).toFloat()).coerceIn(MIN, MAX)

    fun parse(saved: String): Float = saved.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(MIN, MAX) ?: 1f
}
