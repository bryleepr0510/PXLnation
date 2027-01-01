package com.glintwork.app

import android.graphics.RectF
import android.graphics.RuntimeShader
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import kotlin.math.max

/** Parts that several lights share. */
internal const val RND = """float rnd(float2 v) { return fract(sin(dot(v, float2(127.1, 311.7))) * 43758.5453); }
"""
/** The glitter around the soft glow. */
internal const val WHEEL = """// One layer of glitter. Each speck lives in a cell of a wheel around the camera, and the wheel's rings slowly move outward.
float specks(float2 q, float len, float turn, float n, float ring, float speed, float seed, float small) {
    float out1 = (len - r) / ring - time * speed; float2 cell = float2(floor(turn * n), floor(out1));
    float2 pick = float2(rnd(cell + seed), rnd(cell + seed + 17.0)); float on = step(1.0 - 0.75 * glit, rnd(cell + seed + 31.0));
    float a = (cell.x + 0.2 + 0.6 * pick.x) / n * 6.2831853; float l = r + (cell.y + 0.2 + 0.6 * pick.y + time * speed) * ring;
    float2 v = abs(q - l * float2(cos(a), sin(a))) / (dp * grit * small * (0.55 + 0.75 * rnd(cell + seed + 47.0)));
    // Every speck twinkles at its own pace, mostly dim with a short flash.
    float wink = pow(0.5 + 0.5 * sin(time * (1.6 + 2.6 * pick.y) + pick.x * 40.0), 5.0);
    float spot = exp(-dot(v, v) * 2.2); float ray = exp(-v.x * 7.0 - v.y * 1.1) + exp(-v.y * 7.0 - v.x * 1.1);
    return on * (spot * (0.18 + wink) + ray * 0.55 * wink * wink) * step(r, l);
}
"""
/** The glitter of the black hole. */
internal const val FALL = """// The same glitter as the soft glow has, but it circles the hole and slowly falls in. Whole turns only, so nothing jumps when time starts over.
float specks(float2 q, float len, float ang, float n, float ring, float fall, float seed, float small) {
    float o = (len - r) / ring + time * fall; float row = floor(o); float w = (5.0 + floor(rnd(float2(row, seed)) * 8.0)) * 0.010471976;
    float turn = fract((ang - w * time) / TURN + 100.0); float2 cell = float2(floor(turn * n), row);
    float2 pick = float2(rnd(cell + seed), rnd(cell + seed + 17.0)); if (rnd(cell + seed + 31.0) < 1.0 - 0.75 * glit) return 0.0;
    float at1 = (cell.x + 0.2 + 0.6 * pick.x) / n * TURN + w * time; float l = r + (row + 0.2 + 0.6 * pick.y - time * fall) * ring;
    float2 v = abs(q - l * float2(cos(at1), sin(at1))) / (dp * grit * small * (0.55 + 0.75 * rnd(cell + seed + 47.0)));
    float wink = pow(0.5 + 0.5 * sin(now * (1.6 + 2.6 * pick.y) + pick.x * 40.0), 5.0);
    float spot = exp(-dot(v, v) * 2.2); float ray = exp(-v.x * 7.0 - v.y * 1.1) + exp(-v.y * 7.0 - v.x * 1.1);
    return (spot * (0.18 + wink) + ray * 0.55 * wink * wink) * step(r, l);
}
"""

/**
 * Light that seems to come out of the camera. It is brightest exactly at the edge of the hole and has faded to nothing
 * by the time it reaches the capsule's own edge, so there is neither a gap around the camera nor a cut at the border.
 */
