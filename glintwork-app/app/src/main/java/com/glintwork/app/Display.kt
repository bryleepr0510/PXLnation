/*
 * Which Android settings to change, and their formats, come from Essentials (https://github.com/sameerasw/essentials),
 * Copyright (c) 2026 sameerasw.com, MIT. See BORROWED.md. Taken from MainViewModel.kt (lock screen clock), StatusBarIcon.kt,
 * BackGestureController.kt, RefreshRateUtils.kt, AppFlowHandler.kt (night light) and LockscreenShortcutsHandler.kt.
 * Tidying the status bar and showing camera and mic use follow Expressive Cutout (https://github.com/EvanKoe/expressive-cutout), Copyright (C) Evan Koehler and contributors, GPLv3.
 * Changed 2026-12-29: every original value is kept so it can be put back, and lock screen shortcuts never look at the screen's content.
 */
package com.glintwork.app

import android.accessibilityservice.AccessibilityService
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import android.graphics.PixelFormat
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import android.widget.RemoteViews
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** Android settings that need the one-time permission. Remembers what each was before Pixelation first touched it. */
class Sys private constructor(private val app: Context) {
    private val old = app.getSharedPreferences("before", Context.MODE_PRIVATE)
    val allowed get() = app.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == 0
    fun get(table: String, key: String): String? = runCatching { app.contentResolver.call(Uri.parse("content://settings"), "GET_$table", key, null)?.getString("value") }.getOrNull()
    fun int(table: String, key: String, other: Int) = get(table, key)?.toIntOrNull() ?: other
    fun float(table: String, key: String, other: Float) = get(table, key)?.toFloatOrNull() ?: other
    fun set(table: String, key: String, value: String?): Boolean {
        val id = "$table/$key"
        if (!old.contains(id)) old.edit().putString(id, get(table, key) ?: NONE).apply()
        return write(table, key, value)
    }
    private fun write(table: String, key: String, v: String?): Boolean = runCatching { when (table) {
        "secure" -> Settings.Secure.putString(app.contentResolver, key, v); "global" -> Settings.Global.putString(app.contentResolver, key, v)
        else -> Link.helper?.setDisplay(key, v) == true
    } }.onFailure { Link.log("cannot set $key: $it") }.getOrDefault(false).also { Link.log("set $key=$v ok=$it") }
    fun touched(vararg ids: String) = ids.any { old.contains(it) }
    /** Puts back what was there before. A value that can't be put back now stays remembered. */
    fun undo(vararg ids: String) = ids.forEach { id -> old.getString(id, null)?.let { v -> if (write(id.substringBefore('/'), id.substringAfter('/'), v.takeIf { it != NONE })) old.edit().remove(id).apply() } }
    companion object { private const val NONE = "\u0000none"; @Volatile private var one: Sys? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: Sys(c.applicationContext).also { one = it } } }
}

class Displays private constructor(c: Context) {
    private val p = c.getSharedPreferences("display", Context.MODE_PRIVATE)
    var tidy by Kept(p, "tidy", false); var tidyOpen by Kept(p, "tidy.open", false); var camColor by Kept(p, "dots.cam", 0xFF3FD6B4.toInt()); var micColor by Kept(p, "dots.mic", 0xFFFFC23D.toInt()); var dotSize by Kept(p, "dots.size", 10)
    var dots by Kept(p, "dots", false)
    var shorts by Kept(p, "shorts", false); var shortLeft by Kept(p, "shorts.left", "flash"); var shortRight by Kept(p, "shorts.right", "none")
    var night by Kept(p, "night", false); var nightApps by Kept(p, "night.apps", "")
    /** Night light was on and we turned it off for an app. */
    var nightOwed by Kept(p, "night.owed", false)
    var clock by Kept(p, "clock", "DEFAULT"); var weight by Kept(p, "clock.weight", 500); var width by Kept(p, "clock.width", 100); var round by Kept(p, "clock.round", 0)
    var rate by Kept(p, "rate", 0); var clockColor by Kept(p, "clock.color", 0)
    /** App and its refresh rate, one per line. */
    var rateApps: Picks by Kept(p, "rate.apps", ""); var rateOwed by Kept(p, "rate.owed", false)
    companion object { @Volatile private var one: Displays? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: Displays(c.applicationContext).also { one = it } } }
}
fun String.has(pkg: String) = pkg in lines()
fun String.with(pkg: String, on: Boolean) = (lines().filter { it.isNotEmpty() && it != pkg } + listOfNotNull(pkg.takeIf { on })).joinToString("\n")

