package com.glintwork.app

import android.graphics.RectF
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.unit.dp
import kotlin.math.*

val EdgeStyles = listOf("off" to "Off", "tide" to "Tide", "aurora" to "Aurora", "echo" to "Echo", "plain" to "Black edge")
val EdgePaints = listOf("wall" to "Accent", "glow" to "Camera light", "cover" to "Album cover")
val Shimmers = listOf("off" to "Off", "ours" to "Our colors", "rainbow" to "Rainbow")

/** Where the glitter is right now. Shared, so the specks inside and outside the capsule are the same ones. */
class Drift { val time = mutableFloatStateOf(0f); val spin = mutableFloatStateOf(0f) }

private fun ink(h: Float, s: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(((h % 360) + 360) % 360, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))))
private class Hue(c: Int) { private val f = FloatArray(3).also { android.graphics.Color.colorToHSV(c, it) }; val h = f[0]; val strong = (f[1] / .25f).coerceAtMost(1f); val cool = f[0] in 75f..285f; val s = f[1] }
/** Four related colors, back to front. The camera light keeps to its own hue. */
private fun tides(c: Int, calm: Boolean) = Hue(c).run { val a = if (calm) 0f else if (cool) 42f else -75f; val b = if (calm) 0f else if (cool) 32f else -25f
    listOf(ink(h + a, .72f * strong, .5f), ink(h + b, .54f * strong, .78f), ink(h, s.coerceIn(.36f * strong, .6f), .9f), ink(h, .1f * strong, 1f)) }
/** The colors a tilt runs through, like mother-of-pearl. They form a loop, and the shader adds a nearly white glint to it. */
private fun pearls(c: Int, calm: Boolean) = Hue(c).run { val l = if (calm) listOf(0f, 12f, -55f, 24f) else if (cool) listOf(0f, 20f, 50f, 84f) else listOf(0f, 24f, -35f, -85f); l.mapIndexed { i, d -> ink(h + d, (.44f + .07f * i).coerceAtMost(.62f) * strong, 1f) } }
private fun source(k: CapLook, accent: Color, song: Song?, from: String = k.edgePaint) = when (from) { "cover" -> song?.vivid ?: accent.toArgb(); "glow" -> if (k.haloColor != 0) k.haloColor else accent.toArgb(); else -> accent.toArgb() }

/** The music as three springs, and what it did in the last second. */
class Tune {
    val frame = mutableIntStateOf(0); var t = 0f; private set
    private val x = FloatArray(3); private val v = FloatArray(3); private val mean = FloatArray(3)
    private val past = FloatArray(4 * ROOM); private var n = 0
    /** When the last beats came, for the rings. */ val beats = ArrayDeque<Float>(); private var was = 0f
    val awake get() = beats.isNotEmpty() || x.any { it > .004f } || v.any { abs(it) > .02f }
    fun live(i: Int) = x[i].coerceIn(0f, 1.2f)
    fun step(dt: Float, to: FloatArray, real: Boolean) {
        val d = dt / 4
        for (i in 0..2) { mean[i] += (to[i] - mean[i]) * toward(.012f, dt)
            // Steady sound holds the edge out a little. What stands out from it is what kicks.
            val aim = if (real) (to[i] * .42f + max(0f, to[i] - mean[i] * .8f) * 1.15f).coerceAtMost(1f) else to[i]
            repeat(4) { v[i] += ((aim - x[i]) * STIFF[i] - v[i] * DAMP[i]) * d; x[i] += v[i] * d } }
        t += dt; val p = (n % ROOM) * 4; past[p] = t; for (i in 0..2) past[p + 1 + i] = live(i); n++
        if (x[0] > .5f && was <= .5f && (beats.isEmpty() || t - beats.last() > .16f)) beats.addLast(t); was = x[0]; while (beats.isNotEmpty() && t - beats.first() > RING) beats.removeFirst()
        frame.intValue++
    }
    /** The loudest moment of the last [hold] seconds, fading, as heard [late] seconds ago. A longer memory keeps a color out after the beat. */
    fun memory(late: Float, hold: Float, out: FloatArray) { out.fill(0f); for (j in 1..min(n, ROOM)) { val p = ((n - j) % ROOM) * 4; val age = t - late - past[p]; if (age < 0) continue; if (age > hold) break; val q = (1 - age / hold).pow(.7f); for (i in 0..2) out[i] = max(out[i], past[p + 1 + i] * q) } }
    companion object { private const val ROOM = 160; const val RING = .9f; private val STIFF = floatArrayOf(900f, 420f, 1600f); private val DAMP = floatArrayOf(26f, 24f, 50f) }
}
/** A made-up beat for the preview. */
private fun pretend(t: Float, o: FloatArray) { val b = 60f / 104
    fun hit(every: Float, from: Float, fade: Float): Float { val x = (((t - from) % every) + every) % every; return exp(-x / fade) * min(1f, x / .008f) }
    o[0] = maxOf(hit(4 * b, 0f, .17f), hit(4 * b, b, .17f), hit(4 * b, 2.5f * b, .17f)).coerceAtLeast(hit(4 * b, 3 * b, .13f) * .8f); o[1] = .35f + .25f * sin(t * 2.1f) + .6f * hit(2 * b, b, .14f); o[2] = .15f + .85f * hit(b / 2, 0f, .06f) }

