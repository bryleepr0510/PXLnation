package com.glintwork.app

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.*

/** Choices for the modules that are our own: motion gestures, music edge, effects, pals and the side panel. */
class More private constructor(private val c: Context) {
    private fun file(n: String) = c.getSharedPreferences(n, Context.MODE_PRIVATE)
    // Motion gestures
    private val g = file("gestures"); var moves by Kept(g, "on", false); val feel = Group(g, "feel"); var ease by feel.keep("ease", 50); var moveBuzz by feel.keep("buzz", 2); var corner by feel.keep("corner", 40)
    // Music edge
    private val w = file("wave"); init { if (!w.contains("v18")) w.edit().apply { if (!w.contains("wave.match") && w.all.isNotEmpty()) putBoolean("wave.match", false); putBoolean("v18", true) }.apply() }; var wave by Kept(w, "on", false); val waveLook = Group(w, "wave"); /** Nebula's liquid in Event Horizon's color, or its own shapes and colors. */ var waveMatch by waveLook.keep("match", true); init { waveLook.older["match"] = false }; var shape by waveLook.keep("shape", "bars"); var place by waveLook.keep("place", "bottom"); var tall by waveLook.keep("tall", 60); var many by waveLook.keep("many", 28)
    var waveColor by waveLook.keep("color", 0xFF3FD6B4.toInt()); var second by waveLook.keep("second", 0); var clear by waveLook.keep("clear", 70); /** How strongly everything moves, glows and glitters. */ var react by waveLook.keep("react", 100); /** How far it climbs around the corners. */ var bend by waveLook.keep("bend", 40); /** Glitter like the capsule's. Off leaves the liquid and its glow. */ var dust by waveLook.keep("glitter", true)
    // Charging and unlock effects
    private val f = file("fx"); var plug by Kept(f, "plug", false); var unlock by Kept(f, "unlock", false); val fxLook = Group(f, "fx"); var fx by fxLook.keep("kind", "ripple"); var fxColor by fxLook.keep("color", 0xFFFFC23D.toInt()); var fxFor by fxLook.keep("for", 16); var fxSize by fxLook.keep("size", 100); var fxClear by fxLook.keep("clear", 80)
    // Pals
    private val l = file("pals"); var pal by Kept(l, "on", false); val palLook = Group(l, "pal"); var who by palLook.keep("who", "cat"); var palColor by palLook.keep("color", 0xFFFFC23D.toInt()); var palSize by palLook.keep("size", 34); var palX by palLook.keep("x", 50); var palY by palLook.keep("y", 52); var lively by palLook.keep("lively", 50); var pet by palLook.keep("pet", false)
    // Side panel
    private val s = file("panel"); var panel by Kept(s, "on", false); val panelLook = Group(s, "panel"); var right by panelLook.keep("right", true); var handle by panelLook.keep("handle", true); var handleAt by panelLook.keep("at", 35); var handleTall by panelLook.keep("tall", 110); var handleColor by panelLook.keep("color", 0xFFFFC23D.toInt()); var handleClear by panelLook.keep("clear", 60)
    var wide by panelLook.keep("wide", 300); var pages by panelLook.keep("pages", "apps,tools,music,notes"); var columns by panelLook.keep("columns", 3); var panelApps by Kept(s, "apps", ""); var panelNote by Kept(s, "note", "")
    /** Opens or closes the panel. Null while the Accessibility service is off. */
    @Volatile var flip: (() -> Unit)? = null
    /** Plays the effect once. */
    @Volatile var try1: (() -> Unit)? = null
    companion object { @Volatile private var one: More? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: More(c.applicationContext).also { one = it } } }
}
val MoveKinds = listOf(Triple("back2", "Tap the back twice", Icons.pill), Triple("shake", "Shake", Icons.loop), Triple("twist", "Twist twice", Icons.following), Triple("flip", "Lay it face down", Icons.moon), Triple("cornerL", "Hold the bottom left corner", Icons.back), Triple("cornerR", "Hold the bottom right corner", Icons.next))

