@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import androidx.compose.foundation.border
import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.*

/** What the user chose for the pill at the bottom of the screen. */
class NavLook internal constructor(private val c: Context, private val cap: CapLook = CapLook.get(c)) {
    /** The capsule this pill belongs to. */ internal val source get() = cap
    private val p = c.getSharedPreferences("navpill", Context.MODE_PRIVATE)
    var on by Kept(p, "on", false); val look = Group(p, "nav")
    var style by look.keep("style", "grad"); var one by look.keep("one", 0xFF22C7D6.toInt()); var two by look.keep("two", 0xFFB45CF0.toInt()); var three by look.keep("three", 0xFFFF8A4C.toInt())
    var wide by look.keep("wide", 132); var thick by look.keep("thick", 7); var power by look.keep("power", 60); var moves by look.keep("moves", false); /** The matching light breathes and drifts slowly. */ var alive by look.keep("alive", true); var rim by look.keep("rim", true)
    /** Moves the pill up or down, in dp, for a phone that puts its own somewhere else. */ var nudge by look.keep("nudge", 0)
    /** The pill as a part of the capsule: its color, light and glitter, whatever they are right now. */
    var match by look.keep("match", true)
    /** How the matching light falls: "ring" follows the pill's outline, "horizon" is wide and low, like first light. */ var glow by look.keep("glow", "ring"); val horizon get() = match && glow == "horizon"
    /** The theme's own color, as the capsule last used it. */ var tint by Kept(p, "cap.tint", 0xFF8AD8C3.toInt())
    /** On a light capsule the color is a dark one. Outside it, on any wallpaper, a middle tone is easier to see. */
    val capLight get() = (if (cap.haloColor != 0) cap.haloColor else if (cap.accent != 0) cap.accent else tint).let { if (androidx.core.graphics.ColorUtils.calculateLuminance(it) < .12) androidx.core.graphics.ColorUtils.blendARGB(it, 0xFF8AD6C2.toInt(), .5f) else it }
    /** The pill's background: the capsule's, or its own. */ var back by look.keep("back", "same"); val capBody get() = when (back) { "black" -> 0xFF000000.toInt(); "white" -> -1; else -> cap.backColor(c, null) }
    /** Everything the pill follows, so a change on either side shows at once. */
    val follows get() = if (!match) emptyList<Any>() else listOf(glow, capLight, capBody, cap.halo, cap.haloLevel, cap.glitter, cap.glitterSize, cap.haloStyle, cap.holeSpin)
    /** The pill's main color, for anything that should look like it. */ val hue get() = if (match) capLight else one; val body get() = if (match) capBody else 0xFF000000.toInt()
    val drawn get() = if (match) "capsule" else style; val hears get() = if (match) cap.halo > 0 && cap.haloBeats else style == "music"
    private val tap = Kept(p, "tap", "cap:open"); private val hold = Kept(p, "hold", "none"); private val twice = Kept(p, "twice", "none"); var buzz by Kept(p, "buzz", 2)
    var full by Kept(p, "full", true); var lock by Kept(p, "lock", false)
    private fun place(key: String) = when (key) { "tap" -> tap; "hold" -> hold; else -> twice }
    fun act(key: String) = place(key).value
    fun act(key: String, v: String) { place(key).value = v }

    /** Only the touches. Android's own pill stays as it is. */ var quiet by Kept(p, "quiet", false)

    /** Charge in percent, and whether it is charging. */
    var battery by mutableStateOf(100 to false)
    /** Three buttons have no pill to cover. */
    var gestures by mutableStateOf(true); private set
    /** The size of Android's own pill and how far its middle is from the bottom, all in dp. Ours always covers it. */
    var below by mutableStateOf(Triple(108f, 4f, 12f)); private set
    /** Android may use other sizes when the phone is sideways, so this runs again after every turn. */
    fun measure(from: Context) {
        // The setting comes first: after a restart, Android's resource can still claim three buttons while gestures are on.
        gestures = runCatching { val set = android.provider.Settings.Secure.getInt(from.contentResolver, "navigation_mode", -1); if (set >= 0) set == 2 else from.resources.run { getInteger(getIdentifier("config_navBarInteractionMode", "integer", "android")) } == 2 }.getOrDefault(true)
        runCatching { val r = from.createPackageContext("com.android.systemui", 0).createConfigurationContext(from.resources.configuration).resources; val d = r.displayMetrics.density
            fun dp(name: String) = r.getDimension(r.getIdentifier(name, "dimen", "com.android.systemui")) / d
            val tall = dp("navigation_handle_radius") * 2; below = Triple(dp("navigation_home_handle_width"), tall, dp("navigation_handle_bottom") + tall / 2) }.onFailure { Link.log("pill size not found, using Android's usual one") }
        // Android centers its pill in the navigation bar, which is taller on some Pixels than on others.
        runCatching { val bar = from.getSystemService(WindowManager::class.java).maximumWindowMetrics.windowInsets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.navigationBars()).bottom / from.resources.displayMetrics.density; if (bar in 12f..80f) below = below.copy(third = bar / 2) }
        // An unfolded phone or a tablet has a wider pill, drawn by the launcher.
        if (from.resources.configuration.smallestScreenWidthDp >= 600) below = below.copy(first = max(below.first, 220f))
        if (below.first !in 40f..400f || below.second !in 1f..12f || below.third !in 2f..40f) below = Triple(108f, 4f, 12f)
    }
    val width get() = max(wide.toFloat(), below.first + 2); val height get() = max(thick.toFloat(), below.second + 1)
    init { measure(c) }
    companion object { @Volatile private var one: NavLook? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: NavLook(c.applicationContext).also { one = it } } }
}
val NavStyles = listOf("solid" to "Solid", "grad" to "Gradient", "glow" to "Glow", "glitter" to "Glitter", "music" to "Music", "battery" to "Battery")