/** Runs while music plays, and until the edge has come to rest. */
@Composable fun rememberTune(plays: Boolean, real: Boolean): Tune { val tune = remember { Tune() }; val x = LocalContext.current; val saver = remember { Saver(x.getSystemService(android.os.PowerManager::class.java)) }
    LaunchedEffect(plays) { var last = 0L; val to = FloatArray(3); if (!plays && !tune.awake) return@LaunchedEffect
        // Sleeps between its pictures, because waiting for a frame makes Android prepare one.
        while (true) { rest(9); withFrameNanos { now -> if (last == 0L) { last = now; return@withFrameNanos }; if (now - last < 15_000_000L) return@withFrameNanos
            val dt = ((now - last) / 1e9f).coerceAtMost(.05f) * Tempo.slow; last = now
            if (!plays || saver.on()) to.fill(0f) else if (!real) pretend(tune.t, to) else { to[0] = max(Sound.level(0), Sound.level(1) * .6f); to[1] = max(Sound.level(2), Sound.level(1) * .6f); to[2] = Sound.level(3) }
            if (tune.awake || to.any { it > .01f }) tune.step(dt, to, real) }
            if (!plays && !tune.awake) { tune.frame.intValue++; break } } }
    return tune }

/** How one line of the edge moves: [k] and [q] how far above and below, [f] how close its waves are, [v] how fast they run, [p] where they start. */
private class Swell(val k: Float, val q: Float, val f: Float, val v: Float, val p: Float, val late: Float = 0f, val hold: Float = 0f)
private val BLACK = Swell(.5f, .6f, 1f, 1f, 0f); private val ALONE = Swell(1f, 1f, 1f, 1f, 0f)
private val TIDE = listOf(Swell(2.5f, 2.5f, .7f, .5f, .5f, .06f, .75f), Swell(1.9f, 1.95f, .8f, .7f, .3f, .04f, .5f), Swell(1.35f, 1.4f, .9f, .9f, .15f, .02f, .3f), Swell(.8f, .85f, 1f, 1f, 0f, 0f, .05f))
private val AURORA = listOf(Swell(2.3f, 2.3f, .6f, .5f, 0f, .05f, .6f), Swell(2.1f, 2.1f, 1f, -.7f, 2.1f, .03f, .45f), Swell(1.9f, 1.9f, 1.35f, 1.1f, 4f, .08f, .4f), Swell(1.6f, 1.7f, .8f, -1.3f, 5.2f, 0f, .25f))

