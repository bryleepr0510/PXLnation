@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import androidx.core.graphics.drawable.toBitmap
import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.bluetooth.BluetoothAdapter
import android.content.*
import android.content.res.Configuration
import android.database.ContentObserver
import android.hardware.usb.UsbManager
import android.location.LocationManager
import android.media.*
import android.net.*
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.*

/** One thing the capsule can show. Each has an icon, a short text and maybe a picture and a progress, so every side and circle can draw it. */
sealed class Item(val id: String, val kind: String, val icon: ImageVector, val name: String) {
    open val short: String get() = name
    open val picture: ImageBitmap? get() = null
    open val color: Int get() = 0
    open fun part(): Float? = null
}
class SongItem(val s: Song) : Item("song|${s.id}", "music", Icons.note, s.title) { override val picture get() = s.art; override fun part() = s.progress() }
class TimerItem(val t: Timing, private val most: Long) : Item("timer|${t.id}", "timer", Icons.timer, if (t.up) "Stopwatch" else "Timer") { override val short get() = t.text(); override fun part() = if (t.up || most <= 0) null else (t.left().toFloat() / most).coerceIn(0f, 1f) }
class PowerItem(val p: Power) : Item("power", "power", Icons.bolt, "Charging") { override val short get() = "${p.percent}%"; override fun part() = p.percent / 100f }
class DotsItem(val cam: Boolean, val mic: Boolean) : Item("dots|$cam$mic", "dots", if (cam) Icons.camera else Icons.mic, if (cam && mic) "Camera and microphone in use" else if (cam) "Camera in use" else "Microphone in use") { override val short get() = if (cam) "Camera" else "Mic" }
/** A notification: a message, a download or a call. */
class NoteItem(val key: String, kind: String, val pkg: String, title: String, val text: String, override val color: Int, override val picture: ImageBitmap?, val actions: List<Pair<String, PendingIntent>>, val reply: Pair<PendingIntent, RemoteInput>?, val open: PendingIntent?, val progress: Float?, val since: Long?, private val level: Int = 0, /** The app's name. */ val app: String = "", private val face: ImageBitmap? = null, /** Marked by its app as happening right now. */ val live: Boolean = false, private val brief: String? = null, /** [picture] is only the flat sign from the status bar, so it goes on a badge. */ val flat: Boolean = false, /** The button that ends a call, and the one that takes it. */ val ends: String? = null, val takes: String? = null) :
    Item("$kind|$key", kind, when (kind) { "call" -> Icons.call; "record" -> Icons.record; "progress" -> if (live) Icons.next else Icons.down; else -> Icons.bell }, title) {
    override val short get() = when (kind) { "progress" -> brief ?: progress?.let { "${(it * 100).toInt()}%" } ?: if (live) name else "..."; "call", "record" -> since?.let { val s = ((System.currentTimeMillis() - it) / 1000).coerceAtLeast(0); "%d:%02d".format(s / 60, s % 60) } ?: if (kind == "call") "Call" else "REC"; else -> name }
    override fun part() = progress
    /** Only the app's icon and name. */
    private val closed by lazy { NoteItem(key, kind, pkg, app, "New notification", color, face, emptyList(), null, open, null, null) }
    /** The same, but nobody can write a reply on a locked phone. */
    private val bare by lazy { NoteItem(key, kind, pkg, name, text, color, picture, actions, null, open, progress, since, app = app, flat = flat) }
    /** What a locked phone may show, or null for nothing at all. */
    fun locked(say: String): NoteItem? = when { level <= 0 || app.isEmpty() || say != "app" && say != "android" -> null; say == "android" && level == 2 -> bare; else -> closed }
}
/** 2: Android itself would show the text on the lock screen. 1: only that something arrived. 0: nothing. Anything unclear counts as private. */
fun lockLevel(c: Context, n: Notification, r: android.service.notification.NotificationListenerService.Ranking): Int = runCatching {
    fun set(k: String, other: Int) = android.provider.Settings.Secure.getInt(c.contentResolver, k, other)
    val own = listOfNotNull(r.lockscreenVisibilityOverride, r.channel?.lockscreenVisibility).filter { it != android.service.notification.NotificationListenerService.Ranking.VISIBILITY_NO_OVERRIDE }
    when { set("lock_screen_show_notifications", 1) == 0 || n.visibility == Notification.VISIBILITY_SECRET || Notification.VISIBILITY_SECRET in own -> 0
        Notification.VISIBILITY_PRIVATE in own || n.visibility != Notification.VISIBILITY_PUBLIC && set("lock_screen_allow_private_notifications", 0) != 1 -> 1
        else -> 2 }
}.getOrDefault(1)
class TorchItem(val level: Int, val top: Int) : Item("torch", "torch", Icons.light, "Flashlight") { override val short get() = if (top > 1) "${level * 100 / top}%" else "On"; override fun part() = if (top > 1) level.toFloat() / top else null }
class VolumeItem(val level: Int, val top: Int) : Item("volume", "volume", if (level == 0) Icons.mute else Icons.sound, "Volume") { override val short get() = "${level * 100 / top.coerceAtLeast(1)}%"; override fun part() = level.toFloat() / top.coerceAtLeast(1) }
class NetItem(val down: Long, val up: Long) : Item("net", "net", Icons.wifi, "Network speed") { override val short get() = speed(maxOf(down, up)); companion object { fun speed(b: Long) = if (b >= 1_000_000) "%.1f MB/s".format(b / 1e6) else "${b / 1000} KB/s" } }
class MomentItem(val what: String, icon: ImageVector, name: String, override val color: Int) : Item("moment|$what|${SystemClock.elapsedRealtime()}", "moment", icon, name)
/** The date, when you open the capsule and nothing is going on. */
class DayItem(day: String) : Item("day", "day", Icons.day, day)
/** The row of apps you chose. Always the last card. */
object AppsItem : Item("apps", "apps", Icons.grid, "Your apps")
class CardItem(val card: CapCard) : Item("card|${card.id}", "card", card.icon, card.name)

