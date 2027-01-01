/*
 * The touch strips come from Edge Action (https://github.com/sudoflash01/EdgeVolume), Copyright (C) sudoflash01, GPLv3 (EdgeService.kt).
 * The volume button handling comes from Essentials (https://github.com/sameerasw/essentials), Copyright (c) 2026 sameerasw.com, MIT
 * (ButtonRemapHandler.kt and VolumeStepsHandler.kt). See BORROWED.md.
 * Changed 2026-12-29: one strip per side, buttons left alone during calls, alarms and while a camera is open. The edge light is our own drawing.
 */
package com.glintwork.app

import android.accessibilityservice.AccessibilityService
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.*
import android.view.WindowManager.LayoutParams as LP
import android.view.animation.OvershootInterpolator
import kotlin.math.*

/** The strips along the sides of the screen. */
/** The same lens as on the capsule, only stronger, because a strip is thin. */
private const val BOW = """
uniform shader content; uniform float2 at; uniform float on; uniform float r; uniform float force;
half4 main(float2 p) { float2 v = p - at; float f = length(v); return content.eval(p - v * (force * on * exp(-f * f / (r * r)))); }"""

class Strips(private val s: AccessibilityService, private val doer: Doer) {
    private val wm = s.getSystemService(WindowManager::class.java); private val audio = s.getSystemService(AudioManager::class.java)
    private val all = Extras.get(s); private val views = mutableMapOf<String, Strip>(); private val level = LevelShow(s)
    private val d = s.resources.displayMetrics.density
    /** In Battery Saver nothing moves. */ var calm = false
    fun draw(show: Boolean) = listOf(all.left, all.right).forEach { side ->
        val old = views[side.id]
        if (!show || !side.on) { if (old != null) { old.shimmer?.let { runCatching { wm.removeViewImmediate(it) } }; runCatching { wm.removeViewImmediate(old) }; views -= side.id; level.drop() }; return@forEach }
        val screen = wm.maximumWindowMetrics.bounds.height(); val h = (side.tall * d).toInt()
        val lp = LP((all.touchWide.coerceIn(12, 48) * d).toInt(), h, LP.TYPE_ACCESSIBILITY_OVERLAY, LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCH_MODAL or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or if (side.id == "right") Gravity.RIGHT else Gravity.LEFT; y = (screen * side.place / 1000f - h / 2f).toInt().coerceIn(0, screen - h); title = "PXLnation ${side.id} edge"; fitInsetsTypes = 0; layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        if (old != null) { old.backs(); old.invalidate(); runCatching { wm.updateViewLayout(old, lp) } }
        else Strip(side).let { v -> runCatching { wm.addView(v, lp); views[side.id] = v }.onFailure { Link.log("no edge strip: $it") } }
        // What you see has a window of its own that lets every touch through, so light and lens have room and never get in the way.
        val strip = views[side.id] ?: return@forEach; val room = (48 * d).toInt(); val now = strip.shimmer
        if (now != null) { val p = now.layoutParams as LP; p.y = lp.y - room; p.height = h + 2 * room; runCatching { wm.updateViewLayout(now, p) }; now.invalidate() }
        else Shimmer(side).let { v -> runCatching { float(s, v, (72 * d).toInt(), h + 2 * room, lp.gravity, 0, lp.y - room, false, "${side.id} edge picture"); strip.shimmer = v }.onFailure { Link.log("no strip picture: $it") } }
    }

    /** Shows the lens on the strips without a finger. */
    fun demo(on: Boolean) = views.values.forEach { it.demo(on) }

    /** What you see of a strip: its line, with the light and glitter of the capsule and the navigation pill around it. */
    private inner class Shimmer(val side: Extras.Side) : View(s) {
        private val shade = android.graphics.RuntimeShader(KIN); private val paint = Paint(Paint.ANTI_ALIAS_FLAG); private val nav = NavLook.get(s); private val cap = CapLook.get(s); private val hole = Path(); var wide = 0f
        private val lens = android.graphics.RuntimeShader(BOW); private val hue get() = if (all.stripMatch) nav.hue else all.stripColor
        /** Where your finger is, in this window. */ var finger = 0f
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; requestedFrameRate = 30f }
        fun grown(to: Float) { if ((to > .01f) != (wide > .01f)) requestedFrameRate = if (to > .01f) REQUESTED_FRAME_RATE_CATEGORY_HIGH else 30f; wide = to; bow(); invalidate() }
        /** How thick the line is now, and how far its middle is from the edge of the screen. With the lens it steps inward, so it can bulge to both sides. */
        private fun thick() = (all.thick + (if (all.stripLens) 4 else 9) * wide).coerceAtMost(all.touchWide - 4f) * d
        private fun inward() = 3 * d + thick() / 2 + if (all.stripLens) (bulge() - thick() / 2 + 2 * d).coerceAtLeast(8 * d) * wide.coerceAtLeast(0f) else 0f
        /** Slider 75 pulls as hard as the first version did. Past .85 in total the picture would fold over itself. */
        private val force get() = .2f + .56f * all.lensForce.coerceIn(0, 100) / 100f
        /** How far the bulge reaches from the middle of the strip, so it always has room before the edge of the screen. */
        private fun bulge(): Float { var x = thick() / 2; repeat(12) { x = thick() / 2 / (1 - force * kotlin.math.exp(-(x / (52 * d)) * (x / (52 * d)))) }; return x }
        /** Centered on the strip itself, so it bulges evenly around your finger, like on the capsule. */
        fun bow() { val on = if (all.stripLens) wide.coerceIn(0f, 1.15f) else 0f
            if (on < .01f) setRenderEffect(null) else { lens.setFloatUniform("at", if (side.id == "right") width - inward() else inward(), finger); lens.setFloatUniform("on", on); lens.setFloatUniform("r", 52 * d); lens.setFloatUniform("force", force); setRenderEffect(android.graphics.RenderEffect.createRuntimeShaderEffect(lens, "content")) } }
        override fun onDraw(c: Canvas) { if (!all.seen && wide < .05f) return
            val right = side.id == "right"; val w = thick(); val gap = inward(); val long = (side.tall - 20) * d; val x = if (right) width - gap else gap; val y = height / 2f
            val base = if (all.seen) all.stripAlpha * 2.55f else 0f; val seen = (base + (255 - base) * wide).toInt().coerceIn(0, 255)
            if (all.stripSparkle) { shade.setFloatUniform("mid", 0f, 0f); shade.setFloatUniform("half_", ((long - w) / 2).coerceAtLeast(0f)); shade.setFloatUniform("r", w / 2); shade.setFloatUniform("hole", 9f * d); shade.setFloatUniform("far", (10f + cap.halo * .34f).coerceIn(16f, 44f) * d)
                shade.setFloatUniform("power", (cap.haloLevel / 100f).coerceIn(.3f, 1f) * .75f * (.5f + .5f * seen / 255f)); shade.setFloatUniform("time", android.os.SystemClock.uptimeMillis() % 600_000 / 1000f); shade.setFloatUniform("glit", (if (cap.glitter > 0) cap.glitter else 60) / 100f)
                shade.setFloatUniform("grit", cap.glitterSize.coerceAtLeast(1) / 100f); shade.setFloatUniform("dp", d); shade.setFloatUniform("spin", if (cap.haloStyle == "hole") cap.holeSpin / 100f else 0f); shade.setColorUniform("tint", hue)
                paint.shader = shade; c.save(); c.translate(x, y); c.rotate(if (right) -90f else 90f)
                // Up is toward the middle of the screen now. The strip itself stays free, so nothing shines through it.
                hole.rewind(); hole.addRoundRect(-long / 2 + d / 2, -w / 2 + d / 2, long / 2 - d / 2, w / 2 - d / 2, w / 2, w / 2, Path.Direction.CW); c.clipOutPath(hole)
                c.drawRect(-height / 2f, -width.toFloat(), height / 2f, gap, paint); c.restore(); paint.shader = null }
            val box = RectF(x - w / 2, y - long / 2, x + w / 2, y + long / 2); fun faded(color: Int, part: Float) = (color and 0xFFFFFF) or ((seen * part).toInt().coerceIn(0, 255) shl 24)
            if (!all.stripMatch) { paint.color = faded(hue, 1f); c.drawRoundRect(box, w / 2, w / 2, paint) }
            else { paint.color = faded(nav.body, 1f); if (!all.stripSparkle) paint.setShadowLayer(5 * d, 0f, 0f, faded(hue, .9f)); c.drawRoundRect(box, w / 2, w / 2, paint); paint.clearShadowLayer()
                paint.style = Paint.Style.STROKE; paint.strokeWidth = d; paint.color = faded(hue, .85f); box.inset(d / 2, d / 2); c.drawRoundRect(box, w / 2, w / 2, paint); paint.style = Paint.Style.FILL }
            if (all.stripSparkle && !calm && ValueAnimator.areAnimatorsEnabled()) postInvalidateDelayed(33) }
    }

