/*
 * The idea of triggers and actions, and the Quick Settings tiles, follow Essentials (https://github.com/sameerasw/essentials),
 * Copyright (c) 2026 sameerasw.com, MIT. See BORROWED.md. Taken from domain/diy, CombinedActionExecutor.kt and services/tiles.
 * Changed 2026-12-29: our own small rules engine.
 */
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.StatusBarManager
import android.app.TimePickerDialog
import android.content.*
import android.graphics.drawable.Icon
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** One rule: when [trigger] happens, run [acts] in order. [with] holds the apps, the time or the battery level. */
data class Rule(val id: String, val on: Boolean, val trigger: String, val with: String, val acts: List<String>, val name: String = "", val days: Int = 127, val only: String = "") {
    fun json(): JSONObject = JSONObject().put("id", id).put("on", on).put("trigger", trigger).put("with", with).put("acts", JSONArray(acts)).put("name", name).put("days", days).put("only", only)
    companion object { fun of(j: JSONObject) = Rule(j.getString("id"), j.getBoolean("on"), j.getString("trigger"), j.getString("with"), j.getJSONArray("acts").let { a -> List(a.length()) { a.getString(it) } }, j.optString("name"), j.optInt("days", 127), j.optString("only")) }
}
val Triggers = listOf("plug" to "Charger connected", "unplug" to "Charger removed", "low" to "Battery is low", "time" to "At a time", "open" to "An app opens", "close" to "You leave an app", "unlock" to "Phone unlocked", "off" to "Screen turns off", "ears" to "Headphones connected", "noears" to "Headphones removed")
/** Actions only rules offer, on top of the shared list. */
val Does = listOf(Act("torchon", "Flashlight on", Icons.light), Act("torchoff", "Flashlight off", Icons.light), Act("ring", "Sound on", Icons.sound), Act("vibrate", "Vibrate only", Icons.bell), Act("vol0", "Media volume 0%", Icons.sound), Act("vol30", "Media volume 30%", Icons.sound), Act("vol70", "Media volume 70%", Icons.sound),
    Act("awakeon", "Keep the screen on", Icons.timer), Act("awakeoff", "Stop keeping it on", Icons.timer), Act("hion", "Pulsar on", Icons.light), Act("hioff", "Pulsar off", Icons.light), Act("capon", "Event Horizon on", Icons.pill), Act("capoff", "Event Horizon off", Icons.pill), Act("nighton", "Night light on", Icons.moon), Act("nightoff", "Night light off", Icons.moon), Act("aodon", "Afterglow on", Icons.lock), Act("aodoff", "Afterglow off", Icons.lock))
val Waits = listOf(Act("wait5", "Wait 5 seconds", Icons.timer), Act("wait30", "Wait 30 seconds", Icons.timer), Act("wait300", "Wait 5 minutes", Icons.timer))
/** Conditions a rule can also ask for. All chosen ones must be true. */
val Onlys = listOf("power" to "Charging", "battery" to "Not charging", "wifi" to "On Wi-Fi", "ears" to "Headphones on", "dark" to "Dark theme on", "quiet" to "Do Not Disturb on", "day" to "Between 7:00 and 22:00", "nights" to "Between 22:00 and 7:00")
fun doName(c: Context, id: String) = Waits.firstOrNull { it.id == id }?.name ?: Does.firstOrNull { it.id == id }?.name ?: actName(c, id)

class Rules private constructor(private val app: Context) {
    private val p = app.getSharedPreferences("rules", Context.MODE_PRIVATE)
    var all by mutableStateOf(runCatching { JSONArray(p.getString("all", "[]")).let { a -> List(a.length()) { Rule.of(a.getJSONObject(it)) } } }.getOrDefault(emptyList())); private set
    fun save(r: Rule) = write(if (all.any { it.id == r.id }) all.map { if (it.id == r.id) r else it } else all + r)
    fun drop(id: String) = write(all.filter { it.id != id })
    private fun write(l: List<Rule>) { all = l; p.edit().putString("all", JSONArray(l.map { it.json() }).toString()).apply(); alarm() }
    val seesApps get() = all.any { it.on && (it.trigger == "open" || it.trigger == "close") }

