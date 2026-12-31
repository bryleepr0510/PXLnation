package com.glintwork.app

import android.os.Looper
import android.os.Handler
import android.os.BatteryManager
import android.hardware.SensorManager
import android.hardware.SensorEventListener
import android.hardware.SensorEvent
import android.hardware.Sensor
import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout

/** The only things a touch may do while the phone is locked. Anything new stays blocked until it is added here on purpose. */
private val LockedOk = setOf("none", "volume", "volpanel", "flash", "play", "next", "prev", "lock")

object Locked {
    /** Asked fresh each time, so it can never be out of date. */
    fun now(c: Context) = c.getSystemService(KeyguardManager::class.java).isKeyguardLocked
    fun allows(c: Context, id: String) = id in LockedOk || !now(c)
    internal var then: (() -> Unit)? = null

    /** Runs [go] once Android says the phone is unlocked. If the owner doesn't unlock it, nothing happens. */
    fun ask(c: Context, what: String, go: () -> Unit) {
        if (!now(c)) return go()
        if (!c.getSystemService(PowerManager::class.java).isInteractive) { Link.log("locked, so not: $what"); return }
        Link.log("asks to unlock for $what"); then = go
        c.startActivity(Intent(c, UnlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }
}

/** Invisible. It only shows Android's own unlock screen, and never sees a PIN or a fingerprint. */
class UnlockActivity : Activity() {
    private var go: (() -> Unit)? = null; private var tries = 0
    override fun onCreate(b: Bundle?) { super.onCreate(b); go = Locked.then; Locked.then = null; if (go == null) finish() else later(300) }
    // Android puts its unlock screen away again while this page is still arriving, so wait for that first.
    private fun later(ms: Long) { window.decorView.postDelayed({ if (!isFinishing) ask() }, ms) }
    private fun ask() {
        val at = SystemClock.elapsedRealtime(); tries++
        getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { val run = go; finish(); window.decorView.postDelayed({ if (!Locked.now(applicationContext)) run?.invoke() else Link.log("still locked, so nothing ran") }, 150) }
            // Nobody can say no this fast. It was the page still arriving.
            override fun onDismissCancelled() { if (tries < 3 && SystemClock.elapsedRealtime() - at < 500) later(300) else { Link.log("stayed locked"); finish() } }
            override fun onDismissError() { Link.log("could not ask to unlock"); finish() }
        })
    }
}