/** Light like a horizon: brightest in the middle, wide and low, with the same specks as the capsule drifting up out of it. Also shines on the notification cards. */
internal const val HORIZON = """
uniform float2 mid; uniform float far; uniform float flat_; uniform float power; uniform float time; uniform float glit; uniform float grit; uniform float dp; uniform float pale; uniform float hush; /* Breathing and drifting: how much, and its own slow clock. */ uniform float life; uniform float slow; layout(color) uniform half4 tint;
float rnd(float2 v) { return fract(sin(dot(v, float2(127.1, 311.7))) * 43758.5453); }
float specks(float2 q, float wide, float ring, float speed, float seed, float small) {
    float col = floor(q.x / wide); float way = time * speed * (0.5 + rnd(float2(col, seed + 5.0))); float up = -q.y / ring - way; float2 cell = float2(col, floor(up));
    float2 pick = float2(rnd(cell + seed), rnd(cell + seed + 17.0)); float on = step(1.0 - 0.42 * glit, rnd(cell + seed + 31.0));
    float2 v = abs(float2(q.x - (col + 0.2 + 0.6 * pick.x) * wide, (up - cell.y - 0.2 - 0.6 * pick.y) * ring)) / (dp * grit * small * (0.55 + 0.75 * rnd(cell + seed + 47.0)));
    float wink = pow(0.5 + 0.5 * sin(time * (1.6 + 2.6 * pick.y) + pick.x * 40.0), 5.0); float spot = exp(-dot(v, v) * 2.2); float ray = exp(-v.x * 7.0 - v.y * 1.1) + exp(-v.y * 7.0 - v.x * 1.1);
    return on * (spot * (0.18 + wink) + ray * 0.55 * wink * wink);
}
half4 main(float2 p) {
    float2 q = p - mid; float u = clamp(q.x / (far * flat_), -1.0, 1.0);
    // The bright spot wanders along the pill, and swells run through the light like slow northern lights. Both sides stay where they are, so it never reaches the edge of the screen.
    float at = u - life * (0.17 * sin(slow * 0.43) + 0.07 * sin(slow * 0.97)) * (1.0 - u * u);
    float tall = 1.0 + life * (0.15 * sin(slow * 0.71) + (0.17 * sin(at * 4.6 + slow * 0.93) + 0.11 * sin(at * 8.3 - slow * 1.31)) * (1.0 - at * at)); float t = length(float2(at, q.y / (far * tall))); float e = clamp(1.0 - t, 0.0, 1.0);
    float light = (0.46 * exp(-15.0 * t * t) + 0.31 * e * smoothstep(0.0, 0.4, e)) * power * (1.0 + life * (0.16 * sin(slow * 0.71 + 0.6) + 0.06 * sin(slow * 1.67))); float3 c = mix(float3(tint.rgb), float3(1.0), 0.20 * exp(-26.0 * t * t) * (1.0 - pale));
    if (glit > 0.0 && q.y < 0.0) { float s = specks(q, 8.0 * dp, 9.0 * dp, 0.30, 3.0, 1.0) + specks(q, 5.0 * dp, 5.5 * dp, 0.42, 71.0, 0.62); s *= 1.0 - hush;
        s *= smoothstep(1.0, 0.25, abs(q.x) / (far * flat_)) * smoothstep(1.15, 0.2, -q.y / far) * min(power * 1.25, 1.3);
        c = mix(c, mix(float3(1.0), float3(tint.rgb), mix(0.25 * rnd(float2(floor(q.x / (8.0 * dp)), 5.0)), 1.0, pale)), clamp(s * 1.4, 0.0, 1.0)); light = max(light, min(s, 1.0)); }
    float grain = (fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 160.0; float a = clamp(light + grain * step(0.004, light), 0.0, 1.0); return half4(half3(c * a), half(a));
}"""

/** Light that leaves the pill and fades out upward. */
private const val SHINE = """
uniform float2 mid; uniform float half_; uniform float r; uniform float far; uniform float power; layout(color) uniform half4 tint;
float dice(float2 p) { p = fract(p * float2(.1031, .1030)); p += dot(p, p.yx + 33.33); return fract((p.x + p.y) * p.x); }
half4 main(float2 p) {
    float2 q = p - mid; q.x = max(abs(q.x) - half_, 0.0); if (q.y > 0.0) q.y *= 1.8;
    float d = max(length(q) - r, 0.0) / far; float a = d >= 1.0 ? 0.0 : (0.65 * exp(-d * 5.0) + 0.35 * exp(-d * d * 7.0)) * (1.0 - d) * (1.0 - d * d);
    a = clamp(a * power + (dice(p) - 0.5) / 255.0 * step(0.004, a), 0.0, 1.0); return half4(tint.rgb * a, a);
}"""

