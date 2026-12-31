/*
 * From Pixel Halo, core/Effects.kt and core/Look.kt.
 * Copyright (c) 2026 shashankanil. MIT License, see assets/licenses/Pixel Halo.txt.
 * Changed for Pixelation on 2026-12-29: kept four effects and removed the rest.
 * Changed on 2026-12-30: a color for each light, speed, comet length and direction. Added Chase, Wave and Rainbow.
 */
package com.glintwork.app

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** The order is part of the helper's interface. Add new ones at the end. */
enum class Effect(val label: String) { BREATHE("Breathe"), SOLID("Solid"), COMET("Comet"), TWINKLE("Twinkle"), CHASE("Chase"), WAVE("Wave"), RAINBOW("Rainbow") }

/** Used by both the real lights and the preview on screen, so they always match. */
object Effects {
    /** [colors] has one color per light. [speed] is in percent, [size] is the comet's length in lights. */
    fun render(effect: Effect, colors: IntArray, brightness: Float, now: Long, speed: Int = 100, size: Int = 3, back: Boolean = false, n: Int = 8): IntArray {
        val out = IntArray(n) { colors[it % colors.size] }; val color = out.copyOf()
        val t = now / 1000.0 * speed.coerceIn(25, 200) / 100
        fun at(i: Int) = if (back) (n - i) % n else i
        when (effect) {
            Effect.SOLID -> {}
            Effect.BREATHE -> { val k = 0.06 + 0.94 * (0.5 - 0.5 * cos(2 * PI * t / 3.0)); for (i in 0 until n) out[i] = scale(color[i], k) }
            Effect.COMET -> {
                val head = frac(t * 0.5) * n
                for (i in 0 until n) {
                    val behind = ((head - at(i)) % n + n) % n
                    out[i] = scale(color[i], max(0.0, 1.0 - behind / size.coerceIn(1, n)).pow(1.5))
                }
            }
            Effect.TWINKLE -> for (i in 0 until n) {
                val rate = 0.35 + hash(i) * 0.6
                out[i] = scale(color[i], max(0.0, sin(2 * PI * (t * rate + hash(i + 31)))).pow(4))
            }
            // Two lights across from each other, going around.
            Effect.CHASE -> { val head = frac(t * 0.35) * n; for (i in 0 until n) { val d = abs(((at(i) - head) % (n / 2) + n / 2) % (n / 2)).let { minOf(it, n / 2 - it) }; out[i] = scale(color[i], max(0.0, 1.0 - d / 1.2)) } }
            // Light washes from the top to the bottom.
            Effect.WAVE -> for (i in 0 until n) { val y = (1 - cos(2 * PI * i / n)) / 2; out[i] = scale(color[i], 0.08 + 0.92 * (0.5 + 0.5 * sin(2 * PI * (t * 0.4 * (if (back) 1 else -1) + y * 0.6)))) }
            Effect.RAINBOW -> for (i in 0 until n) out[i] = hue(frac(at(i).toDouble() / n - t * 0.2))
        }
        for (i in 0 until n) out[i] = scale(out[i], brightness.toDouble())
        return out
    }
    /** One color of the rainbow, from 0 to 1. */
    private fun hue(h: Double): Int {
        fun part(o: Double): Int = ((abs(frac(h + o) * 6 - 3) - 1).coerceIn(0.0, 1.0) * 255 + 0.5).toInt()
        return (0xFF shl 24) or (part(0.0) shl 16) or (part(2 / 3.0) shl 8) or part(1 / 3.0)
    }

    fun scale(c: Int, f: Double): Int {
        val k = f.coerceIn(0.0, 1.0)
        fun part(shift: Int) = (((c shr shift) and 0xFF) * k + 0.5).toInt() shl shift
        return (0xFF shl 24) or part(16) or part(8) or part(0)
    }

    private fun frac(x: Double) = x - floor(x)
    private fun hash(i: Int): Double = abs(sin(i * 12.9898 + 78.233) * 43758.5453).let { it - floor(it) }
}