/** Puts a view above everything. It never takes the keyboard unless [focus] is set. */
fun float(s: Context, v: View, w: Int, h: Int, at: Int, x: Int, y: Int, touch: Boolean, name: String, focus: Boolean = false): LP = LP(w, h, LP.TYPE_ACCESSIBILITY_OVERLAY,
    LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS or LP.FLAG_HARDWARE_ACCELERATED or (if (touch) 0 else LP.FLAG_NOT_TOUCHABLE) or (if (focus) 0 else LP.FLAG_NOT_FOCUSABLE), PixelFormat.TRANSLUCENT).apply { title = "PXLnation $name"; gravity = at; this.x = x; this.y = y; fitInsetsTypes = 0; layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
    .also { s.getSystemService(WindowManager::class.java).addView(v, it) }
private fun drop(s: Context, v: View?) { v?.let { runCatching { s.getSystemService(WindowManager::class.java).removeViewImmediate(it) } } }
private fun still() = !ValueAnimator.areAnimatorsEnabled()

/** Runs our own modules inside the Accessibility service. */
class Extra(private val s: AccessibilityService, private val scope: CoroutineScope, private val doer: Doer, private val awake: () -> Boolean, private val locked: () -> Boolean, private val sideways: () -> Boolean, private val lift: () -> Unit, private val full: () -> Boolean) {
    val k = More.get(s); private val x = Extras.get(s); private val cap = Capsule.get(s); private val d = s.resources.displayMetrics.density
    private val moves = Moves(s, k) { id -> val a = x.act("g.move.$id"); if (a != "none") { Buzz.play(s, k.moveBuzz); Link.log("move $id"); doer.run(a) } }
    private var wave: Wave? = null; private var pal: Pal? = null; private var fx: Fx? = null; private var handle: View? = null; private val corners = mutableListOf<View>(); val panel = Panel(s, k, doer)
    private val saver get() = s.getSystemService(PowerManager::class.java).isPowerSaveMode
    private fun has(id: String) = k.moves && x.act("g.move.$id") != "none"
    val music get() = k.wave && awake() && !locked() && cap.song?.playing == true && !saver
    fun start() {
        scope.launch { snapshotFlow { if (awake() && !locked()) MoveKinds.map { it.first }.filter(::has) else emptyList() }.collect { l -> moves.listen(l.filter { !it.startsWith("corner") }.toSet()); corners(l) } }
        scope.launch { snapshotFlow { music }.collectLatest { on -> drop(s, wave); wave = null; if (on) { val v = Wave(s, k); wave = v; runCatching { float(s, v, LP.MATCH_PARENT, LP.MATCH_PARENT, Gravity.FILL, 0, 0, false, "music edge") }; lift()
            // The liquid is solid, so it would hide Android's own pill. Full screen apps have none.
            while (true) { v.pill = NavLook.get(s).run { !this.on && gestures } && !kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { full() }; kotlinx.coroutines.delay(500) } } } }
        scope.launch { snapshotFlow { listOf(k.pal && awake() && !locked() && !sideways(), k.palSize, k.palX, k.palY, k.pet) }.collect { l -> drop(s, pal); pal = null; if (l[0] as Boolean) pal = Pal(s, k).also { v -> val px = (k.palSize * d).toInt()
            runCatching { float(s, v, px, px, Gravity.TOP or Gravity.LEFT, (s.resources.displayMetrics.widthPixels - px) * k.palX / 100, (k.palY * d).toInt(), k.pet, "pal") } } } }
        scope.launch { snapshotFlow { listOf(k.panel && k.handle && awake() && !locked(), k.right, k.handleAt, k.handleTall, k.handleColor, k.handleClear) }.collect { l -> drop(s, handle); handle = null; if (l[0] as Boolean) handle = Handle(s, k) { panel.show() }.also { v ->
            val h = s.resources.displayMetrics.heightPixels; runCatching { float(s, v, (22 * d).toInt(), (k.handleTall * d).toInt(), Gravity.TOP or if (k.right) Gravity.RIGHT else Gravity.LEFT, 0, ((h - k.handleTall * d) * k.handleAt / 100).toInt(), true, "panel handle") } } } }
        scope.launch { snapshotFlow { k.panel && !locked() && awake() }.collect { if (!it) panel.hide(true) } }
        k.flip = { scope.launch { if (!locked()) { if (panel.up) panel.hide() else panel.show() } } }; k.try1 = { scope.launch { play() } }
    }
    private fun corners(l: List<String>) { corners.forEach { drop(s, it) }; corners.clear()
        l.filter { it.startsWith("corner") }.forEach { id -> val v = object : View(s) { private val go = Runnable { moves.did(id) }
            init { contentDescription = "Corner. Hold to run its action." }
            override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_DOWN) postDelayed(go, 400) else if (e.actionMasked != MotionEvent.ACTION_MOVE) removeCallbacks(go); return true } }
            val px = (k.corner * d).toInt(); runCatching { float(s, v, px, px, Gravity.BOTTOM or if (id == "cornerL") Gravity.LEFT else Gravity.RIGHT, 0, 0, true, "corner"); corners += v } } }
    fun plugged() { if (k.plug && awake()) scope.launch { play() } }
    fun unlocked() { if (k.unlock) scope.launch { play() } }
    private fun play() { drop(s, fx); fx = null; if (saver || still()) return
        val v = Fx(s, k.fx, k.fxColor, k.fxFor * 100L, k.fxSize / 100f, k.fxClear / 100f) { drop(s, fx); fx = null }; runCatching { float(s, v, LP.MATCH_PARENT, LP.MATCH_PARENT, Gravity.FILL, 0, 0, false, "effect"); fx = v; v.go() } }
    fun stop() { moves.listen(emptySet()); corners(emptyList()); listOf(wave, pal, fx, handle).forEach { drop(s, it) }; wave = null; pal = null; fx = null; handle = null; panel.hide(true); k.flip = null; k.try1 = null }
}

