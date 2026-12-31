package com.glintwork.app

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP

/**
 * An unseen spot around the camera that keeps Tap, Hold and Double tap working while the capsule is hidden.
 * It is only there while one of them does something, and it is as small as a finger needs. Pulling down on it still opens the notifications.
 */
internal class CameraTouch(private val s: AccessibilityService, private val run: (String) -> Unit, /** Brings back a capsule you swiped away. False when there is none. */ private val back: () -> Boolean) {
    private val wm = s.getSystemService(WindowManager::class.java); private val k = CapLook.get(s); private val d = s.resources.displayMetrics.density
    private var view: Spot? = null

    /** [at] is where the camera is on the screen, or null to take the spot away. */
    fun place(at: Rect?) {
        if (at == null) { view?.let { runCatching { wm.removeViewImmediate(it) } }; view = null; return }
        val lp = LP(at.width(), at.height(), LP.TYPE_ACCESSIBILITY_OVERLAY, LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCH_MODAL or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.LEFT; x = at.left; y = at.top; fitInsetsTypes = 0; windowAnimations = 0; layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; title = "PXLnation camera touch" }
        val old = view
        if (old != null) runCatching { wm.updateViewLayout(old, lp) } else Spot().let { v -> runCatching { wm.addView(v, lp); view = v }.onFailure { Link.log("no camera touch: $it") } }
    }

    private inner class Spot : View(s) {
        private var pulled = false; private var y0 = 0f; private var x0 = 0f
        private val shade = Runnable { s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) }
        private val taps = GestureDetector(s, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onLongPress(e: MotionEvent) { if (!pulled) go(k.hold) }
            // Waits for a second tap only when that one does something.
            override fun onSingleTapUp(e: MotionEvent): Boolean { if (k.twice == "none" && !pulled) go(k.tap); return true }
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean { if (k.twice != "none" && !pulled) go(k.tap); return true }
            override fun onDoubleTap(e: MotionEvent): Boolean { go(k.twice); return true }
        })
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        private fun go(id: String) { if (!k.always || id == "none") return; Buzz.play(s, k.buzz); run(id) }
        // Android ignores a window that draws nothing, so this leaves a trace nobody can see.
        override fun onDraw(c: Canvas) = c.drawColor(0x01000000)
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) { pulled = false; x0 = e.rawX; y0 = e.rawY }
            if (e.actionMasked == MotionEvent.ACTION_MOVE && !pulled && e.rawY - y0 > 18 * d && e.rawY - y0 > kotlin.math.abs(e.rawX - x0)) {
                pulled = true }
            // A swipe to either side at the camera brings the capsule back.
            if (e.actionMasked == MotionEvent.ACTION_UP && !pulled && kotlin.math.abs(e.rawX - x0) > 24 * d && kotlin.math.abs(e.rawX - x0) > kotlin.math.abs(e.rawY - y0) && back()) { Buzz.play(s, k.buzz); return true }
            if (e.actionMasked == MotionEvent.ACTION_UP && pulled) post(shade)
            // On the home screen Android takes a pull over after a few pixels, but often drops it halfway. This makes sure it gets there.
            if (e.actionMasked == MotionEvent.ACTION_CANCEL && e.rawY - y0 > 4 * d) postDelayed(shade, 450)
            taps.onTouchEvent(e); return true
        }
    }
}
