package com.glintwork.app

import android.graphics.RuntimeShader
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** How the line of a song looks. */
val SongBars = listOf("meteor" to "Meteor", "shower" to "Meteor shower", "beam" to "Beam", "wave" to "Wavelength", "quanta" to "Quanta")

private const val BAR = """
uniform float2 ends; uniform float mid; uniform float x; uniform float r; uniform float run; uniform float beat; uniform float time; uniform float dp; layout(color) uniform half4 tint; layout(color) uniform half4 core; layout(color) uniform half4 rest;
float pill(float2 p, float a, float b, float w) { return b <= a ? 1e4 : length(float2(p.x - clamp(p.x, a, b), p.y)) - w; }
float fill(float d) { return clamp(0.5 - d, 0.0, 1.0); }
half4 ink(half4 c, float a) { return half4(c.rgb * half(a), half(a)); }
half4 over(half4 a, half4 b) { return a + b * (1.0 - a.a); }
"""

/** Meteors. Each is one drop, round in front and brightest inside, whose light lies behind it. Only the leader shows the place in the song. */
private const val METEOR = BAR + """
uniform float glit; uniform float grit; uniform float shower; uniform half pale;
float rnd(float2 v) { return fract(sin(dot(v, float2(127.1, 311.7))) * 43758.5453); }
// p is measured from the nose. Gives the light of a drop of radius w with a tail of that length.
half4 drop(float2 p, float w, float len, float much) {
    float s = -p.x; float nose = 1.2 * w; if (s < -w * 5.0 || s > len || abs(p.y) > w * 5.0) return half4(0.0);
    float k = max(s - nose, 0.0); float wide = s < nose ? w * sqrt(max(0.0, 1.0 - (1.0 - s / nose) * (1.0 - s / nose))) : w * (0.78 * exp(-k / (w * 5.5)) + 0.22 * (1.0 - k / max(len - nose, 1.0)));
    float fade = (0.16 + 0.84 * exp(-k / (w * 9.0))) * smoothstep(len, len * 0.7, s); float off = s < nose ? (length(float2((p.x + nose) / 1.2, p.y)) - w) : abs(p.y) - wide;
    float body = fill(off) * step(0.0, s + 0.5) * fade; float deep = clamp(1.0 - abs(p.y) / max(wide, 0.5), 0.0, 1.0) * smoothstep(0.0, nose * 0.5, s) * (0.25 + 0.75 * exp(-k / (w * 7.0)));
    float glow = exp(-max(off, 0.0) / (w * 0.75)) * (0.30 + 0.34 * beat) * fade * smoothstep(w * 5.0, w * 2.5, abs(p.y)) * smoothstep(-w * 5.0, -w * 2.0, s);
    return over(ink(half4(mix(tint.rgb, core.rgb, half(smoothstep(0.12, 0.75, deep))), 1.0), body), ink(tint, glow)) * half(much); }
float specks(float2 p, float wide, float ring, float speed, float seed, float small) {
    float2 cell = float2(floor(p.y / wide), floor(p.x / ring - time * speed)); float2 pick = float2(rnd(cell + seed), rnd(cell + seed + 17.0)); float on = step(1.0 - 0.75 * glit, rnd(cell + seed + 31.0));
    float2 v = abs(float2(p.y - (cell.x + 0.2 + 0.6 * pick.x) * wide, p.x - (cell.y + 0.2 + 0.6 * pick.y + time * speed) * ring)) / (dp * grit * small * (0.55 + 0.75 * rnd(cell + seed + 47.0)));
    float wink = pow(0.5 + 0.5 * sin(time * (1.6 + 2.6 * pick.y) + pick.x * 40.0), 5.0); return on * (exp(-dot(v, v) * 2.2) * (0.25 + wink) + (exp(-v.x * 7.0 - v.y * 1.1) + exp(-v.y * 7.0 - v.x * 1.1)) * 0.55 * wink * wink); }
half4 main(float2 q) {
    float2 p = float2(q.x - x, q.y - mid); float gone = max(x - ends.x, 0.0); half4 c = drop(p, r, max(mix(gone, min(gone, 150.0 * dp), shower), r * 2.6), 1.0);
    if (shower > 0.5) {
        c = over(c, ink(tint, fill(pill(float2(q.x, p.y), ends.x, x - r * 2.0, 0.8 * dp)) * 0.45 * smoothstep(ends.x - 40.0 * dp, x, q.x))); }
    float s = -p.x; if (glit > 0.0 && shower < 0.5 && s > r && q.x > ends.x) { float open = (4.0 + 11.0 * sqrt(clamp(s / (130.0 * dp), 0.0, 1.0))) * dp; float see = smoothstep(open, open * 0.45, abs(p.y)) * exp(-s / (62.0 * dp)) * smoothstep(r, r * 2.5, s) * smoothstep(0.0, 12.0 * dp, q.x - ends.x) * (0.45 + 0.55 * run);
        if (see > 0.01) { float2 g = float2(s, p.y); float z = specks(g, 5.0 * dp, 7.0 * dp, 1.9, 3.0, 1.0) + specks(g, 3.2 * dp, 4.2 * dp, 2.4, 71.0, 0.6) + 0.85 * specks(g, 2.4 * dp, 2.8 * dp, 3.0, 143.0, 0.45); c = over(ink(half4(mix(core.rgb, tint.rgb * 0.7, pale), 1.0), clamp(z * 1.6 * see, 0.0, 1.0)), c); } }
    return over(c, ink(rest, fill(pill(float2(q.x, p.y), x + 8.0 * dp, ends.y - 1.5 * dp, 1.5 * dp)) * rest.a)); }"""

