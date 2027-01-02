package com.glintwork.app

import android.os.SystemClock

/**
 * The time that glitter moves by. It runs for a few seconds after something happened, slows down, and stands still until
 * the next time. Nothing has to be drawn while it [sleeps]. Waking goes on from the same picture, so no speck ever jumps.
 */
internal class Idle(/** How long it stays awake, in milliseconds. */ private val awake: Long = 6000L, /** How many seconds it takes to come to life. */ private val up: Float = .5f, /** And to settle. */ private val down: Float = 2.5f, private val rests: () -> Boolean) {
    /** In seconds. */ var t = 0f; private set
    private var pace = 1f; private var until = 0L; private var last = 0L
    val sleeps get() = pace <= 0f; /** 1 while it is awake, 0 at rest, with soft ends. */ val lively get() = pace * pace * (3 - 2 * pace)
    init { wake() }
    fun wake() { until = SystemClock.uptimeMillis() + awake }
    fun tick(ms: Long = SystemClock.uptimeMillis()) {
        // The first picture after a rest continues where it was, however long that took.
        val dt = if (last == 0L || ms - last > 200) .016f else (ms - last) / 1000f; last = ms
        pace = if (ms < until || !rests()) (pace + dt / up).coerceAtMost(1f) else (pace - dt / down).coerceAtLeast(0f)
        t = (t + dt * lively) % 600f
    }
}