    private inner class Strip(val side: Extras.Side) : View(s) {
        private val nav = NavLook.get(s); private val hue get() = if (all.stripMatch) nav.hue else all.stripColor
        val right = side.id == "right"; val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var wide = 0f; var grow: ValueAnimator? = null; var shimmer: Shimmer? = null
        var x0 = 0f; var y0 = 0f; var mode = 0; var from = 0; var last = -1
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        /** Whether holding the strip does it. Then Android's own back stays, with its arrow and preview. */ private val holds get() = all.stripBy == "hold"
        fun backs() { systemGestureExclusionRects = if (holds) emptyList() else listOf(Rect(0, 0, width, height)) }
        override fun onLayout(c: Boolean, l: Int, t: Int, r: Int, b: Int) = backs()
        override fun onDraw(c: Canvas) {
            // Android ignores a fully empty window, so it draws a trace.
            c.drawColor(0x01000000) }
        private fun grow(to: Float) { grow?.cancel(); grow = ValueAnimator.ofFloat(wide, to).apply { duration = if (to > 0) 180 else 380; interpolator = OvershootInterpolator(if (to > 0) 1.5f else 2.5f); addUpdateListener { wide = (it.animatedValue as Float).coerceAtLeast(0f); shimmer?.grown(wide) }; start() } }
        private var shown = false
        fun demo(on: Boolean) { if (on && shown) { shimmer?.grown(wide); return }; if (on == shown || on && wide > .01f) return; shown = on; shimmer?.let { it.finger = it.height / 2f }; grow(if (on) 1f else 0f) }
        private var tapped = 0L; private val bright = Bright; private var light0 = 0f
        private val hold = Runnable { if (mode == 0) { mode = 3; if (holds) grow(1f); did(); doer.run(if (holds) side.act else side.extra("hold")) } }
        private fun did() = Buzz.play(s, all.stripBuzz)
        private fun tick() { if (all.stripBuzz > 0) performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK) }
        override fun onTouchEvent(e: MotionEvent): Boolean {
            shown = false; shimmer?.let { it.finger = e.y + 48 * d; if (wide > .01f) it.bow() }
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; mode = 0; from = audio.getStreamVolume(AudioManager.STREAM_MUSIC); last = from; if (side.to == "bright") light0 = bright.now(s); if (holds) postDelayed(hold, HOLD) else { grow(1f); if (side.extra("hold") != "none") postDelayed(hold, 450) } }
                MotionEvent.ACTION_MOVE -> {
                    val inward = if (right) x0 - e.rawX else e.rawX - x0; val up = y0 - e.rawY
                    if (abs(inward) > 10 * d || abs(up) > 10 * d) removeCallbacks(hold)
                    if (mode == 0 && !holds && inward > all.reach * d && inward > abs(up)) { mode = 1; did(); doer.run(side.act) }
                    else if (mode == 0 && side.to == "acts" && abs(up) > 40 * d && abs(up) > abs(inward)) { mode = 3; did(); doer.run(side.extra(if (up > 0) "up" else "down")) }
                    else if (mode == 0 && (side.to == "volume" || side.to == "bright") && abs(up) > 14 * d && abs(up) > abs(inward)) { mode = 2; if (holds) grow(1f); tick(); if (side.to == "bright" && Link.helper == null) Link.log("brightness needs the helper") }
                    // 260 dp of finger movement covers the whole range.
                    if (mode == 2 && side.to == "bright") { val to = (light0 + up / (260 * d)).coerceIn(0f, 1f); val step = (to * 20).roundToInt(); if (step != last) { last = step; tick() }; if (Link.helper != null) { bright.set(to); val at = IntArray(2); getLocationOnScreen(at); level.show(to, right, at[1] + height / 2, hue) } }
                    else if (mode == 2) {
                        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1); val to = (from + (up / (260 * d / max)).roundToInt()).coerceIn(0, max)
                        if (to != last) { last = to; tick(); runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, to, AudioManager.FLAG_SHOW_UI) } }
                    }
                }
                MotionEvent.ACTION_UP -> { removeCallbacks(hold); grow(0f); level.leave()
                    if (mode == 0) { if (e.eventTime - tapped < 320) { tapped = 0; if (side.extra("twice") != "none") { did(); doer.run(side.extra("twice")) } } else tapped = e.eventTime } }
                MotionEvent.ACTION_CANCEL -> { removeCallbacks(hold); grow(0f); level.leave() }
            }
            return true
        }
    }
}