/** A straight beam, a wave, or small packets of light, with a handle where the song is. */
private const val LINES = BAR + """
uniform float kind; uniform float grip;
half4 main(float2 q) {
    float y = q.y - mid; float end = x - 8.0 * dp; float d; float lit = 1.0;
    if (kind < 1.5) { float a = ends.x + 2.2 * dp; if (kind > 0.5) { float e = clamp(min((q.x - ends.x) / (14.0 * dp), (end - q.x) / (10.0 * dp)), 0.0, 1.0); float turn = (q.x - ends.x) / (26.0 * dp) * 6.28318; float high = 3.4 * dp * run * (1.0 - 0.8 * grip) * e; float lean = high * cos(turn - time * 3.2) * 6.28318 / (26.0 * dp); y = (y - high * sin(turn - time * 3.2)) / sqrt(1.0 + lean * lean); }
        d = pill(float2(q.x, y), a, end - 2.2 * dp, 2.1 * dp); }
    else { float n = max(12.0, floor((ends.y - ends.x) / (17.0 * dp))); float w = (ends.y - ends.x) / n; float i = clamp(floor((q.x - ends.x) / w), 0.0, n - 1.0); float c = ends.x + (i + 0.5) * w; float near = exp(-(c - x) * (c - x) / (900.0 * dp * dp));
        float tall = (2.5 + (run * (1.2 + 3.0 * beat) + 2.5 * grip) * near) * dp; float2 b = abs(float2(q.x - c, y)) - float2(w * 0.5 - 1.7 * dp, tall) + 2.4 * dp; d = length(max(b, 0.0)) + min(max(b.x, b.y), 0.0) - 2.4 * dp; float on = clamp(x - q.x + 0.5, 0.0, 1.0); float in1 = fill(d);
        return over(ink(half4(mix(rest.rgb, tint.rgb, half(on)), 1.0), in1 * mix(rest.a, 1.0, on)), ink(tint, exp(-max(d, 0.0) / (3.0 * dp)) * (0.25 + 0.4 * beat) * near * smoothstep(5.0 * dp, -3.0 * dp, q.x - x))); }
    half4 c = over(ink(tint, fill(d)), ink(tint, exp(-max(d, 0.0) / (2.6 * dp)) * (0.28 + 0.4 * beat))); float g = length(max(abs(float2(q.x - x, q.y - mid)) - float2(0.0, (7.0 + 5.0 * grip) * dp), 0.0)) - (2.0 + grip) * dp;
    c = over(ink(tint, fill(g)), c); return over(c, ink(rest, fill(pill(float2(q.x, q.y - mid), x + 10.0 * dp, ends.y - 2.0 * dp, 2.0 * dp)) * rest.a)); }"""