private const val HALO = """
uniform float2 at; uniform float r; uniform float3 far; uniform float power; uniform float time; uniform float glit; uniform float grit; uniform float dp; uniform float spill; uniform float3 hush; uniform float pale; layout(color) uniform half4 tint;
${RND}${WHEEL}half4 main(float2 p) {
    float2 q = p - at; float len = max(length(q), 0.001); float2 n = q / len;
    // How far the light reaches this way: wide to the sides, only as far as the capsule goes up and down.
    float tall = q.y < 0.0 ? far.y : far.z;
    float edge = 1.0 / sqrt(n.x * n.x / (far.x * far.x) + n.y * n.y / (tall * tall));
    float t = clamp((len - r) / max(edge - r, 1.0), 0.0, 1.0);
    float ease = 1.0 - t; ease = ease * ease * (3.0 - 2.0 * ease);
    // A wide soft glow, plus a tight bright rim that touches the camera.
    float d = max(len - r, 0.0) / r;
    float light = (0.60 * exp(-0.75 * d) + 0.50 * exp(-8.0 * d)) * ease * power;
    // Hotter close to the source, the way real light looks.
    // On a light capsule bright can only mean darker.
    float3 ink = mix(float3(1.0), float3(tint.rgb) * 0.25, pale); float3 c = mix(float3(tint.rgb), ink, 0.6 * exp(-11.0 * d) * min(power, 1.0));
    if (glit > 0.0) { float turn = fract(atan(q.y, q.x) / 6.2831853 + 1.0);
        float s = specks(q, len, turn, 22.0, 7.0 * dp, 0.34, 3.0, 1.0) + specks(q, len, turn, 47.0, 3.6 * dp, 0.42, 71.0, 0.6) + specks(q, len, turn, 71.0, 2.4 * dp, 0.5, 143.0, 0.42) * 0.85;
        float past = 1.0 - clamp((len - r) / max(edge + spill - r, 1.0), 0.0, 1.0); past = past * past * (3.0 - 2.0 * past); s *= 1.0 - hush.x * smoothstep(0.0, 0.45, 1.0 - length(q / hush.yz)); s *= smoothstep(0.0, 0.45, past) * step(r, len) * min(power * 1.25, 1.3); float hue = rnd(float2(floor(turn * 22.0), 5.0));
        float3 dust = mix(ink, float3(1.0), pale * smoothstep(0.96, 1.04, len / edge)); c = mix(c, mix(dust, float3(tint.rgb), 0.35 * hue), clamp(s * 1.4, 0.0, 1.0)); light = max(light, min(s, 1.0)) ; }
    // A touch of noise hides the steps dark gradients would show.
    float grain = (fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 160.0;
    float a = clamp(light + grain * step(0.004, light), 0.0, 1.0);
    return half4(half3(c * a), half(a));
}
"""

/**
 * The same light as a black hole seen from straight above, in three looks that can melt into each other: fine rings, a vortex and a bright band.
 * The camera is the hole. Light climbs softly out of the black around it, so there is no outline and nothing lies over the lens.
 */
