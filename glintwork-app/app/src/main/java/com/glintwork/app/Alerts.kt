/*
 * Flashlight pulse, call vibrations, snoozing, keep screen on and pocket mode follow Essentials (https://github.com/sameerasw/essentials),
 * Copyright (c) 2026 sameerasw.com, MIT. See BORROWED.md. Taken from FlashlightHandler.kt, CallVibrationReceiver.kt, NotificationListener.kt,
 * CaffeinateController.kt and PocketModeHandler.kt.
 * Changed 2026-12-29: shortened, shares one Accessibility service, keep screen on needs no wake lock.
 */
package com.glintwork.app

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.VibratorManager
import android.service.notification.StatusBarNotification
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlin.math.PI
import kotlin.math.sin

class Alerts private constructor(private val app: Context) {
    private val p = app.getSharedPreferences("alerts", Context.MODE_PRIVATE)
    var pulse by Kept(p, "pulse", false); var pulseDown by Kept(p, "pulse.down", true); var pulseLevel by Kept(p, "pulse.level", 50); var pulseTimes by Kept(p, "pulse.times", 1); var pulseSpeed by Kept(p, "pulse.speed", 100)
    val pulseApps = AppRule(p, "pulse", "Apps that may flash")
    var callStart by Kept(p, "calls.start", "one"); var callEnd by Kept(p, "calls.end", "two"); var snoozeFor by Kept(p, "snooze.for", 24)
    var calls by Kept(p, "calls", false); var lastCall by Kept(p, "calls.last", "")
    var snooze by Kept(p, "snooze", false)
    /** Kinds of system notification seen so far, and the ones to snooze. One per line: app, channel, name. */
    var kinds by Kept(p, "snooze.kinds", ""); var quiet by Kept(p, "snooze.quiet", "")
    var pocket by Kept(p, "pocket", false)
    /** When the screen may turn off again, counted from the phone's start. 0 is off, -1 is until the screen is locked. */
    var awake by mutableLongStateOf(0L)
    var pocketWait by Kept(p, "pocket.wait", 2); var pocketSleep by Kept(p, "pocket.sleep", 5); var pocketLock by Kept(p, "pocket.lock", false)
    var awakeFor by Kept(p, "awake.for", 60)
    /** Apps that keep the screen on while they are open. */
    var awakeApps by Kept(p, "awake.apps", ""); var awakePlugged by Kept(p, "awake.plugged", false)
    fun keep(on: Boolean) { awake = if (!on) 0 else if (awakeFor == 0) -1 else SystemClock.elapsedRealtime() + awakeFor * 60_000L }