/** What breaks off a meteor. Every piece falls the same way, only slower, so it drops behind, may split once more and burns out. All in dp. */
private class Breakup {
    class Piece(var x: Float, var y: Float, var vx: Float, var vy: Float, val to: Float, var w: Float, var age: Float, val life: Float, val seed: Float, var splits: Boolean)
    val all = ArrayList<Piece>(); private var x = Float.NaN; private var v = 0f; private var due = 0f; private fun any() = kotlin.random.Random.nextFloat()
    /** [at] is the meteor's nose and [r] its size. Music and a finger that pulls both shake pieces loose. */
    fun step(at: Float, r: Float, dt: Float, run: Float, beat: Float, held: Boolean) {
        if (x.isNaN()) { x = at; repeat(75) { move(r, 1 / 30f, run, 0f) } }
        if (dt <= 0f) return; val by = at - x; if (abs(by) > 90 && !held) all.clear(); v += (by / dt - v) * min(1f, dt * 14); x = at; move(r, dt, run, beat) }
    private fun move(r: Float, dt: Float, run: Float, beat: Float) {
        due -= dt * (run * (2.6f + 9 * beat) + min(abs(v) / 11, 34f))
        while (due < 0) { due += .55f + .9f * any(); if (all.size >= 46) continue; val e = if (any() < .5f) -1 else 1; val w = .5f + 1.5f * any().let { it * it }
            all += Piece(x - r * (1 + 1.6f * any()), e * r * (.25f + .45f * any()), -16f, e * (5 + 19 * any()), -(26 + 46 * any()) * (1.25f - .35f * w), w, 0f, 1.3f + 1.5f * any() + .5f * w, any() * 7, w > 1.05f) }
        val go = dt * (.25f + .75f * run); for (n in all.indices.reversed()) { val o = all[n]; o.age += dt * (.35f + .65f * run) * if (o.x > x + 3 || o.x < x - 170) 4 else 1; if (o.age >= o.life) { all.removeAt(n); continue }
            o.vx += (o.to - o.vx) * min(1f, dt * 2.1f); o.vy *= exp(-dt * 1.9f); o.x += o.vx * go; o.y += o.vy * go
            if (o.splits && o.age > o.life * .38f) { o.splits = false; o.w *= .72f; for (e in intArrayOf(-1, 1)) all += Piece(o.x, o.y, o.vx * .9f, o.vy * .5f + e * (6 + 7 * any()), o.to * (1.05f + .35f * any()), o.w * .62f, o.age, o.age + .5f + .7f * any(), any() * 7, false) } } }
}

/** One piece, drawn once and stamped many times: a hot point with a thin trail, and the glow around it. */
private fun stamp(draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) = ImageBitmap(96, 32).also { androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), LayoutDirection.Ltr, Canvas(it), Size(96f, 32f), draw) }
private fun trail(tint: Color, core: Color) = stamp { for ((c, half, from) in listOf(Triple(tint, 15f, 0f), Triple(core, 8f, 27f))) {
    val path = Path().apply { moveTo(from, 16f); lineTo(80f, 16 - half); cubicTo(80 + half * 1.3f, 16 - half, 80 + half * 1.3f, 16 + half, 80f, 16 + half); close() }
    drawPath(path, Brush.horizontalGradient(0f to c.copy(alpha = 0f), .55f to c.copy(alpha = if (half > 9) .12f else .22f), 1f to c.copy(alpha = if (half > 9) .55f else 1f), startX = from, endX = 82f)) } }
private fun glow(tint: Color) = stamp { drawCircle(Brush.radialGradient(0f to tint.copy(alpha = .6f), .4f to tint.copy(alpha = .16f), 1f to tint.copy(alpha = 0f), center = Offset(16f, 16f), radius = 16f), 16f, Offset(16f, 16f)) }

