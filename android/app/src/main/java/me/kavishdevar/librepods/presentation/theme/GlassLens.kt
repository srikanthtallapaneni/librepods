/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package me.kavishdevar.librepods.presentation.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import kotlin.math.pow
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect

private const val TAG = "LiquidGlass"

internal data class GlassParams(
    val size: Size,
    val radius: Float,
    val blur: Float,
    val bevel: Float,
    val strength: Float,
    val zoom: Float,
    val dispersion: Float,
    val tint: Color,
    val floor: Float,
    val needLight: Boolean,
    val bound: Float,
    val clearBand: Float,
    val rim: Float,
    val light: Offset,
    val specular: Float,
    val touch: GlassTouch?,
    val touchRadius: Float
)

/** Builds a RenderEffect only when something changed. */
internal class GlassEffectCache {
    private var key: GlassParams? = null
    private var effect: ComposeRenderEffect? = null

    private companion object {
        // One compiled shader for every glass element; each effect snapshots its own uniforms.
        var shared: RuntimeShader? = null
        var failed = false
    }

    /** Whether the last effect built includes the lens shader (which also lays the tint). */
    var usedShader = false
        private set

    fun get(params: GlassParams): ComposeRenderEffect? {
        if (params != key) {
            key = params
            effect = build(params)
        }
        return effect
    }

    private fun build(p: GlassParams): ComposeRenderEffect? {
        val blurred = if (p.blur > 0.5f) RenderEffect.createBlurEffect(p.blur, p.blur, Shader.TileMode.CLAMP) else null
        usedShader = false
        if (failed) return blurred?.asComposeRenderEffect()
        val lens = try {
            val shader = shared ?: RuntimeShader(LENS).also { shared = it }
            shader.setUniforms(p)
            RenderEffect.createRuntimeShaderEffect(shader, "content")
        } catch (e: RuntimeException) {
            // A GPU driver that rejects the shader gets the blur-and-tint glass instead of a crash.
            Log.w(TAG, "Lens shader unavailable", e)
            failed = true
            return blurred?.asComposeRenderEffect()
        }
        usedShader = true
        return (if (blurred != null) RenderEffect.createChainEffect(lens, blurred) else lens).asComposeRenderEffect()
    }
}

private fun RuntimeShader.setUniforms(p: GlassParams) {
    setFloatUniform("size", p.size.width, p.size.height)
    setFloatUniform("radius", p.radius)
    setFloatUniform("bevel", maxOf(p.bevel, 1f))
    setFloatUniform("strength", p.strength)
    setFloatUniform("zoom", maxOf(p.zoom, 0.1f))
    setFloatUniform("dispersion", p.dispersion)
    setFloatUniform("tint", p.tint.red, p.tint.green, p.tint.blue)
    setFloatUniform("floorA", p.floor)
    setFloatUniform("needLight", if (p.needLight) 1f else 0f)
    setFloatUniform("bound", p.bound)
    setFloatUniform("clearBand", maxOf(p.clearBand, 0.5f))
    setFloatUniform("rimW", p.rim)
    setFloatUniform("light", p.light.x, p.light.y)
    setFloatUniform("spec", p.specular)
    setFloatUniform("touch", p.touch?.position?.x ?: 0f, p.touch?.position?.y ?: 0f, p.touch?.strength ?: 0f)
    setFloatUniform("touchR", p.touchRadius)
    // Must match the shader's lum(): gamma 2.2 luminance, then back to gamma space.
    val tintLuminance = 0.2126f * p.tint.red.pow(2.2f) + 0.7152f * p.tint.green.pow(2.2f) + 0.0722f * p.tint.blue.pow(2.2f)
    setFloatUniform("tintG", tintLuminance.pow(1 / 2.2f))
    setFloatUniform("boundG", p.bound.coerceAtLeast(0f).pow(1 / 2.2f))
}

