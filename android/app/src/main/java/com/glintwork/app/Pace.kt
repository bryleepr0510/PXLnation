package com.glintwork.app

import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** How many pictures a second a resting capsule asks for. */
const val REST = 40f

/**
 * One slow, even beat for everything that keeps moving while nothing is touched. Each picture costs about the same however little changes in it,
 * so all of it shares the same few. They always fall on every second or third refresh of the screen: 40 a second at 120 Hz, 45 at 90 Hz, 30 at 60 Hz.
 */
internal object Beat { private var at = 0L; private var n = 0
    /** Whether something that moves on every [every]th beat may draw in the frame of [now]. Only used on the main thread. */
    fun due(now: Long, every: Int): Boolean { if (now != at && now - at >= 21_500_000L) { at = now; n++ }; return now == at && n % every == 0 } }

/** Battery Saver, looked up again every 2 seconds, because it can start in the middle of a song. */
class Saver(private val power: android.os.PowerManager) { private var at = 0L; private var on = false
    fun on(): Boolean { val t = android.os.SystemClock.uptimeMillis(); if (at == 0L || t - at > 2000) { at = t; on = power.isPowerSaveMode }; return on } }

/** Runs [draw] on every [often]th beat, and on far fewer in Battery Saver when [saver] says so. */
suspend fun paced(often: Int = 1, saver: Saver? = null, saving: Int = often, draw: (Long) -> Unit) { while (true) { val every = if (saver?.on() == true) saving else often; var drew = false; withFrameNanos { if (Beat.due(it, every)) { drew = true; draw(if (Tempo.slow == 1f) it else (it * Tempo.slow.toDouble()).toLong()) } }; if (drew) rest(17L + 22L * (every - 1)) } }

private val main = android.os.Handler(android.os.Looper.getMainLooper())
/** Slow motion and a made-up beat for filming. Only the test build can change it. */
object Tempo { @Volatile var slow = 1f; @Volatile var staged = false }

/** Like delay, but on this thread's own clock. delay wakes a second thread each time. */
suspend fun rest(ms: Long) = suspendCancellableCoroutine { c -> val go = Runnable { c.resume(Unit) }; main.postDelayed(go, ms); c.invokeOnCancellation { main.removeCallbacks(go) } }

/** How far something gets in [dt] seconds when it covers [part] of the way in a 60th of a second. */
fun toward(part: Float, dt: Float) = 1f - Math.pow((1.0 - part), dt * 60.0).toFloat()