    class Kind(val pkg: String, val channel: String, val name: String) { val id get() = "$pkg\t$channel" }
    fun kindList() = kinds.lines().mapNotNull { l -> l.split('\t').takeIf { it.size == 3 && !safety.containsMatchIn(l) }?.let { Kind(it[0], it[1], it[2]) } }
    fun isQuiet(k: Kind) = k.id in quiet.lines()
    fun setQuiet(k: Kind, on: Boolean) { quiet = (quiet.lines().filter { it.isNotEmpty() && it != k.id } + listOfNotNull(k.id.takeIf { on })).joinToString("\n") }

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob()); private var job: Job? = null
    private val cams = app.getSystemService(CameraManager::class.java)
    private var torch = false
    init { runCatching { cams.registerTorchCallback(app.mainExecutor, object : CameraManager.TorchCallback() { override fun onTorchModeChanged(id: String, on: Boolean) { torch = on } }) } }
    /** One slow pulse of the flashlight. */
    fun flash(test: Boolean = false) {
        if (job?.isActive == true || torch && !test) return
        job = scope.launch {
            if (!test && pulseDown && !faceDown()) return@launch
            runCatching {
                val id = cams.cameraIdList.first { cams.getCameraCharacteristics(it)[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true }
                val top = cams.getCameraCharacteristics(id)[CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL] ?: 1
                val slow = 100f / pulseSpeed.coerceIn(50, 200); val times = pulseTimes.coerceIn(1, 5)
                // Never more than two flashes a second.
                if (top <= 1) repeat(times + 1) { cams.setTorchMode(id, true); delay((300 * slow).toLong().coerceAtLeast(250)); cams.setTorchMode(id, false); delay((300 * slow).toLong().coerceAtLeast(250)) }
                else try { val n = 30; repeat(times) { round -> if (round > 0) { cams.setTorchMode(id, false); delay(200) }; for (i in 1..n) { cams.turnOnTorchWithStrengthLevel(id, (top * pulseLevel / 100f * sin(PI * i / (n + 1))).toInt().coerceIn(1, top)); delay((45 * slow).toLong()) } } } finally { cams.setTorchMode(id, false) }
                Link.log("flash pulse")
            }.onFailure { if (it !is CancellationException) Link.log("no flash pulse: $it") }
        }
    }
    private suspend fun faceDown(): Boolean = withTimeoutOrNull(700) { suspendCancellableCoroutine { k ->
        val m = app.getSystemService(SensorManager::class.java)
        // The first reading can be an old one that Android kept, so wait for a fresh one.
        val from = SystemClock.elapsedRealtimeNanos() + 150_000_000L
        val l = object : SensorEventListener { override fun onSensorChanged(e: SensorEvent) { if (e.timestamp < from) return; m.unregisterListener(this); if (k.isActive) k.resumeWith(Result.success(e.values[2] < -8f)) }; override fun onAccuracyChanged(s: Sensor?, a: Int) {} }
        k.invokeOnCancellation { m.unregisterListener(l) }
        m.registerListener(l, m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), SensorManager.SENSOR_DELAY_GAME)
    } } ?: false

    private val safety = Regex("crisis|emergency|cellbroadcast|earthquake|safety|sos", RegexOption.IGNORE_CASE)
    /** Set while notification access works. Goes through what is showing now. */
    var sweep: (() -> Unit)? = null

    /** Learns which system notifications exist. Returns true when this one should be snoozed. */
    fun sort(n: StatusBarNotification, name: () -> String?): Boolean {
        if (!snooze || !(n.packageName == "android" || n.packageName.startsWith("com.android.") || n.packageName == "com.google.android.gms")) return false
        val ch = n.notification.channelId ?: return false
        // Safety alerts can never be snoozed.
        if (safety.containsMatchIn("${n.packageName} $ch ${name().orEmpty()}")) return false
        val k = Kind(n.packageName, ch, (name() ?: ch.replace('_', ' ')).replace('\t', ' ').replace('\n', ' '))
        if (kindList().none { it.id == k.id }) kinds = (kinds.lines().filter { it.isNotEmpty() } + "${k.id}\t${k.name}").joinToString("\n")
        return isQuiet(k)
    }
    companion object { @Volatile private var one: Alerts? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: Alerts(c.applicationContext).also { one = it } } }
}

/** A tick when a call connects, two when it ends. Android starts this only when a call begins, connects or ends. */
class CallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val a = Alerts.get(c); if (!a.calls || i.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val now = i.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return; val before = a.lastCall
        if (now == before) return
        a.lastCall = now
        val kind = when { now == TelephonyManager.EXTRA_STATE_OFFHOOK -> a.callStart; now == TelephonyManager.EXTRA_STATE_IDLE && before.isNotEmpty() -> a.callEnd; else -> return }
        feel(c, kind); Link.log("call $before to $now, vibrated")
    }
}

val CallFeels = listOf("none" to "Nothing", "one" to "One tick", "two" to "Two ticks", "three" to "Three ticks", "strong" to "Strong", "long" to "Long")
fun feel(c: Context, kind: String) { val vib = c.getSystemService(VibratorManager::class.java).defaultVibrator
    val e = when (kind) { "one" -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK); "two" -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK); "three" -> VibrationEffect.createWaveform(longArrayOf(0, 30, 110, 30, 110, 30), -1)
        "strong" -> VibrationEffect.createWaveform(longArrayOf(0, 140), intArrayOf(0, 255), -1); "long" -> VibrationEffect.createOneShot(500, 180); else -> return }
    runCatching { vib.vibrate(e, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_COMMUNICATION_REQUEST)) } }

/** A one pixel window that asks Android to keep the screen on. */
class Awake(private val s: AccessibilityService) {
    private val wm = s.getSystemService(WindowManager::class.java); private var v: View? = null
    fun set(on: Boolean) {
        if (on && v == null) runCatching { val n = View(s); wm.addView(n, LP(1, 1, LP.TYPE_ACCESSIBILITY_OVERLAY, LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_KEEP_SCREEN_ON, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.LEFT; title = "Pixelation keep screen on" }); v = n }
        else if (!on) { v?.let { runCatching { wm.removeViewImmediate(it) } }; v = null }
    }
}

