package com.glintwork.app

import android.app.Dialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

private val Shade = Color(0xFF0B1512)
/** How strong the halo is at each point, 0 at the outer end and 1 at the pill. An S-curve, so neither end shows an edge. */
private fun strength(x: Float) = 1f - x * x * x * (x * (6 * x - 15) + 10)
/** The tint is so faint that its layers simply add up. Many fine ones, because plain backgrounds show every step. */
private const val FINE = 28
private val fine = FloatArray(FINE) { strength((FINE - it - .5f) / FINE) - if (it == 0) 0f else strength((FINE - it + .5f) / FINE) }

/** Blurs what is behind the capsule. Android lets a window blur the area behind it, with one strength from edge to edge.
 *  So a few empty windows sit inside each other under the capsule. Each one blurs a little more, and the blur fades out in small steps.
 *  They must be added before the capsule, or they would cover it. */
class SoftBlur(private val ctx: Context) {
    private val reach = floatArrayOf(.74f, .46f, .18f); private val share = floatArrayOf(.28f, .52f, .8f)
    private val rings = reach.map { Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar) }
    private val shapes = reach.map { GradientDrawable() }; private val last = IntArray(reach.size) { -1 }
    fun open() = rings.forEachIndexed { i, d -> d.setCancelable(false); d.setContentView(View(ctx)); d.window!!.run {
        setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY); setBackgroundDrawable(shapes[i]); setWindowAnimations(0); decorView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        attributes = attributes.apply { gravity = Gravity.TOP or Gravity.LEFT; width = 1; height = 1; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; setFitInsetsTypes(0); title = "Pixelation soft blur" } }; d.show() }
    /** Puts the halo around [box] on the screen. */
    fun place(box: Rect, corner: Float, far: Float) = rings.forEachIndexed { i, d -> val out = far * reach[i]; val b = box.inflate(out); shapes[i].cornerRadius = corner + out
        d.window!!.run { attributes = attributes.apply { x = b.left.roundToInt(); y = b.top.roundToInt(); width = b.width.roundToInt(); height = b.height.roundToInt() } } }
    /** [px] is how strong the blur is right beside the pill. Blurs on top of each other add up like the sides of a triangle. */
    fun level(px: Float) = rings.forEachIndexed { i, d -> val b = (px * share[i]).roundToInt(); if (b != last[i]) { last[i] = b; d.window!!.setBackgroundBlurRadius(b) } }
    /** Out of the way, so an unused halo costs nothing. */
    fun rest() { level(0f); rings.forEach { d -> d.window!!.run { attributes = attributes.apply { width = 1; height = 1 } } } }
    fun close() = rings.forEach { runCatching { it.dismiss() } }
}

/** A thin, soft halo around the pills or cards. [box] is where they are now, with their corner size. [soft] does the blur and is missing in a preview. */
@Composable fun Haze(k: CapLook, on: Boolean, soft: SoftBlur?, box: () -> Pair<Rect, Float>) {
    val level = animateFloatAsState(if (on) 1f else 0f, MaterialTheme.motionScheme.slowEffectsSpec(), label = "haze"); val view = LocalView.current; val now by rememberUpdatedState(box)
    // The blur comes in once everything stands still, and leaves before it moves again.
    if (soft != null) LaunchedEffect(soft, on, k.hazeReach, k.hazeLevel) {
        val d = view.resources.displayMetrics.density; val most = 1.9f * d * k.hazeLevel / 100f
        snapshotFlow { now() }.collectLatest { (b, r) ->
            soft.level(0f); if (!on) { soft.rest(); return@collectLatest }
            delay(70); val at = IntArray(2); view.getLocationOnScreen(at); soft.place(b.translate(at[0].toFloat(), at[1].toFloat()), r, k.hazeReach * d); delay(32)
            for (i in 1..12) { soft.level(most * i / 12f); delay(16) } }
    }
    val seen by remember { derivedStateOf { level.value > .004f } }; if (!seen || k.hazeTint == 0) return
    Box(Modifier.fillMaxSize().drawBehind { val (b, r) = now(); val far = k.hazeReach.dp.toPx()
        for (i in 0 until FINE) { val out = far * (FINE - i) / FINE; val at = b.inflate(out); drawRoundRect(Shade.copy(alpha = fine[i] * level.value * k.hazeTint / 100f), at.topLeft, Size(at.width, at.height), CornerRadius(r + out)) } })
}