/** Listens to the motion sensors, only for the gestures that have an action and only while the phone is on and unlocked. */
private class Moves(s: Context, private val k: More, private val run: (String) -> Unit) : SensorEventListener {
    private val m = s.getSystemService(SensorManager::class.java); private var want = emptySet<String>(); private var quiet = 0L
    private var turns = 0; private var turnAt = 0L; private var side = 0; private var spins = 0; private var spinAt = 0L; private var spin = 0; private var downAt = 0L; private var upSeen = false; private var tapAt = 0L; private var z = 0f; private var calm = 0f
    fun listen(l: Set<String>) { if (l == want) return; m.unregisterListener(this); want = l; upSeen = false
        if (l.any { it != "twist" }) m.registerListener(this, m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), if ("back2" in l) 5_000 else SensorManager.SENSOR_DELAY_GAME)
        if ("twist" in l) m.registerListener(this, m.getDefaultSensor(Sensor.TYPE_GYROSCOPE), SensorManager.SENSOR_DELAY_GAME) }
    /** One movement often looks like another, so nothing else counts for a second. */
    fun did(id: String) { val t = SystemClock.elapsedRealtime(); if (t < quiet) return; quiet = t + 1000; turns = 0; spins = 0; tapAt = 0; run(id) }
    override fun onAccuracyChanged(x: Sensor?, a: Int) {}
    override fun onSensorChanged(e: SensorEvent) { val t = SystemClock.elapsedRealtime(); val ease = 1.4f - k.ease / 125f
        if (e.sensor.type == Sensor.TYPE_GYROSCOPE) { val v = e.values[1]; val way = if (v > 6 * ease) 1 else if (v < -6 * ease) -1 else 0
            if (way != 0 && way != spin) { spins = if (t - spinAt < 450) spins + 1 else 1; spinAt = t; spin = way; if (spins >= 4) did("twist") }; return }
        val (ax, ay, az) = e.values
        if ("shake" in want) { val way = if (ax > 14 * ease) 1 else if (ax < -14 * ease) -1 else 0; if (way != 0 && way != side) { turns = if (t - turnAt < 400) turns + 1 else 1; turnAt = t; side = way; if (turns >= 4) did("shake") } }
        if ("flip" in want) { if (az > 3) { upSeen = true; downAt = 0 } else if (az < -9 && upSeen) { if (downAt == 0L) downAt = t else if (t - downAt > 600) { upSeen = false; did("flip") } } else downAt = 0 }
        if ("back2" in want) { // A tap is one sharp jump straight through the phone, while it is otherwise held still.
            val jump = abs(az - z); z = az; val sideways = abs(hypot(ax, ay) - calm); calm += (hypot(ax, ay) - calm) * .1f
            if (jump > 2.6f * ease && jump > sideways * 1.5f) { val gap = t - tapAt; if (gap in 110..480) did("back2") else if (gap > 480) tapAt = t } }
    }
}