/** Turns night light off while a chosen app is in front, and back on afterwards. */
fun nightFor(c: Context, pkg: String) {
    val d = Displays.get(c); val s = Sys.get(c); if (!s.allowed || !d.night && !d.nightOwed) return
    val here = d.night && d.nightApps.has(pkg); val on = s.int("secure", "night_display_activated", 0) == 1
    if (here && on) { d.nightOwed = true; Settings.Secure.putInt(c.contentResolver, "night_display_activated", 0); Link.log("night light off for $pkg") }
    else if (!here && d.nightOwed) { d.nightOwed = false; if (!on) Settings.Secure.putInt(c.contentResolver, "night_display_activated", 1); Link.log("night light back on") }
}

/** Gives a chosen app its own refresh rate, and goes back to the usual one afterwards. */
fun rateFor(c: Context, pkg: String) { val d = Displays.get(c); val want = d.rateApps.color(pkg); if (want == null && !d.rateOwed || Link.helper == null) return
    val v = want ?: d.rate; d.rateOwed = want != null; setRate(c, v) }
fun setRate(c: Context, v: Int) { val s = Sys.get(c); if (v == 0) s.undo("system/peak_refresh_rate", "system/min_refresh_rate") else { s.set("system", "peak_refresh_rate", "$v.0"); s.set("system", "min_refresh_rate", "$v.0") } }

/** Two buttons on the lock screen. They leave at the first touch anywhere else, so they never cover the PIN page or your notifications. */
class Shorts(private val s: AccessibilityService, private val doer: Doer) {
    private val wm = s.getSystemService(WindowManager::class.java); private val views = mutableListOf<Pair<ComposeView, Owner>>()
    fun show(on: Boolean) {
        clear(); if (!on) return
        val d = Displays.get(s); listOf(d.shortLeft to Gravity.LEFT, d.shortRight to Gravity.RIGHT).filter { it.first != "none" }.forEach { (act, side) ->
            val o = Owner(); val px = { v: Int -> (v * s.resources.displayMetrics.density).toInt() }
            val v = ComposeView(s).apply { setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
                setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE) clear(); false }
                setContent { PixelationTheme(remember { LookChoice.get(s) }, dark = true) {
                    Surface({ doer.run(act); if (act.startsWith("app:")) clear() }, Modifier.fillMaxSize().padding(6.dp).semantics { contentDescription = actName(s, act) }, shape = CircleShape, color = Color(0xCC1B2B27), contentColor = Color.White) { Box(contentAlignment = Alignment.Center) {
                        val app = remember { if (act.startsWith("app:")) runCatching { s.packageManager.getApplicationIcon(act.drop(4)).toBitmap(96, 96).asImageBitmap() }.getOrNull() else null }
                        if (app != null) Image(app, null, Modifier.size(34.dp)) else LineIcon(Acts.firstOrNull { it.id == act }?.icon ?: Icons.grid, 26.dp) } }
                } } }
            runCatching { wm.addView(v, LP(px(72), px(72), LP.TYPE_ACCESSIBILITY_OVERLAY, LP.FLAG_NOT_FOCUSABLE or LP.FLAG_NOT_TOUCH_MODAL or LP.FLAG_WATCH_OUTSIDE_TOUCH or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS or LP.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.BOTTOM or side; x = px(24); y = px(40); fitInsetsTypes = 0; title = "Pixelation shortcut" }) }.onSuccess { o.registry.currentState = Lifecycle.State.RESUMED; views += v to o }
        }
    }
    private fun clear() { views.forEach { (v, o) -> runCatching { wm.removeViewImmediate(v) }; o.registry.currentState = Lifecycle.State.DESTROYED }; views.clear() }
}

/** One tap on the home screen turns the screen off. */
class OffWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = ids.forEach { id -> m.updateAppWidget(id, RemoteViews(c.packageName, R.layout.widget_off).apply { setOnClickPendingIntent(R.id.off, PendingIntent.getBroadcast(c, 0, Intent(c, OffWidget::class.java).setAction("off"), PendingIntent.FLAG_IMMUTABLE)) }) }
    override fun onReceive(c: Context, i: Intent) { if (i.action != "off") return super.onReceive(c, i); val act = Extras.get(c).act
        if (act != null) act("lock") else android.widget.Toast.makeText(c, "Open Pixelation and set up Screen-off widget first", android.widget.Toast.LENGTH_LONG).show() }
    companion object { fun pin(c: Context) = AppWidgetManager.getInstance(c).requestPinAppWidget(ComponentName(c, OffWidget::class.java), null, null) }
}