    fun fire(trigger: String, fits: (Rule) -> Boolean = { true }) = all.filter { it.on && it.trigger == trigger && fits(it) && today(it) && met(it) }.forEach(::play)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    /** Runs a rule's steps in order. A wait holds back the ones after it. */
    fun play(r: Rule) { Link.log("rule ${r.trigger} runs ${r.acts}"); var at = 0L; r.acts.forEach { a -> if (a.startsWith("wait")) at += a.drop(4).toLong() * 1000 else if (at == 0L) run(a) else main.postDelayed({ run(a) }, at) } }
    private fun today(r: Rule) = r.days shr (java.time.LocalDate.now().dayOfWeek.value - 1) and 1 == 1
    private fun met(r: Rule) = r.only.lines().filter { it.isNotEmpty() }.all { o -> when (o) {
        "power", "battery" -> (app.getSystemService(android.os.BatteryManager::class.java).isCharging) == (o == "power")
        "wifi" -> app.getSystemService(android.net.ConnectivityManager::class.java).run { getNetworkCapabilities(activeNetwork) }?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
        "ears" -> app.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in Ears.kinds }
        "dark" -> app.resources.configuration.isNightModeActive; "quiet" -> app.getSystemService(android.app.NotificationManager::class.java).currentInterruptionFilter > 1
        "day", "nights" -> (java.time.LocalTime.now().hour in 7..21) == (o == "day"); else -> true } }
    private fun run(id: String) { runCatching {
        val audio = app.getSystemService(AudioManager::class.java); val h = HiLight.get(app)
        when (id) {
            "torchon", "torchoff" -> { val m = app.getSystemService(android.hardware.camera2.CameraManager::class.java); m.cameraIdList.firstOrNull { m.getCameraCharacteristics(it)[android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE] == true }?.let { m.setTorchMode(it, id == "torchon") } }
            "ring" -> audio.ringerMode = AudioManager.RINGER_MODE_NORMAL; "vibrate" -> audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
            "vol0", "vol30", "vol70" -> audio.setStreamVolume(AudioManager.STREAM_MUSIC, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * id.drop(3).toInt() / 100, 0)
            "awakeon", "awakeoff" -> Alerts.get(app).keep(id == "awakeon"); "hion", "hioff" -> h.set(on = id == "hion"); "capon", "capoff" -> Capsule.get(app).on = id == "capon"
            "nighton", "nightoff" -> Sys.get(app).set("secure", "night_display_activated", if (id == "nighton") "1" else "0"); "aodon", "aodoff" -> Sys.get(app).set("secure", "doze_always_on", if (id == "aodon") "1" else "0")
            // A rule can't start another one, so two can never chase each other.
            else -> if (id.startsWith("look:")) Looks.use(app, id) else if (!id.startsWith("rule:")) Extras.get(app).auto?.invoke(id)
        }
    }.onFailure { Link.log("rule could not do $id: $it") } }

    /** Wakes at the next time any rule asks for. Android may run it a few minutes late to save battery. */
    fun alarm() {
        val m = app.getSystemService(AlarmManager::class.java); val i = PendingIntent.getBroadcast(app, 7, Intent(app, RuleClock::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val next = all.filter { it.on && it.trigger == "time" }.mapNotNull { it.with.toIntOrNull() }.minOfOrNull { min -> Calendar.getInstance().run { set(Calendar.HOUR_OF_DAY, min / 60); set(Calendar.MINUTE, min % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1); timeInMillis } }
        if (next == null) m.cancel(i) else { p.edit().putLong("next", next).apply(); m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, i) }
    }
    fun ring() { val due = Calendar.getInstance().apply { timeInMillis = p.getLong("next", 0) }.run { get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE) }; fire("time") { it.with == "$due" }; alarm() }
    companion object { @Volatile private var one: Rules? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: Rules(c.applicationContext).also { one = it } } }
}
class RuleClock : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { when (i.action) { null -> Rules.get(c).ring(); "quiet" -> HiLight.get(c).send(); else -> { Rules.get(c).alarm(); HiLight.get(c).send() } } } }