/** Covers the screen while something is right in front of it, so a pocket can't press anything. */
class Pocket(private val s: AccessibilityService, private val scope: CoroutineScope) : SensorEventListener {
    private val wm = s.getSystemService(WindowManager::class.java); private val m = s.getSystemService(SensorManager::class.java)
    private val near = m.getDefaultSensor(Sensor.TYPE_PROXIMITY); private var wait: Job? = null; private var v: View? = null; private var heard = false; private var let = false
    /** The sensor only runs while the screen is on. */
    fun listen(on: Boolean) {
        if (on == heard) return
        heard = on; if (on) m.registerListener(this, near, SensorManager.SENSOR_DELAY_NORMAL) else { m.unregisterListener(this); clear(); let = false }
    }
    override fun onAccuracyChanged(x: Sensor?, a: Int) {}
    override fun onSensorChanged(e: SensorEvent) { if (e.values[0] < minOf(near?.maximumRange ?: 5f, 5f)) { if (wait == null && v == null && !let) wait = scope.launch { delay(Alerts.get(s).pocketWait * 1000L); wait = null; cover() } } else { let = false; clear() } }
    private fun cover() {
        // Someone holding the phone to their ear has it covered too.
        if (s.getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL) return
        if (Alerts.get(s).pocketLock && !s.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return
        val n = Cover(s) { let = true; clear() }
        runCatching { wm.addView(n, LP(LP.MATCH_PARENT, LP.MATCH_PARENT, LP.TYPE_ACCESSIBILITY_OVERLAY, LP.FLAG_NOT_FOCUSABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS, PixelFormat.OPAQUE).apply { title = "Pixelation pocket"; fitInsetsTypes = 0; layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }); v = n; Link.log("pocket covered") }
        wait = scope.launch { if (Alerts.get(s).pocketSleep == 0) return@launch; delay(Alerts.get(s).pocketSleep * 1000L); if (v != null) s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN); wait = null }
    }
    private fun clear() { wait?.cancel(); wait = null; v?.let { runCatching { wm.removeViewImmediate(it) } }; v = null }

    private class Cover(c: Context, val leave: () -> Unit) : View(c) {
        val d = resources.displayMetrics.density; val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = resources.getFont(R.font.google_sans_flex) }
        val out = Runnable(leave); val start = SystemClock.uptimeMillis()
        init { contentDescription = "Pocket mode. Uncover the top of the screen, or hold anywhere for 3 seconds." }
        override fun onDraw(k: Canvas) {
            k.drawColor(0xFF000000.toInt()); val t = (SystemClock.uptimeMillis() - start) / 1000.0; val r = 26 + 5 * sin(t * PI).toFloat()
            p.color = 0xFF8AD6C2.toInt(); p.alpha = 150; k.drawCircle(width / 2f, 150 * d, r * d, p); p.alpha = 255
            p.color = 0xFFE4F2EC.toInt(); p.textSize = 26 * d; k.drawText("Pocket mode", width / 2f, height / 2f, p)
            p.textSize = 15 * d; p.alpha = 190; k.drawText("Uncover the top of the screen,", width / 2f, height / 2f + 32 * d, p); k.drawText("or hold anywhere for 3 seconds", width / 2f, height / 2f + 54 * d, p)
            postInvalidateDelayed(33)
        }
        override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked == MotionEvent.ACTION_DOWN) postDelayed(out, 3000) else if (e.actionMasked != MotionEvent.ACTION_MOVE) removeCallbacks(out); return true }
    }
}

/** Volume for each app, in percent. The helper applies it. */
class AppVolumes private constructor(c: Context) {
    private val p = c.getSharedPreferences("volumes", Context.MODE_PRIVATE)
    var on by Kept(p, "on", false); val mix = Group(p, "mix"); private var saved by mix.keep("levels", p.getString("levels", "")!!)
    val levels: Map<String, Int> get() = saved.lines().mapNotNull { l -> l.split('=').takeIf { it.size == 2 }?.let { it[0] to (it[1].toIntOrNull() ?: 100) } }.toMap()
    fun set(pkg: String, v: Int) { saved = (levels + (pkg to v)).filter { it.value < 100 }.entries.joinToString("\n") { "${it.key}=${it.value}" }; send() }
    val needed get() = on && levels.isNotEmpty()
    fun send() { runCatching { val l = if (on) levels else emptyMap(); Link.helper?.setAppVolumes(l.keys.toTypedArray(), l.values.toIntArray()) }.onFailure { Link.log("volumes failed: $it") } }
    companion object { @Volatile private var one: AppVolumes? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: AppVolumes(c.applicationContext).also { one = it } } }
}