private const val HOLE = """
uniform float2 at; uniform float r; uniform float3 far; uniform float power; uniform float time; uniform float glit; uniform float grit; uniform float dp; uniform float spill; uniform float3 hush; uniform float pale; uniform float beat; uniform float3 part; uniform float now; layout(color) uniform half4 tint;
const float TURN = 6.2831853;
${RND}float smo(float f) { return f * f * (3.0 - 2.0 * f); }
// A thin lane of light. Each goes around at its own speed, faster close to the hole. All speeds fit into the 600 seconds after which time starts over.
float lane(float j, float a, float s) { float v = rnd(float2(j, 3.0 + s)); float k = 1.0 + floor(v * 3.0); float w = floor(181.0 / (1.0 + j * 0.13)) * 0.010471976;
    return (0.25 + 0.75 * fract(v * 17.31)) * (0.5 + 0.32 * sin(k * (a - w * time) + fract(v * 91.7) * TURN) + 0.18 * sin((k + 2.0) * (a - w * time) + fract(v * 233.1) * TURN)); }
float arcs(float g, float a, float s) { float j = floor(g); return mix(lane(j, a, s), lane(j + 1.0, a, s), smo(g - j)); }
// Streams that wind inward. The same [n] repeat around the hole, so there is no seam.
float wind(float lg, float a, float n, float tight, float w, float s) { float g = lg * tight + (w * time - a / TURN) * n; float j = floor(g); return mix(rnd(float2(mod(j, n), s)), rnd(float2(mod(j + 1.0, n), s)), smo(g - j)); }
${FALL}half4 main(float2 p) {
    float2 q = p - at; float len = max(length(q), 0.001); if (len <= r) return half4(0.0); float2 n = q / len;
    float tall = q.y < 0.0 ? far.y : far.z; float edge = 1.0 / sqrt(n.x * n.x / (far.x * far.x) + n.y * n.y / (tall * tall));
    float t = clamp((len - r) / max(edge - r, 1.0), 0.0, 1.0); if (t >= 1.0 && spill < 0.5) return half4(0.0); float ease = smo(1.0 - t);
    float d = len / r - 1.0; float a = atan(q.y + (abs(q.y) < 0.02 ? 0.02 : 0.0), q.x); float reach = 1.0 + 0.35 * beat; float light = 0.0; float hot = 0.0;
    if (part.x > 0.0) { float s = arcs(d * 9.0, a, 0.0) * 0.65 + arcs(d * 15.0, a, 40.0) * 0.35;
        light += part.x * (exp(-4.6 * d / reach) + 0.72 * exp(-0.95 * d / reach) * (0.12 + 1.55 * s)); hot += part.x * (0.8 * exp(-4.5 * d / reach) + 0.18 * s * exp(-1.5 * d)); }
    if (part.y > 0.0) { float lg = log(1.0 + d); float s = wind(lg, a, 7.0, 6.0, 0.13, 2.0) * 0.36 + wind(lg, a, 17.0, 13.0, 0.17, 7.0) * 0.34 + wind(lg, a, 37.0, 26.0, 0.21, 11.0) * 0.3; s = smoothstep(0.26, 0.8, s);
        light += part.y * (0.95 * exp(-4.6 * d / reach) * (0.55 + 0.6 * s) + exp(-0.8 * d / reach) * s); hot += part.y * (0.75 * exp(-4.5 * d / reach) * (0.5 + 0.7 * s) + 0.25 * s * exp(-1.8 * d)); }
    if (part.z > 0.0) { float s = arcs(d * 12.0, a, 20.0); float x = (d - 0.4) / 0.2; float band = exp(-x * x) * (0.35 + s);
        light += part.z * (0.62 * exp(-8.0 * d / reach) + 0.95 * band + 0.34 * exp(-0.75 * d / reach) * (0.3 + 1.2 * s)); hot += part.z * (0.55 * exp(-8.0 * d / reach) + 0.3 * band); }
    float rise = smoothstep(-0.03, 0.2 + 0.04 * beat, d) * ease * (1.0 + 0.3 * beat); light *= rise; float k = 0.0;
    // Short streaks of light on their way in.
    { float o = d * 7.0 + time * 0.55; float row = floor(o); float turn = fract(a / TURN - floor(51.0 + 40.0 * rnd(float2(row, 6.0))) * time / 600.0 + 1000.0) * 7.0; float c = floor(turn); float u = turn - c; float y = (o - row - 0.5) * 5.5;
        k = step(0.82, rnd(float2(c, row))) * smoothstep(0.0, 0.7, u) * (1.0 - smoothstep(0.7, 1.0, u)) * exp(-y * y); light = max(light, k * rise * 0.3 * exp(-0.35 * d)); }
    light *= power; hot = clamp(hot + 0.45 * k, 0.0, 1.0); float3 ink = mix(float3(1.0), float3(tint.rgb) * 0.25, pale); float3 c = mix(float3(tint.rgb) * (1.0 - 0.45 * clamp(d / 3.5, 0.0, 1.0) * (1.0 - pale)), ink, hot);
    if (glit > 0.0) { float g = specks(q, len, a, 22.0, 7.0 * dp, 0.2, 3.0, 1.0) + specks(q, len, a, 47.0, 3.6 * dp, 0.28, 71.0, 0.6) + specks(q, len, a, 71.0, 2.4 * dp, 0.34, 143.0, 0.42) * 0.85;
        float past = smo(1.0 - clamp((len - r) / max(edge + spill - r, 1.0), 0.0, 1.0)); g *= 1.0 - hush.x * smoothstep(0.0, 0.45, 1.0 - length(q / hush.yz)); g *= smoothstep(0.0, 0.45, past) * smoothstep(0.0, 0.05, d) * min(power * 1.25, 1.3); c = mix(c, mix(mix(ink, float3(1.0), pale * smoothstep(0.96, 1.04, len / edge)), float3(tint.rgb), 0.2), clamp(g * 1.4, 0.0, 1.0)); light = max(light, min(g, 1.0)); }
    float grain = (fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 160.0;
    float al = clamp(light + grain * step(0.004, light), 0.0, 1.0);
    return half4(half3(c * al), half(al));
}
"""