/** The capsule's own light, with the camera's round hole stretched into a pill. The numbers are the same as in [HALO], so both look like one set. */
internal const val KIN = """
uniform float2 mid; uniform float half_; uniform float r; uniform float hole; uniform float far; uniform float power; uniform float time; uniform float glit; uniform float grit; uniform float dp; uniform float spin; uniform float2 ball; uniform float cut; uniform float pale; /* Stardust takes over from the white glitter. */ uniform float hush; /* The same slow life as the horizon's. */ uniform float life; uniform float slow; layout(color) uniform half4 tint;
${MELT}float rnd(float2 v) { return fract(sin(dot(v, float2(127.1, 311.7))) * 43758.5453); }
float specks(float2 q, float len, float wide, float ring, float speed, float seed, float small) {
    float mean = r + 10.0 * dp; float bend = 1.0; float side = q.x; if (abs(q.x) > half_) { side = sign(q.x) * (half_ + atan(abs(q.x) - half_, max(abs(q.y), 0.001)) * mean); bend = (r + len) / mean; }
    side += (q.y > 0.0 ? 4096.0 : 0.0) * dp + spin * time * 9.0 * dp; float way = spin > 0.0 ? -1.0 : 1.0; float out1 = len / ring - way * time * speed; float2 cell = float2(floor(side / wide), floor(out1));
    float2 pick = float2(rnd(cell + seed), rnd(cell + seed + 17.0)); float on = step(1.0 - 0.75 * glit, rnd(cell + seed + 31.0));
    float2 v = abs(float2((side - (cell.x + 0.2 + 0.6 * pick.x) * wide) * bend, len - (cell.y + 0.2 + 0.6 * pick.y + way * time * speed) * ring)) / (dp * grit * small * (0.55 + 0.75 * rnd(cell + seed + 47.0)));
    float wink = pow(0.5 + 0.5 * sin(time * (1.6 + 2.6 * pick.y) + pick.x * 40.0), 5.0);
    float spot = exp(-dot(v, v) * 2.2); float ray = exp(-v.x * 7.0 - v.y * 1.1) + exp(-v.y * 7.0 - v.x * 1.1);
    return on * (spot * (0.18 + wink) + ray * 0.55 * wink * wink);
}
half4 main(float2 p) {
    float2 q = p - mid; float2 e = float2(max(abs(q.x) - half_, 0.0), q.y); float off = melt(q, half_, r, ball); if (cut > 0.5 && off < -0.5) return half4(0.0); float len = max(off, 0.0);
    float reach = far * (1.0 - 0.45 * smoothstep(0.0, 1.0, max(q.y, 0.0) / max(length(e), 0.001))); float at = q.x / (half_ + 1.0); reach *= 1.0 + life * (0.12 * sin(slow * 0.71) + 0.17 * sin(at * 2.6 + slow * 0.93) + 0.09 * sin(at * 4.9 - slow * 1.31)); float t = clamp(len / reach, 0.0, 1.0); float ease = 1.0 - t; ease = ease * ease * (3.0 - 2.0 * ease);
    float d = len / hole; float light = 0.74 * exp(-0.85 * d) * ease * power * (1.0 + life * (0.16 * sin(slow * 0.71 + 0.6) + 0.16 * sin(at * 1.9 - slow * 0.43))); // Starts soft: a hot edge would look like an outline.
    float3 c = mix(float3(tint.rgb), float3(1.0), 0.18 * exp(-3.0 * d) * min(power, 1.0));
    if (glit > 0.0) { float s = specks(q, len, 6.5 * dp, 7.0 * dp, 0.34, 3.0, 1.0) + specks(q, len, 3.4 * dp, 3.6 * dp, 0.42, 71.0, 0.6) + specks(q, len, 2.4 * dp, 2.4 * dp, 0.5, 143.0, 0.42) * 0.85;
        s *= (1.0 - hush) * smoothstep(0.0, 0.45, ease) * min(power * 1.25, 1.3); c = mix(c, mix(float3(1.0), float3(tint.rgb), mix(0.35, 0.95, pale) * rnd(float2(floor(q.x / (6.5 * dp)), 5.0))), clamp(s * 1.4, 0.0, 1.0)); light = max(light, min(s, 1.0)); }
    float grain = (fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 160.0; float a = clamp(light + grain * step(0.004, light), 0.0, 1.0); return half4(half3(c * a), half(a));
}"""

/** Skyline's light, and what the cards need to know about it while they divide out of the pill. */
internal object Sky { /** The glitter's time on the real pill. */ var time = 1f; /** How much of the light the cards draw themselves, so that it lies behind the liquid instead of on top of it. */ var veil = 0f
    /** Seconds on a clock that comes full circle without a jump. */ fun slow() = (SystemClock.uptimeMillis() % 628_318L) / 1000f }
internal class Dawn { private val ink = RuntimeShader(HORIZON); private val p = Paint(1)
    /** [x] and [y] are the middle of the pill, [wide] the screen's width. Nothing is drawn below [foot] or higher than [room] above the pill. */
    fun draw(g: Canvas, x: Float, y: Float, wide: Float, foot: Float, room: Float, d: Float, cap: CapLook, big: Float, beat: Float, open: Float, touch: Float, power: Float, glit: Float, grit: Float, time: Float, tint: Int, life: Float) {
        val far = min((21f + big * .38f) * (1 + .12f * open) * d * (1 + beat * .25f) * (1 + .16f * touch), room)
        // As wide as the screen allows, not as the pill is: the light fades out just before both sides.
        val flat = (wide / 2f * .94f * (.6f + .4f * (big / 45f).coerceAtMost(1.4f)) * (1 + .06f * open)).coerceAtMost(min(wide * .49f, 190f * d)) * (1 + beat * .06f) / far
        ink.setFloatUniform("mid", x, y); ink.setFloatUniform("far", far); ink.setFloatUniform("flat_", flat); ink.setFloatUniform("power", power * 1.5f * (1 + .45f * touch)); ink.setFloatUniform("time", time % 600f); ink.setFloatUniform("glit", glit); ink.setFloatUniform("grit", grit); ink.setFloatUniform("dp", d); ink.setFloatUniform("pale", 0f); ink.setFloatUniform("life", life); ink.setFloatUniform("slow", Sky.slow()); ink.setColorUniform("tint", tint)
        p.shader = ink; p.color = Color.BLACK; g.drawRect(max(0f, x - far * flat), max(0f, y - far * 1.45f), min(wide, x + far * flat), foot, p) }
}