/** Follows the real sound along one or more edges. */
class Wave(c: Context, private val k: More, private val fake: Boolean = false, private val fixed: Pair<String, String>? = null) : View(c) {
    private val glide = if (fake) Glide() else null; private fun f(key: String, v: Int) = glide?.num(key, v.toFloat()) ?: v.toFloat(); private fun hue(key: String, c: Int) = glide?.color(key, c) ?: c
    private val d = resources.displayMetrics.density; private val p = Paint(1); private val path = Path(); private var at = FloatArray(0); private var last = 0L; private val start = SystemClock.uptimeMillis()
    private val surf by lazy { Surf() }; private val nav = NavLook.get(c)
    /** Whether Android's own pill is under here and has to be drawn again on top. */ var pill = false
    init { requestedFrameRate = 60f }
    override fun onDraw(g: Canvas) { val now = SystemClock.uptimeMillis(); val dt = if (last == 0L) .016f else min((now - last) / 1000f, .05f); last = now; val t = (now - start) / 1000f; glide?.tick(now * 1_000_000)
        // More or fewer bars take over the shape the old ones had.
        val n = k.many.coerceIn(4, 80); if (at.size != n) { val old = at; at = FloatArray(n) { i -> if (old.isEmpty()) 0f else { val x = i * (old.size - 1f) / (n - 1); val a = x.toInt(); old[a] + (old[min(a + 1, old.size - 1)] - old[a]) * (x - a) } } }
        repeat(n) { i -> val f = i * 3f / (n - 1); val b = f.toInt().coerceAtMost(2); fun lv(j: Int) = if (fake) (.45f + .4f * sin(t * (2.2f + j) + j * 2)) else Sound.level(j)
            // Bass sits on the left and highs on the right. Neighbours differ a little, so it doesn't move as one block.
            val v = (lv(b) + (lv(b + 1) - lv(b)) * (f - b)) * (.72f + .28f * sin(i * 2.4f + t * 5f)) * f("react", k.react) / 100f; val goal = v.coerceIn(0f, 1f); at[i] += (goal - at[i]) * (1 - exp(-dt * if (goal > at[i]) 26f else 9f)) }
        if (k.waveMatch) surf.hear(dt) { i -> (if (fake) .45f + .4f * sin(t * (2.2f + i) + i * 2) else Sound.level(i)) }
        val spots = when (fixed?.second ?: k.place) { "top" -> listOf(0); "sides" -> listOf(2, 3); "all" -> listOf(0, 1, 2, 3); else -> listOf(1) }
        spots.forEach { e -> g.save(); val long = if (e < 2) width.toFloat() else height.toFloat()
            val h = height.toFloat()
            when (e) { 0 -> g.scale(1f, -1f, 0f, h / 2); 2 -> { g.rotate(90f); g.translate(0f, -h) }; 3 -> { g.translate(width.toFloat(), h); g.rotate(-90f); g.translate(0f, -h) } }
            edge(g, long, height.toFloat(), t, e); g.restore() }
        if (!still()) postInvalidateOnAnimation() }
    /** The camera, and the capsule with it, is at the top only while the phone is upright. */
    private fun sideways() = !fake && width > height
    /** Draws along the bottom of a strip that is [w] long. */
    private fun edge(g: Canvas, w: Float, h: Float, t: Float, e: Int) { // Only the bottom has space for tall waves. Elsewhere they would cover the capsule and what you read.
        if (k.waveMatch) { surf.draw(g, nav, w, h, f("tall", k.tall).coerceAtLeast(1f) * d * (if (e == 1) 1f else .32f), t, d, f("react", k.react) / 100f, k.dust, if (e == 0 && !sideways()) 84 * d else 0f,
                if ((fixed?.second ?: k.place) == "bottom") f("bend", k.bend) / 100f else -1f, if (fake) 28 * d else rootWindowInsets?.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_LEFT)?.radius?.toFloat() ?: 0f)
            if (pill && e == 1) { val (wide, thick, up) = nav.below; val x = w / 2; val y = h - up * d; p.shader = null; p.style = Paint.Style.FILL; p.color = if (bright(nav.capBody)) 0xD9101413.toInt() else 0xE6FFFFFF.toInt(); g.drawRoundRect(x - wide * d / 2, y - thick * d / 2, x + wide * d / 2, y + thick * d / 2, thick * d / 2, thick * d / 2, p) }
            return }; val n = at.size; val top = f("tall", k.tall).coerceAtLeast(1f) * d; val step = w / n; val one = hue("one", k.waveColor); val two = hue("two", if (k.second == 0) k.waveColor else k.second)
        p.shader = LinearGradient(0f, 0f, w, 0f, one, two, Shader.TileMode.CLAMP); p.alpha = (f("clear", k.clear) * 2.55f).toInt().coerceIn(0, 255); p.style = Paint.Style.FILL
        when (fixed?.first ?: k.shape) {
            "wave" -> { path.rewind(); path.moveTo(0f, h); path.lineTo(0f, h - at[0] * top); for (i in 0 until n - 1) { val x0 = i * w / (n - 1); val x1 = (i + 1) * w / (n - 1); val m = (x0 + x1) / 2; path.cubicTo(m, h - at[i] * top, m, h - at[i + 1] * top, x1, h - at[i + 1] * top) }; path.lineTo(w, h); path.close(); g.drawPath(path, p) }
            "dots" -> repeat(n) { i -> val r = step * .22f; val y = h - r - 3 * d - at[i] * top; g.drawCircle((i + .5f) * step, y, r + at[i] * step * .18f, p) }
            "pixels" -> { val s = step * .84f; repeat(n) { i -> repeat((at[i] * top / step + .5f).toInt()) { j -> g.drawRect(i * step + step * .08f, h - (j + 1) * step, i * step + step * .08f + s, h - (j + 1) * step + s, p) } } }
            else -> repeat(n) { i -> val r = step * .3f; val y = h - max(at[i] * top, r); g.drawRoundRect((i + .5f) * step - r, y, (i + .5f) * step + r, h + r, r, r, p) } } }
}

