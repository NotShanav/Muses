package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * LIQUID L2: every liquid-glass piece of one window, keyed by id, with its bounds in root pixels
 * (already including any press swell or follow animation).
 *
 * UI thread only. [version] is snapshot state that moves only when a registered shape really
 * changed; read it in a draw or layout block, never in composition, so a moving piece redraws the
 * glass without recomposing the screen. [clusters] is cached until the next change, and the list it
 * returns is the same instance until then (a surface uses that to know its effect is still valid).
 */
@Stable
internal class DesktopLiquidRegistry {
    private val entries = LinkedHashMap<String, LiquidShapeSpec>()
    private var generation = 0
    private var cachedGeneration = -1
    private var cachedClusters: List<List<LiquidShapeSpec>> = emptyList()
    private val byId = HashMap<String, List<LiquidShapeSpec>>()

    /** Moves each time a shape is added, removed or changed. */
    var version by mutableIntStateOf(0)
        private set

    /** How many shapes are registered. */
    val size: Int get() = entries.size

    /** Adds or replaces the shape with [LiquidShapeSpec.id]; returns whether anything changed. */
    fun update(spec: LiquidShapeSpec): Boolean {
        if (entries[spec.id] == spec) return false
        entries[spec.id] = spec
        generation += 1
        version = generation
        return true
    }

    /** Removes a shape; returns whether it was there. */
    fun remove(id: String): Boolean {
        if (entries.remove(id) == null) return false
        generation += 1
        version = generation
        return true
    }

    /** The registered rectangle of [id] exactly as it was given, or null. */
    fun rawOf(id: String): LiquidShapeSpec? = entries[id]

    /** All blobs (see [DesktopLiquidMath.clusters]); cached until the registry changes. */
    fun clusters(): List<List<LiquidShapeSpec>> {
        refresh()
        return cachedClusters
    }

    /** The blob [id] belongs to (sanitized specs), or null when the id is unknown or unusable. */
    fun clusterOf(id: String): List<LiquidShapeSpec>? {
        refresh()
        return byId[id]
    }

    private fun refresh() {
        if (cachedGeneration == generation) return
        cachedClusters = DesktopLiquidMath.clusters(entries.values.toList())
        byId.clear()
        for (cluster in cachedClusters) for (s in cluster) byId[s.id] = cluster
        cachedGeneration = generation
    }
}

/** The registry of the window the glass sits in; null outside a frame (then every liquid surface falls back). */
internal val LocalDesktopLiquid = staticCompositionLocalOf<DesktopLiquidRegistry?> { null }

/** One registry per window. */
@Composable
internal fun rememberDesktopLiquidRegistry(): DesktopLiquidRegistry = remember { DesktopLiquidRegistry() }
