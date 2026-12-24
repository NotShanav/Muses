package com.music.muses.desktop

/**
 * The few love-song words that Magazine and Window lights paint in rose red.
 * Kept short on purpose: a long list turns every line red. "heart" and "dil" are left out
 * for that reason.
 */
internal object DeskKeywords {
    private val exact = setOf(
        "love", "loved", "loves", "lover", "lovers", "loving", "lovin",
        "kiss", "kisses", "kissed", "kissing",
        "romance", "romantic", "darling", "sweetheart",
        "pyaar", "pyar", "ishq", "mohabbat", "kadhal", "prema",
        "प्यार", "इश्क", "इश्क़", "मोहब्बत", "காதல்", "ప్రేమ", "愛", "恋",
    )

    /** Korean joins particles to the noun, so this one matches as a prefix. */
    private const val SARANG = "사랑"

    private val edges = Regex("^[^\\p{L}\\p{M}]+|[^\\p{L}\\p{M}]+$")

    fun isRomantic(word: String): Boolean {
        val plain = word.replace(edges, "").lowercase(java.util.Locale.ROOT)
            .removeSuffix("'s").removeSuffix("’s")
        return plain in exact || plain.startsWith(SARANG)
    }
}
