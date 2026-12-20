package com.music.muses.desktop

/*
 * WAKE W2: turns the enrolled takes into a model and a sensitivity into a match threshold. Pure maths.
 */
internal object WakeCalibration {

    /** A take shorter than this many frames (0.25 s) cannot be a word. */
    const val MIN_TAKE_FRAMES: Int = 25
    const val MIN_TAKES: Int = 4
    const val LEAVE_ONE_OUT_MARGIN: Float = 1.15f
    /** The base threshold never goes below this, so a set of near identical takes cannot make a model nothing can match. */
    const val MIN_BASE_THRESHOLD: Float = 1.0f

    /** 0 -> base x 0.75, 0.5 -> base, 1 -> base x 1.3 (straight lines between). */
    fun thresholdFor(model: WakeModel, sensitivity: Float): Float {
        val s: Float = if (sensitivity.isNaN()) 0.5f else sensitivity.coerceIn(0f, 1f)
        val factor: Float = if (s <= 0.5f) {
            0.75f + (1.0f - 0.75f) * (s / 0.5f)
        } else {
            1.0f + (1.3f - 1.0f) * ((s - 0.5f) / 0.5f)
        }
        return model.baseThreshold * factor
    }

    /**
     * Needs at least [MIN_TAKES] usable takes. For each take the best DTW distance to any other take is found
     * (leave one out); the base threshold is the largest of those times 1.15, never below [MIN_BASE_THRESHOLD].
     * A take that cannot be matched to any other is dropped. Aliases start empty (W3 and W4 fill them in later).
     */
    fun buildModel(takes: List<Array<FloatArray>>): WakeModel? {
        val usable = ArrayList<Array<FloatArray>>()
        for (t in takes) {
            if (t.size >= MIN_TAKE_FRAMES && t.all { f -> f.size == WakeFeatures.COEFFS }) usable.add(t)
        }
        if (usable.size < MIN_TAKES) return null
        val n: Int = usable.size
        val dist: Array<FloatArray> = Array(n) { FloatArray(n) }
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val d: Float = WakeDtw.distance(usable[i], usable[j])
                dist[i][j] = d
                dist[j][i] = d
            }
        }
        val keep = ArrayList<Int>()
        val best = ArrayList<Float>()
        for (i in 0 until n) {
            var b: Float = WakeDtw.NO_MATCH
            for (j in 0 until n) {
                if (j != i && dist[i][j] < b) b = dist[i][j]
            }
            if (b < WakeDtw.NO_MATCH && !b.isNaN()) {
                keep.add(i)
                best.add(b)
            }
        }
        if (keep.size < MIN_TAKES) return null
        var worst = 0f
        for (b in best) if (b > worst) worst = b
        val base: Float = maxOf(worst * LEAVE_ONE_OUT_MARGIN, MIN_BASE_THRESHOLD)
        val templates = ArrayList<WakeTemplate>()
        for (i in keep) templates.add(WakeTemplate(usable[i]))
        return WakeModel(templates, base)
    }

    /** The same model with new aliases (the model class is immutable). */
    fun withAliases(model: WakeModel, aliases: List<String>): WakeModel =
        WakeModel(model.templates, model.baseThreshold, aliases)
}