/** Draws the pill. [fake] is a preview, which also moves while no music plays. */
class PillView(c: Context, private val k: NavLook, private val fake: Boolean = false) : View(c) {
    private val d = resources.displayMetrics.density; private val p = Paint(1); private val rim = Paint(1).apply { style = Paint.Style.STROKE }; private val shine = RuntimeShader(SHINE); private val kin by lazy { RuntimeShader(KIN) }; private val dawn by lazy { Dawn() }; private val cap = CapLook.get(c); private var beat = 0f; /** A call the capsule shows right now. The pill beats along. */ var call = Pulse.None; private var called = 0L; private val star = Path(); private val box = RectF()
    private val glide = Glide(); private val at = FloatArray(24); private val still = !ValueAnimator.areAnimatorsEnabled()
    /** Grows out of Android's pill, and gives a little when you touch it. Never smaller than Android's, which would show. */
    private var push = 0f; private var pushed = 0f
    private var style = k.drawn; private var was = ""; private var mix = 0f; private var until = 0L; private var last = 0L
    var saver = false; var music = false
    private val all = Extras.get(c); private val drift = Idle { !fake && all.rests }; /** The light lives a little longer than the glitter. Then it settles into its steady shape, and nothing is drawn any more. */ private val breath = Idle(15_000L, 1.2f, 4f) { !fake && all.rests }; private fun wake() { drift.wake(); breath.wake() }
    /** Lets the light and its glitter move again for a while. */ fun stir() { wake(); if (isAttachedToWindow) postInvalidateOnAnimation() }
    /** For a small preview: how far the pill sits above the bottom, and the widest it may be, in dp. 0 is like on the real screen. */ var lift = 0f; var narrow = 0f
    /** One timer for the next picture. Asking again replaces it, so they never add up. */ private val next = Runnable { invalidate() }; private fun later(ms: Long) { removeCallbacks(next); postDelayed(next, ms) }
    /** Something changed: draw until it has settled. */
    fun kick() { until = SystemClock.uptimeMillis() + 1500; wake(); postInvalidateOnAnimation() }
    /** 0 at its place, 1 gone with the app that a swipe carries away. */ private var trip = 0f; /** Where the app goes: up, or -1 and 1 to a side. */ var side = 0
    /** 0 is Android's own pill, 1 is ours. In between the real one turns into ours: first the color, then the size, then the light. */ private var form = if (fake) 1f else 0f
    private var moving: ValueAnimator? = null; var away = false; private set
    private var left = 0L; private val back = Runnable { come() }; private val calm = Runnable { requestedFrameRate = 60f }
    private fun go(from: Float, to: Float, long: Long, how: android.animation.TimeInterpolator, then: () -> Unit = {}, step: (Float) -> Unit) { moving?.cancel(); removeCallbacks(calm); requestedFrameRate = REQUESTED_FRAME_RATE_CATEGORY_HIGH; postDelayed(calm, long + 300)
        moving = ValueAnimator.ofFloat(from, to).apply { duration = long; interpolator = how; addUpdateListener { step(it.animatedValue as Float); kick() }
            addListener(object : android.animation.AnimatorListenerAdapter() { private var cut = false; override fun onAnimationCancel(a: android.animation.Animator) { cut = true }; override fun onAnimationEnd(a: android.animation.Animator) { if (!cut) then() } }); start() } }
    /** Turns Android's pill into ours, right where it is. */
    fun come() { removeCallbacks(back); away = false; if (still) { form = 1f; trip = 0f; invalidate(); return }; go(if (trip > 0) 0f else form, 1f, 460, android.view.animation.LinearInterpolator()) { trip = 0f; form = it } }
    /** Goes along with the app. If Android never says that the swipe is over, it comes back by itself. */
    fun leave() { if (still || away) return; away = true; left = SystemClock.uptimeMillis(); removeCallbacks(back); postDelayed(back, 1700); go(trip, 1f, 170, android.view.animation.AccelerateInterpolator(1.2f)) { trip = it } }
    /** The swipe is over. Android's pill needs a moment to fade in before it can turn into ours. */
    fun settle() { if (!away) return; removeCallbacks(back); postDelayed(back, (left + 380 - SystemClock.uptimeMillis()).coerceAtLeast(0)) }
    /** Turns back into Android's pill. */
    fun end(then: () -> Unit) { removeCallbacks(back); if (still || away) then() else go(form, 0f, 220, android.view.animation.LinearInterpolator(), then) { form = it } }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (!fake) come() }
    private fun part(a: Float, b: Float) = ((form - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    /** A finger is on the pill, so its direction counts. */ var held = false; set(v) { field = v; if (v) stir() }
    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; kick() }
    /** The notification cards are up, so the horizon opens wider under them. */ var spread = false; set(v) { if (field != v) { field = v; kick() } }
    fun tapped() { if (!still) { pushed = 26f; kick() } }

    override fun onDraw(g: Canvas) {
        val ms = SystemClock.uptimeMillis(); val dt = if (last == 0L) .016f else min((ms - last) / 1000f, .05f); last = ms; glide.tick(ms * 1_000_000)
        drift.tick(ms); breath.tick(ms); val t = if (still) 1f else drift.t
        if (!still) { var left = dt; while (left > 0) { val s = min(left, .006f); left -= s; pushed += (-push * 520f - pushed * 24f) * s; push += pushed * s } }
        if (style != k.drawn) { was = style; style = k.drawn; mix = if (still) 0f else 1f }; mix = max(0f, mix - dt * 3.4f)
        val low = k.below; val far = part(.25f, .8f); lit = part(.08f, .85f); val more = max(push, 0f)
        val w = (low.first + 1 + (glide.num("wide", k.width) - low.first - 1) * far + more * 9f).coerceAtLeast(low.first + 1).let { if (narrow > 0) min(it, narrow) else it } * d; val h = (low.second + 1 + (glide.num("thick", k.height) - low.second - 1) * far + more * 3f).coerceAtLeast(low.second + 1) * d
        val x = width / 2f; val y = height - (if (lift > 0) lift else low.third + glide.num("nudge", k.nudge.toFloat()) * far.coerceAtMost(1f)) * d; box.set(x - w / 2, y - h / 2, x + w / 2, y + h / 2)
        val seen = part(0f, .45f) * (1 - ((trip - .35f) / .65f).coerceIn(0f, 1f)); if (alpha != seen) alpha = seen
        if (trip > 0) { if (side == 0) g.translate(0f, -trip * 120 * d) else g.translate(side * trip * 210 * d, 0f); val small = if (side == 0) 1 - .4f * trip else 1f; g.scale(small, small, x, y) }
        // The old style fades out on top of the new one, so Android's pill never shows through.
        paint(g, style, t, dt); if (mix > 0 && was.isNotEmpty()) { val n = g.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (mix * 255).toInt()); paint(g, was, t, dt); g.restoreToCount(n) }
        if (still) return; val calm = saver && !fake; val playing = style == "music" && (fake || music || at.any { it > .01f }) || style == "capsule" && (music || beat > .01f || call != Pulse.None && cap.haloCalls)
        if (playing) wake()
        if (!fake) Sky.time = t
        // The light breathes on for a while after the glitter has gone to rest. It is so slow that a few pictures a second are enough.
        val breathes = k.alive && !breath.sleeps && !calm && style == "capsule" && cap.halo > 0 && cap.haloLevel > 0
        if (ms < until || mix > 0 || playing && !calm || Sky.veil > 0 && !fake) postInvalidateOnAnimation() else if (breathes && (drift.sleeps || cap.glitter == 0)) later(80) else if (!calm && !drift.sleeps && (style == "glitter" || style == "capsule" && cap.halo > 0 && cap.glitter > 0 || k.moves && (style == "grad" || style == "glow"))) later(33) else last = 0
    }
    private fun colors(): IntArray { val a = glide.color("one", k.one); val b = glide.color("two", k.two); return if (k.three == 0) intArrayOf(a, b) else intArrayOf(a, b, glide.color("three", k.three)) }
    private fun sweep(t: Float): Shader { val l = colors(); val s = LinearGradient(box.left, 0f, box.right, 0f, l, null, Shader.TileMode.MIRROR); if (k.moves && !(saver && !fake)) s.setLocalMatrix(Matrix().apply { setTranslate(box.width() * 2 * (t / 9f % 1f), 0f) }); return s }
    private fun bar(g: Canvas, color: Int = 0, s: Shader? = null) { p.shader = s; p.color = if (s != null) Color.BLACK else color; g.drawRoundRect(box, box.height() / 2, box.height() / 2, p); p.shader = null; edge(g) }
    private fun edge(g: Canvas) { if (k.rim) { rim.strokeWidth = .75f * d; rim.color = 0x59000000; val i = rim.strokeWidth / 2; g.drawRoundRect(box.left + i, box.top + i, box.right - i, box.bottom - i, box.height() / 2, box.height() / 2, rim) } }
    /** How much of the light is there yet. */ private var lit = 1f
    private fun light(g: Canvas, color: Int, reach: Float, full: Float) { val power = full * lit; if (power <= 0) return
        shine.setFloatUniform("mid", box.centerX(), box.centerY()); shine.setFloatUniform("half_", box.width() / 2 - box.height() / 2); shine.setFloatUniform("r", box.height() / 2); shine.setFloatUniform("far", reach * d); shine.setFloatUniform("power", power); shine.setColorUniform("tint", color)
        p.shader = shine; p.color = Color.BLACK; g.drawRect(box.left - 46 * d, max(0f, box.top - 62 * d), box.right + 46 * d, height.toFloat(), p); p.shader = null }
    private fun paint(g: Canvas, style: String, t: Float, dt: Float) { val one = glide.color("one", k.one); val strong = glide.num("power", k.power.toFloat()).coerceIn(0f, 100f) / 100f
        when (style) {
            "grad" -> bar(g, s = sweep(t))
            "capsule" -> { val c = glide.color("kin", k.capLight); val body = glide.color("body", k.capBody); val rings = call != Pulse.None && cap.haloCalls; val big = glide.num("big", cap.halo.toFloat()).coerceAtLeast(0f)
                if (!rings) called = 0L else if (called == 0L) called = last; val to = if (rings) call.at((last - called) / 1000f) else if (music && cap.haloBeats) max(Sound.level(0), Sound.level(1) * .7f) else 0f
                beat += (to - beat) * (1 - exp(-dt * if (to > beat) 34f else 7f)); val follow = rings || music && cap.haloBeats
                val wide = glide.num("horizon", if (k.horizon) 1f else 0f).coerceIn(0f, 1f); val level = glide.num("level", cap.haloLevel.toFloat()) / 100f * (big / 3f).coerceIn(0f, 1f) * (if (follow) .75f + .6f * beat else 1f) * lit; val glit = glide.num("glit", cap.glitter.toFloat()).coerceIn(0f, 100f) / 100f * lit; val grit = glide.num("grit", cap.glitterSize.toFloat()).coerceAtLeast(1f) / 100f
                val open = glide.num("spread", if (spread) 1f else 0f).coerceIn(0f, 1.3f)
                val touch = max(push, 0f).coerceAtMost(1.2f); val life = if (k.alive && !still && !(saver && !fake)) breath.lively else 0f
                // In a preview it ends before the picture does.
                if (big > .05f && wide > .01f) dawn.draw(g, box.centerX(), box.centerY(), width.toFloat(), height.toFloat(), if (fake) height - box.centerY() else 1e5f, d, cap, big, beat, open, touch, level * wide * if (fake) 1f else 1 - Sky.veil, glit * wide * if (fake) 1f else 1 - Sky.veil, grit, if (still) 1f else t, c, life)
                if (big > .05f && wide < .99f) { kin.setFloatUniform("mid", box.centerX(), box.centerY()); kin.setFloatUniform("half_", box.width() / 2 - box.height() / 2); kin.setFloatUniform("r", box.height() / 2); kin.setFloatUniform("hole", 9f * d); kin.setFloatUniform("far", (10f + big * .34f) * d * (1 + beat * .25f))
                    kin.setFloatUniform("power", level * (1 - wide) * (1 + .45f * touch) * if (fake) 1f else 1 - Sky.veil); kin.setFloatUniform("life", life); kin.setFloatUniform("slow", Sky.slow()); kin.setFloatUniform("time", if (still) 1f else t % 600f); kin.setFloatUniform("glit", glit)
                    kin.setFloatUniform("grit", grit); kin.setFloatUniform("dp", d); kin.setFloatUniform("spin", if (cap.haloStyle == "hole") cap.holeSpin / 100f else 0f); kin.setColorUniform("tint", c); kin.setFloatUniform("pale", if (bright(body)) 1f else 0f)
                    p.shader = kin; p.color = Color.BLACK; g.drawRect(box.left - 46 * d, max(0f, box.top - 62 * d), box.right + 46 * d, height.toFloat(), p); p.shader = null }
                p.color = body; g.drawRoundRect(box, box.height() / 2, box.height() / 2, p); val i = .5f * d; rim.strokeWidth = d; /* No line around it, so it is one body with what grows out of it. Only without any light, a faint gray keeps it visible on black. */ if (big <= .05f) { rim.color = androidx.core.graphics.ColorUtils.setAlphaComponent(if (bright(body)) Color.BLACK else Color.WHITE, (46 * lit).toInt()); g.drawRoundRect(box.left + i, box.top + i, box.right - i, box.bottom - i, box.height() / 2, box.height() / 2, rim) } }
            "glow" -> { light(g, one, 12f + 22f * strong, (.35f + .75f * strong) * if (k.moves && !(saver && !fake)) .8f + .2f * sin(t * 1.4f) else 1f); bar(g, one) }
            "glitter" -> { light(g, one, 20f, .35f * strong); bar(g, one); specks(g, t, one, strong) }
            "music" -> { val l = sweep(t); val n = at.size; val step = (box.width() - box.height()) / n; var any = 0f
                repeat(n) { i -> val f = i * 3f / (n - 1); val b = min(f.toInt(), 2); fun lv(j: Int) = if (fake) .45f + .35f * sin(t * (2.2f + j) + j * 2) else if (music) Sound.level(j) else 0f
                    // Bass on the left, highs on the right, and lower at both ends so it stays one shape.
                    val goal = ((lv(b) + (lv(b + 1) - lv(b)) * (f - b)) * (.7f + .3f * sin(i * 2.4f + t * 5f)) * sqrt(sin(PI.toFloat() * (i + .5f) / n)) * (.5f + strong)).coerceIn(0f, 1f); at[i] += (goal - at[i]) * (1 - exp(-dt * if (goal > at[i]) 26f else 9f)); any = max(any, at[i]) }
                if (any > .01f) { p.shader = l; p.color = Color.BLACK; repeat(n) { i -> val r = step * .34f; val m = box.left + box.height() / 2 + (i + .5f) * step; g.drawRoundRect(m - r, box.centerY() - box.height() / 2 - at[i] * 26 * d, m + r, box.centerY(), r, r, p) }; p.shader = null }
                bar(g, s = l) }
            "battery" -> { val (now, plugged) = if (fake) 72 to false else k.battery; val full = glide.num("charge", now.toFloat()).coerceIn(0f, 100f) / 100f; val c = if (now <= 15 && !plugged) 0xFFE5484D.toInt() else one
                bar(g, mixed(c, 0xFF8A9692.toInt(), .78f)); g.save(); g.clipRect(box.left, box.top, box.left + max(box.width() * full, box.height()), box.bottom); p.color = glide.color("fill", c); g.drawRoundRect(box, box.height() / 2, box.height() / 2, p); g.restore(); edge(g) }
            else -> bar(g, one)
        } }
    private fun mixed(a: Int, b: Int, f: Float) = androidx.core.graphics.ColorUtils.blendARGB(a, b, f)
    private fun roll(i: Int, n: Int) = (sin(i * 127.1f + n * 311.7f) * 43758.547f).let { it - floor(it) }
    /** Each speck is born at the pill, drifts up and twinkles away. */
    private fun specks(g: Canvas, t: Float, one: Int, strong: Float) { val two = glide.color("two", k.two)
        repeat((10 + 38 * strong).toInt()) { i -> val life = 1.8f + 2.4f * roll(i, 1); val run = t / life + roll(i, 2); val n = floor(run).toInt() % 997; val f = run - floor(run)
            val x = box.left - 9 * d + (box.width() + 18 * d) * roll(i, n + 3); val y = box.top - (1 + (4 + 24 * roll(i, n + 5).pow(2)) * (.35f + .65f * f)) * d; val shown = sin(PI.toFloat() * f) * (.55f + .45f * sin(t * (5 + 5 * roll(i, 7)) + i))
            p.color = when (i % 3) { 0 -> Color.WHITE; 1 -> mixed(one, Color.WHITE, .35f); else -> two }; p.alpha = (255 * shown.coerceIn(0f, 1f) * lit).toInt(); val r = (.5f + 1.1f * roll(i, n + 9)) * d
            if (i % 5 == 0) { val s = r * 2.6f; star.rewind(); star.moveTo(x, y - s); star.quadTo(x, y, x + s, y); star.quadTo(x, y, x, y + s); star.quadTo(x, y, x - s, y); star.quadTo(x, y, x, y - s); g.drawPath(star, p) } else g.drawCircle(x, y, r * .8f, p) }
        p.alpha = 255 }
}