/** [cam] is the camera hole in the window, [left] and [top] say where this box sits in it. Both are only read while drawing. */
/** A call's own rhythm for the light. Nobody's voice is heard or measured. */
enum class Pulse { None, Ring, Talk, End;
    /** How strong it is after [t] seconds, from 0 to 1. Ringing is two beats every two seconds, slow enough to be no flicker. */
    fun at(t: Float): Float = when (this) { None -> 0f; Talk -> .3f - .3f * kotlin.math.cos(t * 2 * Math.PI.toFloat() / 4.5f)
        // One last ripple, then dark.
        End -> if (t < .2f) 1f else 0f
        Ring -> { fun hit(from: Float): Float { val s = t % 2f - from; return if (s < 0) 0f else if (s < .12f) s / .12f else kotlin.math.exp(-(s - .12f) / .22f) }; max(hit(0f), hit(.5f)) } }
}
@Composable fun Modifier.cameraLight(k: CapLook, color: Color, cam: RectF, left: () -> Float, top: () -> Float, music: Boolean, real: Boolean, call: Pulse = Pulse.None, drift: Drift = remember { Drift() }, /** How far glitter may go past the edge, in pixels. */ spill: () -> Float = { 0f }, /** How much of the glitter makes way for the shimmer, and how far around the camera. */ hush: () -> Triple<Float, Float, Float> = { Triple(0f, 1f, 1f) }): Modifier {
    val m = androidx.compose.material3.MaterialTheme.motionScheme
    @Composable fun ease(v: Int, name: String) = androidx.compose.animation.core.animateFloatAsState(v.toFloat(), m.defaultEffectsSpec(), label = name)
    val big = ease(k.halo, "halo"); val level = ease(k.haloLevel, "level"); val fit = ease(k.haloFit, "fit"); val specks = ease(k.glitter, "glitter"); val grain = ease(k.glitterSize, "grain"); val ink = androidx.compose.animation.animateColorAsState(color, m.defaultEffectsSpec(), label = "ink")
    val gone by remember { derivedStateOf { big.value < .05f } }; if (k.halo == 0 && gone) return this
    val shader = remember { RuntimeShader(HALO) }; val hole = remember { RuntimeShader(HOLE) }; /** 0 for the soft glow, 1 for the black hole, and both for a moment in between. */ val dark by androidx.compose.animation.core.animateFloatAsState(if (k.haloStyle == "hole") 1f else 0f, m.defaultEffectsSpec(), label = "style"); val parts = HoleKinds.map { androidx.compose.animation.core.animateFloatAsState(if (k.holeKind == it.first) 1f else 0f, m.defaultEffectsSpec(), label = it.first) }; val beat = remember { mutableFloatStateOf(0f) }; /** The bass as of the last redrawn picture. */ val swell = remember { mutableFloatStateOf(0f) }
    val moves = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }; val pulse = if (k.haloCalls && moves) call else Pulse.None; val hears = music && k.haloBeats && moves && pulse == Pulse.None
    val follow = hears || pulse != Pulse.None
    val time = drift.time; val x = LocalContext.current; val saver = remember { Saver(x.getSystemService(android.os.PowerManager::class.java)) }; val glitter = (k.glitter > 0 || k.haloStyle == "hole") && moves; val spin = drift.spin; val rate by rememberUpdatedState(k.holeSpin / 100f)
    // Specks drift slowly, so they move on every second beat, and rest in Battery Saver. The bass only makes the finished picture brighter, which costs next to nothing.
    LaunchedEffect(glitter) { if (!glitter) return@LaunchedEffect; var last = 0L
        fun step(it: Long) { if (last != 0L) { val dt = ((it - last) / 1e9f).coerceAtMost(.1f); time.floatValue = (time.floatValue + dt) % 600f; spin.floatValue = (spin.floatValue + dt * rate * (1 + swell.floatValue * .8f)) % 600f }; last = it; swell.floatValue = beat.floatValue }
        paced(2, saver, 90, ::step) }
    LaunchedEffect(follow, hears, pulse) { if (!follow) { beat.floatValue = 0f; swell.floatValue = 0f; return@LaunchedEffect }; var last = 0L; var t = 0f
        if (!hears) return@LaunchedEffect paced(if (pulse == Pulse.Talk) 2 else 1, saver, 4) { val dt = if (last == 0L) .025f else ((it - last) / 1e9f).coerceAtMost(.1f); last = it; t += dt
            val to = pulse.at(t)
            beat.floatValue += (to - beat.floatValue) * toward(if (to > beat.floatValue) .5f else .09f, dt); if (!glitter) swell.floatValue = beat.floatValue }
        paced(1, saver, 4) { val dt = if (last == 0L) .025f else ((it - last) / 1e9f).coerceAtMost(.1f); last = it
            val to = max(Sound.level(0), Sound.level(1) * .7f); beat.floatValue += (to - beat.floatValue) * toward(if (to > beat.floatValue) .64f else .19f, dt); if (!glitter) swell.floatValue = beat.floatValue } }
    val dp = LocalDensity.current.density; val pale = androidx.compose.animation.core.animateFloatAsState(if (androidx.compose.material3.MaterialTheme.colorScheme.surface.toArgb().let(::bright)) 1f else 0f, m.defaultEffectsSpec(), label = "pale")
    // The imagined camera of a preview covers the light, and stays black whatever the bass does.
    return drawWithContent { drawContent(); if (!real) drawCircle(Color.Black, cam.width() / 2 * fit.value / 100f, Offset(cam.centerX() - left(), cam.centerY() - top())) }.graphicsLayer { if (follow) { alpha = ((.7f + .6f * beat.floatValue) / 1.3f).coerceIn(0f, 1f); compositingStrategy = CompositingStrategy.ModulateAlpha } }.drawBehind {
        val b = if (follow) swell.floatValue else 0f; val r = cam.width() / 2 * fit.value / 100f; val at = Offset(cam.centerX() - left(), cam.centerY() - top())
        val wide = r + size.height.coerceAtMost(r * 3) * (.5f + big.value / 28f) * (1 + b * .25f)
        fun light(shader: RuntimeShader, share: Float, t: Float) {
        shader.setFloatUniform("at", at.x, at.y); shader.setFloatUniform("r", r)
        shader.setFloatUniform("far", wide.coerceAtMost(max(at.x, size.width - at.x)).coerceAtLeast(r + 1), at.y.coerceIn(r + 1, wide.coerceAtLeast(r + 1)), (size.height - at.y).coerceIn(r + 1, wide.coerceAtLeast(r + 1)))
        shader.setFloatUniform("power", level.value / 100f * (big.value / 3f).coerceIn(0f, 1f) * (if (follow) 1.3f else 1f) * share); shader.setFloatUniform("time", t); shader.setFloatUniform("glit", specks.value / 100f); hush().let { shader.setFloatUniform("hush", it.first, it.second, it.third) }; shader.setFloatUniform("spill", spill()); shader.setFloatUniform("pale", pale.value.coerceIn(0f, 1f)); shader.setFloatUniform("grit", grain.value / 100f); shader.setFloatUniform("dp", dp); shader.setColorUniform("tint", ink.value.toArgb())
        // A new brush each time, because Compose keeps the old picture when it sees the same one.
        drawRect(ShaderBrush(shader)) }
        if (dark < .99f) light(shader, 1 - dark, time.floatValue)
        if (dark > .01f) { hole.setFloatUniform("part", parts[0].value.coerceIn(0f, 1f), parts[1].value.coerceIn(0f, 1f), parts[2].value.coerceIn(0f, 1f)); hole.setFloatUniform("beat", b); hole.setFloatUniform("now", time.floatValue); light(hole, dark, spin.floatValue) }
    }
}