/** A black page with only the edge light on it, for a notification that arrives while the screen is off. */
class DarkLight : Activity() {
    private var over = false; private var up = false; private var seen: BroadcastReceiver? = null; private var ring: Glow.Ring? = null
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); val x = Extras.get(this)
        val v = Glow.Ring(this, x.glowLook, x.glowLook.color.takeIf { it != 0 } ?: x.flashColor.takeIf { it != 0 } ?: 0xFFFFC23D.toInt())
        v.painter.span = x.darkFor * 1000L; v.painter.dim = x.darkLevel / 100f
        ring = v; v.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        setContentView(FrameLayout(this).apply { setBackgroundColor(Color.BLACK); addView(v) })
        window.insetsController?.run { systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsets.Type.systemBars()) }
        seen = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { if (up) leave(false) } }
            .also { registerReceiver(it, IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(Intent.ACTION_SCREEN_OFF) }) }
        window.decorView.postDelayed({ if (!up && !over) { Link.log("dark light never got the screen"); leave(false) } }, 4_000)
    }
    // A sleeping phone opens this page, stops it for a moment and only then wakes the screen. So nothing counts until it has the screen.
    override fun onWindowFocusChanged(on: Boolean) { super.onWindowFocusChanged(on); if (!on || up || over) return; up = true
        Link.log("dark light on after ${SystemClock.elapsedRealtime() - asked} ms"); ring?.go { leave(true) } }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_DOWN) leave(false); return true }
    override fun onStop() { super.onStop(); if (up) leave(false) }
    override fun onDestroy() { seen?.let(::unregisterReceiver); ring?.end(); super.onDestroy() }
    /** The screen goes dark again only when the light ended by itself. After a touch or an unlock, someone is using the phone. */
    private fun leave(dark: Boolean) {
        if (over) return; over = true
        if (dark && Locked.now(this)) Extras.get(this).act?.invoke("lock")
        Link.log(if (dark) "dark light off" else "dark light ended early")
        if (dark) window.decorView.postDelayed({ finish() }, 400) else finish()
    }

    companion object {
        private var asked = 0L
        /** Lights a sleeping phone for a notification from [app]. The quick rules come first, then one look at the sensors. */
        fun show(c: Context, app: String) {
            val now = SystemClock.elapsedRealtime(); val why = stay(c, app, now); if (why != null) { Link.log("stays dark: $why"); return }
            val was = asked; asked = now
            // Holds the processor just long enough for the sensors and the page.
            c.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pixelation:light").acquire(3_500)
            if (!Extras.get(c).darkSense) return open(c)
            Hidden(c) { hidden -> if (hidden == null) open(c) else { asked = was; Link.log("stays dark: $hidden") } }
        }
        /** "Try it": turns the screen off, then lights it, whatever the rules say. */
        fun preview(c: Context) {
            val x = Extras.get(c); x.act?.invoke("lock") ?: return; x.flashColor = 0
            c.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pixelation:light").acquire(6_000)
            Handler(Looper.getMainLooper()).postDelayed({ if (!c.getSystemService(PowerManager::class.java).isInteractive) { asked = SystemClock.elapsedRealtime(); open(c) } }, 2_500)
        }
        private fun open(c: Context) {
            // Someone may have picked the phone up in the meantime.
            if (c.getSystemService(PowerManager::class.java).isInteractive) return
            runCatching { c.startActivity(Intent(c, DarkLight::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }.onFailure { Link.log("no dark light: $it") }
        }
        private fun stay(c: Context, app: String, now: Long): String? { val a = c.getSystemService(AudioManager::class.java); val x = Extras.get(c)
            return when {
                app.isNotEmpty() && !x.darkApps.allows(app) -> "not a chosen app"
                asked != 0L && now - asked < x.darkGap.coerceAtLeast(5) * 1000L -> "lit a moment ago"
                x.darkQuiet && within(x.darkFrom, x.darkUntil) -> "quiet hours"
                x.darkPlugged && !c.getSystemService(BatteryManager::class.java).isCharging && c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == 0 -> "not charging"
                c.getSystemService(PowerManager::class.java).isPowerSaveMode -> "Battery Saver"
                a.mode != AudioManager.MODE_NORMAL || Capsule.get(c).rings != null -> "a call"
                a.activePlaybackConfigurations.any { it.audioAttributes.usage == AudioAttributes.USAGE_ALARM } -> "an alarm"
                else -> null } }
    }
}

/**
 * One look at the sensors: is the phone in a pocket or face down? It takes a moment at most and then lets them rest again.
 * Without an answer the phone counts as in the open, so a missing sensor can't switch the light off for good.
 */
private class Hidden(c: Context, private val done: (String?) -> Unit) : SensorEventListener {
    private val m = c.getSystemService(SensorManager::class.java); private val h = Handler(Looper.getMainLooper()); private var over = false
    private val near = m.getDefaultSensor(Sensor.TYPE_PROXIMITY); private val tilt = m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var open = near == null; private var level = tilt == null; private val late = Runnable { Link.log("sensors were slow: near=$open tilt=$level"); end(null) }
    init { h.postDelayed(late, 600); near?.let { m.registerListener(this, it, SensorManager.SENSOR_DELAY_FASTEST, h) }; tilt?.let { m.registerListener(this, it, SensorManager.SENSOR_DELAY_UI, h) }; if (open && level) end(null) }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    override fun onSensorChanged(e: SensorEvent) { if (over) return
        if (e.sensor.type == Sensor.TYPE_PROXIMITY) { if (e.values[0] < minOf(near?.maximumRange ?: 5f, 5f)) return end("covered"); open = true }
        // Lying on its screen, gravity pulls the other way.
        else { if (e.values[2] < -8f) return end("face down"); level = true }
        if (open && level) end(null) }
    private fun end(why: String?) { if (over) return; over = true; h.removeCallbacks(late); m.unregisterListener(this); done(why) }
}