/** The line of a song, [at] from 0 to 1. Its light needs more room than its own height, and fades before the words and buttons around it. */
@Composable fun SongBar(kind: String, at: () -> Float, playing: Boolean, held: Float, modifier: Modifier = Modifier, /** Whose colors and glitter it uses. */ k: CapLook = CapLook.get(LocalContext.current), /** A picture of a song that plays, standing still. */ pose: Boolean = false) {
    val x = LocalContext.current; val c = MaterialTheme.colorScheme; val pale = bright(c.surface.toArgb()); val still = remember { !android.animation.ValueAnimator.areAnimatorsEnabled() }
    val tint = if (k.haloColor != 0 && !pale) Color(k.haloColor) else c.primary; val core = if (pale) lerp(tint, Color.White, .84f) else Color(0xFFF6FFFC)
    val fly = kind == "meteor" || kind == "shower"; val shader = remember(fly) { RuntimeShader(if (fly) METEOR else LINES) }; val left = LocalLayoutDirection.current == LayoutDirection.Rtl
    val saver = remember { Saver(x.getSystemService(android.os.PowerManager::class.java)) }; val time = remember { mutableFloatStateOf(3f) }; val run = remember { mutableFloatStateOf(if (pose || playing && !still && !saver.on()) 1f else 0f) }; val beat = remember { mutableFloatStateOf(0f) }
    val bits = remember(kind) { if (kind == "shower" && !still) Breakup() else null }; val looks = remember(tint, core, bits != null) { if (bits != null) trail(tint, core) to glow(tint) else null }; val tick = remember { mutableIntStateOf(0) }; var wide by remember { mutableFloatStateOf(0f) }
    val pull by rememberUpdatedState(held); val spot by rememberUpdatedState(at); val pulled = held > 0f; fun size() = if (kind == "shower") 5.4f + 2f * pull else 6.2f + 2.4f * pull
    // Beam and Quanta only move with the sound, so without it they cost nothing.
    val hears = Sound.live; val moves = !still && (kind != "beam" && kind != "quanta" || hears)
    LaunchedEffect(playing, moves, hears, bits, bits != null && pulled) { if (pose) return@LaunchedEffect; if (!moves) { beat.floatValue = 0f; run.floatValue = if (playing && !still) 1f else 0f; return@LaunchedEffect }; var last = 0L
        while (playing || run.floatValue > .004f || beat.floatValue > .004f || bits != null && (pull > 0f || bits.all.isNotEmpty())) { withFrameNanos { }; if (!Beat.due(android.os.SystemClock.uptimeNanos(), 1)) continue; val now = android.os.SystemClock.uptimeNanos(); val dt = if (last == 0L) .016f else ((now - last) / 1e9f).coerceAtMost(.1f); last = now; val off = saver.on()
            run.floatValue += ((if (playing && !off) 1f else 0f) - run.floatValue) * (1 - exp(-dt * 3)); val to = if (!playing || off) 0f else if (hears) max(Sound.level(0), Sound.level(1) * .7f) else 0f
            beat.floatValue += (to - beat.floatValue) * (1 - exp(-dt * if (to > beat.floatValue) 34f else 8f)); time.floatValue = (time.floatValue + dt * run.floatValue) % 600f
            if (bits != null && wide > 0) { val n = size(); bits.step(n * .9f + (wide - n * 1.8f) * spot().coerceIn(0f, 1f), n, dt, run.floatValue, beat.floatValue, pull > 0f); tick.intValue++ }
            if (off && run.floatValue < .01f && bits?.all.isNullOrEmpty() && pull == 0f) rest(2000) }
        run.floatValue = 0f; beat.floatValue = 0f }
    androidx.compose.foundation.layout.Spacer(modifier.fillMaxWidth().height(20.dp).drawBehind {
        val d = density; val w = this.size.width; wide = w / d; tick.intValue; val r = size() * d; val edge = if (fly) r * .9f else 3 * d; val room = 24 * d; val p = at().coerceIn(0f, 1f); val here = edge + (w - edge * 2) * p
        shader.setFloatUniform("ends", 0f, w); shader.setFloatUniform("mid", this.size.height / 2); shader.setFloatUniform("run", run.floatValue); shader.setFloatUniform("beat", beat.floatValue); shader.setFloatUniform("time", time.floatValue); shader.setFloatUniform("dp", d); shader.setFloatUniform("r", r)
        shader.setFloatUniform("x", if (fly) here + r * .1f else here); shader.setColorUniform("tint", tint.toArgb()); shader.setColorUniform("core", core.toArgb()); shader.setColorUniform("rest", c.surfaceContainerHigh.toArgb())
        if (fly) { shader.setFloatUniform("glit", k.glitter.coerceIn(0, 100) / 100f); shader.setFloatUniform("grit", k.glitterSize.coerceAtLeast(1) / 100f); shader.setFloatUniform("shower", if (kind == "shower") 1f else 0f); shader.setFloatUniform("pale", if (pale) 1f else 0f) }
        else { shader.setFloatUniform("kind", when (kind) { "beam" -> 0f; "wave" -> 1f; else -> 2f }); shader.setFloatUniform("grip", held) }
        val high = this.size.height
        scale(if (left) -1f else 1f, 1f) { if (bits != null && looks != null) { val nose = here / d; for (o in bits.all) { val u = o.age / o.life; val see = min(1f, o.age * 9) * (1 - u).let { Math.pow(it.toDouble(), .8).toFloat() } * ((nose - r / d * .4f - o.x) / 6).coerceIn(0f, 1f) * (o.x / 10).coerceIn(0f, 1f) * (.7f + .3f * kotlin.math.sin(o.age * 23 + o.seed * 9)); if (see <= .01f) continue
                val n = o.w * (1 - .55f * u) * 1.9f; val len = min((7 + o.w * 9) * (1 - .45f * u), o.x); val px = o.x * d; val py = high / 2 + o.y * d; val g = n * 4.2f * d
                drawImage(looks.second, IntOffset.Zero, IntSize(32, 32), IntOffset((px - g).toInt(), (py - g).toInt()), IntSize((g * 2).toInt(), (g * 2).toInt()), see)
                // The trail ends at 80 of 96, and its thickest part is 30 of 32 high.
                val lw = len * d * 96 / 80; val lh = n * 1.9f * d * 32 / 30; rotate(Math.toDegrees(kotlin.math.atan2(o.vy * .16f, len).toDouble()).toFloat(), Offset(px, py)) { drawImage(looks.first, IntOffset.Zero, IntSize(96, 32), IntOffset((px - lw * 80 / 96).toInt(), (py - lh / 2).toInt()), IntSize(lw.toInt().coerceAtLeast(1), lh.toInt().coerceAtLeast(2)), see) } } }
            drawRect(ShaderBrush(shader), Offset(-room, -room * .6f), Size(w + room * 2, high + room * 1.2f)) } }) }
