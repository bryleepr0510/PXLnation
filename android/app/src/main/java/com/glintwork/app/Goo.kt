package com.glintwork.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import kotlin.math.*

/** One body of the liquid: [x] and [y] are its middle, [q] how far it has come out, which goes past 1 while it bounces. [melts] is how softly it joins what is next to it. */
class Drop(var x: Float, var y: Float, var w: Float, var h: Float, var r: Float, val q: Float, val melts: Float = 0f)
/** What holds two bodies together. [n] is 1 when it is as wide as they allow and 0 when it is a thread. Below 0 it has let go, and both halves sink back. */
class Neck(val x: Float, val y: Float, val gap: Float, /** Half of its narrowest part. */ val half: Float, /** Half of its length. */ val long: Float, val k: Float, val flare: Float, val round: Float, val across: Boolean, val n: Float, /** Where it is thinnest: below 0 nearer to the first body, above 0 nearer to the second. */ val lean: Float = 0f)

/** Remembers when each pair of bodies came apart, and how its membrane thins and lets go. */
class Skins { private val born = HashMap<String, Float>()
    fun clear() = born.clear()
    /** [hold] is how many seconds the membrane lasts. While [closing], it forms again as the two get near. */
    fun of(pair: String, t: Float, gap: Float, hold: Float, closing: Boolean, near: Float): Float? {
        if (closing) { val v = soft(t / .14f) * (1.25f - gap / near).coerceIn(0f, 1f); return if (v < .3f) null else (v - .3f) / .7f }
        if (gap <= .5f) { born.remove(pair); return 1f }; val a = t - born.getOrPut(pair) { t }; return if (a < hold) 1 - a / hold else if (a < hold + LIFE) hold - a else null }
    /** Both sides shiver a little when it lets go. */
    fun shiver(pair: String, t: Float, hold: Float): Float { val a = t - (born[pair] ?: return 0f) - hold; return if (a <= 0 || a > .6f) 0f else exp(-8 * a) * sin(24 * a) }
    companion object { /** How long both halves of a torn membrane have to sink back, in seconds. */ const val LIFE = .85f
        fun soft(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        /**
         * The membrane between [a] and [b], side by side when [across]. Gravity draws it out evenly, like an hourglass, until it is as thin as a hair.
         * Then the same shape opens from its middle and both halves sink back in one movement, so nothing is ever swapped. Null while the two touch, or once it is gone.
         */
        fun between(a: Drop, b: Drop, across: Boolean, n: Float, dp: Float, hold: Float): Neck? {
            val gap = if (across) b.x - b.w / 2 - a.x - a.w / 2 else b.y - b.h / 2 - a.y - a.h / 2; if (gap <= 0) return null
            val half = if (across) min(a.h, b.h) / 2 - 3 * dp else max(5 * dp, min(a.w / 2 - a.r * .9f, b.w / 2 - min(b.r, 20 * dp) * .9f)); val mid = (if (across) a.x + a.w / 2 else a.y + a.h / 2) + gap / 2; val k = min((if (across) 13 else 24) * dp, gap * .9f + 2 * dp); val flare = if (across) min(gap * .8f, 6 * dp) else min(min(gap * .8f, 46 * dp), min(a.w, b.w) * .3f)
            // The lower or inner body is the heavier one, so it is thinnest near the other.
            val lean = (if (across) .3f else -.3f) * (1 - n.coerceIn(0f, 1f)); val w = if (n > 0) max(.5f * dp, .62f * half * n.pow(1.9f)) else { val u = -n / .34f; if (u >= 1) return null; .5f * dp - (flare + k + dp) * soft(u) }
            return if (across) Neck(mid, a.y, gap, w, gap / 2 + 5 * dp, k, flare, if (n > 0) min(dp, w) else 0f, true, n, lean) else Neck(b.x, mid, gap, w, gap / 2 + 5 * dp, k, flare, if (n > 0) min(dp, w) else 0f, false, n, lean) } }
}

/** Every body and membrane as one surface, so each join flows. A lens on an Orbit strip melts into it in the same way. */
private const val GOO = """
uniform float4 box[14]; uniform float4 how[14]; uniform float only; uniform float glow; uniform float dp; uniform float foot; uniform float body1;
layout(color) uniform half4 ink; layout(color) uniform half4 pill; layout(color) uniform half4 tint;
// One body: how far p is from it. The z of how widens both ends of a membrane. Its w is 10 for one that lies across, plus where it is thinnest.
// A membrane that has let go has less than no width in its middle, so it opens there first.
float body(float2 p, float4 b, float4 h) { float v = step(5.0, h.w); float lean = h.w - 10.0 * v; float2 s = p - b.xy; float u = clamp(mix(s.y / b.w, s.x / b.z, v), -1.0, 1.0); float w = (u - lean) / (1.0 + abs(lean));
    float2 a = abs(s) - h.z * w * w * float2(1.0 - v, v); float2 q = a - b.zw + float2(h.x); return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - h.x; }
float join(float d, float e, float k) { float m = max(k - abs(d - e), 0.0) / k; return min(d, e) - m * m * k * 0.25; }
half4 main(float2 p) {
    float d = 100000.0; float plain = 100000.0;
    for (int i = 0; i < 14; i++) { float e = body(p, box[i], how[i]); d = join(d, e, how[i].y); plain = min(plain, e + step(7.5, float(i)) * 100000.0); }
    float inside = clamp(0.5 - d, 0.0, 1.0); float seen = inside * mix(1.0, clamp(plain + 1.0, 0.0, 1.0) * clamp((plain - d) * 2.0, 0.0, 1.0), only);
    float3 c = mix(float3(ink.rgb), float3(pill.rgb), smoothstep(foot - 16.0 * dp, foot - 3.0 * dp, p.y));
    // Only a soft light behind it: it begins gently, so there is never a line around the shape.
    float o = clamp(d / dp, 0.0, 30.0); float out1 = glow * (1.0 - inside) * exp(-o / 9.0) * (1.0 - smoothstep(12.0, 30.0, o));
    float a = seen * body1; return half4(half3(c * a + float3(tint.rgb) * out1), half(a + out1));
}"""

/** Draws the liquid. Only used while something moves: at rest, everything is an ordinary card again. */
class Goo { private val shader = RuntimeShader(GOO); private val p = Paint(); private val box = FloatArray(56); private val how = FloatArray(56)
    /** [only] leaves out what the bodies draw themselves. Below [foot], the liquid has Skyline's color. */
    fun pour(g: Canvas, drops: List<Drop>, necks: List<Neck>, dp: Float, ink: Int, tint: Int, glow: Float, only: Boolean = false, pill: Int = ink, foot: Float = 1e6f, alpha: Float = 1f) {
        val d = drops.take(8); val n = necks.take(6); if (d.isEmpty()) return; var left = 1e6f; var top = 1e6f; var right = 0f; var low = 0f
        // The first 8 places are for bodies and the last 6 for membranes. Empty ones lie far away, so the drawing always does the same work.
        for (i in 0..13) put(i, -90000f, -90000f, 1f, 1f, 0f, 0f, 0f, 0f)
        d.forEachIndexed { i, b -> put(i, b.x, b.y, b.w / 2, b.h / 2, min(b.r, min(b.w, b.h) / 2), b.melts, 0f, 0f); left = min(left, b.x - b.w / 2); right = max(right, b.x + b.w / 2); top = min(top, b.y - b.h / 2); low = max(low, b.y + b.h / 2) }
        n.forEachIndexed { i, b -> if (b.across) put(8 + i, b.x, b.y, b.long, b.half, b.round, b.k, b.flare, 10f + b.lean) else put(8 + i, b.x, b.y, b.half, b.long, b.round, b.k, b.flare, b.lean) }
        shader.setFloatUniform("box", box); shader.setFloatUniform("how", how); shader.setFloatUniform("only", if (only) 1f else 0f); shader.setFloatUniform("glow", glow)
        shader.setFloatUniform("dp", dp); shader.setFloatUniform("foot", foot); shader.setFloatUniform("body1", alpha); shader.setColorUniform("ink", ink or (0xFF shl 24)); shader.setColorUniform("pill", pill or (0xFF shl 24)); shader.setColorUniform("tint", tint or (0xFF shl 24))
        p.shader = shader; val m = 30 * dp; g.drawRect(left - m, top - m, right + m, low + m, p) }
    private fun put(i: Int, x: Float, y: Float, w: Float, h: Float, r: Float, k: Float, flare: Float, across: Float) { val j = i * 4; box[j] = x; box[j + 1] = y; box[j + 2] = if (abs(w) < .01f) .01f else w; box[j + 3] = if (abs(h) < .01f) .01f else h; how[j] = r; how[j + 1] = max(k, .05f); how[j + 2] = flare; how[j + 3] = across }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    /** One speck of Event Horizon's glitter: a fine point, and thin rays for the moment it catches the light. */
    private fun speck(g: Canvas, x: Float, y: Float, r: Float, shown: Float, wink: Float) { dot.alpha = (255 * shown * (.5f + .5f * wink)).toInt(); g.drawCircle(x, y, r * .62f, dot); dot.alpha = (255 * shown * (.12f + .22f * wink)).toInt(); g.drawCircle(x, y, r * 1.2f, dot)
        if (wink > .35f) { val l = r * (1.1f + 1.5f * wink); dot.strokeWidth = r * .3f; dot.alpha = (150 * shown * wink * wink).toInt(); g.drawLine(x - l, y, x + l, y, dot); g.drawLine(x, y - l, x, y + l, dot) } }
    /**
     * Our glitter inside one body, never outside of it. It rides along, carries on when the body stops, and bounces back off the far wall, slower than it came.
     * Places are shares of the body, so it stays inside while the body grows. [side] points from the far wall to where the body came from: 1 is down or right, -1 is up or left.
     * [age] is in seconds since the body set off. When it flows [back], the glitter sinks the other way.
     */
    fun inside(g: Canvas, seed: Int, b: Drop, n: Int, across: Boolean, side: Int, age: Float, back: Boolean, strong: Float, dp: Float, color: Int, grain: Float = 1f) { if (age <= 0 || strong < .03f) return
        fun rnd(a: Int, c: Int): Float { val s = sin(a * 127.1f + c * 311.7f) * 43758.547f; return s - floor(s) }
        val edge = min(5 * dp, min(b.w, b.h) * .28f); val w = b.w / 2 - edge; val h = b.h / 2 - edge; if (w <= 0 || h <= 0) return; val r = (min(b.r, min(b.w, b.h) / 2) - edge).coerceIn(0f, min(w, h))
        repeat(n) { j -> val k = seed * 17 + j * 5 + 3; val late = .14f * rnd(k, 1); val u = age - late; if (u <= 0) return@repeat
            // 0 is the wall it set off from and 1 the far one. What lies beyond 1 is folded back, with less than half the speed.
            val far = .75f + .95f * rnd(k, 2); val way = if (back) (.85f - .5f * rnd(k, 2)) * (1 - Skins.soft(u / .5f)) + .06f else .08f + far * (1 - exp(-3.1f * u)); val run = if (way > 1) 1 - (way - 1) * .62f else way
            val drift = (rnd(k, 3) - .5f) * 1.7f + (rnd(k, 4) - .5f) * .22f * min(u, 1.2f); val flat = if (abs(drift) > 1) (2 - abs(drift)) * (if (drift < 0) -1 else 1) else drift
            val main = (1 - 2 * run) * side; var x = (if (across) main else flat) * w; var y = (if (across) flat else main) * h
            // Round corners are walls too.
            val cx = abs(x) - (w - r); val cy = abs(y) - (h - r); if (cx > 0 && cy > 0) { val l = sqrt(cx * cx + cy * cy); if (l > r) { x = (w - r + cx / l * r) * (if (x < 0) -1 else 1); y = (h - r + cy / l * r) * (if (y < 0) -1 else 1) } }
            val shown = strong * (.62f + .38f * rnd(k, 5)) * Skins.soft(u / .16f) * (1 - Skins.soft((u - (if (back) .25f else .85f)) / (if (back) .25f else .5f))); if (shown < .03f) return@repeat
            dot.color = color; val wink = (.5f + .5f * sin(age * (3.2f + 4 * rnd(k, 7)) + rnd(k, 8) * 40)).pow(3); speck(g, b.x + x, b.y + y, (.58f + .5f * rnd(k, 6).pow(2)) * dp * grain, shown.coerceIn(0f, 1f), wink) } }
}

/** Where a body of the dividing cards ends up, and when it leaves, in seconds. */
class Aim(val key: String, val x: Float, val y: Float, val w: Float, val h: Float, val after: Float, val button: Boolean = false, /** It holds on to the next one below it. */ val chained: Boolean = true)

/**
 * The notification cards climbing out of Skyline's pull. What lies between them is drawn out until it is as thin as a hair, and lets go.
 * [beat] and [bounce] are the capsule's own speed and bounce, so both feel the same.
 */
class Divide(private val dp: Float, private val beat: Float, bounce: Float) { private val z = (bounce - .06f).coerceIn(.35f, .98f)
    /** How far it is, in its own slower seconds. See PACE. */ val t = androidx.compose.runtime.mutableFloatStateOf(0f); /** How much each card is a card of its own again. */ val own = androidx.compose.runtime.mutableFloatStateOf(1f)
    /** How far everything behind the cards has dimmed. */ val dim = androidx.compose.runtime.mutableFloatStateOf(1f); val moving = androidx.compose.runtime.mutableStateOf(false)
    var closing = false; private set; var drops: Map<String, Drop> = emptyMap(); private set; private var necks: List<Neck> = emptyList(); private var all: List<Drop> = emptyList(); private var set: List<Aim> = emptyList(); private val skins = Skins()
    private var from: Map<String, Float> = emptyMap(); private var own0 = 1f; private var dim0 = 1f
    fun rest(open: Boolean) { own.floatValue = if (open) 1f else 0f; dim.floatValue = own.floatValue; moving.value = false }
    private fun spring(t: Float): Float { if (t <= 0) return 0f; val w = 12.5f; val d = w * sqrt(1 - z * z); return 1 - exp(-z * w * t) * (cos(d * t) + z * w / d * sin(d * t)) }
    private fun drop(a: Aim, q: Float, sky: Drop, jig: Float, melts: Float): Drop { val o = q.coerceIn(0f, 1f); val over = max(0f, q - 1); val up = if (q < 1) q * q * (.55f + .45f * q) else 1 + over * 1.15f; val wide = Skins.soft((o - .1f) / .72f); val tall = Skins.soft((o - .02f) / .86f); fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
        val w = mix((if (a.button) 26 else 46) * dp, a.w, wide) * (1 + over * .35f) * (1 - jig * if (a.button) .05f else .007f); val h = mix(if (a.button) sky.h else sky.h * 2, a.h, tall) * (1 - over * .3f) * (1 + jig * if (a.button) .09f else .022f)
        return Drop(mix(sky.x, a.x, o) + (a.x - sky.x) * over, mix(sky.y, a.y, up), w, h, min(h / 2, 30 * dp), q, melts) }
    private fun hold(a: Aim, b: Aim?) = if (b == null) .38f else if (b.button) .34f else .32f
    /** One picture. [aims] go from top to bottom, and [pill] is Skyline. */
    private fun step(aims: List<Aim>, pill: Drop) { set = aims; val t = t.floatValue; fun soft(v: Float) = Skins.soft(v)
        val join = if (closing) 1 - own0 * (1 - soft((t - .02f) / .18f)) else 1 - soft((t - .7f) / .4f); own.floatValue = 1 - join; dim.floatValue = if (closing) dim0 * (1 - soft(t / SHUT)) else soft(t / .5f)
        val swell = if (closing) soft((t - .3f) / .25f) * (1 - soft((t - .55f) / .18f)) else soft(t / .1f) * (1 - soft((t - .18f) / .5f)); val sky = Drop(pill.x, pill.y, pill.w + 6 * dp * swell, pill.h + 5 * dp * swell, (pill.h + 5 * dp * swell) / 2, 1f)
        val chain = aims.filter { it.chained }; val last = aims.maxOfOrNull { it.after } ?: 0f
        fun q(a: Aim) = if (closing) { val u = ((t - (last - a.after) * .5f) / (SHUT - .15f)).coerceIn(0f, 1f); (from[a.key] ?: 1f) * (1 - u * u * (3 - 2 * u)) } else spring(t - a.after)
        fun jig(a: Aim): Float { if (closing) return 0f; val i = chain.indexOf(a); if (i < 0) return 0f; val b = chain.getOrNull(i + 1); val up = chain.getOrNull(i - 1); return (skins.shiver(a.key, t, hold(a, b)) + (up?.let { skins.shiver(it.key, t, hold(it, a)) } ?: 0f)).coerceIn(-1f, 1f) }
        val made = LinkedHashMap<String, Drop>(); for (a in aims) made[a.key] = drop(a, q(a), sky, jig(a), 20 * dp * join)
        val n = ArrayList<Neck>()
        chain.forEachIndexed { i, a -> val b = chain.getOrNull(i + 1); val top = made.getValue(a.key); val low = b?.let { made.getValue(it.key) } ?: sky; val gap = low.y - low.h / 2 - top.y - top.h / 2
            made[a.key] = Drop(top.x, top.y, top.w, top.h, top.r, top.q, top.melts * (1 - gap / (4 * dp)).coerceIn(0f, 1f)); val long = hold(a, b); val s = skins.of(a.key, t, gap, long, closing, 58 * dp); if (s != null && gap > 0) Skins.between(top, low, false, s, dp, long)?.let { n += it } }
        Sky.veil = if (closing) soft(t / .1f) * (1 - soft((t - .56f) / .16f)) else soft(t / .08f) * (1 - soft((t - .95f) / .3f))
        drops = made; necks = n; all = listOf(sky) + made.values.filter { it.q > .004f }.reversed() }
    /** Runs the whole way. [aims] is asked for every picture, because the cards can already be turned while they still divide. */
    suspend fun run(out: Boolean, pill: Drop, aims: () -> List<Aim>) { from = if (moving.value) drops.mapValues { it.value.q } else emptyMap(); own0 = if (moving.value) own.floatValue else 1f; dim0 = if (moving.value) dim.floatValue else 1f; closing = out; skins.clear(); t.floatValue = 0f; step(aims(), pill); moving.value = true
        val scale = kotlin.coroutines.coroutineContext[androidx.compose.ui.MotionDurationScale]?.scaleFactor?.takeIf { it > 0 } ?: 1f; var was = 0L; val end = if (out) SHUT else OPEN; val from1 = android.os.SystemClock.uptimeMillis(); var ready = 0L; var pictures = 0
        while (t.floatValue < end) androidx.compose.runtime.withFrameNanos { now -> val dt = if (was == 0L) 0f else min((now - was) / 1e9f, .034f); was = now; val next = min(end, t.floatValue + dt * PACE * beat / scale * Tempo.slow); androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot { t.floatValue = next; step(aims(), pill) }; pictures++; if (ready == 0L && own.floatValue > .98f) ready = android.os.SystemClock.uptimeMillis() - from1 }
        android.util.Log.i("Pixelation", "cards ${if (out) "closed" else "ready after $ready ms, open"} in ${android.os.SystemClock.uptimeMillis() - from1} ms, $pictures pictures")
        Sky.veil = 0f; if (out) { own.floatValue = 0f; dim.floatValue = 0f } else rest(true) }
    fun draw(g: Canvas, goo: Goo, ink: Int, pill: Int, tint: Int, light: Float, glitter: Int, grain: Float = 1f) { val t = t.floatValue; if (!moving.value || all.isEmpty()) return; val sky = all[0]
        goo.pour(g, all, necks, dp, ink, tint, .2f * light * (1 - own.floatValue), pill = pill, foot = sky.y - sky.h / 2)
        // It streams through what still holds two cards together, too.
        if (glitter != 0) necks.forEachIndexed { i, b -> if (b.n > .12f && b.half > 2 * dp) goo.inside(g, 30 + i, Drop(b.x, b.y, 2 * b.half, b.gap + 12 * dp, 2 * dp, 1f), 12, false, 1, if (closing) t else t - (set.getOrNull(i)?.after ?: 0f), closing, Skins.soft(b.n * 2.5f), dp, glitter, grain) }
        // It stays in the cards until they are cards of their own again, and fades with the liquid.
        if (glitter != 0) set.forEachIndexed { i, a -> drops[a.key]?.let { goo.inside(g, i + 1, it, if (a.button) 6 else 30, false, 1, if (closing) t else t - a.after - .04f, closing, if (closing) 1f else 1 - Skins.soft((own.floatValue - .55f) / .45f), dp, glitter, grain) } } }
    /** How much of the words in a card shows. */
    fun words(a: Aim?, early: Boolean): Float { val t = t.floatValue; if (!moving.value) return own.floatValue; val solid = ((own.floatValue - .8f) / .2f).coerceIn(0f, 1f); if (closing) return if (early) 1 - Skins.soft(t / .17f) else solid; val q = a?.let { drops[it.key]?.q } ?: return solid; return if (early) Skins.soft((q - .72f) / .25f) * Skins.soft((t - a.after - .16f) / .2f) else solid }
    companion object { const val OPEN = 1.35f; const val SHUT = .74f
        /** How fast it runs. On a Pixel 11 Pro the cards are ready after about 900 ms. 2.4 took 620 ms, which was too fast to enjoy. */ const val PACE = 1.65f }
}

/** The membranes between parts of the capsule while something splits off or flows back. The parts draw themselves, this only joins them. */
class Bonds { val live = androidx.compose.runtime.mutableStateOf(false); val t = androidx.compose.runtime.mutableFloatStateOf(0f); /** How firmly they still hold together, so that no outline crosses the join. */ val tie = androidx.compose.runtime.mutableFloatStateOf(0f)
    private val skins = Skins(); private var necks: List<Neck> = emptyList(); private var back = false; private var drops: List<Drop> = emptyList(); private val goo = Goo()
    /** Where everything is right now. Set again whenever the capsule is laid out, because its window grows when something joins. */ var parts: () -> List<Drop> = { emptyList() }
    suspend fun run(splits: Boolean, across: Boolean, hold: Float, dp: Float) { skins.clear(); back = !splits; t.floatValue = 0f; live.value = true; val end = if (splits) 1.75f else .75f; var was = 0L; val scale = kotlin.coroutines.coroutineContext[androidx.compose.ui.MotionDurationScale]?.scaleFactor?.takeIf { it > 0 } ?: 1f
        while (t.floatValue < end) androidx.compose.runtime.withFrameNanos { at -> val dt = if (was == 0L) 0f else min((at - was) / 1e9f, .034f); was = at; t.floatValue = min(end, t.floatValue + dt / scale * Tempo.slow); now = { place(parts(), !splits, across, hold, dp) }; tie.floatValue = Skins.soft(now() * 3) }
        live.value = false; tie.floatValue = 0f }
    /** Worked out again while drawing, so it always belongs to the layout on the screen. */ private var now: () -> Float = { 0f }
    private fun place(l: List<Drop>, closing: Boolean, across: Boolean, hold: Float, dp: Float): Float { val n = ArrayList<Neck>(); val made = ArrayList<Drop>(); var most = 0f; l.firstOrNull()?.let { made += it }
        for (i in 1 until l.size) { val a = l[i - 1]; val b = l[i]; val gap = if (across) b.x - b.w / 2 - a.x - a.w / 2 else b.y - b.h / 2 - a.y - a.h / 2; val key = "$i"; val s = skins.of(key, t.floatValue, gap, hold, closing, 26 * dp); if (s != null) most = max(most, s)
            made += Drop(b.x, b.y, b.w, b.h, b.r, b.q, b.melts * (1 - gap / (4 * dp)).coerceIn(0f, 1f)); if (s != null && gap > 0) Skins.between(a, b, across, s, dp, hold)?.let { n += it } }
        drops = made; necks = n; return most }
    fun draw(g: Canvas, dp: Float, ink: Int, alpha: Float, tint: Int) { t.floatValue; if (!live.value) return; now(); if (drops.size < 2) return; goo.pour(g, drops, necks, dp, ink, tint, 0f, only = true, alpha = alpha)
    }
    /** The glitter inside the [i]th part, which is [w] by [h] and draws itself. */
    fun glitter(g: Canvas, i: Int, w: Float, h: Float, dp: Float, across: Boolean, color: Int, grain: Float = 1f) { val t = t.floatValue; if (live.value) goo.inside(g, i, Drop(w / 2, h / 2, w, h, min(h / 2, 28 * dp), 1f), if (across) 8 else 28, across, -1, t - .06f * i, back, if (across) .75f else 1f, dp, color, grain) }
}