/** Draws the outline of a rounded box, pushed outward only. It works out the right half and folds it over, so both sides are always the same. */
private class Outline(private val dp: Float) {
    private val px = FloatArray(96); private val py = FloatArray(96); private val own = FloatArray(3); private val seen = FloatArray(3)
    private fun up(w: Swell, s: FloatArray, a: Float, wide: Float, t: Float) = w.k * s[0] * 7.4f * (.62f + .38f * cos(a * 9 * w.f * sqrt(wide) - t * 11 * w.v + w.p))
    private fun low(w: Swell, s: FloatArray, a: Float, wide: Float, t: Float) = wide.pow(.7f).let { z -> w.q * (s[1] * 9.5f * (.6f + .4f * sin(a * 12 * w.f * z - t * 5 * w.v + w.p)) * (.75f + .25f * sin(a * 4 * w.f - t * 2.3f * w.v + w.p * 2)) + s[2] * 3.6f * (.5f + .5f * sin(a * 30 * w.f * z - t * 13 * w.v + w.p))) }
    /** [black] moves with the live music, and [over] adds its own wave on top, so a color is always carried along. [out] pushes everything out evenly. */
    fun put(path: Path, tune: Tune, box: Rect, round: Float, room: Float, amp: Float, black: Swell?, over: Swell?, out: Float = 0f) {
        val r = round.coerceAtMost(min(box.width, box.height) / 2); val hw = box.width / 2; val cx = box.center.x; val t = tune.t; val wide = hw / dp / 95
        for (i in 0..2) own[i] = tune.live(i); if (over != null) tune.memory(over.late, over.hold, seen)
        var n = 0; fun add(x: Float, y: Float, nx: Float, ny: Float) { val u = (abs(x) / hw).coerceAtMost(1f); val end = cos(u * PI.toFloat() / 2).coerceAtLeast(0f).pow(.8f); val a = sqrt(u * u + .02f); var d = 0f
            if (ny < 0) d = -ny * soft((amp * ((if (black != null) up(black, own, a, wide, t) else 0f) + (if (over != null) up(over, seen, a, wide, t) * .95f else 0f)) + out) * end, min(9.5f, room))
            if (ny > 0) d = ny * soft((amp * ((if (black != null) low(black, own, a, wide, t) else 0f) + (if (over != null) low(over, seen, a, wide, t) * .95f else 0f)) + out) * end, 15f)
            px[n] = x + nx * d * dp; py[n] = y + ny * d * dp; n++ }
        val flat = hw - r; for (i in 0 until FLAT) add(flat * i / FLAT, box.top, 0f, -1f)
        for (i in 0..BEND) { val a = -PI.toFloat() / 2 * (1 - i / BEND.toFloat()); add(flat + r * cos(a), box.top + r + r * sin(a), cos(a), sin(a)) }
        for (i in 0..BEND) { val a = PI.toFloat() / 2 * i / BEND; add(flat + r * cos(a), box.bottom - r + r * sin(a), cos(a), sin(a)) }
        for (i in FLAT - 1 downTo 0) add(flat * i / FLAT, box.bottom, 0f, 1f)
        path.rewind(); path.moveTo(cx, py[0])
        for (i in 1 until n - 1) path.quadraticTo(cx + px[i], py[i], cx + (px[i] + px[i + 1]) / 2, (py[i] + py[i + 1]) / 2)
        path.lineTo(cx, py[n - 1])
        for (i in n - 2 downTo 1) path.quadraticTo(cx - px[i], py[i], cx - (px[i] + px[i - 1]) / 2, (py[i] + py[i - 1]) / 2)
        path.close()
    }
    private fun soft(d: Float, m: Float) = if (m <= .1f) 0f else m * tanh(d / m)
    private companion object { const val FLAT = 32; const val BEND = 11 }
}

/** Glitter just outside the edge. The same wheels of specks as inside, only lit by how close they are to the capsule. */
private val SPRAY = "uniform float2 at; uniform float r; uniform float4 box; uniform float2 loud; uniform float hole; uniform float time; uniform float spin; uniform float glit; uniform float grit; uniform float dp; layout(color) uniform half4 tint;" + "\nconst float TURN = 6.2831853;\n" + RND + WHEEL + FALL.replace("float specks", "float falls").replace("now", "NOW").replace("time", "spin").replace("NOW", "time") + """
half4 main(float2 p) {
    float up = p.y < at.y ? 1.0 : 0.0; float d = (up > 0.5 ? box.y - p.y : p.y - box.w) / dp; float side = 1.0 - abs(p.x - 0.5 * (box.x + box.z)) / (0.5 * (box.z - box.x));
    if (side <= 0.0 || d < -24.0) return half4(0.0);
    float see = smoothstep(0.0, 0.55, side) * (1.0 - smoothstep(3.0, up > 0.5 ? 11.0 : 17.0, d)) * (up > 0.5 ? loud.x : loud.y); if (see < 0.01) return half4(0.0);
    float2 q = p - at; float len = max(length(q), 0.001); float turn = fract(atan(q.y, q.x) / TURN + 1.0); float s = 0.0;
    if (hole < 0.5) s = specks(q, len, turn, 22.0, 7.0 * dp, 0.34, 3.0, 1.0) + specks(q, len, turn, 47.0, 3.6 * dp, 0.42, 71.0, 0.6) + specks(q, len, turn, 71.0, 2.4 * dp, 0.5, 143.0, 0.42) * 0.85;
    else { float a = atan(q.y, q.x); s = falls(q, len, a, 22.0, 7.0 * dp, 0.2, 3.0, 1.0) + falls(q, len, a, 47.0, 3.6 * dp, 0.28, 71.0, 0.6) + falls(q, len, a, 71.0, 2.4 * dp, 0.34, 143.0, 0.42) * 0.85; }
    float a = clamp(s * 1.3 * see, 0.0, 1.0); float hue = rnd(float2(floor(turn * 22.0), 5.0));
    return half4(half3(mix(float3(1.0), float3(tint.rgb), 0.35 * hue) * a), half(a));
}
"""

/** Where the capsule is at this moment, in its window. */
class Place(val left: () -> Float, val top: () -> Float, val wide: () -> Float, val high: () -> Float, val round: () -> Float)