/** Puts the pill over Android's own one. The picture lets every touch through. A second, unseen window takes taps only while one of them does something, and Android takes its swipes back from it. */
internal class NavPill(private val s: AccessibilityService, private val run: (String) -> Unit) {
    private val k = NavLook.get(s); private val wm = s.getSystemService(WindowManager::class.java); private val d = s.resources.displayMetrics.density
    private var pill: PillView? = null; private var touch: View? = null; private var music = false; private var saver = false; private var call = Pulse.None
    private val foot = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
    fun draw(show: Boolean) {
        if (!show || !k.gestures) { stop(); return }
        val w = s.resources.displayMetrics.widthPixels; val h = (200 * d).toInt(); val v = pill
        if (k.quiet) { pill = null; v?.end { v.post { runCatching { wm.removeViewImmediate(v) } } } }
        else if (v == null) PillView(s, k).also { n -> n.music = music; n.saver = saver; n.call = call; n.requestedFrameRate = 60f; runCatching { float(s, n, w, h, foot, 0, 0, false, "navigation pill"); pill = n }.onFailure { Link.log("no pill: $it") } }
        else { val lp = v.layoutParams as WindowManager.LayoutParams; if (lp.width != w) { lp.width = w; runCatching { wm.updateViewLayout(v, lp) } }; v.kick() }
        val wants = listOf("tap", "hold", "twice").any { k.act(it) != "none" }; val tw = ((k.width + 24) * d).toInt(); val th = (k.below.third * 2 * d).toInt(); val old = touch
        if (!wants) { old?.let { runCatching { wm.removeViewImmediate(it) } }; touch = null }
        else if (old == null) Spot().also { n -> apart = false; runCatching { float(s, n, tw, th, foot, 0, 0, true, "navigation pill touch"); touch = n }.onFailure { Link.log("no pill touch: $it") } }
        else (old.layoutParams as WindowManager.LayoutParams).let { lp -> if (lp.width != tw || lp.height != th) { lp.width = tw; lp.height = th; runCatching { wm.updateViewLayout(old, lp) } } }
    }
    fun now(music: Boolean, saver: Boolean, call: Pulse) { this.music = music; this.saver = saver; this.call = call; pill?.let { it.music = music; it.saver = saver; it.call = call; it.kick() } }
    /** A swipe carries Android's pill away together with the app, so ours goes too. The touch knows the direction, the launcher only that something moves, and either can be first. */
    fun swiped(way: Int? = null) { val v = pill ?: return; if (way != null) v.side = way else if (!v.held && !v.away) v.side = 0; v.leave() }
    private var apart = false
    /** Lets every touch through to what lies below, such as the notification panel. */
    fun aside(v: Boolean) { if (apart == v) return; apart = v; val t = touch ?: return; val lp = t.layoutParams as WindowManager.LayoutParams; lp.flags = if (v) lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv(); runCatching { wm.updateViewLayout(t, lp) } }
    /** Something happened, so the glitter moves again for a while. */ fun stir() { pill?.stir() }
    /** Some screen has settled in front, so Android's pill is back at its place. */
    fun settled() { pill?.settle() }
    /** True while the home screen is in front. There Android's pill stays where it is. */ var atHome = { false }
    /** Whether a full screen app has sent Android's own pill away. Windows above the navigation bar are never told, so someone has to ask. */
    fun covered() = runCatching { !wm.maximumWindowMetrics.windowInsets.isVisible(android.view.WindowInsets.Type.navigationBars()) }.getOrDefault(false)
    /** Back on top, after another window of ours came up at the bottom. Same view, so it keeps its shape. */
    /** Opens the horizon wider while the cards are up. */ fun spread(v: Boolean) { pill?.spread = v }
    fun lift() { val v = pill ?: return; val lp = v.layoutParams; runCatching { wm.removeViewImmediate(v); wm.addView(v, lp) }.onFailure { Link.log("no pill: $it"); pill = null } }
    fun stop(now: Boolean = false) { touch?.let { runCatching { wm.removeViewImmediate(it) } }; touch = null; val v = pill ?: return; pill = null
        fun gone() { runCatching { wm.removeViewImmediate(v) } }; if (now) gone() else v.end { v.post { gone() } } }