/** Hears headphones come and go. The first call only says what is already there. */
class Ears(private val c: Context) : AudioDeviceCallback() {
    private val a = c.getSystemService(AudioManager::class.java); private var first = true
    private fun ear(l: Array<out AudioDeviceInfo>) = l.any { it.isSink && it.type in kinds }
    companion object { val kinds = setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET) }
    fun start() { first = true; a.registerAudioDeviceCallback(this, null) }
    fun stop() = a.unregisterAudioDeviceCallback(this)
    override fun onAudioDevicesAdded(l: Array<out AudioDeviceInfo>) { if (first) { first = false; return }; if (ear(l)) Rules.get(c).fire("ears") }
    override fun onAudioDevicesRemoved(l: Array<out AudioDeviceInfo>) { if (ear(l)) Rules.get(c).fire("noears") }
}

private fun say(c: Context, r: Rule) = Triggers.first { it.first == r.trigger }.second + when (r.trigger) {
    "time" -> r.with.toIntOrNull()?.let { ": %d:%02d".format(it / 60, it % 60) } ?: ""; "low" -> ": ${r.with}%"
    "open", "close" -> r.with.lines().filter { it.isNotEmpty() }.let { l -> if (l.isEmpty()) "" else ": " + actName(c, "app:${l[0]}").removePrefix("Open ") + if (l.size > 1) " and ${l.size - 1} more" else "" }; else -> "" }
@Composable fun RoutinesScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; val rules = Rules.get(ctx); val live = Capsule.get(ctx).live; val c = MaterialTheme.colorScheme
    Page("Automations", back, Modifier.growsFrom(route)) {
        item { Button({ if (!live) open("capsetup/routines") else "r${System.currentTimeMillis()}".let { rules.save(Rule(it, true, "plug", "", emptyList())); open("rule/$it") } }, modifier = Modifier.rise(0).fillMaxWidth().heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text(if (live) "New rule" else "Quick setup first", style = MaterialTheme.typography.titleMedium) } }
        if (rules.all.isEmpty()) item { Note("When something happens, PXLnation does something for you. For example: when headphones connect, play music.") } else item { Heading("Your rules") }
        itemsIndexed(rules.all, key = { _, r -> r.id }) { i, r -> SegmentRow(i, rules.all.size, r.name.ifEmpty { say(ctx, r) }, (if (r.name.isEmpty()) "" else say(ctx, r) + ". ") + if (r.acts.isEmpty()) "Does nothing yet" else r.acts.joinToString(", ") { doName(ctx, it) } + if (r.on) "" else " (off)", Modifier.padding(bottom = 3.dp).growsFrom("rule/${r.id}"), { open("rule/${r.id}") }) { Blob(MaterialShapes.Cookie6Sided, 48.dp, if (r.on) Amber else c.secondaryContainer, if (r.on) OnAmber else c.onSecondaryContainer, it) { LineIcon(Icons.loop, 22.dp) } } }
        about("What your rules need: charging, battery, headphones, and which app is in front only if a rule uses apps. It all stays on this phone.", "Essentials", ESS, open)
    }
}
@Composable fun RuleScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; val rules = Rules.get(ctx); val r = rules.all.firstOrNull { it.id == route.substringAfter('/') }; if (r == null) { LaunchedEffect(Unit) { back() }; return }
    val list = rememberApps(remember { r.with }); val offers = remember { Waits + Looks.acts(ctx) + Does + Acts.filter { it.id !in setOf("none", "flash", "volume", "back") } }
    fun put(x: Rule) = rules.save(x)
    fun clock() = (r.with.toIntOrNull() ?: 480).let { m -> TimePickerDialog(ctx, { _, h, n -> put(r.copy(with = "${h * 60 + n}")) }, m / 60, m % 60, android.text.format.DateFormat.is24HourFormat(ctx)).show() }
    Page("Rule", back, Modifier.growsFrom(route)) {
        item { SwitchCard(r.on, if (r.on) "On" else "Off", if (r.acts.isEmpty()) "Pick what it does below" else "", Modifier.rise(0)) { put(r.copy(on = it)) } }
        item { OutlinedTextField(r.name, { put(r.copy(name = it.take(40))) }, Modifier.padding(top = 12.dp).fillMaxWidth(), label = { Text("Name") }, placeholder = { Text(say(ctx, r)) }, singleLine = true, shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)) }
        item { Heading("When") }
        item { Choice(Triggers, r.trigger) { t -> if (t != r.trigger) put(r.copy(trigger = t, with = when (t) { "time" -> "480"; "low" -> "20"; else -> "" })) } }
        if (r.trigger == "time") item { FilledTonalButton(::clock, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text(say(ctx, r).replace("At a time: ", "Every day at "), style = MaterialTheme.typography.titleMedium) } }
        if (r.trigger == "time") item { Note("Android may run it a few minutes late to save battery.") }
        if (r.trigger == "low") item { Column(Modifier.padding(top = 12.dp)) { Amount("Battery level", r.with.toIntOrNull() ?: 20, 5..80, "${r.with}%") { put(r.copy(with = "$it")) } } }
        item { Heading("On these days") }
        item { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) { java.time.DayOfWeek.entries.forEachIndexed { i, d -> val on = r.days shr i and 1 == 1; val l = java.util.Locale.getDefault()
            ToggleButton(on, { put(r.copy(days = (r.days xor (1 shl i)).let { if (it == 0) 127 else it })) }, Modifier.weight(1f).heightIn(min = 52.dp).semantics { contentDescription = d.getDisplayName(java.time.format.TextStyle.FULL, l) }, contentPadding = PaddingValues(0.dp)) { Text(d.getDisplayName(java.time.format.TextStyle.NARROW, l)) } } } }
        item { Heading("Only if") }
        item { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Onlys.forEach { (id, name) -> val on = r.only.has(id); FilterChip(on, { put(r.copy(only = r.only.with(id, !on))) }, { Text(name) }, Modifier.heightIn(min = 48.dp)) } } }
        item { Heading("Do") }
        if (r.acts.isNotEmpty()) item { Column { Note("In this order: " + r.acts.joinToString(", then ") { doName(ctx, it).lowercase() } + "."); FilledTonalButton({ rules.play(r) }, modifier = Modifier.padding(vertical = 12.dp).fillMaxWidth().heightIn(min = tall(56.dp)), shapes = ButtonDefaults.shapes()) { Text("Try it now") } } }
        itemsIndexed(offers, key = { _, a -> a.id }) { i, a -> val at = r.acts.indexOf(a.id)
            Toggle(i, offers.size, a.name, if (at >= 0 && r.acts.size > 1) "Step ${at + 1}" else "", a.icon, at >= 0, Modifier.padding(bottom = 3.dp)) { put(r.copy(acts = if (it) r.acts + a.id else r.acts - a.id)) } }
        if (r.trigger == "open" || r.trigger == "close") { item { Heading("For these apps") }; apps(list, r.with) { put(r.copy(with = it)) } }
        item { OutlinedButton({ val n = "r${System.currentTimeMillis()}"; rules.save(r.copy(id = n, name = r.name.ifEmpty { say(ctx, r) }.take(33) + " copy")); back() }, modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = tall(56.dp)), shapes = ButtonDefaults.shapes()) { Text("Make a copy") } }
        item { OutlinedButton({ rules.drop(r.id); back() }, modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = tall(56.dp)), shapes = ButtonDefaults.shapes()) { Text("Delete this rule") } }
    }
}

