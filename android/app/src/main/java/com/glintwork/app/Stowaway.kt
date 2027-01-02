package com.glintwork.app

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * The stowaways: six small friends in one style. Our own drawings, made of curves on a field of 100 by 100, so they are sharp at every size.
 * Each has big eyes, a soft rim and a little light that glows. Aikido, the tuxedo cat, is white only on its jaw, chest, paws and the tip of its tail. Its muzzle stays black.
 */
internal class Stowaway {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }; private val path = Path()
    private val deg = PI.toFloat() * 2
    // How it holds itself. Every value glides to a new mood instead of jumping.
    private var hop = 0f; private var squash = 0f; private var tilt = 0f; private var tail = 0f; private var ear = 0f; private var look = 0f; private var shut = 0f; private var smile = 0f; private var sag = 0f; private var beat = 0f; private var lie = false; private var fresh = true
    private fun soft(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    /** Moves to where it is at [t] seconds. [gap] is the time between two stretches in which it does something while resting. Returns in how many milliseconds the next picture is worth drawing, or 0 for the next one. */
    fun step(t: Float, dt: Float, mood: String, gap: Float, music: Float?, still: Boolean): Long {
        var h = 0f; var q = 0f; var r = 0f; var tl = .2f; var e = 0f; var l = 0f; var s = 0f; var sm = 0f; var sg = 0f; var b = 0f; var next = 0L; lie = mood == "sleep"
        val blink = t % 3.7f; if (blink < .16f) s = sin(blink / .16f * PI.toFloat())
        when (mood) {
            "dance" -> { val w = sin(t * 4.1f); b = music ?: abs(w); h = b * 4; q = if (b < .25f) -.05f * (1 - b / .25f) else .02f; r = w * 8; tl = sin(t * 4.1f - .7f); sm = 1f }
            "happy" -> { h = abs(sin(t * 6)) * 5; r = sin(t * 3) * 6; tl = sin(t * 6 - .7f) * .9f; sm = 1f }
            "eat" -> { val at = t % 16; val on = at < 6.28f; if (on) { b = (1 - cos(at * 3)) / 2; q = b * .03f; tl = sin(at) * .35f } else tl = 0f; next = rest(on, 42, 16 - at, blink) }
            "hungry" -> { val at = t % 24; val on = at < 8.97f; sg = 1f; tl = if (on) sin(at * .7f) * .12f else 0f; e = -.9f; s = max(s, .45f); next = rest(on, 100, 24 - at, blink) }
            // Two slow breaths, then it lies still for a while. Nothing is drawn until the next ones.
            "sleep" -> { val at = t % 30; val on = at < 11.42f; s = 1f; q = if (on) (1 - cos(at * 1.1f)) * .019f else 0f; tl = if (on) sin(at * .55f) * .06f else 0f; next = rest(on, 100, 30 - at, null) }
            // Resting: for a few seconds it wags, twitches an ear and looks around. In between it sits still and only blinks, so it costs next to nothing.
            else -> { val at = t % gap; val on = soft(at / .6f) * (1 - soft((at - 3.2f) / .8f)); tl = .2f + sin(at * 2.1f) * .55f * on; l = (if ((t / gap).toInt() % 2 == 0) -1 else 1) * soft((at - .8f) / .3f) * (1 - soft((at - 2.8f) / .3f)); e = if (at in 1.4f..1.75f) sin((at - 1.4f) / .35f * deg) * .5f else 0f; q = sin(at * 2) * .012f * on
                next = rest(at < 4.2f, 33, gap - at, blink) }
        }
        if (still) { hop = 0f; squash = 0f; tilt = 0f; tail = .2f; ear = if (sg > 0) -.9f else 0f; look = 0f; shut = if (mood == "sleep") 1f else if (sg > 0) .45f else 0f; smile = sm; sag = sg; beat = .5f; return 2000 }
        val f = if (fresh) 1f else 1 - exp(-dt * 16); fresh = false; fun to(a: Float, z: Float) = a + (z - a) * f
        hop = to(hop, h); squash = to(squash, q); tilt = to(tilt, r); tail = to(tail, tl); ear = to(ear, e); look = to(look, l); shut += (s - shut) * if (f == 1f) 1f else 1 - exp(-dt * 40); smile = to(smile, sm); sag = to(sag, sg); beat = to(beat, b)
        // Still on its way from one mood to the next.
        return if (abs(sag - sg) + abs(smile - sm) + abs(hop - h) + abs(tail - tl) + abs(squash - q) + abs(ear - e) > .05f && next > 33 || abs(shut - s) > .03f) 16 else next }
    /** When to draw again: every [ms] while it moves, then not before the next blink or the next movement, which starts in [left] seconds. */
    private fun rest(moves: Boolean, ms: Long, left: Float, blink: Float?): Long = if (moves) ms else if (blink != null && blink < .24f) 0 else (minOf(if (blink == null) left else 3.7f - blink, left) * 1000).toLong().coerceIn(16, 30_000)

    // The colors of the one being drawn: coat, shade, pale parts, and the light.
    private var who = "tux"; private var coat = FUR; private var shade = LEG; private var pale = WHITE; private var lit = MINT; private val tux get() = who == "tux"
    private fun mix(a: Int, b: Int, f: Float) = androidx.core.graphics.ColorUtils.blendARGB(a, b, f)
    private fun near(a: Int, b: Int) = androidx.core.graphics.ColorUtils.distanceEuclidean(lab(a), lab(b)) < 42; private fun lab(c: Int) = DoubleArray(3).also { androidx.core.graphics.ColorUtils.colorToLAB(c or (0xFF shl 24), it) }
    private var asked = 0 to ""
    private fun dress(id: String, color: Int) { if (asked.first == color && asked.second == id) return; asked = color to id; who = id
        if (tux) { coat = FUR; shade = LEG; pale = WHITE; lit = color } else { coat = color or (0xFF shl 24); shade = if (id == "chick") mix(coat, 0xFFD9731C.toInt(), .42f) else mix(coat, 0xFF1B1410.toInt(), .24f); pale = mix(coat, WHITE, .74f); lit = if (id != "robot" && near(coat, MINT)) 0xFFFFD98A.toInt() else MINT } }

    /** [color] is the coat, or the eyes of Aikido. The soft rim lifts dark fur off a dark screen. */
    fun draw(g: Canvas, size: Float, id: String, color: Int) { dress(id, color); val eyes = lit; val k = size / 100f; g.save(); g.scale(k, k); g.translate(4f, -1f); g.scale(.92f, .92f); g.translate(0f, 4f - hop)
        // Drawn in one color on a layer of its own, or it would get darker where two parts overlap.
        val n = g.saveLayerAlpha(-4f, -6f, 106f, 106f, if (tux) 78 else 56); any(g, EDGE, eyes); g.restoreToCount(n); any(g, 0, eyes); g.restore() }
    private fun any(g: Canvas, ink: Int, eyes: Int) { if (who == "cat" || tux) { body(g, ink, eyes); return }
        // The others don't curl up. They sink down a little and close their eyes.
        val low = if (lie) 1f else 0f; g.save(); g.scale((1 + .05f * low) / (1 + squash), (1 + squash) * (1 - .1f * low), 50f, 95f); when (who) { "robot" -> robot(g, ink, eyes); "bean" -> bean(g, ink, eyes); "frog" -> frog(g, ink, eyes); else -> chick(g, ink, eyes) }; g.restore() }

    private fun oval(x: Float, y: Float, w: Float, h: Float) { path.rewind(); path.addOval(x - w, y - h, x + w, y + h, Path.Direction.CW) }
    private fun box(x: Float, y: Float, w: Float, h: Float, r: Float) { path.rewind(); path.addRoundRect(x - w, y - h, x + w, y + h, r, r, Path.Direction.CW) }
    private fun limb(g: Canvas, x: Float, y: Float, x1: Float, y1: Float, wide: Float, c: Int, ink: Int) { line.strokeWidth = wide + if (ink != 0) 2.4f else 0f; line.color = if (ink != 0) ink else c; path.rewind(); path.moveTo(x, y); path.quadTo(x + (x1 - x) * .9f, y + (y1 - y) * .35f, x1, y1); g.drawPath(path, line) }
    /** The same soft light from above on everyone. Draws over the path that is set. */
    private fun sheen(g: Canvas, top: Float, low: Float) { fit.setScale(1f, (low - top) / 28f); fit.postTranslate(0f, top + 34f * (low - top) / 28f); GLOSS.setLocalMatrix(fit); p.shader = GLOSS; p.color = -0x1000000; g.drawPath(path, p); p.shader = null }
    private val fit = android.graphics.Matrix()
    /** Big dark eyes with two lights in them. */
    private fun gaze(g: Canvas, x: Float, y: Float, r: Float, c: Int = DARK) { for (s in SIDES) { g.save(); g.translate(s * x, y)
        if (smile > .5f || shut > .9f) { line.color = c; line.strokeWidth = 2.1f; val w = r * .85f; if (smile > .5f) g.drawArc(-w, -w * .5f, w, w * 1.5f, 205f, 130f, false, line) else g.drawArc(-w, -w * 1.5f, w, w * .5f, 25f, 130f, false, line) }
        else { val h = r * 1.15f * (1 - shut); oval(look * 1.2f, 0f, r, h); p.color = c; g.drawPath(path, p); if (c == DARK) { g.save(); g.clipPath(path); p.color = -1; g.drawCircle(look * 1.9f - r * .3f, -r * .42f, r * .36f, p); g.drawCircle(look * 1.9f + r * .34f, r * .42f, r * .17f, p); g.restore() } }; g.restore() } }
    private fun cheeks(g: Canvas, x: Float, y: Float) { for (s in SIDES) oval(g, s * x, y, 3.9f, 2.4f, 0x73F2788A) }
    private fun grin(g: Canvas, y: Float, w: Float, deep: Float, c: Int = mix(shade, DARK, .55f), wide: Float = 1.1f) { line.color = c; line.strokeWidth = wide; path.rewind(); path.moveTo(-w, y); path.quadTo(0f, y + deep * (1 - 1.6f * sag), w, y); g.drawPath(path, line) }
    private fun lamp(g: Canvas, x: Float, y: Float, eyes: Int, big: Float = 8f) { val r = big * (.75f + .25f * beat); if (eyes != lamp) { lamp = eyes; glow = RadialGradient(0f, 0f, 1f, eyes and 0xFFFFFF or (0xBF shl 24), eyes and 0xFFFFFF, Shader.TileMode.CLAMP) }
        g.save(); g.translate(x, y); g.save(); g.scale(r, r); p.shader = glow; p.color = -0x1000000; g.drawCircle(0f, 0f, 1f, p); p.shader = null; g.restore(); p.color = mix(eyes, -1, .7f); g.drawCircle(0f, 0f, big * .29f, p); g.restore() }

    private fun robot(g: Canvas, ink: Int, eyes: Int) { val wave = tail - .2f
        for (s in SIDES) { box(50 + s * 9f, 91.5f, 6.5f, 4f, 3.4f); fill(g, shade, ink); limb(g, 50 + s * 17f, 68f, 50 + s * (25 + 3 * abs(wave)), 80 - s * wave * 9 - smile * 9, 6.4f, shade, ink) }
        box(50f, 75f, 19f, 15.5f, 10f); fill(g, coat, ink); if (ink == 0) { sheen(g, 59f, 78f); box(50f, 76f, 10.5f, 8f, 5f); p.color = pale; g.drawPath(path, p); lamp(g, 50f, 76f, eyes) }
        g.save(); g.translate(50f, 41 + sag * 5); g.rotate(tilt - sag * 5)
        limb(g, 0f, -17f, wave * 7 + ear * 3, -29f, 2.4f, shade, ink); if (ink == 0) lamp(g, wave * 7 + ear * 3, -30f, eyes, 10f) else { oval(wave * 7 + ear * 3, -30f, 2.6f, 2.6f); fill(g, 0, ink) }
        for (s in SIDES) { box(s * 27.5f, -1f, 4f, 7f, 3f); fill(g, shade, ink) }
        box(0f, 0f, 27f, 19f, 14f); fill(g, coat, ink); if (ink == 0) { sheen(g, -19f, 2f); box(0f, .5f, 20.5f, 13f, 9.5f); p.color = 0xFF0B1513.toInt(); g.drawPath(path, p); gaze(g, 9f, -1.5f, 4.3f, eyes); grin(g, 6.2f, 3f, 2.6f, eyes, 1.3f) }
        g.restore() }

    private fun bean(g: Canvas, ink: Int, eyes: Int) { val wave = tail - .2f
        for (s in SIDES) { oval(50 + s * 9.5f, 92f, 7f, 3.6f); fill(g, shade, ink) }
        g.save(); g.rotate(tilt * .7f, 50f, 92f); g.translate(50f, 0f)
        // A sprout that swings along
        val top = 15 + sag * 2; limb(g, 0f, 27f, wave * 6, top, 2.4f, 0xFF4FA67C.toInt(), ink); for (s in SIDES) { g.save(); g.translate(wave * 6, top); g.rotate(s * (-28 + 46 * sag) + wave * 14 + ear * 10); path.rewind(); path.moveTo(0f, 0f); path.cubicTo(s * 3f, -7f, s * 11f, -7f, s * 14f, -1f); path.cubicTo(s * 10f, 4f, s * 4f, 4f, 0f, 0f); path.close(); fill(g, if (s < 0) 0xFF5FBF8E.toInt() else 0xFF74D2A1.toInt(), ink); g.restore() }
        for (s in SIDES) limb(g, s * 23f, 64f, s * (30 + 2 * abs(wave)), 73 - s * wave * 8 - smile * 12, 6f, shade, ink)
        path.set(BEAN); fill(g, coat, ink); if (ink == 0) { sheen(g, 24f, 56f); oval(g, 0f, 79f, 14.5f, 11.5f, pale); lamp(g, 0f, 79f, eyes); g.save(); g.translate(0f, 50 + sag * 3); cheeks(g, 17.5f, 7f); gaze(g, 10.5f, 0f, 5.4f); grin(g, 7f, 3.4f, 3.6f); g.restore() }
        g.restore() }

    private fun frog(g: Canvas, ink: Int, eyes: Int) { val wave = tail - .2f
        for (s in SIDES) { oval(50 + s * 21f, 82f, 11f, 11.5f); fill(g, shade, ink); oval(50 + s * 25f, 92.3f, 10.5f, 3.3f); fill(g, shade, ink) }
        oval(50f, 77f, 22f, 17.5f); fill(g, coat, ink); if (ink == 0) { oval(g, 50f, 82f, 13.5f, 11.5f, pale) }
        for (s in SIDES) { limb(g, 50 + s * 14.5f, 74f, 50 + s * 11f, 90f - max(0f, s * wave) * 4, 6.6f, shade, ink); if (ink == 0) oval(g, 50 + s * 10.5f, 92.4f - max(0f, s * wave) * 4, 6.2f, 3.1f, pale) }
        g.save(); g.translate(50f, 50 + sag * 5); g.rotate(tilt - sag * 4)
        for (s in SIDES) { oval(s * 16f, -14f, 11.5f, 11.5f); fill(g, coat, ink) }
        path.set(WIDE); fill(g, coat, ink); if (ink == 0) { sheen(g, -17f, 2f)
            if (smile < .5f && shut < .9f) for (s in SIDES) oval(g, s * 16f, -14.5f, 8.6f, 8.6f * (1 - shut * .9f), WHITE); gaze(g, 16f, -14.5f, 5.6f); for (s in SIDES) oval(g, s * 2.6f, -3f, .8f, .8f, shade); cheeks(g, 23f, 4f); grin(g, 3.5f, 15f, 9f, wide = 1.4f) }
        g.restore(); if (ink == 0) lamp(g, 50 - tilt * .1f, 69 + sag * 4, eyes) }

    private fun chick(g: Canvas, ink: Int, eyes: Int) { val wave = tail - .2f; val feet = 0xFFEF8B3A.toInt()
        for (s in SIDES) for (a in -1..1) limb(g, 50 + s * 9f, 88f, 50 + s * 9f + a * 4.6f, 94f, 2.8f, feet, ink)
        g.save(); g.rotate(tilt * .8f, 50f, 90f); g.translate(50f, 0f)
        for (i in -1..1) limb(g, i * 1.5f, 27 + sag * 2, i * 6f + wave * 5 + ear * 3, 15 + abs(i) * 3.5f + sag * 6, 3.4f, shade, ink)
        path.set(EGG); fill(g, coat, ink); if (ink == 0) { sheen(g, 23f, 56f); oval(g, 0f, 77f, 17f, 12f, pale) }
        // Little wings that flap when it is happy
        for (s in SIDES) { g.save(); g.translate(s * 25f, 60f); g.rotate(s * (-16 - 34 * smile * (.5f + .5f * beat) - 10 * abs(wave) - smile * 22 * abs(wave))); path.rewind(); path.moveTo(-s * 3f, -5f); path.cubicTo(s * 7f, -5f, s * 10f, 8f, s * 4f, 17f); path.cubicTo(-s * 2f, 16f, -s * 5f, 6f, -s * 3f, -5f); path.close(); fill(g, shade, ink); g.restore() }
        if (ink == 0) { lamp(g, 0f, 70f, eyes); g.save(); g.translate(0f, 46 + sag * 3); cheeks(g, 18f, 6.5f); gaze(g, 11.5f, 0f, 5.4f); path.rewind(); path.moveTo(-5f, 4.6f); path.quadTo(0f, .6f, 5f, 4.6f); path.quadTo(0f, 11.5f, -5f, 4.6f); path.close(); p.color = feet; g.drawPath(path, p); line.color = 0xFFC96A20.toInt(); line.strokeWidth = .8f; g.drawLine(-4.2f, 5f, 4.2f, 5f, line); g.restore() }
        g.restore() }

    private fun fill(g: Canvas, c: Int, ink: Int) { p.color = if (ink != 0) ink else c; g.drawPath(path, p); if (ink != 0) { line.color = ink; line.strokeWidth = 2.4f; g.drawPath(path, line) } }
    private fun oval(g: Canvas, x: Float, y: Float, w: Float, h: Float, c: Int) { p.color = c; g.drawOval(x - w, y - h, x + w, y + h, p) }

    private fun body(g: Canvas, ink: Int, eyes: Int) {
        // The tail
        val x = if (lie) LIES else { SITS[2] = 86 + tail * 3; SITS[4] = 92 + tail * 6; SITS[5] = 70 + sag * 14; SITS[6] = 82 + tail * 11; SITS[7] = 58 + sag * 22; SITS }
        path.rewind(); path.moveTo(x[0], x[1]); path.cubicTo(x[2], x[3], x[4], x[5], x[6], x[7]); line.strokeWidth = if (ink != 0) 9.4f else 7f; line.color = if (ink != 0) ink else coat; g.drawPath(path, line)
        if (ink == 0) { path.rewind(); for (i in 0..7) { val u = .86f + i * .02f; val v = 1 - u; fun at(j: Int): Float { return v * v * v * x[j] + 3 * v * v * u * x[2 + j] + 3 * v * u * u * x[4 + j] + u * u * u * x[6 + j] }; if (i == 0) path.moveTo(at(0), at(1)) else path.lineTo(at(0), at(1)) }; line.color = pale; g.drawPath(path, line) }
        // The body
        g.save(); g.translate(50f, 95f); g.scale(1 / (1 + squash), 1 + squash)
        if (lie) { path.rewind(); path.addOval(-26f, -27f, 34f, 1f, Path.Direction.CW); fill(g, coat, ink); if (ink == 0) { oval(g, -16f, -3f, 6f, 3.4f, pale); oval(g, -5f, -3f, 6f, 3.4f, pale) } }
        else { path.set(TRUNK); fill(g, coat, ink)
            if (ink == 0) { p.color = pale; g.drawPath(BIB, p); p.shader = CHIN; p.color = -0x1000000; g.drawPath(BIB, p); p.shader = null; p.color = if (tux) shade else mix(coat, shade, .4f)
                for (s in SIDES) g.drawRoundRect(s * 7.5f - 5, -20f, s * 7.5f + 5, 0f, 5f, 5f, p); for (s in SIDES) oval(g, s * 7.5f, -3.4f, 6f, 3.9f, pale) } }
        g.restore()
        // The head
        g.save(); g.translate(if (lie) 38f else 50f, 52 + (if (lie) 27 else 0) + sag * 5 - squash * 60); g.rotate(tilt - sag * 5 - if (lie) 7 else 0)
        for (s in SIDES) { g.save(); g.translate(s * 16.5f, -31f); g.rotate(s * (.16f + (if (s > 0) ear * .35f else 0f) + .42f * sag) * 57.3f); ear(1f); fill(g, coat, ink); if (ink == 0) { g.translate(0f, -.6f); ear(.56f); p.color = 0xBFF2A0A8.toInt(); g.drawPath(path, p) }; g.restore() }
        path.set(HEAD); fill(g, coat, ink); if (ink != 0) { g.restore(); return }
        p.shader = SHEEN; p.color = -0x1000000; g.drawPath(HEAD, p); p.shader = null; if (!tux) stripes(g); p.color = pale; g.drawPath(JAW, p)
        for (s in SIDES) { g.save(); g.translate(s * 12.2f, -12f); pupil(g, eyes); g.restore() }
        path.rewind(); path.moveTo(-2.4f, -4.4f); path.quadTo(0f, -5.4f, 2.4f, -4.4f); path.quadTo(1.6f, -1.9f, 0f, -1.5f); path.quadTo(-1.6f, -1.9f, -2.4f, -4.4f); p.color = 0xFFF2A0A8.toInt(); g.drawPath(path, p)
        path.rewind(); path.moveTo(-3.6f, 1.7f); path.quadTo(-1.7f, 3.8f, 0f, 1.5f); path.quadTo(1.7f, 3.8f, 3.6f, 1.7f); line.color = 0xFF3B3F44.toInt(); line.strokeWidth = .9f; g.drawPath(path, line)
        line.color = 0x80EBF2EF.toInt(); line.strokeWidth = .55f; path.rewind(); for (s in SIDES) { path.moveTo(s * 17f, -3.4f); path.quadTo(s * 25f, -4.4f, s * 33f, -6.4f); path.moveTo(s * 17f, 0f); path.quadTo(s * 25f, -1f, s * 33f, 1.5f) }; g.drawPath(path, line)
        g.restore()
        // The little light on its collar takes the color of its eyes.
        if (!lie) lamp(g, 50 - tilt * .12f, 63.5f + sag * 4, eyes) }
    /** Three short ones on the forehead and two on each cheek. */
    private fun stripes(g: Canvas) { line.color = shade; line.strokeWidth = 2.4f; path.rewind(); for (i in -1..1) { path.moveTo(i * 6.2f, -31f + abs(i)); path.lineTo(i * 5.2f, -23f - abs(i) * 1.5f) }; for (s in SIDES) { path.moveTo(s * 26.4f, -14f); path.lineTo(s * 21.5f, -12.6f); path.moveTo(s * 26f, -7.5f); path.lineTo(s * 21.5f, -7f) }; g.drawPath(path, line) }
    private var lamp = 0; private var glow: Shader? = null
    private fun ear(k: Float) { path.rewind(); path.moveTo(-10 * k, 10f); path.quadTo(-5 * k, -9 * k, -.8f, 1 - 14 * k); path.quadTo(0f, 1 - 15 * k, .8f, 1 - 14 * k); path.quadTo(7 * k, -7 * k, 10 * k, 10f); path.close() }
    private fun pupil(g: Canvas, color: Int) {
        if (smile > .5f || shut > .9f) { line.color = color; line.strokeWidth = 2f; if (smile > .5f) g.drawArc(-5f, -2.5f, 5f, 7.5f, 205f, 130f, false, line) else g.drawArc(-5f, -7.5f, 5f, 2.5f, 25f, 130f, false, line); return }
        val h = 7.6f * (1 - shut); path.rewind(); path.addOval(-7f, -h, 7f, h, Path.Direction.CW); p.color = color; g.drawPath(path, p); p.shader = LID; p.color = -0x1000000; g.drawPath(path, p); p.shader = null
        g.save(); g.clipPath(path); val x = look * 1.9f; oval(g, x, .2f, 4.5f, 5.5f, 0xFF07100E.toInt()); p.color = -1; g.drawCircle(x - 1.6f, -2.4f, 1.7f, p); g.drawCircle(x + 1.7f, 2.2f, .8f, p); g.restore() }

    companion object { const val MINT = 0xFF86DCC2.toInt(); private const val FUR = 0xFF16181B.toInt(); private const val DARK = 0xFF07100E.toInt(); private const val LEG = 0xFF24282C.toInt(); private const val WHITE = 0xFFFAF8F3.toInt(); private const val EDGE = 0xFFD5DAD8.toInt(); private val SIDES = intArrayOf(-1, 1)
        private val LIES = floatArrayOf(74f, 84f, 90f, 84f, 92f, 95f, 66f, 92f); private val SITS = floatArrayOf(66f, 86f, 86f, 90f, 92f, 70f, 82f, 58f)
        private val TRUNK = Path().apply { moveTo(-11f, -46f); cubicTo(-20f, -34f, -25f, -16f, -22f, -5f); quadTo(-20f, 0f, -12f, 0f); lineTo(12f, 0f); quadTo(20f, 0f, 22f, -5f); cubicTo(25f, -16f, 20f, -34f, 11f, -46f); close() }
        private val BIB = Path().apply { moveTo(-9f, -46f); cubicTo(-11f, -32f, -7f, -24f, 0f, -18f); cubicTo(7f, -24f, 11f, -32f, 9f, -46f); close(); op(TRUNK, Path.Op.INTERSECT) }
        private val HEAD = Path().apply { moveTo(0f, -34f); cubicTo(19f, -34f, 28f, -25f, 28f, -12f); cubicTo(28f, 2f, 16f, 8f, 0f, 8f); cubicTo(-16f, 8f, -28f, 2f, -28f, -12f); cubicTo(-28f, -25f, -19f, -34f, 0f, -34f); close() }
        private val JAW = Path().apply { moveTo(-10f, 12f); cubicTo(-12.5f, 2f, -6f, -1.9f, 0f, -1.9f); cubicTo(6f, -1.9f, 12.5f, 2f, 10f, 12f); close(); op(HEAD, Path.Op.INTERSECT) }
        private fun even(build: Path.() -> Unit) = Path().apply { build(); close() }
        private val BEAN = even { moveTo(0f, 24f); cubicTo(17f, 24f, 22f, 39f, 23.5f, 55f); cubicTo(26f, 74f, 27f, 93f, 0f, 93f); cubicTo(-27f, 93f, -26f, 74f, -23.5f, 55f); cubicTo(-22f, 39f, -17f, 24f, 0f, 24f) }
        private val EGG = even { moveTo(0f, 23f); cubicTo(16f, 23f, 23f, 34f, 24.5f, 48f); cubicTo(28f, 58f, 30f, 90f, 0f, 90f); cubicTo(-30f, 90f, -28f, 58f, -24.5f, 48f); cubicTo(-23f, 34f, -16f, 23f, 0f, 23f) }
        private val WIDE = even { moveTo(0f, -17f); cubicTo(20f, -17f, 31f, -9f, 31f, 1f); cubicTo(31f, 12f, 18f, 17f, 0f, 17f); cubicTo(-18f, 17f, -31f, 12f, -31f, 1f); cubicTo(-31f, -9f, -20f, -17f, 0f, -17f) }
        /** The color each one has until you choose your own. */ fun natural(id: String) = when (id) { "cat" -> 0xFFF0964A.toInt(); "robot" -> 0xFFB7C7D3.toInt(); "bean" -> 0xFFB79AF0.toInt(); "frog" -> 0xFF6CC47A.toInt(); else -> 0xFFFFCB52.toInt() }
        private fun down(a: Float, b: Float, from: Int, to: Int) = LinearGradient(0f, a, 0f, b, from, to, Shader.TileMode.CLAMP)
        /** The shadow of the chin on the chest. */ private val CHIN = down(-38f, -27f, 0x8016181B.toInt(), 0x0016181B); private val SHEEN = down(-34f, -6f, 0x1AFFFFFF, 0x00FFFFFF); private val GLOSS = down(-34f, -6f, 0x52FFFFFF, 0x00FFFFFF); private val LID = down(-8f, 1.6f, 0x73002820, 0x00002820) }
}
