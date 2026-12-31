@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlin.math.exp

/**
 * Lets a hand-drawn preview glide to a new setting instead of jumping. Each value on screen follows its setting on the same spring as the rest of the app.
 * Only for previews: the real edge, capsule and lights always use the settings as they are.
 */
class Glide {
    private class Num(var x: Float, var v: Float, var goal: Float)
    private class Tint(val x: FloatArray, var goal: Int)
    private val still = !ValueAnimator.areAnimatorsEnabled(); private val nums = HashMap<String, Num>(); private val tints = HashMap<String, Tint>(); private var last = 0L

    /** Once a frame, before drawing. Returns how many seconds have passed. */
    fun tick(now: Long): Float {
        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceIn(0f, .05f); last = now
        var left = dt; while (left > 0f) { val s = minOf(left, .008f); left -= s; nums.values.forEach { it.v += ((it.goal - it.x) * 380f - it.v * 31f) * s; it.x += it.v * s } }
        val k = 1 - exp(-dt * 11); tints.values.forEach { t -> repeat(4) { i -> t.x[i] += (part(t.goal, i) - t.x[i]) * k } }
        return dt
    }
    fun num(key: String, goal: Float): Float { if (still) return goal; val n = nums.getOrPut(key) { Num(goal, 0f, goal) }; n.goal = goal; return n.x }
    fun color(key: String, goal: Int): Int { if (still) return goal; val t = tints.getOrPut(key) { Tint(FloatArray(4) { part(goal, it) }, goal) }; t.goal = goal
        var c = 0; repeat(4) { c = (c shl 8) or (t.x[it] + .5f).toInt().coerceIn(0, 255) }; return c }
    private fun part(c: Int, i: Int) = ((c ushr (24 - 8 * i)) and 255).toFloat()
}

/** Kinds have nothing halfway, so the old one fades into the new one. With [grow] the new one also springs up. */
@Composable fun <T> Blend(now: T, modifier: Modifier = Modifier, grow: Boolean = false, content: @Composable (T) -> Unit) { val m = MaterialTheme.motionScheme
    AnimatedContent(now, modifier, transitionSpec = { (if (grow) (fadeIn(m.defaultEffectsSpec()) + scaleIn(m.defaultSpatialSpec(), .6f)) togetherWith (fadeOut(m.fastEffectsSpec()) + scaleOut(m.fastSpatialSpec(), .6f)) else fadeIn(m.slowEffectsSpec()) togetherWith fadeOut(m.slowEffectsSpec())).using(androidx.compose.animation.SizeTransform(clip = false)) }, contentAlignment = Alignment.Center, label = "kind") { content(it) }
}
