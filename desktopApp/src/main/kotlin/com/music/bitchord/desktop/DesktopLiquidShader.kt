package com.music.bitchord.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/**
 * LIQUID L1: the liquid-glass shader, compiled once and guarded exactly like [DesktopGlassShader].
 *
 * The SkSL is a port of the tuned reference shader (MIT, https://github.com/retro7/liquid-glass-windows):
 * rim-weighted refraction pushed inward along the SDF normal, per-channel dispersion, a frost mix from a
 * blurred child, tint in display space, rim light and a soft shadow. The output is an OVERLAY
 * (premultiplied): shadow alpha outside the shapes, opaque glass inside. No time input: it never shimmers.
 *
 * Children: `backdrop` is the cropped picture (page over backdrop), `frosted` the same picture blurred.
 * Coordinates are local to the cropped layer; `uOrigin` rescues window coordinates when a Skia build
 * passes those instead. A failure of any kind flips [available] to false and callers keep the frosted pane.
 */
internal object DesktopLiquidShader {

    const val SKSL: String = """
uniform shader backdrop;
uniform shader frosted;

uniform float4 uBox[4];
uniform float4 uParam[4];
uniform float  uCount;
uniform float  uDpi;
uniform float  uBezel;
uniform float4 uOptics;
uniform float4 uMat;
uniform float3 uTint;
uniform float2 uLight;
uniform float2 uOrigin;
uniform float2 uSize;
uniform float  uRange;

float sdBox(float2 p, float4 b, float r, out float2 g) {
    float2 q0 = p - b.xy;
    float2 sg = float2(q0.x < 0.0 ? -1.0 : 1.0, q0.y < 0.0 ? -1.0 : 1.0);
    float2 q = abs(q0) - b.zw + r;
    if (q.x > 0.0 && q.y > 0.0) {
        float l = length(q);
        g = sg * q / max(l, 1e-5);
        return l - r;
    }
    if (q.x > q.y) {
        g = float2(sg.x, 0.0);
        return q.x - r;
    }
    g = float2(0.0, sg.y);
    return q.y - r;
}

float field(float2 p, out float2 g) {
    float d = 1e5;
    g = float2(0.0, 1.0);
    for (int i = 0; i < 4; i++) {
        if (float(i) < uCount) {
            float2 gi;
            float di = sdBox(p, uBox[i], uParam[i].x, gi);
            if (i == 0) {
                d = di;
                g = gi;
            } else {
                float k = max(uParam[i].y, 1e-3);
                float h = clamp(0.5 + 0.5 * (d - di) / k, 0.0, 1.0);
                d = mix(d, di, h) - k * h * (1.0 - h);
                g = mix(g, gi, h);
            }
        }
    }
    g = g / max(length(g), 1e-5);
    return d;
}

float2 keepInside(float2 q) {
    return clamp(q, float2(0.5), uSize - float2(0.5));
}

half4 main(float2 fcIn) {
    // Normally fcIn runs 0..uSize inside the layer. If this Skia build hands over window coordinates,
    // the point lies far outside that box; then take the layer's window position off and add it back
    // for every child sample.
    float2 shift = float2(0.0);
    if (fcIn.x < -2.0 || fcIn.y < -2.0 || fcIn.x > uSize.x + 2.0 || fcIn.y > uSize.y + 2.0) {
        shift = uOrigin;
    }
    float2 p = fcIn - shift;

    float2 g;
    float d = field(p, g);
    // Far from every shape: nothing to draw, no child is sampled.
    if (d > uRange) {
        return half4(0.0);
    }

    // Soft drop shadow plus a tight contact shadow.
    float2 g2;
    float ds = field(p - float2(0.0, 6.0 * uDpi), g2);
    float sb = 20.0 * uDpi;
    float sh = 1.0 - smoothstep(-sb, sb, ds);
    float shadowA = uMat.w * (sh * sh + 0.45 * exp(-max(d, 0.0) / (3.5 * uDpi)));
    float cov = clamp(0.5 - d, 0.0, 1.0);
    float sa = clamp(shadowA, 0.0, 1.0) * (1.0 - cov);
    if (cov <= 0.0) {
        return half4(0.0, 0.0, 0.0, half(sa));
    }

    // Refraction: push the sample point inward along the edge normal, hardest at the rim.
    float t = max(-d, 0.0);
    float w = max(uBezel, 1.0);
    float u = 1.0 - clamp(t / w, 0.0, 1.0);
    float mag = uOptics.x * w * pow(u, uOptics.y);
    float2 inward = -g;
    float dsp = uOptics.z;
    float2 pr = keepInside(p + inward * mag * (1.0 - dsp)) + shift;
    float2 pg = keepInside(p + inward * mag) + shift;
    float2 pb = keepInside(p + inward * mag * (1.0 + dsp)) + shift;

    float3 col;
    col.r = backdrop.eval(pr).r;
    col.g = backdrop.eval(pg).g;
    col.b = backdrop.eval(pb).b;
    float fr = clamp(uOptics.w, 0.0, 1.0);
    if (fr > 0.002) {
        float3 cf;
        cf.r = frosted.eval(pr).r;
        cf.g = frosted.eval(pg).g;
        cf.b = frosted.eval(pb).b;
        col = mix(col, cf, clamp(fr * 1.6, 0.0, 1.0));
    }

    // Material: saturation, then the glass tint.
    float lum = dot(col, float3(0.2126, 0.7152, 0.0722));
    col = max(mix(float3(lum), col, uMat.y), 0.0);
    col = mix(col, uTint, min(uMat.x, 0.94));

    // Lighting: hairline on the outer pixel, faint sheen, thin dark band inside the rim.
    float nd = dot(g, uLight);
    float dirT = pow(abs(nd), 2.5);
    float rim = exp(-t / (0.7 * uDpi));
    float sheen = u * u * u;
    col += uMat.z * rim * (0.02 + 0.60 * dirT);
    col += uMat.z * sheen * (0.015 + 0.042 * dirT);
    col *= 1.0 - 0.08 * uMat.z * clamp(1.0 - abs(t - 3.0 * uDpi) / (2.5 * uDpi), 0.0, 1.0) * (1.0 - dirT);

    col = clamp(col, 0.0, 1.0);
    return half4(half3(col * cov), half(cov + sa));
}
"""