/** The moving edge. It lies behind the capsule, so the capsule itself never changes, and nothing reaches the camera or the words. Give it a box that is [PadX] and [PadY] larger on each side. */
@Composable fun Edges(k: CapLook, tune: Tune, drift: Drift, at: Place, cam: RectF, black: () -> Color, song: Song?, modifier: Modifier, style: String = k.edges) {
    val d = LocalDensity.current.density; val c = MaterialTheme.colorScheme; val spec = MaterialTheme.motionScheme.slowEffectsSpec<Color>()
    val from = source(k, c.primary, song); val inks = tides(from, k.edgePaint == "glow").mapIndexed { i, it -> animateColorAsState(it, spec, label = "edge$i") }
    val amp = androidx.compose.animation.core.animateFloatAsState(k.edgeForce / 100f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "force")
    val line = remember(d) { Outline(d) }; val path = remember { Path() }; val inner = remember { Path() }
    fun DrawScope.box() = Rect(PadX.toPx(), PadY.toPx(), size.width - PadX.toPx(), size.height - PadY.toPx())
    fun DrawScope.room() = at.top() / density - 1f
    /** Brightest at the camera, fading toward both ends, as if its light spills out. */
    fun DrawScope.lit(c: Color, low: Float, a: Float = 1f): Brush { val m = low + (1 - low) * .45f; return Brush.horizontalGradient(0f to c.copy(alpha = low * a), .22f to c.copy(alpha = m * a), .5f to c.copy(alpha = a), .78f to c.copy(alpha = m * a), 1f to c.copy(alpha = low * a), startX = PadX.toPx(), endX = size.width - PadX.toPx()) }
    /** A see-through capsule must not show what lies behind it. */
    fun DrawScope.outside(draw: DrawScope.() -> Unit) { if (black().alpha > .99f) draw() else { inner.rewind(); inner.addRoundRect(RoundRect(box(), CornerRadius(at.round()))); clipPath(inner, ClipOp.Difference, draw) } }
    val quiet by remember { derivedStateOf { tune.frame.intValue; !tune.awake } }; if (quiet) return
    Box(modifier.preferredFrameRate(60f)) {
        if (style == "tide" || style == "aurora") Box(Modifier.matchParentSize().then(if (style == "aurora") Modifier.graphicsLayer { renderEffect = BlurEffect(2.2.dp.toPx(), 2.2.dp.toPx(), TileMode.Decal); alpha = .9f } else Modifier).drawBehind { tune.frame.intValue; outside {
            (if (style == "tide") TIDE else AURORA).forEachIndexed { i, w -> line.put(path, tune, box(), at.round(), room(), amp.value, BLACK, w); drawPath(path, lit(inks[i].value, if (style == "aurora") .05f else .3f)) } } })
        Box(Modifier.matchParentSize().drawBehind { tune.frame.intValue; outside {
            val b = box(); val r = at.round()
            if (style == "echo") tune.beats.forEach { val z = (tune.t - it) / Tune.RING; if (z in 0f..1f) { line.put(path, tune, b, r, room(), amp.value, BLACK, null, z * 13 * min(1.2f, amp.value + .3f)); drawPath(path, lit(inks[if (z < .35f) 3 else 2].value, .12f, (1 - z).pow(1.2f)), style = Stroke(1.8.dp.toPx())) } }
            line.put(path, tune, b, r, room(), amp.value, if (style == "plain") ALONE else BLACK, null); drawPath(path, black())
            // Without colors, a thin light on the edge shows that it moves.
            if (style == "plain" || style == "echo") { val hi = tune.live(0).coerceAtMost(1f); val lo = max(tune.live(1), tune.live(2)).coerceAtMost(1f)
                drawPath(path, Brush.verticalGradient(0f to inks[3].value.copy(alpha = .8f * hi), .35f to inks[2].value.copy(alpha = .05f * hi), .65f to inks[2].value.copy(alpha = .05f * lo), 1f to inks[2].value.copy(alpha = .75f * lo), startY = b.top - 6.dp.toPx(), endY = b.bottom + 8.dp.toPx()), style = Stroke(1.5.dp.toPx())) } } })
        if (k.edgeGlitter && k.halo > 0 && k.glitter > 0) { val shader = remember { RuntimeShader(SPRAY) }; val mem = remember { FloatArray(3) }; val tint = if (k.haloColor != 0) k.haloColor else c.primary.toArgb()
            Box(Modifier.matchParentSize().drawBehind { tune.frame.intValue; outside { val b = box(); tune.memory(0f, .5f, mem); val e = min(1f, amp.value * 1.4f) * min(1f, 6 * maxOf(mem[0], mem[1], mem[2]))
                shader.setFloatUniform("at", cam.centerX() - at.left() + b.left, cam.centerY() - at.top() + b.top); shader.setFloatUniform("r", cam.width() / 2 * k.haloFit / 100f); shader.setFloatUniform("box", b.left, b.top, b.right, b.bottom)
                shader.setFloatUniform("loud", (.35f + .85f * mem[0]) * e, (.35f + .85f * max(mem[1], mem[2])) * e); shader.setFloatUniform("hole", if (k.haloStyle == "hole") 1f else 0f); shader.setFloatUniform("time", drift.time.floatValue); shader.setFloatUniform("spin", drift.spin.floatValue)
                shader.setFloatUniform("glit", k.glitter / 100f); shader.setFloatUniform("grit", k.glitterSize / 100f); shader.setFloatUniform("dp", density); shader.setColorUniform("tint", tint); drawRect(ShaderBrush(shader)) } }) }
    }
}
val PadX = 10.dp; val PadY = 18.dp