class MomentKind(val id: String, val group: String, val title: String, val text: String, val icon: ImageVector)
val MomentKinds = listOf(
    MomentKind("buds.on", "Sound", "Headphones connected", "Connected", Icons.sound), MomentKind("buds.off", "Sound", "Headphones disconnected", "Disconnected", Icons.sound),
    MomentKind("ring", "Sound", "Ring", "Ring", Icons.bell), MomentKind("vibrate", "Sound", "Vibrate", "Vibrate", Icons.sound), MomentKind("silent", "Sound", "Silent", "Silent", Icons.mute),
    MomentKind("dnd.on", "Sound", "Do Not Disturb on", "Quiet", Icons.moon), MomentKind("dnd.off", "Sound", "Do Not Disturb off", "Quiet off", Icons.bell),
    MomentKind("unplug", "Power", "Charger removed", "On battery", Icons.bolt), MomentKind("full", "Power", "Fully charged", "Charged", Icons.bolt), MomentKind("low", "Power", "Battery low", "Battery low", Icons.bolt),
    MomentKind("saver.on", "Power", "Battery Saver on", "Saver on", Icons.bolt), MomentKind("saver.off", "Power", "Battery Saver off", "Saver off", Icons.bolt),
    MomentKind("wifi.on", "Connections", "Wi-Fi connected", "Wi-Fi", Icons.wifi), MomentKind("wifi.off", "Connections", "Wi-Fi disconnected", "Wi-Fi off", Icons.wifi),
    MomentKind("bt.on", "Connections", "Bluetooth on", "Bluetooth on", Icons.loop), MomentKind("bt.off", "Connections", "Bluetooth off", "Bluetooth off", Icons.loop),
    MomentKind("vpn.on", "Connections", "VPN on", "VPN on", Icons.shield), MomentKind("vpn.off", "Connections", "VPN off", "VPN off", Icons.shield),
    MomentKind("spot.on", "Connections", "Hotspot on", "Hotspot on", Icons.wifi), MomentKind("spot.off", "Connections", "Hotspot off", "Hotspot off", Icons.wifi),
    MomentKind("plane.on", "Connections", "Airplane mode on", "Airplane on", Icons.next), MomentKind("plane.off", "Connections", "Airplane mode off", "Airplane off", Icons.next),
    MomentKind("usb", "Connections", "USB device connected", "USB device", Icons.bolt),
    MomentKind("unlock", "Phone", "Phone unlocked", "Welcome", Icons.lock), MomentKind("turn.on", "Phone", "Auto-rotate on", "Rotate on", Icons.loop), MomentKind("turn.off", "Phone", "Auto-rotate off", "Rotate off", Icons.loop),
    MomentKind("place.on", "Phone", "Location on", "Location on", Icons.check), MomentKind("place.off", "Phone", "Location off", "Location off", Icons.check),
    MomentKind("dark", "Phone", "Dark theme on", "Dark", Icons.moon), MomentKind("light", "Phone", "Light theme on", "Light", Icons.light),
    MomentKind("auto.on", "Phone", "Adaptive brightness on", "Auto light", Icons.light), MomentKind("auto.off", "Phone", "Adaptive brightness off", "Auto off", Icons.light))