/** Android waits a quarter of a second for its back swipe. After that the touch is ours. */ private const val HOLD = 320L

/** How the edge light looks. Sizes are in dp. */
class GlowLook(val g: Group, runs: Boolean) {
    var move by g.keep("move", if (runs) "run" else "breathe"); var color by g.keep("color", 0); var second by g.keep("second", 0)
    var wide by g.keep("wide", 4); var soft by g.keep("soft", 50); var speed by g.keep("speed", 100); var level by g.keep("level", 100)
    var long by g.keep("long", 50); var times by g.keep("times", 1); var where by g.keep("where", "all"); var inset by g.keep("inset", 0); var round by g.keep("round", 0)
    /** What the light looks like as it spreads inward: plain, sparkle, soft, prism, waves, or a plain line. */
    var kind by g.keep("kind", "plain"); var deep by g.keep("deep", 60); var much by g.keep("much", 60); var grain by g.keep("grain", 15)
    /** One round never gets shorter than half a second, so nothing flashes more than twice a second. */
    val round1 get() = (when (move) { "run" -> 3000; "breathe" -> 3200; "pulse" -> 1100; "comet" -> 2400; else -> 1500 } * 100L / speed.coerceIn(50, 200)).coerceAtLeast(500)
    val total get() = round1 * times.coerceIn(1, 5)
}
val GlowMoves = listOf("run" to "Run", "breathe" to "Breathe", "pulse" to "Pulse", "comet" to "Comet", "ripple" to "Ripple")