private const val LENS = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float bevel;
uniform float strength;
uniform float zoom;
uniform float dispersion;
uniform float3 tint;
uniform float floorA;
uniform float needLight;
uniform float bound;
uniform float clearBand;
uniform float rimW;
uniform float2 light;
uniform float spec;
uniform float3 touch;
uniform float touchR;
uniform float tintG;
uniform float boundG;

float3 S(float2 q) { return content.eval(q).rgb; }

float sdf(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float lum(float3 c) {
    float3 l = pow(clamp(c, 0.0, 1.0), float3(2.2));
    return dot(l, float3(0.2126, 0.7152, 0.0722));
}

bool ok(float3 c) {
    float L = lum(c);
    return needLight > 0.5 ? L >= bound : L <= bound;
}

half4 main(float2 coord) {
    float2 c = size * 0.5;
    float2 p = coord - c;
    float d = -sdf(p, c, radius);
    float2 n = float2(0.0, -1.0);
    float x = 1.0;
    if (d < bevel) {
        float e = 0.75;
        float2 g = float2(sdf(p + float2(e, 0.0), c, radius) - sdf(p - float2(e, 0.0), c, radius),
                          sdf(p + float2(0.0, e), c, radius) - sdf(p - float2(0.0, e), c, radius));
        n = g / max(length(g), 0.0001);
        x = clamp(d / bevel, 0.0, 1.0);
    }
    // Convex bevel: steep at the very edge, flat in the middle.
    float u = 1.0 - x;
    float prof = 1.0 - sqrt(max(0.0, 1.0 - u * u));
    float2 bend = -n * strength * prof;
    // Only this element's own picture exists: stay inside it.
    float2 src = clamp(c + p / zoom + bend, float2(0.5), size - 0.5);

    float3 col;
    if (d < bevel && dispersion > 0.0) {
        float2 o = bend * dispersion;
        col = float3(S(src - o).r, S(src).g, S(src + o).b);
    } else {
        col = S(src);
    }

    // Light gathered inside the glass: an inner glow along the lit edges and the press glow.
    float facing = dot(n, light);
    col += float3(spec * 0.07 * u * u * u * (0.35 + 0.65 * max(facing, 0.0)));
    if (touch.z > 0.0) {
        float2 dt = coord - touch.xy;
        col += float3(touch.z * 0.16 * exp(-dot(dt, dt) / (touchR * touchR)));
    }

    // Adaptive tint: the least that makes this pixel readable, never less than the floor.
    float a = floorA;
    if (!ok(mix(col, tint, a))) {
        if (!ok(tint)) {
            a = 1.0;
        } else {
            // Solve for the tint in one step (luminance mixes almost linearly in gamma space), then
            // check it exactly. Only the rare pixel the estimate misses gets a short search.
            float lc = pow(lum(col), 1.0 / 2.2);
            float den = tintG - lc;
            float g = abs(den) > 0.0001 ? (boundG - lc) / den : 1.0;
            a = clamp(max(g, a) + 0.03, a, 1.0);
            if (!ok(mix(col, tint, a))) {
                float lo = a;
                float hi = 1.0;
                for (int i = 0; i < 4; i++) {
                    float m = (lo + hi) * 0.5;
                    if (ok(mix(col, tint, m))) { hi = m; } else { lo = m; }
                }
                a = hi;
            }
        }
    }
    a = mix(floorA * 0.6, a, smoothstep(0.0, clearBand, d));
    float3 outc = mix(col, tint, a);

    // Specular rim: brightest where the edge faces the light, a fainter echo opposite.
    if (d < bevel) {
        float rim = 1.0 - smoothstep(0.0, rimW, d);
        float s = pow(max(facing, 0.0), 1.5) + 0.4 * pow(max(-facing, 0.0), 2.0);
        outc += float3(rim * spec * (0.12 + 0.6 * s));
    }
    return half4(half3(clamp(outc, 0.0, 1.0)), 1.0);
}
"""
