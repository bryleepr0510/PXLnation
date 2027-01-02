package com.glintwork.app

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Shared by both shaders: how far a point is from the rounded edge, a steady random number, and rainbow colors. */
private const val TOOLS = """
float edge(float2 p, float2 s, float c) { float2 q = abs(p - s * .5) - (s * .5 - c); return -(length(max(q, float2(0))) + min(max(q.x, q.y), 0.) - c); }
float dice(float2 p) { p = fract(p * float2(.1031, .1030)); p += dot(p, p.yx + 33.33); return fract((p.x + p.y) * p.x * 7.13); }
half3 rainbow(float h) { return half3(clamp(abs(fract(h + float3(0., .667, .333)) * 6. - 3.) - 1., 0., 1.) * .75 + .25); }
// The glitter from around the camera: round specks, a few of them with fine rays, each winking in its own time.
float speck(float2 p, float wide, float seed, float small, float much, float t) {
    float2 c = floor(p / wide) + seed; float2 pick = float2(dice(c), dice(c + 17.)); float2 v = abs(p - (c - seed + .2 + .6 * pick) * wide) / (small * (.55 + .75 * dice(c + 47.)));
    float wink = pow(.5 + .5 * sin(t * (1.6 + 2.6 * pick.y) + pick.x * 40.), 5.); return step(1. - much, dice(c + 31.)) * (exp(-dot(v, v) * 2.2) * (.2 + wink) + (exp(-v.x * 7. - v.y * 1.1) + exp(-v.y * 7. - v.x * 1.1)) * .55 * wink * wink); }
// Bigger specks get more room, so none is cut off.
float stars(float2 p, float much, float t, float d, float grain) { float w = max(d, grain); return min(1., 1.5 * (speck(p, 9. * w, 3., 1.25 * grain, much, t) + speck(p, 5. * w, 71., .75 * grain, much, t) + .85 * speck(p, 3.4 * w, 143., .5 * grain, much, t))); }
"""

/** Light under your finger, with the nearest edge lighting up too. */
private const val TOUCH = TOOLS + """
uniform float2 size; uniform float2 at; uniform float on; uniform float t; uniform float r; uniform float corner; uniform float rim; uniform float kind; uniform float d; uniform float grain; layout(color) uniform half4 tint;
half4 main(float2 p) {
    float far = distance(p, at); float near = exp(-far * far / (r * r)); float e = edge(p, size, corner); half3 c = tint.rgb; float a;
    if (kind < .5) a = near * .16 + sqrt(near) * stars(p, .55, t, d, grain);
    else if (kind < 1.5) a = near * .6;
    else if (kind < 2.5) { float g = (far - r * .8) / (r * .1); a = exp(-g * g) * .8 + near * .12; }
    else if (kind < 3.5) { a = near * .75; c = rainbow(far / (r * 2.2) - t * .25); }
    else if (kind < 4.5) a = near * pow(.5 + .5 * sin(far / (3.2 * d) - t * 9.), 2.) * .8;
    else a = near * .22 + near * stars(p, .2, t, d, grain);
    a += rim * exp(-max(e, 0.) / (3.5 * d)) * exp(-far * far / (r * r * 5.));
    a = clamp(a * on * tint.a, 0., 1.); return half4(c * a, a);
}"""
/** Pushes the picture away from your finger, like a lens. */
private const val BEND = """
uniform shader content; uniform float2 at; uniform float on; uniform float r;
half4 main(float2 p) { float2 v = p - at; float f = length(v); return content.eval(p - v * (.45 * on * exp(-f * f / (r * r)))); }"""

val TouchLights = listOf("none" to "None", "sparkle" to "Sparkles", "soft" to "Soft", "ring" to "Ring", "prism" to "Rainbow", "waves" to "Waves", "bend" to "Lens")

/** Follows the finger without taking the touch away from anything underneath. Costs nothing while you aren't touching. */
fun Modifier.touchLight(k: CapLook, color: Color, corner: () -> Float): Modifier = if (k.light == "none") this else composed {
    val shader = remember { RuntimeShader(TOUCH) }; val lens = remember { RuntimeShader(BEND) }; val on = remember { Animatable(0f) }; var down by remember { mutableStateOf(false) }
    var at by remember { mutableStateOf(Offset.Zero) }; val time = remember { mutableFloatStateOf(0f) }; val kind = TouchLights.indexOfFirst { it.first == k.light } - 1
    val press = androidx.compose.material3.MaterialTheme.motionScheme.fastEffectsSpec<Float>(); val let = androidx.compose.material3.MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    LaunchedEffect(down) { on.animateTo(if (down) 1f else 0f, if (down) press else let) }
    val busy by remember { derivedStateOf { on.value > 0f || down } }
    if (busy) LaunchedEffect(Unit) { val from = withFrameNanos { it }; while (true) withFrameNanos { time.floatValue = (it - from) / 1e9f } }
    pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); e.changes.firstOrNull()?.let { if (it.pressed) at = it.position }; down = e.changes.any { it.pressed } } } }
        .graphicsLayer { if (k.light == "bend" && on.value > .01f) { lens.setFloatUniform("at", at.x, at.y); lens.setFloatUniform("on", on.value); lens.setFloatUniform("r", (44 * k.lightSize / 100f).dp.toPx()); renderEffect = RenderEffect.createRuntimeShaderEffect(lens, "content").asComposeRenderEffect() } }
        .drawWithContent { drawContent(); if (on.value > .005f) {
            shader.setFloatUniform("size", size.width, size.height); shader.setFloatUniform("at", at.x, at.y); shader.setFloatUniform("on", on.value); shader.setFloatUniform("t", time.floatValue); shader.setFloatUniform("r", (44 * k.lightSize / 100f).dp.toPx())
            shader.setFloatUniform("corner", corner().coerceAtMost(size.minDimension / 2)); shader.setFloatUniform("rim", k.lightEdge / 100f); shader.setFloatUniform("kind", kind.toFloat()); shader.setFloatUniform("d", density); shader.setFloatUniform("grain", density * k.grain / 13f); shader.setColorUniform("tint", color.copy(alpha = k.lightLevel / 100f).toArgb())
            drawRect(ShaderBrush(shader)) } }
}

