package com.glintwork.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** Flare and Resonance as relatives of Event Horizon: its color, glow and glitter, read live, so one change reaches them all. */
private const val DUST = """
uniform float time; uniform float glit; uniform float grit; uniform float dp; uniform float spin; uniform float power; uniform float pale; layout(color) uniform half4 tint; layout(color) uniform half4 body;
float rnd(float2 v) { return fract(sin(dot(v, float2(127.1, 311.7))) * 43758.5453); }
float specks(float side, float len, float wide, float ring, float speed, float seed, float small) {
    side += spin * time * 9.0 * dp; float way = spin > 0.0 ? -1.0 : 1.0; float2 cell = float2(floor(side / wide), floor(len / ring - way * time * speed));
    float2 pick = float2(rnd(cell + seed), rnd(cell + seed + 17.0)); float on = step(1.0 - 0.75 * glit, rnd(cell + seed + 31.0));
    float2 v = abs(float2(side - (cell.x + 0.2 + 0.6 * pick.x) * wide, len - (cell.y + 0.2 + 0.6 * pick.y + way * time * speed) * ring)) / (dp * grit * small * (0.55 + 0.75 * rnd(cell + seed + 47.0)));
    float wink = pow(0.5 + 0.5 * sin(time * (1.6 + 2.6 * pick.y) + pick.x * 40.0), 5.0); float spot = exp(-dot(v, v) * 2.2); float ray = exp(-v.x * 7.0 - v.y * 1.1) + exp(-v.y * 7.0 - v.x * 1.1);
    return on * (spot * (0.18 + wink) + ray * 0.55 * wink * wink); }
// The same light as around the camera: bright at its source, gone at far, with white glitter drifting away from it.
// lay is where the glitter lies. It stays put while the surface under it moves, so it never smears.
half4 shine(float2 p, float side, float len, float lay, float far, float hole, float lit) {
    float t = clamp(len / far, 0.0, 1.0); float ease = 1.0 - t; ease = ease * ease * (3.0 - 2.0 * ease); float d = len / hole; float light = (0.50 * exp(-0.75 * d) + 0.35 * exp(-6.0 * d)) * ease * power * lit;
    float3 c = mix(float3(tint.rgb), float3(1.0), 0.35 * exp(-11.0 * d) * min(power, 1.0));
    if (glit > 0.0 && lit > 0.01) { float s = specks(side, lay, 9.0 * dp, 9.5 * dp, 0.34, 3.0, 1.25) + specks(side, lay, 5.0 * dp, 5.2 * dp, 0.42, 71.0, 0.75) + specks(side, lay, 3.4 * dp, 3.4 * dp, 0.5, 143.0, 0.5) * 0.85;
        s *= smoothstep(0.0, 0.5, ease) * min(power * 1.25, 1.3) * lit; c = mix(c, mix(float3(1.0), float3(tint.rgb), 0.3 * rnd(float2(floor(side / (9.0 * dp)), 5.0))), clamp(s * 1.4, 0.0, 1.0)); light = max(light, min(s, 1.0)); }
    float grain = (fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 160.0; float a = clamp(light + grain * step(0.004, light), 0.0, 1.0); return half4(half3(c * a), half(a)); }
// A liquid body with one thin line of light on its surface. off is the distance from that surface, below zero inside.
half4 pour(half4 under, float off, float seen) { float inside = clamp(0.5 - off, 0.0, 1.0) * seen; float line = inside * clamp(off + 1.2 * dp + 0.5, 0.0, 1.0); return half4(mix(body.rgb, tint.rgb, half(line)) * half(inside), half(inside)) + under * half(1.0 - inside); }
"""
private const val RIM = DUST + """
uniform float2 size; uniform float corner; uniform float inset; uniform float far; uniform float from; uniform float to; uniform float comet; uniform float where; uniform float liquid;
half4 main(float2 p) {
    float2 q0 = abs(p - size * 0.5) - (size * 0.5 - inset - max(corner - inset, 1.0)); float len = max(corner - inset, 1.0) - length(max(q0, float2(0.0))) - min(max(q0.x, q0.y), 0.0);
    if (len > far + liquid * 12.0 * dp) return half4(0.0); if (len < 0.0) len = -len * 2.5;
    // Where along the edge this point belongs: 0 at the top middle, by the camera, and 1 at the bottom middle.
    float2 v = p - size * 0.5; float k = min(size.x * 0.5 / max(abs(v.x), 0.01), size.y * 0.5 / max(abs(v.y), 0.01)); float2 h = v * k; float all = size.x + size.y; float ax = abs(h.x);
    float u = ax > size.x * 0.5 - 1.0 ? (size.x * 0.5 + h.y + size.y * 0.5) / all : h.y < 0.0 ? ax / all : (all - ax) / all;
    float s = comet > 0.5 && v.x < 0.0 ? 2.0 - u : u; float f = comet > 0.5 ? (to - from) * 0.45 : 0.14;
    float a = (from <= 0.0 && comet < 0.5 ? 1.0 : smoothstep(from, from + f, s)) * (to >= 1.0 && comet < 0.5 ? 1.0 : 1.0 - smoothstep(to - f, to, s));
    if (where > 2.5) a *= smoothstep(0.6, 0.85, u); else if (where > 1.5) a *= 1.0 - smoothstep(0.15, 0.4, u); else if (where > 0.5) a *= smoothstep(0.12, 0.3, u) * (1.0 - smoothstep(0.7, 0.88, u));
    if (a < 0.004) return half4(0.0);
    float2 near = size * 0.5 - abs(v); float side = near.x < near.y ? v.y + sign(v.x) * 4096.0 * dp : v.x + sign(v.y) * 9000.0 * dp;
    float rise = liquid * a * (4.5 + 2.0 * sin(u * 26.0 - time * 2.4) + 1.4 * sin(u * 61.0 + time * 3.1)) * dp; float off = len - rise;
    half4 c = shine(p, side, max(off, 0.0), len, far, far * 0.28, a); return liquid > 0.5 ? pour(c, off, smoothstep(0.02, 0.3, a)) : c;
}"""
private const val SURF = DUST + """
uniform float2 size; uniform float tall; uniform float4 lv; uniform float gap; uniform float bend; uniform float rv; uniform float reach; uniform float strong;
float level(float f) { f = clamp(f, 0.0, 1.0) * 3.0; float s = smoothstep(0.0, 1.0, fract(f)); return f < 1.0 ? mix(lv.x, lv.y, s) : f < 2.0 ? mix(lv.y, lv.z, s) : f < 3.0 ? mix(lv.z, lv.w, s) : lv.w; }
// Where a point belongs: how far along the edge from the middle, and how far from the glass. Around a corner it is one line, so nothing breaks there.
float2 spot(float2 p) { float x = abs(p.x - size.x * 0.5); float y = size.y - p.y; float a = size.x * 0.5 - rv; if (bend < 0.5 || x <= a) return float2(x, y);
    if (y < rv) { float2 v = float2(x - a, rv - y); return float2(a + rv * atan(v.x, max(v.y, 0.001)), rv - length(v)); } return float2(a + rv * 1.5708 + y - rv, size.x * 0.5 - x); }
// Next to the camera it makes room for the capsule.
float room(float s) { return gap > 0.0 ? smoothstep(gap, gap + 52.0 * dp, s) : 1.0; }
// Towards its ends the wave calms down and sinks behind the glass.
float calm(float s) { return 1.0 - smoothstep(0.55, 1.0, (s - gap) / (reach - gap)); }
// Bass in the middle and highs at the ends, both halves alike. Loud passages lean against a limit, so the wave swells and never spikes.
float top(float s, float big, float busy, float at) { float end = calm(s); float q = sqrt(s * s / (1444.0 * dp * dp) + 1.2) - 1.095; float a = size.x * 0.5 - rv;
    float move = 0.64 + (0.24 * sin(q * 1.25 * busy - time * 2.1 + at) + 0.10 * sin(q * 2.3 * busy - time * 3.0 + at)) * min(1.25, strong) * end;
    float raw = (level(max(s - gap, 0.0) / (reach - gap)) * 0.95 * strong + 0.08) * move; float high = tall * big * raw / sqrt(1.0 + raw * raw * 0.7);
    float side = bend > 0.5 ? mix(1.0, min(1.0, rv * 0.27 / tall), smoothstep(a * 0.45, a, s)) : 1.0; return (high * side * end * end + 2.5 * dp * end) * room(s) - 6.0 * dp * (1.0 - end); }
float away(float2 u, float big, float busy, float at) { float h = top(u.x, big, busy, at); float lean = (top(u.x + dp, big, busy, at) - h) / dp; return (u.y - h) / sqrt(1.0 + lean * lean); }
half4 main(float2 p) {
    float2 u = spot(p); if (u.x > reach) return half4(0.0); float end = calm(u.x) * smoothstep(0.0, 0.5, room(u.x)); float off = away(u, 1.0, 1.0, 0.0); float far = (26.0 + 26.0 * lv.x * min(strong, 1.3)) * dp;
    half4 c = shine(p, p.x < size.x * 0.5 ? -u.x : u.x, max(off, 0.0), u.y, far, 7.0 * dp, end);
    // Two thinner waves behind, each at its own pace. Related colors, so it stays one light.
    float b1 = away(u, 1.5, 0.8, 1.4); float b2 = away(u, 1.28, 1.1, 3.1); half3 cool = mix(tint.rgb, half3(0.35, 0.58, 1.0), 0.38); float e2 = end * min(1.0, 0.25 + 0.75 * strong);
    half w1 = half(clamp(0.5 - b1 / dp, 0.0, 1.0) * 0.30 * exp(min(b1, 0.0) / (22.0 * dp)) * e2); half w2 = half(clamp(0.5 - b2 / dp, 0.0, 1.0) * 0.38 * exp(min(b2, 0.0) / (18.0 * dp)) * e2);
    half4 back = half4(cool * w1, w1); back = half4(tint.rgb * w2, w2) + back * (1.0 - w2); c = c + back * (1.0 - c.a);
    float inside = clamp(0.5 - off, 0.0, 1.0) * smoothstep(0.0, 0.5, room(u.x)); float line = inside * clamp(off + 1.2 * dp + 0.5, 0.0, 1.0) * end; return half4(mix(body.rgb, tint.rgb, half(line)) * half(inside), half(inside)) + c * half(1.0 - inside);
}"""