private const val FX = """
uniform float2 size; uniform float t; uniform float time; uniform float big; uniform float see; uniform int kind; uniform float2 mid; uniform float fill; layout(color) uniform half4 tint;
float dice(float2 p) { p = fract(p * float2(.1031, .1030)); p += dot(p, p.yx + 33.33); return fract((p.x + p.y) * p.x * 7.13); }
half4 main(float2 q) {
  float u = size.x; float a = 0.; float out1 = 1. - smoothstep(.7, 1., t); float3 c = tint.rgb;
  if (kind == 0) { float r = length(q - mid) / u; float w = .16 * big; float at = t * 2.6; for (int i = 0; i < 3; i++) { float x = (r - at + float(i) * .32) / w; a += exp(-x * x * 4.) * (1. - float(i) * .28); } a *= out1; }
  else if (kind == 1) { float s = u / 18. * big; float2 g = floor(q / s); float n = dice(g); float r = length((g + .5) * s - mid) / u; float on = t * 3.2 - r - n * .5; float2 e = abs(fract(q / s) - .5); a = smoothstep(0., .12, on) * (1. - smoothstep(.35, .8, on)) * step(max(e.x, e.y), .44) * (.45 + .55 * n); c = mix(c, float3(1), n * n * .4); }
  else if (kind == 2) { float up = smoothstep(0., .55, t) * fill; float y = 1. - q.y / size.y; float w = sin(q.x / u * 9. + time * 5.) * .012 * big + sin(q.x / u * 17. - time * 7.) * .006 * big; float dd = up + w - y; a = smoothstep(0., .004, dd) * (.35 + .5 * exp(-dd * 14.)) * (1. - smoothstep(.75, 1., t)); }
  else { float s = u / 16. * big; for (int i = 0; i < 3; i++) { float f = float(i); float2 z = q / s + float2(f * 7.3, time * (3. + f * 1.7)); float2 g = floor(z); float n = dice(g + f * 31.); float2 o = fract(z) - .5 - (float2(dice(g + 9.), dice(g + 23.)) - .5) * .6; float r = length(o); a += step(.72, n) * smoothstep(.16, 0., r) * (.5 + .5 * sin(time * 9. + n * 60.)); } a *= smoothstep(0., .15, t) * out1 * (.35 + .65 * q.y / size.y) * 1.3; }
  a = clamp(a * see, 0., 1.); return half4(half3(c) * a, a);
}"""
val FxKinds = listOf("ripple" to "Ripple", "pixels" to "Pixels", "liquid" to "Liquid", "sparks" to "Sparks")
/** One full-screen moment that takes itself away. */
class Fx(c: Context, kind: String, color: Int, private val long: Long, big: Float, see: Float, private val done: () -> Unit) : View(c) {
    private val sh = RuntimeShader(FX).apply { setIntUniform("kind", FxKinds.indexOfFirst { it.first == kind }.coerceAtLeast(0)); setColorUniform("tint", color); setFloatUniform("big", big); setFloatUniform("see", see)
        val b = c.getSystemService(android.os.BatteryManager::class.java).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY); setFloatUniform("fill", b.coerceIn(8, 100) / 100f) }
    private val p = Paint().apply { shader = sh }; private var t = 0f; private var anim: ValueAnimator? = null
    init { requestedFrameRate = REQUESTED_FRAME_RATE_CATEGORY_HIGH }
    fun go() { anim = ValueAnimator.ofFloat(0f, 1f).apply { duration = long; interpolator = null; addUpdateListener { t = it.animatedValue as Float; invalidate(); if (t >= 1f) post(done) }; start() } }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); anim?.removeAllUpdateListeners(); anim?.cancel() }
    override fun onDraw(g: Canvas) { sh.setFloatUniform("size", width.toFloat(), height.toFloat()); sh.setFloatUniform("mid", width / 2f, height * .98f); sh.setFloatUniform("t", t); sh.setFloatUniform("time", t * long / 1000f); g.drawPaint(p) }
}
private class Handle(c: Context, private val k: More, private val open: () -> Unit) : View(c) {
    private val d = resources.displayMetrics.density; private val p = Paint(1); private var x0 = 0f; private var did = false
    init { contentDescription = "Side panel. Swipe in or tap to open." }
    override fun onDraw(g: Canvas) { val w = 5 * d; p.color = k.handleColor; p.alpha = k.handleClear * 255 / 100; val l = if (k.right) width - w - 2 * d else 2 * d; g.drawRoundRect(l, 0f, l + w, height.toFloat(), w, w, p) }
    override fun onTouchEvent(e: MotionEvent): Boolean { when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { x0 = e.rawX; did = false }; MotionEvent.ACTION_MOVE -> if (!did && (if (k.right) x0 - e.rawX else e.rawX - x0) > 16 * d) { did = true; Buzz.play(context, 2); open() }; MotionEvent.ACTION_UP -> if (!did && abs(e.rawX - x0) < 8 * d) open() }; return true }
}

