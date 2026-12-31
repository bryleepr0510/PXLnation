package com.glintwork.app

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.graphics.*
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.*

/** The brightness slider that appears beside a strip while a finger slides along it. It takes no touches and leaves by itself. */
internal class LevelShow(private val s: AccessibilityService) {
    private val d = s.resources.displayMetrics.density; private val wm = s.getSystemService(WindowManager::class.java); private var view: Bar? = null

    /** [at] is 0 to 1, [mid] the middle of the strip on the screen, and [tint] the strip's color. */
    fun show(at: Float, right: Boolean, mid: Int, tint: Int) {
        val v = view ?: Bar().also { b -> val w = (WIDE * d).toInt(); val h = (TALL * d).toInt(); val high = wm.maximumWindowMetrics.bounds.height()
            b.pivotX = if (right) w.toFloat() else 0f; b.pivotY = h / 2f; b.now = at
            // Far enough from the edge that the thumb doesn't hide it.
            runCatching { float(s, b, w, h, Gravity.TOP or if (right) Gravity.RIGHT else Gravity.LEFT, (56 * d).toInt(), (mid - h / 2).coerceIn((48 * d).toInt(), (high - h - 48 * d).toInt()), false, "brightness level"); view = b }.onFailure { Link.log("no level: $it"); return } }
        v.tint = tint; v.to(at)
    }
    fun leave() { view?.leave() }
    fun drop() { view?.let { runCatching { wm.removeViewImmediate(it) } }; view = null }

    private inner class Bar : View(s) {
        var now = 0f; var tint = 0; private var aim = 0f; private var seen = 0f; private var fade: ValueAnimator? = null; private var last = 0L
        private val gone = Runnable { fade(0f) { if (view === this) drop() } }
        private val ink = Paint(Paint.ANTI_ALIAS_FLAG); private val shape = Path(); private val box = RectF()
        private val word = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create(resources.getFont(R.font.google_sans_flex), 700, false); textSize = 20 * d; fontFeatureSettings = "tnum" }
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; alpha = 0f; fade(1f) {} }
        fun to(v: Float) { removeCallbacks(gone); if (fade?.isRunning != true && seen < 1f || leaving) fade(1f) {}
            if (v != aim || now != v) { aim = v; invalidate() } }
        /** Goes most of the way to the finger on every frame. An animation would start over with each touch and never get going. */
        private fun chase() { val t = drawingTime; val gone = (t - last).coerceIn(8, 120); last = t
            now = if (abs(aim - now) < .002f || !ValueAnimator.areAnimatorsEnabled()) aim else now + (aim - now) * (1 - exp(-gone / 28f)); if (now != aim) postInvalidateOnAnimation() }
        fun leave() { removeCallbacks(gone); postDelayed(gone, 900) }
        private var leaving = false
        private fun fade(to: Float, then: () -> Unit) { fade?.cancel(); leaving = to == 0f
            fade = ValueAnimator.ofFloat(seen, to).apply { duration = if (to > 0) 260 else 200; interpolator = if (to > 0) OvershootInterpolator(1.4f) else DecelerateInterpolator()
                addUpdateListener { seen = it.animatedValue as Float; alpha = seen.coerceIn(0f, 1f); scaleX = .7f + .3f * seen; scaleY = scaleX }
                var cut = false; addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationCancel(a: android.animation.Animator) { cut = true }; override fun onAnimationEnd(a: android.animation.Animator) { if (!cut) post(then) } }); start() } }
        override fun onDraw(c: Canvas) { chase()
            val w = width.toFloat(); val h = height.toFloat(); val r = 28 * d
            ink.style = Paint.Style.FILL; ink.color = 0xF20E1413.toInt(); box.set(0f, 0f, w, h); c.drawRoundRect(box, r, r, ink)
            word.color = -1; c.drawText("${(aim * 100).roundToInt()}%", w / 2, 34 * d, word)
            // The track, and how much of it is lit, with a knob where the finger's level is.
            box.set(12 * d, 50 * d, w - 12 * d, h - 12 * d); val rr = 20 * d; shape.rewind(); shape.addRoundRect(box, rr, rr, Path.Direction.CW)
            ink.color = 0xFF2A3835.toInt(); c.drawPath(shape, ink); val y = box.bottom - box.height() * now.coerceIn(0f, 1f)
            c.save(); c.clipPath(shape); ink.color = tint or 0xFF000000.toInt(); c.drawRect(box.left, y, box.right, box.bottom, ink); c.restore()
            // A sun whose rays grow with the light.
            val x = w / 2; val sy = box.bottom - 22 * d; val lit = y < sy; ink.color = if (lit) 0xFF0B1F1A.toInt() else 0xFFDCE8E4.toInt(); c.drawCircle(x, sy, 4.5f * d, ink)
            ink.style = Paint.Style.STROKE; ink.strokeWidth = 2 * d; ink.strokeCap = Paint.Cap.ROUND; val from = 7.5f * d; val long = from + (1f + 3f * now) * d
            for (i in 0 until 8) { val a = i * PI.toFloat() / 4; c.drawLine(x + cos(a) * from, sy + sin(a) * from, x + cos(a) * long, sy + sin(a) * long, ink) }
        }
    }
    private companion object { const val WIDE = 72; const val TALL = 236 }
}