private fun RuntimeShader.dust(nav: NavLook, t: Float, d: Float, color: Int, strong: Float) = apply { val k = nav.source
    setFloatUniform("time", t % 600f); setFloatUniform("glit", k.glitter.coerceIn(0, 100) / 100f); setFloatUniform("grit", k.glitterSize.coerceAtLeast(1) / 100f); setFloatUniform("dp", d); setFloatUniform("spin", if (k.haloStyle == "hole") k.holeSpin / 100f else 0f)
    setFloatUniform("power", (k.haloLevel / 100f).coerceIn(.3f, 1f) * strong); setFloatUniform("pale", if (bright(nav.capBody)) 1f else 0f); setColorUniform("tint", color); setColorUniform("body", nav.capBody) }

/** Flare in Event Horizon's look. */
class Rim { private val s = RuntimeShader(RIM)
    fun of(nav: NavLook, liquid: Boolean, where: String, deep: Float, w: Float, h: Float, corner: Float, inset: Float, t: Float, d: Float, color: Int, from: Float, to: Float, comet: Boolean, swell: Float, glitter: Boolean) = s.dust(nav, t, d, color, 1f).apply { if (!glitter) setFloatUniform("glit", 0f)
       
        setFloatUniform("size", w, h); setFloatUniform("corner", corner); setFloatUniform("inset", inset); setFloatUniform("far", (deep * 1.25f * swell * d).coerceAtLeast(d)); setFloatUniform("from", from); setFloatUniform("to", to); setFloatUniform("comet", if (comet) 1f else 0f)
        setFloatUniform("where", listOf("all", "sides", "top", "bottom").indexOf(where).toFloat()); setFloatUniform("liquid", if (liquid) 1f else 0f) } }