/** A Quick Settings tile for one switch. */
abstract class Quick(private val which: Int) : TileService() {
    private fun draw() { val t = qsTile ?: return; val k = Quicks[which]; val ready = k.ready(this); t.state = if (ready && k.on(this)) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE; t.subtitle = if (!ready) "Set up" else if (k.on(this)) "On" else "Off"; t.updateTile() }
    override fun onStartListening() = draw()
    override fun onClick() { val k = Quicks[which]
        if (k.ready(this)) { k.set(this, !k.on(this)); draw() }
        else startActivityAndCollapse(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)) }
}
class QuickLight : Quick(0); class QuickAwake : Quick(1); class QuickCapsule : Quick(2); class QuickGlow : Quick(3); class QuickEdges : Quick(4); class QuickAod : Quick(5)
/** A tile that runs whatever you choose. */
abstract class Own(private val n: Int) : TileService() {
    override fun onStartListening() { val x = Extras.get(this); val a = x.act("g.tile$n"); qsTile?.run { label = x.tileName(n).ifBlank { if (a == "none") "My tile $n" else actName(this@Own, a) }; subtitle = if (a == "none") "Set up" else null; state = Tile.STATE_INACTIVE; updateTile() } }
    override fun onClick() { val x = Extras.get(this); val a = x.act("g.tile$n"); val run = x.act; if (a != "none" && run != null) run(a) else startActivityAndCollapse(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)) }
}
class Own1 : Own(1); class Own2 : Own(2); class Own3 : Own(3)
class QuickKind(val name: String, val type: Class<out Quick>, val icon: ImageVector, val art: Int, val ready: (Context) -> Boolean, val on: (Context) -> Boolean, val set: (Context, Boolean) -> Unit)
val Quicks = listOf(
    QuickKind("Pulsar", QuickLight::class.java, Icons.light, R.drawable.tile_light, { Link.helper != null && Link.lights > 0 }, { HiLight.get(it).on }, { c, v -> HiLight.get(c).set(on = v) }),
    QuickKind("Keep screen on", QuickAwake::class.java, Icons.timer, R.drawable.tile_timer, { Capsule.get(it).live }, { Alerts.get(it).awake != 0L }, { c, v -> Alerts.get(c).keep(v) }),
    QuickKind("Event Horizon", QuickCapsule::class.java, Icons.pill, R.drawable.tile_pill, { Capsule.get(it).live }, { Capsule.get(it).on }, { c, v -> Capsule.get(c).on = v }),
    QuickKind("Flare", QuickGlow::class.java, Icons.bell, R.drawable.tile_bell, { Capsule.get(it).run { live && hears } }, { Extras.get(it).glow }, { c, v -> Extras.get(c).glow = v }),
    QuickKind("Orbit", QuickEdges::class.java, Icons.swipe, R.drawable.tile_swipe, { Capsule.get(it).live }, { Extras.get(it).edges }, { c, v -> Extras.get(c).edges = v }),
    QuickKind("Afterglow", QuickAod::class.java, Icons.lock, R.drawable.tile_lock, { Sys.get(it).allowed }, { Sys.get(it).int("secure", "doze_always_on", 0) == 1 }, { c, v -> Sys.get(c).set("secure", "doze_always_on", if (v) "1" else "0") }))