/** How the phone is held, compared with how you usually hold it. [e] is how much of the shimmer shows. */
class Lean { val x = mutableFloatStateOf(0f); val y = mutableFloatStateOf(0f); val e = mutableFloatStateOf(0f); internal var gx = 0f; internal var gy = 0f }

/** Listens to the phone's tilt only while [on]. That needs no permission. */
@Composable fun rememberLean(on: Boolean, /** A preview also sways by itself, so its sliders show something on a phone that lies still. */ sways: Boolean = false): Lean { val lean = remember { Lean() }; val x = LocalContext.current; val saver = remember { Saver(x.getSystemService(android.os.PowerManager::class.java)) }
    DisposableEffect(on) { val s = x.getSystemService(SensorManager::class.java); val g = if (on && !saver.on()) s.getDefaultSensor(Sensor.TYPE_GRAVITY) else null; var restX = 0f; var restY = 0f; var first = true
        val ear = object : SensorEventListener { override fun onAccuracyChanged(s: Sensor?, a: Int) {}
            override fun onSensorChanged(e: SensorEvent) { val ax = e.values[0] / 9.8f; val ay = e.values[1] / 9.8f; if (first) { first = false; restX = ax; restY = ay }
                // The way you hold it slowly becomes the middle again.
                restX += (ax - restX) * .003f; restY += (ay - restY) * .003f; lean.gx = ((restX - ax) * 2.2f).coerceIn(-.9f, .9f); lean.gy = ((ay - restY) * 1.8f).coerceIn(-.7f, .7f) } }
        if (g != null) s.registerListener(ear, g, SensorManager.SENSOR_DELAY_GAME); onDispose { s.unregisterListener(ear); lean.gx = 0f; lean.gy = 0f } }
    LaunchedEffect(on) { var last = 0L; var t = 0f; while (on || lean.e.floatValue > .004f) { if (!sways && lean.e.floatValue == 0f && abs(lean.gx - lean.x.floatValue) + abs(lean.gy - lean.y.floatValue) < .01f) { rest(40); last = 0L }; withFrameNanos { now -> val dt = (if (last == 0L) .016f else ((now - last) / 1e9f).coerceAtMost(.05f)) * Tempo.slow; last = now
        t += dt; val sx = if (sways) .5f * sin(t * .9f) else 0f; val sy = if (sways) .25f * sin(t * .63f + 1) else 0f
        val dx = (lean.gx + sx - lean.x.floatValue) * (1 - exp(-dt * 9)); val dy = (lean.gy + sy - lean.y.floatValue) * (1 - exp(-dt * 9)); if (abs(dx) + abs(dy) > .0002f) { lean.x.floatValue += dx; lean.y.floatValue += dy }
        val to = max(hypot(dx, dy) / dt * 1.2f, hypot(lean.x.floatValue, lean.y.floatValue) * 2.2f - .06f).coerceIn(0f, 1f); val n = lean.e.floatValue + (to - lean.e.floatValue) * (1 - exp(-dt * (if (to > lean.e.floatValue) 10f else 1.1f))); if (to == 0f && n < .004f) lean.e.floatValue = 0f else if (abs(n - lean.e.floatValue) > .0003f) lean.e.floatValue = n } } }
    return lean }

/**
 * Glitter with depth. Three layers shift against each other as the phone tilts, one light moves over the card, and each speck is a tiny mirror
 * that flashes only when it throws that light at you, and a glint runs along the rim. The black itself stays black.
 */