    private inner class Spot : View(s) {
        private var fromX = 0f; private var fromY = 0f
        private val taps = GestureDetector(s, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onLongPress(e: MotionEvent) = go("hold")
            // Waits for a second tap only when that one does something.
            override fun onSingleTapUp(e: MotionEvent): Boolean { if (k.act("twice") == "none") go("tap"); return true }
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean { if (k.act("twice") != "none") go("tap"); return true }
            override fun onDoubleTap(e: MotionEvent): Boolean { go("twice"); return true }
        })
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        private fun go(key: String) { val id = k.act(key); if (id == "none") return; pill?.tapped(); Buzz.play(s, k.buzz); Link.log("pill $key"); run(id) }
        override fun onDraw(c: Canvas) = c.drawColor(0x01000000)
        @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { taps.onTouchEvent(e); when (e.actionMasked) { MotionEvent.ACTION_DOWN -> { fromX = e.rawX; fromY = e.rawY; pill?.held = true }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_CANCEL -> { val x = e.rawX - fromX; val way = if (kotlin.math.abs(x) > kotlin.math.abs(e.rawY - fromY)) (if (x > 0) 1 else -1) else 0; if (e.actionMasked == MotionEvent.ACTION_CANCEL) { if (!atHome()) swiped(way); pill?.held = false } else pill?.side = way }
            // Android takes every swipe up over an app or the home screen, which arrives here as a cancel. One that ends here started over the open notification panel, so it is meant to close that.
            MotionEvent.ACTION_UP -> { pill?.held = false; val up = fromY - e.rawY; if (up > 32 * resources.displayMetrics.density && up > kotlin.math.abs(e.rawX - fromX)) s.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE) } }; return true }
    }
}