    private val compiled: Result<RuntimeEffect> by lazy {
        runCatching { RuntimeEffect.makeForShader(SKSL) }
    }

    /** A failure after the compile (building a filter, setting a uniform); null until one happens. */
    private var runtimeFailure: String? by mutableStateOf(null)

    /** True when the shader compiled and nothing has failed since. False means: keep the frosted pane. */
    val available: Boolean
        get() = compiled.isSuccess && runtimeFailure == null

    /** Why the shader is unavailable (for logs); null while it is available. */
    val error: String?
        get() = compiled.exceptionOrNull()?.describe() ?: runtimeFailure

    /** Records a failure from a caller (for example a surface whose [effect] came back null). */
    fun reportFailure(message: String) {
        if (runtimeFailure == null) runtimeFailure = message
    }

    // One builder serves every cluster: every uniform is rewritten on each call. All access is under [lock].
    private val lock = Any()
    private var builder: RuntimeShaderBuilder? = null
    private var blurSigma = Float.NaN
    private var blurFilter: ImageFilter? = null
    private val scratch = FloatArray(DesktopLiquidMath.UNIFORM_LENGTH)

    /**
     * The render effect for one cluster drawn into a layer of [layerWidth] x [layerHeight] px whose
     * top-left corner is at ([originX],[originY]) in root px, or null when the shader is unavailable,
     * the cluster has no usable shape, or anything goes wrong (which also marks it unavailable).
     * The result is a snapshot of the uniforms, so a new one is needed whenever a shape moved;
     * the builder and the blur filter are reused.
     */
    fun effect(
        cluster: List<LiquidShapeSpec>,
        density: Float,
        originX: Float,
        originY: Float,
        layerWidth: Float,
        layerHeight: Float,
    ): RenderEffect? {
        if (!available) return null
        if (cluster.isEmpty()) return null
        return try {
            synchronized(lock) {
                val shader = compiled.getOrNull() ?: return null
                val u = DesktopLiquidMath.uniformsFor(cluster, originX, originY, density, layerWidth, layerHeight, scratch)
                if (u[32] < 1f) return null // no usable shape
                val b = builder ?: RuntimeShaderBuilder(shader).also { builder = it }
                var at = 0
                for (k in DesktopLiquidMath.UNIFORM_NAMES.indices) {
                    val name = DesktopLiquidMath.UNIFORM_NAMES[k]
                    when (DesktopLiquidMath.UNIFORM_WIDTHS[k]) {
                        1 -> b.uniform(name, u[at])
                        2 -> b.uniform(name, u[at], u[at + 1])
                        3 -> b.uniform(name, u[at], u[at + 1], u[at + 2])
                        4 -> b.uniform(name, u[at], u[at + 1], u[at + 2], u[at + 3])
                        else -> b.uniform(name, u.copyOfRange(at, at + DesktopLiquidMath.UNIFORM_WIDTHS[k]))
                    }
                    at += DesktopLiquidMath.UNIFORM_WIDTHS[k]
                }
                val sigma = (DesktopLiquidMaterial.BLUR_SIGMA_PX * DesktopLiquidMath.safeDensity(density)).coerceAtLeast(0.5f)
                val blur = blurFilter?.takeIf { sigma == blurSigma }
                    ?: ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP).also {
                        blurFilter = it
                        blurSigma = sigma
                    }
                ImageFilter.makeRuntimeShader(
                    b,
                    arrayOf("backdrop", "frosted"),
                    arrayOf<ImageFilter?>(null, blur),
                ).asComposeRenderEffect()
            }
        } catch (t: Throwable) {
            reportFailure(t.describe())
            null
        }
    }

    private fun Throwable.describe(): String = (message ?: javaClass.simpleName).trim().take(400)
}