/** Twelve by twelve pixels each. # is the body, o the dark parts, + the light parts. */
private val Sprites = mapOf(
    // k black fur, w white fur, e eyes, n nose. Only the jaw is white, the muzzle stays black.
    "tux" to listOf(".k........k.", ".kk......kk.", ".kkkkkkkkkk.", ".kkkkkkkkkk.", ".kkekkkkekk.", ".kkkknnkkkk.", ".kkkwwwwkkk.", "..kkkkkkkk..", "..kkwwwwkk..", "..kkkwwkkk..", "..kk....kk..", "..ww....ww.."),
    "cat" to listOf("............", ".#........#.", ".##......##.", ".##########.", ".##########.", ".##o####o##.", ".##########.", ".####oo####.", "..########..", "..########..", "..##....##..", "..##....##.."),
    "robot" to listOf(".....++.....", ".....##.....", "..########..", ".##########.", ".#++####++#.", ".#+o####+o#.", ".##########.", ".###oooo###.", "..########..", "...######...", "...##..##...", "..###..###.."),
    "bean" to listOf("............", "....####....", "..########..", "..########..", ".##########.", ".##o####o##.", ".##########.", ".#+######+#.", ".####oo####.", ".##########.", "..########..", "...##..##..."),
    "frog" to listOf("............", "..##....##..", ".#oo#..#oo#.", ".#oo#..#oo#.", ".##########.", "############", "############", "##oooooooo##", ".##########.", "..########..", ".###....###.", "###......###"),
    "chick" to listOf("............", ".....#......", "....####....", "..########..", ".##########.", ".##o####o##.", ".####++####.", "#####++#####", "############", ".##########.", "..########..", "....+..+...."))