@Composable fun NavPillScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val c = LocalContext.current; val k = NavLook.get(c); val x = Extras.get(c)
    LaunchedEffect(Unit) { k.measure(c) }
    val app = LookChoice.get(c); PXLnationTheme(app, dark = !bright(CapLook.get(c).backColor(c, null))) { val own = androidx.compose.material3.MaterialTheme.colorScheme.primary; SideEffect { own.toArgb().let { if (k.tint != it) k.tint = it } } }
    val tabs = rememberTabs("Look", "Touch", "When")
    Page("Skyline", back, Modifier.growsFrom(route), flip = main(k.on, "navpill", open) { k.on = it }, sub = "Navigation pill", tabs = tabs, group = k.look, pin = {
        // Half on a dark and half on a light screen, because the pill can't know what is behind it.
        val state = listOf(k.alive, k.glow, k.style, k.one, k.two, k.three, k.wide, k.thick, k.power, k.moves, k.rim, k.follows, k.match, k.nudge, k.below); val low = !LocalRoomy.current
        Row(Modifier.rise(0).fillMaxWidth().height(sized(96.dp, 120.dp)).clip(RoundedCornerShape(30.dp)).border(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(30.dp)).semantics { contentDescription = "Preview on a dark and a light screen" }) { listOf(0xFF0B1614, 0xFFEFF5F0).forEach { Box(Modifier.weight(1f).fillMaxHeight().background(androidx.compose.ui.graphics.Color(it))) } }
        if (k.quiet) Box(Modifier.fillMaxWidth().height(sized(96.dp, 120.dp)), androidx.compose.ui.Alignment.Center) { Row(Modifier.size(k.below.first.dp, k.below.second.dp).clip(androidx.compose.foundation.shape.CircleShape)) { listOf(0xFFF2F2F2, 0xFF1C1C1C).forEach { Box(Modifier.weight(1f).fillMaxHeight().background(androidx.compose.ui.graphics.Color(it))) } } }
        else AndroidView({ PillView(it, k, true).apply { lift = if (low) 46f else 58f } }, Modifier.fillMaxWidth().height(sized(96.dp, 120.dp))) { v -> state.size; v.kick() } }) {
        if (tabs.on("Look")) { item { Column(Modifier.padding(top = 4.dp)) { Toggle(0, 1, "Show a look", if (k.quiet) "Touch only. Android's own pill stays as it is" else "Your own look for the pill", Icons.drop, !k.quiet) { k.quiet = !it } } }
        if (k.quiet) item { Note("Skyline draws nothing now. What you chose under Touch still works.", whole = true) } else {
        if (!k.gestures) item { Note("Your phone uses three buttons, which have no pill. Switch to Gesture navigation in Android's settings to use this.", whole = true) }
        item { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Toggle(0, if (k.match) 2 else 1, "Match Event Horizon", if (k.match) "Same color, light and glitter" else "Off, so the pill has its own look", Icons.heart, k.match) { k.match = it }
            if (k.match) Pick(1, 2, "Change the look", "Changes Event Horizon and Skyline together", Icons.drop) { open("cap/look") } } }
        if (k.match) item { Column { Heading("Glow"); Choices(listOf("ring" to "Around the pill", "horizon" to "Horizon"), k.glow) { k.glow = it }; Note(if (k.glow == "horizon") "Wide and low, with glitter rising out of it. Constellation's cards get the same light." else "Close to the pill, the same as around the camera.", whole = true); Spacer(Modifier.height(8.dp)); Toggle(0, 1, "Living light", "Breathes and drifts when you touch it, unlock or go home, then settles to save battery", Icons.loop, k.alive) { k.alive = it } } }
        if (k.match) item { Column { Heading("Background"); Choices(listOf("same" to "Same as Event Horizon", "black" to "Black", "white" to "White"), k.back) { k.back = it } } }
        if (!k.match) item { Column { Heading("Style"); Choices(NavStyles, k.style) { k.style = it } } }
        if (k.drawn == "music" && !Capsule.get(c).hears) item { androidx.compose.material3.Button({ open("capsetup/card") }, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = tall(64.dp)), shapes = androidx.compose.material3.ButtonDefaults.shapes()) { androidx.compose.material3.Text("Allow notification access", style = androidx.compose.material3.MaterialTheme.typography.titleMedium) }; Note("That is how it knows a song is playing. Until then it stays a plain pill.", whole = true) }
        if (k.drawn == "music" && Link.helper == null) item { Note("Music needs the helper to hear how loud it is. Until then it stays a plain pill.", whole = true) }
        val pair = !k.match && (k.style == "grad" || k.style == "music")
        if (!k.match) item { ColorPick(if (pair) "First color" else "Color", k.one, null) { k.one = it } }
        if (pair || k.drawn == "glitter") item { ColorPick(if (pair) "Second color" else "Glitter color", k.two, null) { k.two = it } }
        if (pair) item { ColorPick("Third color", k.three, "No third color") { k.three = it } }
        item { Sliders { Amount("Width", k.wide, 110..260, "${k.wide}") { k.wide = it }; Amount("Thickness", k.thick, 5..14, "${k.thick}") { k.thick = it }; Amount("Up or down", k.nudge, -8..8, if (k.nudge == 0) "Centered" else if (k.nudge > 0) "${k.nudge} up" else "${-k.nudge} down") { k.nudge = it }
            if (k.drawn in listOf("glow", "glitter", "music")) Amount(when (k.style) { "glow" -> "Glow"; "glitter" -> "Glitter"; else -> "How strongly it moves" }, k.power, 10..100, "${k.power}%") { k.power = it } } }
        item { Note("It can't be smaller than Android's own pill, which stays underneath. Move it only if you can see Android's pill beside it.") }
        if (!k.match) item { Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(3.dp)) { val flows = pair || k.drawn == "glow"
            if (flows) Toggle(0, 2, if (k.style == "glow") "Breathe slowly" else "Colors drift slowly", "Uses a little more battery", Icons.loop, k.moves) { k.moves = it }
            Toggle(if (flows) 1 else 0, if (flows) 2 else 1, "Thin outline", "Easier to see on a similar color", Icons.pill, k.rim) { k.rim = it } } }
        looks(k.look) } }
        if (tabs.on("Touch")) {
        item { Column(Modifier.padding(top = 4.dp)) { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Pick(0, 3, "Tap", actName(c, k.act("tap")), Icons.pill) { open("act/nav.tap") }; Pick(1, 3, "Double tap", actName(c, k.act("twice")), Icons.pill) { open("act/nav.twice") }
            Pick(2, 3, "Press and hold", if (k.act("hold") == "none") "Left to Android" else actName(c, k.act("hold")), Icons.lock) { open("act/nav.hold") } }
            Note("Swipes still belong to Android. If Circle to Search opens when you press and hold, leave that one to Android.") } }
        item { VibePick("Vibration", k.buzz) { k.buzz = it } }
        }
        if (tabs.on("When")) {
        item { Column(Modifier.padding(top = 4.dp)) { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Toggle(0, 2, "Hide in full screen", "Leaves together with Android's pill", Icons.play, k.full) { k.full = it }; Toggle(1, 2, "On the lock screen", "", Icons.lock, k.lock) { k.lock = it } } } }
        item { RestRow("Skyline and Orbit") }
        item { Note("In Battery Saver and while the screen is off, everything rests.") }
        ours("Only touches on the pill, the battery level, and how loud your music is if the pill moves with it. It can't read your screen.") }
    } }