private val SHINE = "uniform float2 at; uniform float r; uniform float2 size; uniform float corner; uniform float2 lean; uniform float e; uniform float level; uniform float2 reach; uniform float4 words; uniform float quiet; uniform float rainbow; uniform float time; uniform float glit; uniform float grit; uniform float dp; uniform float pale; uniform float up;\nlayout(color) uniform half4 c0; layout(color) uniform half4 c1; layout(color) uniform half4 c2; layout(color) uniform half4 c3;\n" + RND + """
float near1(float q, float i, float n) { float d = abs(q - i); d = min(d, n - d); d = clamp(1.0 - d, 0.0, 1.0); return d * d * (3.0 - 2.0 * d); }
float3 pearl(float h, float w, float n) { h = fract(h / 360.0); float3 white = float3(0.94, 1.0, 0.98);
    if (rainbow > 0.5) return mix(white, 0.62 + 0.38 * cos(6.2831853 * (h + float3(0.0, 0.67, 0.33))), w);
    float q = h * n; float3 c = float3(c0.rgb) * near1(q, 0.0, n) + float3(c1.rgb) * near1(q, 1.0, n) + float3(c2.rgb) * near1(q, 2.0, n) + float3(c3.rgb) * near1(q, 3.0, n); if (n > 4.5) c += white * near1(q, 4.0, n); return mix(white, c, w); }
float band(float2 p, float2 lamp) { float q = ((p.x - lamp.x) * 0.93 + (p.y - lamp.y) * 0.36) / (72.0 * dp); return exp(-q * q * 0.5); }
// One wheel of the same glitter as around the camera. [deep] is how near it seems, and so how far it moves.
float4 mirrors(float2 q0, float n, float ring, float speed, float seed, float small, float deep, float row, float2 lamp) {
    float2 q = q0 + lean * float2(30.0, 22.0) * dp * deep; float len = max(length(q), 0.001); float turn = fract(atan(q.y, q.x) / 6.2831853 + 1.0);
    float2 cell = float2(floor(turn * n), floor((len - r) / ring - time * speed) + row); if (rnd(cell + seed + 31.0) < 1.0 - 0.75 * glit) return float4(0.0);
    float2 pick = float2(rnd(cell + seed), rnd(cell + seed + 17.0)); float a = (cell.x + 0.2 + 0.6 * pick.x) / n * 6.2831853; float l = r + (cell.y + 0.2 + 0.6 * pick.y + time * speed) * ring; if (l < r) return float4(0.0);
    float2 to = l * float2(cos(a), sin(a)); float2 spot = to - lean * float2(30.0, 22.0) * dp * deep;
    float mx = sin(pick.x * 6.283 + lean.x * 8.0); float my = sin(pick.y * 6.283 + lean.y * 8.0 + pick.x * 3.0); float f = min(1.0, 1.35 * exp(-(mx * mx + my * my) * 3.5) * (0.22 + 0.95 * band(at + spot, lamp)));
    float2 v = abs(q - to) / (dp * grit * small * (0.55 + 0.75 * rnd(cell + seed + 47.0)) * (1.0 + 0.9 * f * e));
    float wink = pow(0.5 + 0.5 * sin(time * (1.6 + 2.6 * pick.y) + pick.x * 40.0), 5.0) * (1.0 - 0.25 * e) + 0.3 * e + 1.1 * f * e; float thin = 1.1 - 0.55 * f * e;
    float s = exp(-dot(v, v) * 2.2) * (0.18 + wink) * min(level, 1.5) + (exp(-v.x * 7.0 - v.y * thin) + exp(-v.y * 7.0 - v.x * thin)) * 0.55 * min(wink * wink, 1.3) + f * e * (0.16 * exp(-dot(v, v) * 0.16) + 0.1 * exp(-dot(v, v) * 0.045));
    s *= 1.0 - smoothstep(0.55, 1.1, length(q - to) / ring); float side = fract(turn * n); s *= smoothstep(0.0, 0.18, min(side, 1.0 - side)); // Long rays and halos end softly instead of at the next ring or sector.
    float2 w = spot / dp; float h = w.x * 1.1 + w.y * 1.6 + lean.x * 430.0 + lean.y * 300.0 + (pick.x - 0.5) * 190.0;
    return float4(pearl(h, e * (1.0 - 0.38 * min(1.0, f * 1.2)), 5.0) * s, s);
}
half4 main(float2 p) {
    float2 q = p - at; float len = length(q); if (len <= r) return half4(0.0); float2 lamp = at + float2(lean.x * 185.0, 66.0 - 148.0 * up + lean.y * 130.0) * dp; float3 c = float3(0.0);
    float hue = lean.x * 430.0 + lean.y * 300.0;
    float2 b = abs(p - size * 0.5) - size * 0.5 + corner; float d = length(max(b, 0.0)) + min(max(b.x, b.y), 0.0) - corner; float g = (p.x - lamp.x) / (62.0 * dp); c += pearl(hue, 0.85, 4.0) * smoothstep(-1.8 * dp, -0.5 * dp, d) * exp(-g * g) * 0.85 * e * min(level, 1.15) * smoothstep(0.35, 0.8, reach.x / (222.0 * dp)) * step(0.0, corner); // A picture without a card has no rim.
    float2 t = q / reach; float see = smoothstep(0.0, 0.45, 1.0 - length(t)); 
    if (see > 0.01 && glit > 0.0) { float calm = mix(1.0, 0.55, smoothstep(38.0, 50.0, p.y / dp) * (1.0 - up));
        float2 in1 = smoothstep(words.xy - 13.0 * dp, words.xy + 6.0 * dp, p) * (1.0 - smoothstep(words.zw - 6.0 * dp, words.zw + 16.0 * dp, p)); calm *= 1.0 - quiet * in1.x * in1.y;
        float4 s = mirrors(q, 22.0, 7.0 * dp, 0.34, 3.0, 1.0, 1.0, 0.0, lamp) + mirrors(q, 22.0, 7.0 * dp, 0.34, 3.0, 1.0, 1.0, -1.0, lamp) + mirrors(q, 22.0, 7.0 * dp, 0.34, 3.0, 1.0, 1.0, 1.0, lamp) + mirrors(q, 47.0, 3.6 * dp, 0.42, 71.0, 0.6, 0.5, 0.0, lamp) + mirrors(q, 71.0, 2.4 * dp, 0.5, 143.0, 0.42, 0.18, 0.0, lamp) * 0.85;
        c += s.rgb * see * calm * level * min(1.0, e * 1.5) * 1.4; }
    c /= max(1.0, max(c.r, max(c.g, c.b))); // Brighter must not mean whiter.
    float a = max(c.r, max(c.g, c.b)); if (pale > 0.5) { float3 h = c / max(a, 0.001); c = h * h * h * 0.62 * a; } // On white, color shows by being deeper.
    return half4(half3(c), half(a));
}
"""