val PalKinds = listOf("cat" to "Cat", "tux" to "Tuxedo cat", "robot" to "Robot", "bean" to "Bean", "frog" to "Frog", "chick" to "Chick")
/** A small friend. It rests most of the time and only draws while it moves. */
class Pal(c: Context, private val k: More, private val mood: String? = null, private val fixed: String? = null) : View(c) {
    private val glide = if (mood != null) Glide() else null; private val who get() = fixed ?: k.who; private val hue get() = glide?.color("own", k.palColor) ?: k.palColor
    private val cap = Capsule.get(c); private val p = Paint(); private var hop = 0f; private var tilt = 0f; private var shut = false; private var happy = 0L; private val born = SystemClock.uptimeMillis()
    private val edge = android.graphics.Path()
    private val still get() = !ValueAnimator.areAnimatorsEnabled()
    init { requestedFrameRate = 60f; contentDescription = "Your pixel pal" }
    private fun now(): String { mood?.let { return it }; val b = context.getSystemService(android.os.BatteryManager::class.java); val h = java.time.LocalTime.now().hour
        return if (SystemClock.uptimeMillis() < happy) "happy" else if (cap.song?.playing == true) "dance" else if (b.isCharging) "eat" else if (b.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) <= 15) "hungry" else if (h >= 23 || h < 7) "sleep" else "idle" }
    private var is1 = "idle"; private var asked = 0L
    override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_DOWN) { happy = SystemClock.uptimeMillis() + 2500; asked = 0; Buzz.play(context, 1); invalidate() }; return true }
    override fun onDraw(g: Canvas) { val ms = SystemClock.uptimeMillis(); glide?.tick(ms * 1_000_000); if (ms - asked > 900) { is1 = now(); asked = ms }; val t = (ms - born) / 1000f; val quick = .6f + k.lively / 60f
        val beat = if (Sound.live) Sound.level(0) else (sin(t * 7) + 1) / 2; val gap = (9 - k.lively / 14f); val turn = t % gap
        when (is1) { "dance" -> { hop = beat * .9f; tilt = sin(t * 5.5f * quick) * 11 }; "happy" -> { hop = abs(sin(t * 9)); tilt = sin(t * 9) * 8 }; "eat" -> { hop = abs(sin(t * 3)) * .25f; tilt = 0f }; "sleep" -> { hop = (sin(t * 1.2f) + 1) * .08f; tilt = 0f }; "hungry" -> { hop = 0f; tilt = if (turn < 1.2f) sin(turn * 16) * 4 else 0f }; else -> { hop = if (turn < .8f) abs(sin(turn * PI.toFloat() / .4f)) * .6f else 0f; tilt = 0f } }
        if (still) { hop = 0f; tilt = 0f }
        shut = is1 == "sleep" || is1 == "happy" || (turn % 3.1f) in 2.9f..3.05f
        val rows = Sprites[who] ?: Sprites.getValue("cat"); val u = width / 14f; val squash = 1 - (if (hop < .1f && is1 == "dance") .06f else 0f)
        g.save(); g.translate(u, u * 2 - hop * u * 1.8f); g.rotate(tilt, 6 * u, 12 * u); g.scale(1f, squash, 6 * u, 12 * u)
        val body = if (is1 == "hungry") blend(hue, 0xFF8A8F8C.toInt()) else hue
        // Black fur would vanish on a dark screen, so a soft see-through gray edge lifts it off. On light screens it hardly shows.
        // One shape for the whole cat, because separate see-through pieces would get darker where they overlap.
        if (who == "tux") for ((far, see) in listOf(.5f to 0x38, .24f to 0x70)) { val o = u * far; edge.rewind(); rows.forEachIndexed { y, r -> r.forEachIndexed { x, ch -> if (ch != '.') edge.addRect(x * u - o, y * u - o, (x + 1) * u + o, (y + 1) * u + o, android.graphics.Path.Direction.CW) } }; p.color = 0xD5DAD8 or (see shl 24); g.drawPath(edge, p) }
        val fur = if (is1 == "hungry") 0xFF4A4E50.toInt() else 0xFF17191B.toInt()
        rows.forEachIndexed { y, r -> r.forEachIndexed { x, ch -> if (ch != '.') { val eye = (ch == 'o' || ch == 'e') && y in 2..5; p.color = when (ch) { 'o' -> 0xFF10211D.toInt(); '+' -> -1; 'k' -> fur; 'w' -> 0xFFFAF8F3.toInt(); 'n' -> 0xFFF2A0A8.toInt(); else -> body }
            if (eye && shut) { p.color = if (ch == 'e') fur else body; g.drawRect(x * u, y * u, (x + 1.03f) * u, (y + 1.03f) * u, p); p.color = if (ch == 'e') body else 0xFF10211D.toInt(); if (y != 2) g.drawRect(x * u, (y + .6f) * u, (x + 1.03f) * u, (y + 1f) * u, p) } else g.drawRect(x * u, y * u, (x + 1.03f) * u, (y + 1.03f) * u, p) } } }
        g.restore()
        if (!still) if (is1 == "idle" && turn > .9f && !((turn % 3.1f) in 2.6f..3.1f) || is1 == "hungry" && turn > 1.3f) postInvalidateDelayed(120) else if (is1 == "sleep") postInvalidateDelayed(66) else postInvalidateOnAnimation() else postInvalidateDelayed(2000) }
    private fun blend(a: Int, b: Int) = Color.rgb((Color.red(a) + Color.red(b)) / 2, (Color.green(a) + Color.green(b)) / 2, (Color.blue(a) + Color.blue(b)) / 2)
}