@Composable fun TilesScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; var said by remember { mutableStateOf("") }; val c = MaterialTheme.colorScheme
    Page("Quick Settings tiles", back, Modifier.growsFrom(route)) {
        item { Heading("Tap to add") }
        itemsIndexed(Quicks) { i, q -> SegmentRow(i, Quicks.size, q.name, if (q.ready(ctx)) "Ready" else "Set up this module first", Modifier.padding(bottom = 3.dp), {
            ctx.getSystemService(StatusBarManager::class.java).requestAddTileService(ComponentName(ctx, q.type), q.name, Icon.createWithResource(ctx, q.art), ctx.mainExecutor) { r -> said = when (r) { StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "${q.name} was added."; StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "${q.name} is already there."; else -> "" } }
        }) { Blob(MaterialShapes.Cookie7Sided, 48.dp, c.secondaryContainer, c.onSecondaryContainer, it) { LineIcon(q.icon, 22.dp) } } }
        item { Heading("Your own tiles") }
        (1..3).forEach { n -> item { val x = Extras.get(ctx); val type = listOf(Own1::class.java, Own2::class.java, Own3::class.java)[n - 1]
            Column(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(3.dp)) {
                Pick(0, 2, "Tile $n does", actName(ctx, x.act("g.tile$n")), Icons.grid) { open("act/g.tile$n") }
                Pick(1, 2, "Add tile $n", "To Quick Settings", Icons.down) { ctx.getSystemService(StatusBarManager::class.java).requestAddTileService(ComponentName(ctx, type), x.tileName(n).ifBlank { "My tile $n" }, Icon.createWithResource(ctx, R.drawable.tile_star), ctx.mainExecutor) {} }
                if (x.act("g.tile$n") != "none") OutlinedTextField(x.tileName(n), { x.tileName(n, it.take(20)) }, Modifier.padding(top = 8.dp).fillMaxWidth(), label = { Text("Name") }, placeholder = { Text(actName(ctx, x.act("g.tile$n"))) }, singleLine = true, shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)) } } }
        item { Note(said.ifEmpty { "Swipe down twice from the top of the screen to find your tiles." }) }
        about("Nothing. Tiles only switch PXLnation's own modules.", "Essentials", ESS, open)
    }
}