/** Resonance in Event Horizon's look: Nebula's liquid, along an edge of the screen. */
class Surf { private val s = RuntimeShader(SURF); private val p = Paint(); private val now = FloatArray(4)
    fun hear(dt: Float, level: (Int) -> Float) = repeat(4) { i -> val goal = level(i).coerceIn(0f, 1f); now[i] += (goal - now[i]) * (1 - exp(-dt * if (goal > now[i]) 24f else 7f)) }
    /** Draws along the bottom of a strip that is [w] long. Only the part it can reach costs anything. */
    fun draw(g: Canvas, nav: NavLook, w: Float, h: Float, tall: Float, t: Float, d: Float, strong: Float, glitter: Boolean, /** Half the space kept free in the middle. */ gap: Float = 0f, /** How far it climbs the sides, 0 to 1, or -1 for a straight edge. */ up: Float = -1f, corner: Float = 0f) {
        val bends = up >= 0; val arc = 1.5708f
        // A wider bend than the glass has, so a tall wave fits around it. What lies between the two is filled. Short ends stay close to the glass.
        val own = corner.coerceIn(8 * d, min(w, h) * .45f); val rv = own + ((72 * d).coerceIn(own, max(own, min(w * .24f, h * .5f))) - own) * (up * 3).coerceIn(0f, 1f); val a = w / 2 - rv
        val reach = if (!bends) w / 2 else a + rv * arc * .7f + up * (rv * arc * .3f + (h - 2 * rv).coerceAtLeast(0f) * .66f); val high = max(tall * 1.5f + 58 * d, if (bends) rv else 0f).coerceAtMost(h)
        s.dust(nav, t, d, nav.capLight, min(1.5f, .25f + .75f * strong)); s.setFloatUniform("glit", if (!glitter) 0f else (nav.source.glitter.coerceIn(0, 100) / 100f * (.25f + .75f * strong)).coerceAtMost(1f))
        s.setFloatUniform("size", w, h); s.setFloatUniform("tall", tall); s.setFloatUniform("gap", gap.coerceAtMost(w * .3f)); s.setFloatUniform("bend", if (bends) 1f else 0f); s.setFloatUniform("rv", rv); s.setFloatUniform("reach", reach); s.setFloatUniform("strong", strong)
        s.setFloatUniform("lv", now[0], now[1], now[2], now[3]); p.shader = s; g.drawRect(0f, h - high, w, h, p)
        val top = (reach - a - rv * arc + rv).coerceAtMost(h); if (bends && top > high) { g.drawRect(0f, h - top, rv, h - high, p); g.drawRect(w - rv, h - top, w, h - high, p) } } }