/** Draws one moment of the edge light. The real edge and the preview both use it. */
class GlowPainter(private val look: GlowLook, private val d: Float, /** Only in a preview. */ private val glide: Glide? = null, private val fixed: Triple<String, String, String>? = null) {
    private val kind get() = fixed?.first ?: look.kind; private val moves get() = fixed?.second ?: look.move; private val where get() = fixed?.third ?: look.where
    private fun f(key: String, v: Int) = glide?.num(key, v.toFloat()) ?: v.toFloat()
    /** Seconds since the preview began, so changing the speed doesn't make the sparkles jump. */ var clock = -1f
    /** Its own length in milliseconds and brightness, for the dark screen. Rounds only ever get longer, so nothing flashes faster. */
    var span = 0L; var dim = 1f
    val total get() = if (span > 0) span else look.total
    private val times get() = if (span > 0) (span / look.round1).toInt().coerceAtLeast(1) else look.times.coerceIn(1, 5)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val half = Path(); private val bit = Path(); private val piece = Path(); private val mirror = Matrix(); private val measure = PathMeasure(); private var key = ""; private var drawn = ""; private var long = 0f; private val spread by lazy { Spread() }; private val fill = Paint()
    private fun second(color: Int) = (if (look.second != 0) look.second else color).let { glide?.color("second", it) ?: it }
    private fun shape(w: Float, h: Float, corner: Float, i: Float) {
        val k = "$w $h $corner $i ${where}"; if (k == key) return; key = k
        val r = (corner - i).coerceIn(0f, minOf(w, h) / 2 - i)
        // Half the outline, from the top middle down the right side to the bottom middle. The other half is its mirror.
        half.reset(); val all = where == "all"
        if (all || where == "top") { half.moveTo(w / 2, i); half.lineTo(w - i - r, i); half.arcTo(w - i - 2 * r, i, w - i, i + 2 * r, -90f, 90f, false) } else half.moveTo(w - i, if (where == "bottom") h - i - r else i + r)
        if (all || where == "sides") half.lineTo(w - i, h - i - r)
        if (all || where == "bottom") { half.arcTo(w - i - 2 * r, h - i - 2 * r, w - i, h - i, 0f, 90f, false); half.lineTo(w / 2, h - i) }
        measure.setPath(half, false); long = measure.length; mirror.setScale(-1f, 1f, w / 2, 0f)
    }
    /** [t] runs from 0 to 1 over the whole show. */
    fun draw(c: Canvas, w: Float, h: Float, corner: Float, t: Float, color: Int, still: Boolean) {
        val u = if (still) .5f else (t * times).let { if (t >= 1f) 1f else it % 1f }; val move = if (still) "breathe" else look.move
        var i = ((if (kind == "line") 2 else 0) + f("inset", look.inset)) * d; var wide = 1f; var a: Float; var from = 0f; var to = 1f; val len = f("long", look.long) / 100f
        when (move) {
            // The front runs ahead and lands softly. The tail lets go later and catches up.
            "run" -> { to = 1 - (1 - (u / .55f).coerceAtMost(1f)).pow(2); from = ((u - (.1f + .6f * len)) / (.9f - .6f * len)).coerceIn(0f, 1f).pow(2); a = if (u > .9f) (1 - u) / .1f else 1f }
            "comet" -> { val l = .1f + .8f * len; to = u * (2 + l); from = to - l; a = 1f }
            "pulse" -> a = sin(u * PI.toFloat()).pow(1.5f)
            "ripple" -> { val e = 1 - (1 - u).pow(3); i += 26 * d * e; wide = 1 + 1.5f * (1 - e); a = (1 - u) * (u / .12f).coerceAtMost(1f) }
            else -> a = if (still) 1f else sin(u * PI.toFloat() * 2 - PI.toFloat() / 2) * .5f + .5f
        }
        val v = a.coerceIn(0f, 1f) * f("level", look.level) / 100f * dim
        if (kind != "line") { val r = corner.coerceAtMost(minOf(w, h) / 2)
            // Breathing in also reaches further in, so the light swells instead of only getting brighter.
            val swell = if (still || move != "breathe" && move != "pulse") 1f else .5f + .5f * a.coerceIn(0f, 1f)
            fill.shader = spread.of(kind, where, f("deep", look.deep), f("wide", look.wide), f("much", look.much), f("grain", look.grain), second(color), w, h, r, i, if (still) 1f else if (clock >= 0f) clock else t * total / 1000f, d, color, from, to, move == "comet", swell); fill.alpha = (255 * v).toInt()
            // Only the part that can light up. The middle of the screen costs nothing.
            val reach = i + 2 * f("deep", look.deep) * d * swell + .3f * r
            if (reach * 2 >= minOf(w, h)) c.drawRect(0f, 0f, w, h, fill) else { c.drawRect(0f, 0f, w, reach, fill); c.drawRect(0f, h - reach, w, h, fill); c.drawRect(0f, reach, reach, h - reach, fill); c.drawRect(w - reach, reach, w, h - reach, fill) }
            return }
        shape(w, h, corner, i)
        // Android keeps a shape it has drawn, as long as nobody touches it. Only the brightness changes in most frames.
        val now = "$key $move $from $to"
        if (now != drawn) { drawn = now; piece.reset()
        if (move == "comet") { // Down the right side, then up the left.
            bit.reset(); measure.getSegment(from.coerceIn(0f, 1f) * long, to.coerceIn(0f, 1f) * long, bit, true); piece.addPath(bit)
            bit.reset(); measure.getSegment((2 - to).coerceIn(0f, 1f) * long, (2 - from).coerceIn(0f, 1f) * long, bit, true); piece.addPath(bit, mirror)
        } else { bit.reset(); measure.getSegment(from * long, to * long, bit, true); piece.addPath(bit); piece.addPath(bit, mirror) } // One shape, so see-through layers don't add up where they meet.
        }
        p.color = color; p.shader = if (look.second != 0) LinearGradient(0f, 0f, 0f, h, color, second(color), Shader.TileMode.CLAMP) else null
        val core = f("wide", look.wide) * wide; val soft = f("soft", look.soft) / 50f
        // Three layers make a glow without a costly blur.
        fun layer(w: Float, k: Float) { p.strokeWidth = w * d; p.alpha = (255 * k * v).toInt(); c.drawPath(piece, p) }
        if (soft > 0) { layer(core + 14 * soft, .12f); layer(core + 5 * soft, .28f) }; layer(core, 1f)
    }
}