/** How far the shimmer spreads from the camera at a tilt of [e]. At its smallest it is a thin ring of sparks, at its largest it fills the card. */
fun reachOf(k: CapLook, e: Float, r: Float, dp: Float): Offset { val f = k.shimmerReach / 100f; return Offset(r + (12 + (44 + 150 * e) * f) * dp, r + (9 + (4 + 106 * e) * f) * dp) }

/** The shimmer of the open card. [words] is where its text is, in dp, and stays calmer. */
@Composable fun Modifier.shimmer(k: CapLook, lean: Lean, drift: Drift, open: () -> Float, at: Place, cam: RectF, words: Rect, quiet: Float, song: Song?, /** For a light that shines up from below, like Skyline: how far it is from the middle. */ below: (() -> Float)? = null): Modifier {
    val c = MaterialTheme.colorScheme; val spec = MaterialTheme.motionScheme.slowEffectsSpec<Color>(); val inks = pearls(source(k, c.primary, song, k.shimmerPaint), k.shimmerPaint == "glow").mapIndexed { i, it -> animateColorAsState(it, spec, label = "pearl$i") }
    val shader = remember { RuntimeShader(SHINE) }
    val pale = bright(c.surface.toArgb()); return drawBehind { shader.setFloatUniform("pale", if (pale) 1f else 0f); val e = (lean.e.floatValue * (open() * 2 - 1).coerceIn(0f, 1f)); if (e < .01f) return@drawBehind
        val r = if (below != null) 4 * density else cam.width() / 2; if (below != null) shader.setFloatUniform("at", size.width / 2 + below(), size.height + 5 * density) else shader.setFloatUniform("at", cam.centerX() - at.left(), cam.centerY() - at.top()); shader.setFloatUniform("up", if (below != null) 1f else 0f); shader.setFloatUniform("r", if (below != null) r else r * k.haloFit / 100f); shader.setFloatUniform("size", size.width, size.height); shader.setFloatUniform("corner", at.round())
        shader.setFloatUniform("lean", lean.x.floatValue, lean.y.floatValue); shader.setFloatUniform("e", e); shader.setFloatUniform("level", k.shimmerForce / 100f); reachOf(k, e, r, density).let { shader.setFloatUniform("reach", it.x, it.y) }; shader.setFloatUniform("words", words.left * density, words.top * density, min(words.right * density, size.width), if (below != null) size.height - words.bottom * density else words.bottom * density); shader.setFloatUniform("quiet", quiet); shader.setFloatUniform("rainbow", if (k.shimmer == "rainbow") 1f else 0f)
        shader.setFloatUniform("time", drift.time.floatValue); shader.setFloatUniform("glit", (if (k.halo > 0) k.glitter else 45) / 100f); shader.setFloatUniform("grit", k.glitterSize / 100f); shader.setFloatUniform("dp", density); inks.forEachIndexed { i, it -> shader.setColorUniform("c$i", it.value.toArgb()) }
        drawRect(ShaderBrush(shader)) }
}