/** Watches for the small changes that get a short pop-up. Listens only while at least one is on. */
class Moments(private val s: AccessibilityService, private val scope: CoroutineScope) {
    private val cap = Capsule.get(s); private val k = CapLook.get(s); private val h = Handler(Looper.getMainLooper()); private var on = false; private var ready = 0L
    private var ending: Job? = null; private var night = s.resources.configuration.isNightModeActive
    fun say(what: String, text: String? = null) {
        if (!k.moments.has(what) || SystemClock.elapsedRealtime() < ready) return
        val m = MomentKinds.first { it.id == what }; val own = k.momentTexts.lines().firstOrNull { it.substringBefore('\t') == what }?.substringAfter('\t')?.takeIf { it.isNotBlank() }
        cap.moment = MomentItem(what, m.icon, own ?: text ?: m.text, k.momentColors.color(what) ?: 0); Link.log("moment $what")
        ending?.cancel(); ending = scope.launch { delay(k.momentsFor * 1000L); cap.moment = null }
    }
    /** How each thing is now, by the part of its name before the dot. Android also announces things that didn't change: a Pixel's hidden adaptive saving says "Battery Saver changed" while it stays off. */
    private val state = mutableMapOf<String, String>()
    private fun turned(what: String, of: String = what.substringBefore('.')) { if (state.put(of, what) != what) say(what) }
    private fun Boolean.named(name: String) = "$name.${if (this) "on" else "off"}"
    private fun saver() = s.getSystemService(PowerManager::class.java).isPowerSaveMode.named("saver")
    private fun quiet() = (s.getSystemService(NotificationManager::class.java).currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL).named("dnd")
    private fun ringer(mode: Int) = when (mode) { 0 -> "silent"; 1 -> "vibrate"; else -> "ring" }
    private fun turns() = (Settings.System.getInt(s.contentResolver, "accelerometer_rotation", 0) == 1).named("turn")
    private fun auto() = (Settings.System.getInt(s.contentResolver, "screen_brightness_mode", 0) == 1).named("auto")
    /** Takes note of how things are, without a word. */
    private fun look() { state.clear(); listOf(saver(), quiet(), turns(), auto(), (Settings.Global.getInt(s.contentResolver, "airplane_mode_on", 0) == 1).named("plane"), s.getSystemService(LocationManager::class.java).isLocationEnabled.named("place")).forEach { state[it.substringBefore('.')] = it }
        state["ringer"] = ringer(s.getSystemService(AudioManager::class.java).ringerMode) }
    private val told = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { when (i.action) {
        AudioManager.RINGER_MODE_CHANGED_ACTION -> if (!isInitialStickyBroadcast) turned(ringer(i.getIntExtra(AudioManager.EXTRA_RINGER_MODE, 2)), "ringer")
        NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> turned(quiet())
        PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> turned(saver())
        Intent.ACTION_BATTERY_LOW -> say("low"); Intent.ACTION_POWER_DISCONNECTED -> say("unplug")
        BluetoothAdapter.ACTION_STATE_CHANGED -> when (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0)) { BluetoothAdapter.STATE_ON -> say("bt.on"); BluetoothAdapter.STATE_OFF -> say("bt.off") }
        Intent.ACTION_AIRPLANE_MODE_CHANGED -> turned(i.getBooleanExtra("state", false).named("plane"))
        "android.net.wifi.WIFI_AP_STATE_CHANGED" -> if (!isInitialStickyBroadcast) when (i.getIntExtra("wifi_state", 0)) { 13 -> say("spot.on"); 11 -> say("spot.off") }
        UsbManager.ACTION_USB_DEVICE_ATTACHED -> say("usb")
        LocationManager.MODE_CHANGED_ACTION -> turned(i.getBooleanExtra(LocationManager.EXTRA_LOCATION_ENABLED, false).named("place"))
    } } }
    private val sounds = object : AudioDeviceCallback() {
        private fun bud(d: AudioDeviceInfo) = d.isSink && d.type in setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET)
        override fun onAudioDevicesAdded(l: Array<out AudioDeviceInfo>) { l.firstOrNull(::bud)?.let { say("buds.on", it.productName?.toString()?.takeIf { n -> n.isNotBlank() && n != android.os.Build.MODEL }) } }
        override fun onAudioDevicesRemoved(l: Array<out AudioDeviceInfo>) { if (l.any(::bud)) say("buds.off") }
    }
    private fun net(name: String) = object : ConnectivityManager.NetworkCallback() { private val seen = mutableSetOf<Network>()
        override fun onAvailable(n: Network) { h.post { if (seen.add(n) && seen.size == 1) say("$name.on") } }
        override fun onLost(n: Network) { h.post { if (seen.remove(n) && seen.isEmpty()) say("$name.off") } } }
    private var nets = listOf<ConnectivityManager.NetworkCallback>()
    private val settings = object : ContentObserver(h) { override fun onChange(self: Boolean, uri: Uri?) { when (uri?.lastPathSegment) {
        "accelerometer_rotation" -> turned(turns())
        "screen_brightness_mode" -> turned(auto()) } } }
    fun theme(c: Configuration) { if (c.isNightModeActive != night) { night = c.isNightModeActive; say(if (night) "dark" else "light") } }
    fun listen(want: Boolean) {
        if (want == on) return; on = want; val cm = s.getSystemService(ConnectivityManager::class.java); val audio = s.getSystemService(AudioManager::class.java)
        if (!want) { runCatching { s.unregisterReceiver(told) }; audio.unregisterAudioDeviceCallback(sounds); nets.forEach { n -> runCatching { cm.unregisterNetworkCallback(n) } }; nets = emptyList(); s.contentResolver.unregisterContentObserver(settings); return }
        look(); ready = SystemClock.elapsedRealtime() + 1500 // Android first reports how things are now. Only changes count.
        s.registerReceiver(told, IntentFilter().apply { listOf(AudioManager.RINGER_MODE_CHANGED_ACTION, NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED, PowerManager.ACTION_POWER_SAVE_MODE_CHANGED, Intent.ACTION_BATTERY_LOW, Intent.ACTION_POWER_DISCONNECTED, BluetoothAdapter.ACTION_STATE_CHANGED,
            Intent.ACTION_AIRPLANE_MODE_CHANGED, "android.net.wifi.WIFI_AP_STATE_CHANGED", UsbManager.ACTION_USB_DEVICE_ATTACHED, LocationManager.MODE_CHANGED_ACTION).forEach(::addAction) }, Context.RECEIVER_EXPORTED)
        audio.registerAudioDeviceCallback(sounds, h)
        nets = listOf("wifi" to NetworkCapabilities.TRANSPORT_WIFI, "vpn" to NetworkCapabilities.TRANSPORT_VPN).map { (n, t) -> net(n).also { cb -> runCatching { cm.registerNetworkCallback(NetworkRequest.Builder().addTransportType(t).apply { if (t == NetworkCapabilities.TRANSPORT_VPN) removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) }.build(), cb) } } }
        listOf("accelerometer_rotation", "screen_brightness_mode").forEach { s.contentResolver.registerContentObserver(Settings.System.getUriFor(it), false, settings) }
    }
}