/** Light around the screen. Touches pass straight through, and its window is gone afterwards. */
class Glow(private val s: AccessibilityService) {
    private val wm = s.getSystemService(WindowManager::class.java); private var now: Ring? = null
    /** [own] is the color that came with the notification, or 0. */
    fun light(look: GlowLook, own: Int) {
        stop()
        val v = Ring(s, look, look.color.takeIf { it != 0 } ?: own.takeIf { it != 0 } ?: 0xFFFFC23D.toInt())
        val lp = LP(LP.MATCH_PARENT, LP.MATCH_PARENT, LP.TYPE_ACCESSIBILITY_OVERLAY, LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS or LP.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT).apply { title = "PXLnation edge light"; fitInsetsTypes = 0; layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
        runCatching { v.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH; wm.addView(v, lp); now = v; v.go { if (now === v) stop() } }.onFailure { Link.log("no edge light: $it") }
    }
    fun stop() { now?.let { v -> now = null; v.end(); runCatching { wm.removeViewImmediate(v) } } }

    internal class Ring(c: Context, val look: GlowLook, val color: Int) : View(c) {
        val d = resources.displayMetrics.density; var t = 0f; var anim: ValueAnimator? = null; val painter = GlowPainter(look, d)
        fun go(done: () -> Unit) {
            if (!ValueAnimator.areAnimatorsEnabled()) { postDelayed({ done() }, if (painter.span > 0) painter.span else 2500); return }
            anim = ValueAnimator.ofFloat(0f, 1f).apply { duration = painter.total; interpolator = null; addUpdateListener { t = it.animatedValue as Float; invalidate() }
                addListener(object : AnimatorListenerAdapter() { override fun onAnimationEnd(a: Animator) { post { done() } } }); start() }
        }
        fun end() { anim?.removeAllListeners(); anim?.cancel() }
        override fun onDraw(c: Canvas) {
            val r = if (look.round > 0) look.round * d else (rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat() ?: 0f).coerceAtLeast(24 * d)
            painter.draw(c, width.toFloat(), height.toFloat(), r, t, color, !ValueAnimator.areAnimatorsEnabled())
        }
    }
}

/** Volume buttons: hold for an action, and bigger steps. */
class Buttons(private val s: AccessibilityService, private val doer: Doer) {
    private val x = Extras.get(s); private val audio = s.getSystemService(AudioManager::class.java); private val h = Handler(Looper.getMainLooper())
    private val more = Extras2.get(s)
    private var held = 0; private var did = false; private var since = 0L
    private val hold = Runnable { did = true; doer.run(if (held == KeyEvent.KEYCODE_VOLUME_UP) x.up else x.down); buzz() }
    private val again = object : Runnable { override fun run() { if (SystemClock.uptimeMillis() - since < 10_000 && step(held == KeyEvent.KEYCODE_VOLUME_UP)) h.postDelayed(this, 120) } }
    /** One press waits a moment, in case a second one follows. Only while a double press has an action. */
    private var waiting = 0; private val single: Runnable = Runnable { val k = waiting; waiting = 0; if (k != 0) step(k == KeyEvent.KEYCODE_VOLUME_UP) }
    private fun twice(up: Boolean) = x.act(if (up) "g.keys.up2" else "g.keys.down2")
    private val phones get() = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in listOf(android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES, android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET, android.media.AudioDeviceInfo.TYPE_USB_HEADSET, android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, android.media.AudioDeviceInfo.TYPE_BLE_HEADSET) }
    /** Calls, alarms and cameras need the real buttons. */
    private fun leave() = audio.isVolumeFixed || audio.mode != AudioManager.MODE_NORMAL || Capsule.get(s).rings != null || doer.filming || audio.activePlaybackConfigurations.any { it.audioAttributes.usage == AudioAttributes.USAGE_ALARM }
    fun on(e: KeyEvent): Boolean {
        val k = e.keyCode; if (k != KeyEvent.KEYCODE_VOLUME_UP && k != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (e.action == KeyEvent.ACTION_DOWN) {
            if (e.repeatCount > 0 || held == k) return held == k
            // The other button too: that's Android's own shortcut, or a mistake. Stop waiting.
            if (held != 0) { clear(); return false }
            if (leave() || !s.getSystemService(android.os.PowerManager::class.java).isInteractive) return false
            val up = k == KeyEvent.KEYCODE_VOLUME_UP; val act = x.keys && (if (up) x.up else x.down) != "none"; val two = x.keys && twice(up) != "none"
            // The second press of a double press.
            if (waiting == k) { h.removeCallbacks(single); waiting = 0; held = k; did = true; buzz(); doer.run(twice(up)); return true }
            if (waiting != 0) { h.removeCallbacks(single); single.run() }
            if (!act && !two && !x.steps && !more.vol) return false
            held = k; did = false; since = SystemClock.uptimeMillis()
            if (act) h.postDelayed(hold, x.holdFor.coerceIn(300, 1000).toLong()) else if (!two) { step(k == KeyEvent.KEYCODE_VOLUME_UP); did = true; h.postDelayed(again, 400) }
            return true
        }
        if (held != k) return false
        val short = !did; clear(); if (short) { if (x.keys && twice(k == KeyEvent.KEYCODE_VOLUME_UP) != "none") { waiting = k; h.postDelayed(single, 280) } else step(k == KeyEvent.KEYCODE_VOLUME_UP) }
        return true
    }
    fun clear() { h.removeCallbacks(hold); h.removeCallbacks(again); held = 0 }
    /** Returns false at the end of the range. */
    private fun step(up: Boolean): Boolean {
        if (more.vol && !x.steps && audio.isMusicActive.or(audio.mode == AudioManager.MODE_NORMAL)) { val m = AudioManager.STREAM_MUSIC; val was = audio.getStreamVolume(m); runCatching { audio.adjustStreamVolume(m, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0) }; more.showVol?.invoke(); return audio.getStreamVolume(m) != was }
        if (!x.steps) { audio.adjustSuggestedStreamVolume(if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI); return true }
        val m = AudioManager.STREAM_MUSIC; val now = audio.getStreamVolume(m); val by = if (x.stepPhones > 0 && phones) x.stepPhones else x.stepSize; val to = (now + if (up) by else -by).coerceIn(audio.getStreamMinVolume(m), audio.getStreamMaxVolume(m))
        runCatching { audio.setStreamVolume(m, to, if (more.vol) 0 else AudioManager.FLAG_SHOW_UI) }; if (more.vol) more.showVol?.invoke(); return to != now
    }
    private fun buzz() = Buzz.play(s, x.keyBuzz)
}