/** Event Horizon's two big effects, as live pictures of themselves. Everything else on the page is a plain setting. */
@Composable fun FeatureCards(k: CapLook, modifier: Modifier, open: (String) -> Unit) { val tall = LocalDensity.current.fontScale > 1.3f
    val nebula = EdgeStyles.firstOrNull { it.first == k.edges && it.first != "off" }?.second; val dust = Shimmers.firstOrNull { it.first == k.shimmer && k.dusts }?.second
    @Composable fun one(tilt: Boolean, m: Modifier) = FeatureCard(k, tilt, if (tilt) "Stardust" else "Nebula", if (tilt) "Glitter that changes color as you tilt" else "Edges that dance to your music", (if (tilt) dust else nebula)?.let { "On. $it" } ?: "Off. Tap to try it", m) { open(if (tilt) "tilt" else "edges") }
    if (tall) Column(modifier) { one(false, Modifier.fillMaxWidth()); one(true, Modifier.fillMaxWidth()) } else Row(modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(14.dp)) { one(false, Modifier.weight(1f).fillMaxHeight()); one(true, Modifier.weight(1f).fillMaxHeight()) } }

@Composable private fun FeatureCard(k: CapLook, tilt: Boolean, name: String, what: String, says: String, modifier: Modifier, open: () -> Unit) = CapTheme(k, null, dark = true) {
    val d = LocalDensity.current.density; val c = MaterialTheme.colorScheme; val moves = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }
    val tune = rememberTune(moves && !tilt, false); val drift = remember { Drift() }; val lean = rememberLean(moves && tilt, true); val round = 28.dp; val eye = if (tilt) 15.dp else 11.dp; val spill = 8.dp
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(1, 1)) }; val pill = 124f; val at = remember(d, tilt) { if (tilt) Place({ 0f }, { spill.value * d }, { size.width.toFloat() }, { size.height.toFloat() }, { round.value * d }) else Place({ size.width / 2f - pill / 2 * d }, { (spill.value + 24) * d }, { pill * d }, { 40 * d }, { 20 * d }) }
    val x = size.width / 2f; val y = (spill.value + 44) * d; val cam = RectF(x - eye.value * d, y - eye.value * d, x + eye.value * d, y + eye.value * d)
    Box(modifier.padding(vertical = spill)) {
        androidx.compose.material3.Surface(open, Modifier.fillMaxSize().onSizeChanged { size = it }, shape = androidx.compose.foundation.shape.RoundedCornerShape(round), color = if (tilt) Color.Black else Night) { Box {
            if (moves && !tilt) Edges(k, tune, drift, at, cam, { Color.Black }, null, Modifier.align(Alignment.TopCenter).offset(y = 24.dp).layout { m, _ -> val w = (pill * d).toInt(); val h = (40 * d).toInt(); val it = m.measure(androidx.compose.ui.unit.Constraints.fixed(w + PadX.roundToPx() * 2, h + PadY.roundToPx() * 2)); layout(w, h) { it.place(-PadX.roundToPx(), -PadY.roundToPx()) } }, if (k.edges == "off") "tide" else k.edges)
            Box((if (tilt) Modifier.matchParentSize() else Modifier.align(Alignment.TopCenter).padding(top = 24.dp).size(pill.dp, 40.dp).background(Color.Black, androidx.compose.foundation.shape.CircleShape).clip(androidx.compose.foundation.shape.CircleShape)).cameraLight(k, if (k.haloColor != 0) Color(k.haloColor) else c.primary, cam, at.left, at.top, false, false, drift = drift, hush = { lean.e.floatValue.let { e -> val r = reachOf(k, e, eye.value * d, d); Triple(e, r.x, r.y) } }))
            if (tilt) Box(Modifier.matchParentSize().shimmer(k, lean, drift, { 1f }, at, cam, Rect(0f, 88f, 2000f, 2000f), .6f, null))
            Column(Modifier.padding(16.dp, 88.dp, 12.dp, 14.dp)) {
                androidx.compose.material3.Text(name, color = Color.White, style = MaterialTheme.typography.titleLarge)
                androidx.compose.material3.Text(what, Modifier.padding(top = 2.dp), color = Color(0xFFC4D3CD), style = MaterialTheme.typography.bodyMedium)
                androidx.compose.material3.Text(says, Modifier.padding(top = 8.dp), color = c.primary, style = MaterialTheme.typography.labelLarge)
            } } }
    }
}