/** The surface of the edge light: how it spreads inward from the edge of the screen, and how it moves along it. */
private const val SPREAD = TOOLS + """
uniform float2 size; uniform float t; uniform float corner; uniform float inset; uniform float deep; uniform float core; uniform float kind; uniform float d; uniform float much; uniform float grain; uniform float swell;
uniform float from; uniform float to; uniform float comet; uniform float where; layout(color) uniform half4 tint; layout(color) uniform half4 second;
half4 main(float2 p) {
    float e = edge(p - inset, size - 2. * inset, max(corner - inset, 1.)); if (e < -deep || e > deep * 2.) return half4(0.);
    // Where along the edge this point belongs: 0 at the top middle, 1 at the bottom middle.
    float2 v = p - size * .5; float k = min(size.x * .5 / max(abs(v.x), .01), size.y * .5 / max(abs(v.y), .01)); float2 h = v * k; float len = size.x + size.y; float ax = abs(h.x);
    float u = abs(h.x) > size.x * .5 - 1. ? (size.x * .5 + h.y + size.y * .5) / len : h.y < 0. ? ax / len : (size.x + size.y - ax) / len;
    float s = comet > .5 && v.x < 0. ? 2. - u : u; float f = comet > .5 ? (to - from) * .45 : .14;
    float a = (from <= 0. && comet < .5 ? 1. : smoothstep(from, from + f, s)) * (to >= 1. && comet < .5 ? 1. : 1. - smoothstep(to - f, to, s));
    if (where > 2.5) a *= smoothstep(.6, .85, u); else if (where > 1.5) a *= 1. - smoothstep(.15, .4, u); else if (where > .5) a *= smoothstep(.12, .3, u) * (1. - smoothstep(.7, .88, u));
    // No line anywhere: strongest at the glass, then ever weaker towards the middle. The bright part and the far part fade at their own pace.
    float far = deep * swell; float in_ = e >= 0. ? e : inset < 1. ? 0. : -e * 2.5; float fade = 1. - smoothstep(far * .3, far * 2., in_); float fall = exp(-in_ / far * 2.2) * fade; float rim = exp(-in_ / (core * 3.)) * fade; half3 c = mix(tint.rgb, second.rgb, half(p.y / size.y)); float g;
    if (kind < -.5) g = rim * .5 + fall * .5;
    else if (kind < .5) { float z = min(1., 1.35 * sqrt(fall)) * stars(p, much, t, d, grain) * fade; g = rim * .45 + fall * .3 + z; c = mix(c, half3(1.), half(.8 * z)); }
    else if (kind < 1.5) { float x = in_ / far; g = .7 * exp(-pow(x, 1.25) * 1.7) * fade; }
    else if (kind < 2.5) { g = rim * .4 + fall * .6; c = rainbow(s * (comet > .5 ? .5 : .5 * sign(v.x)) + t * .2 + in_ / deep * .1); }
    else g = rim * .5 + fall * pow(.5 + .5 * sin(in_ / (3.5 * d) - t * 7.), 2.);
    // A hint of noise, so the long fade never shows steps on a black screen.
    a *= clamp(g, 0., 1.); a = clamp(a + (fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - .5) / 255. * step(.004, a), 0., 1.); return half4(c * a, a);
}"""
val Surfaces = listOf("plain" to "Fade", "sparkle" to "Sparkles", "soft" to "Mist", "prism" to "Rainbow", "waves" to "Waves", "line" to "Line")
class Spread { private val s = RuntimeShader(SPREAD)
    fun of(kind: String, where: String, deep: Float, wide: Float, much: Float, grain: Float, second: Int, w: Float, h: Float, corner: Float, inset: Float, t: Float, d: Float, color: Int, from: Float, to: Float, comet: Boolean, swell: Float) = s.apply {
        setFloatUniform("swell", swell)
        setFloatUniform("size", w, h); setFloatUniform("t", t); setFloatUniform("corner", corner); setFloatUniform("inset", inset); setFloatUniform("deep", (deep * d).coerceAtLeast(1f)); setFloatUniform("core", (wide * d).coerceAtLeast(0f)); setFloatUniform("d", d); setFloatUniform("much", (much / 100f).coerceIn(0f, 1f)); setFloatUniform("grain", (d * grain / 15f).coerceAtLeast(.1f))
        setFloatUniform("kind", (Surfaces.indexOfFirst { it.first == kind } - 1).toFloat()); setFloatUniform("from", from); setFloatUniform("to", to); setFloatUniform("comet", if (comet) 1f else 0f); setFloatUniform("where", listOf("all", "sides", "top", "bottom").indexOf(where).toFloat())
        setColorUniform("tint", color); setColorUniform("second", second) } }