/** The same color, light enough to read on the black capsule. Some apps use one that is nearly black. */
fun onWhite(v: Int): Int { val full = v or 0xFF000000.toInt(); for (i in 0..10) { val it = androidx.core.graphics.ColorUtils.blendARGB(full, 0xFF000000.toInt(), i / 10f); if (androidx.core.graphics.ColorUtils.calculateContrast(it, -1) >= 5.0) return it }; return 0xFF10211D.toInt() }
fun onBlack(v: Int): Int { val full = v or 0xFF000000.toInt(); for (i in 0..10) { val it = androidx.core.graphics.ColorUtils.blendARGB(full, -1, i / 10f); if (androidx.core.graphics.ColorUtils.calculateContrast(it, 0xFF000000.toInt()) >= 10.0) return it }; return -1 }

/** Reads a notification into something the capsule can show. */
/** Whether a call's button takes the call, or ends it. Android's own call notices say so. Otherwise its color tells, and then its name. */
private fun role(a: Notification.Action, x: android.os.Bundle, takes: Boolean): Boolean {
    val said = (if (takes) listOf(Notification.EXTRA_ANSWER_INTENT) else listOf(Notification.EXTRA_HANG_UP_INTENT, Notification.EXTRA_DECLINE_INTENT)).mapNotNull { x.getParcelable(it, PendingIntent::class.java) }
    if (said.isNotEmpty()) return a.actionIntent in said
    val ink = (a.title as? android.text.Spanned)?.getSpans(0, a.title.length, android.text.style.ForegroundColorSpan::class.java)?.firstOrNull()?.foregroundColor
    if (ink != null) { val h = FloatArray(3); android.graphics.Color.colorToHSV(ink, h); if (h[1] > .3f) return if (takes) h[0] in 80f..170f else h[0] < 20f || h[0] > 340f }
    val t = a.title.toString().lowercase(); return (if (takes) listOf("answer", "accept") else listOf("hang up", "end", "decline", "reject", "dismiss")).any { Regex("\\b$it\\b") in t }
}
fun noteItem(c: Context, n: android.service.notification.StatusBarNotification, kind: String, tint: Int? = null, level: Int = 0, live: Boolean = false): NoteItem? = runCatching {
    val o = n.notification; val x = o.extras; fun t(k: String) = x.getCharSequence(k)?.toString()?.trim().orEmpty()
    val app = c.packageManager.run { runCatching { getApplicationLabel(getApplicationInfo(n.packageName, 0)).toString() }.getOrDefault("") }
    val top = x.getInt(Notification.EXTRA_PROGRESS_MAX, 0); val at = x.getInt(Notification.EXTRA_PROGRESS, 0)
    val pic = (o.getLargeIcon() ?: o.smallIcon)?.loadDrawable(c)?.let { d -> if (o.getLargeIcon() == null) d.setTint(if (o.color == 0) -1 else onBlack(o.color)); val b = android.graphics.Bitmap.createBitmap(120, 120, android.graphics.Bitmap.Config.ARGB_8888); d.setBounds(0, 0, 120, 120); d.draw(android.graphics.Canvas(b)); b }
    val face = if (level > 0 || live) runCatching { c.packageManager.getApplicationIcon(n.packageName).toBitmap(120, 120).asImageBitmap() }.getOrNull() else null
    val all = o.actions.orEmpty().filter { it.actionIntent != null && !it.title.isNullOrBlank() }
    NoteItem(n.key, kind, n.packageName, t(Notification.EXTRA_TITLE).let { n -> n.split(": ").let { if (it.size == 2 && it[0] == it[1]) it[0] else n } }.ifEmpty { app }, t(Notification.EXTRA_TEXT).ifEmpty { t(Notification.EXTRA_SUB_TEXT) }, tint ?: if (o.color == 0) 0 else o.color or 0xFF000000.toInt(), if (kind == "record") null else if (live && o.getLargeIcon() == null && face != null) face else pic?.asImageBitmap(),
        all.filter { it.remoteInputs == null }.map { it.title.toString() to it.actionIntent }, all.firstNotNullOfOrNull { a -> a.remoteInputs?.firstOrNull { it.allowFreeFormInput }?.let { a.actionIntent to it } }, o.contentIntent,
        if (top > 0 && !x.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)) (at.toFloat() / top).coerceIn(0f, 1f) else null, if ((kind == "call" || kind == "record") && x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)) o.`when` else null,
        level, app, face, live, o.shortCriticalText?.toString()?.trim()?.takeIf { it.isNotEmpty() }, o.getLargeIcon() == null && kind != "record" && !(live && face != null), if (kind == "call") all.firstOrNull { role(it, x, false) }?.title?.toString() else null, if (kind == "call") all.firstOrNull { role(it, x, true) }?.title?.toString() else null)
}.onFailure { Link.log("cannot read a notification: ${it.javaClass.simpleName}") }.getOrNull()
