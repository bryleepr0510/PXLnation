@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.content.Intent
import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

const val ESS = "By Sameera Sandakelum and contributors, MIT"
/** True once the helper has given PXLnation the one-time permission. */
@Composable fun mayWrite(): Boolean { val c = LocalContext.current; var ok by remember { mutableStateOf(Sys.get(c).allowed) }; LaunchedEffect(Unit) { while (true) { ok = Sys.get(c).allowed; delay(1000) } }; return ok }
/** Leads to setup when something is missing. */
fun LazyListScope.gate(ok: Boolean, once: Boolean, route: String, open: (String) -> Unit) { if (!ok) item {
    val c = MaterialTheme.colorScheme
    SpringCard(List(4) { 36.dp }, c.secondaryContainer, Modifier.fillMaxWidth().padding(bottom = 12.dp).growsFrom("setup/$route"), c.onSecondaryContainer, { open("setup/$route") }) { p -> Row(Modifier.padding(16.dp, 14.dp, 20.dp, 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Blob(MaterialShapes.Cookie9Sided, 44.dp, c.primary, c.onPrimary, p) { LineIcon(Icons.wifi, 22.dp) }
        Column(Modifier.weight(1f)) { Text("Needs the helper" + if (once) " once" else "", style = MaterialTheme.typography.titleMedium); Text(if (once) "Tap to set it up. After that, this keeps working without it." else "Tap to set it up or start it again.", style = MaterialTheme.typography.bodyMedium) }
        LineIcon(Icons.next, 20.dp) } }
} }
/** Puts Android's own settings back. */
fun LazyListScope.putBack(ids: Array<String>, after: () -> Unit) = item { val s = Sys.get(LocalContext.current); var n by remember { mutableIntStateOf(0) }
    OutlinedButton({ s.undo(*ids); n++; after() }, modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 56.dp), shapes = ButtonDefaults.shapes()) { Text(if (n > 0) "Back to how it was" else "Put it back how it was") } }
@Composable fun Choice(names: List<Pair<String, String>>, now: String, enabled: Boolean = true, pick: (String) -> Unit) = Choices(names, now, enabled = enabled, pick = pick)
/** Every app on the phone with a switch. Chosen ones come first when the page opens. */
@Composable fun rememberApps(first: String): List<Pair<String, String>> { val ctx = LocalContext.current; return produceState(emptyList<Pair<String, String>>()) { value = withContext(Dispatchers.IO) { ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName to it.loadLabel(ctx.packageManager).toString() }.distinctBy { it.first }.filter { it.first != ctx.packageName }.sortedWith(compareBy({ !first.has(it.first) }, { it.second.lowercase() })) } }.value }
fun LazyListScope.apps(list: List<Pair<String, String>>, chosen: String, sub: String = "", set: (String) -> Unit) = itemsIndexed(list, key = { _, a -> a.first }) { i, (pkg, name) ->
    val ctx = LocalContext.current; val on = chosen.has(pkg); val icon by produceState<ImageBitmap?>(null, pkg) { value = withContext(Dispatchers.IO) { runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull() } }
    SegmentRow(i, list.size, name, if (on) sub else "", Modifier.padding(bottom = 3.dp).semantics { role = Role.Switch; toggleableState = androidx.compose.ui.state.ToggleableState(on) }, { set(chosen.with(pkg, !on)) }, { AmberSwitch(on) }) { Box(Modifier.size(48.dp), Alignment.Center) { icon?.let { Image(it, null, Modifier.size(40.dp)) } } }
}

private val StatusNames = listOf("battery" to "Battery", "clock" to "Clock", "wifi" to "Wi-Fi", "mobile" to "Mobile signal", "airplane" to "Airplane mode", "bluetooth" to "Bluetooth", "alarm_clock" to "Alarm", "zen" to "Do Not Disturb", "volume" to "Vibrate or silent", "mute" to "Mute", "rotate" to "Auto-rotate", "headset" to "Headphones", "hotspot" to "Hotspot", "cast" to "Casting", "nfc" to "NFC", "vpn" to "VPN", "data_saver" to "Data Saver", "managed_profile" to "Work profile", "no_calling" to "No calling")
private val StatusIcons by lazy { mapOf("battery" to Icons.battery, "clock" to Icons.timer, "wifi" to Icons.wifi, "mobile" to Icons.signal, "airplane" to Icons.plane, "bluetooth" to Icons.blue, "alarm_clock" to Icons.bell, "zen" to Icons.moon, "volume" to Icons.sound, "mute" to Icons.mute,
    "rotate" to Icons.loop, "headset" to Icons.phones, "hotspot" to Icons.spot, "cast" to Icons.cast, "nfc" to Icons.code, "vpn" to Icons.shield, "data_saver" to Icons.down, "managed_profile" to Icons.user, "no_calling" to Icons.call) }
private val least by lazy { StatusNames.map { it.first }.toSet() - setOf("battery", "clock") }
private val clean by lazy { least - setOf("wifi", "mobile", "airplane", "zen") }
@Composable fun IconsScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val s = Sys.get(LocalContext.current); val ok = mayWrite(); fun read() = s.get("secure", "icon_blacklist").orEmpty().split(',').filter { it.isNotBlank() && it != "null" }
    var off by remember { mutableStateOf(read()) }; var secs by remember { mutableStateOf(s.int("secure", "clock_seconds", 0) == 1) }
    Page("Status bar icons", back, Modifier.growsFrom(route)) {
        gate(ok, true, "icons", open)
        if (ok) item { Column { Heading("Quick sets"); Choices(listOf(0 to "Everything", 1 to "Clean", 2 to "Essentials"), if (off.isEmpty()) 0 else if (off.toSet() == clean) 1 else if (off.toSet() == least) 2 else -1) { n -> val new = if (n == 0) emptySet() else if (n == 1) clean else least; if (s.set("secure", "icon_blacklist", new.joinToString(","))) off = new.toList() } } }
        item { Heading("Show in the status bar") }
        itemsIndexed(StatusNames) { i, (id, name) -> val on = id !in off
            SegmentRow(i, StatusNames.size, name, "", Modifier.padding(bottom = 3.dp).semantics { role = Role.Switch; toggleableState = androidx.compose.ui.state.ToggleableState(on) }, if (!ok) null else ({ val n = if (on) off + id else off - id; if (s.set("secure", "icon_blacklist", n.joinToString(","))) off = n }), { AmberSwitch(on, ok) }) { Blob(MaterialShapes.Cookie7Sided, 40.dp, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, it) { LineIcon(StatusIcons[id] ?: Icons.pill, 18.dp) } } }
        item { Heading("Clock") }
        item { Toggle(0, 1, "Show seconds", "Uses a little more battery", Icons.timer, secs) { if (ok && s.set("secure", "clock_seconds", if (it) "1" else "0")) secs = it } }
        item { Note("Android's camera, microphone and location warnings can't be hidden here, on purpose.") }
        if (ok) putBack(arrayOf("secure/icon_blacklist", "secure/clock_seconds")) { off = read(); secs = s.int("secure", "clock_seconds", 0) == 1 }
        about("Only these settings. It doesn't look at your notifications.", "Essentials", ESS, open)
    }
}
@Composable fun TidyScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; val d = Displays.get(ctx); val on = d.tidy && Link.helper != null
    Page("Hide icons", back, Modifier.growsFrom(route)) {
        item { SwitchCard(on, if (on) "On" else "Off", if (Link.helper == null) "Needs the helper first. Tap to start." else if (on) "While the capsule is out, notification icons step aside" else "", Modifier.rise(0)) { if (Link.helper == null) { d.tidy = true; open("setup/tidy") } else d.tidy = it } }
        item { Column(Modifier.rise(1)) { Heading("When"); Choices(listOf(false to "Capsule showing", true to "Capsule open"), d.tidyOpen) { d.tidyOpen = it } } }
        item { Note("The icons come back as soon as the capsule goes away, and if the helper stops. The notifications themselves stay where they are. Needs the capsule to be on.") }
        about("Whether the capsule is showing. Nothing else.", "Expressive Cutout", "By Evan Koehler and contributors, GPLv3", open)
    }
}
@Composable fun DotsScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val d = Displays.get(LocalContext.current)
    Page("Camera and mic dots", back, Modifier.growsFrom(route)) {
        item { Main(d.dots, "The capsule shows when an app uses them", "dots", open) { d.dots = it } }
        item { ColorPick("Camera", d.camColor, null) { d.camColor = it } }
        item { ColorPick("Microphone", d.micColor, null) { d.micColor = it } }
        item { Column(Modifier.padding(top = 16.dp).clip(RoundedCornerShape(24.dp))) { Amount("Dot size", d.dotSize, 6..16, "${d.dotSize}") { d.dotSize = it } } }
        item { Note("This adds to Android's own green dot and doesn't replace it. Android doesn't tell normal apps which app it is, or when location is used, so those aren't shown.") }
        about("Whether any app is using a camera or the microphone. Never the picture or the sound.", "Expressive Cutout", "By Evan Koehler and contributors, GPLv3", open)
    }
}

private val Clocks = listOf("DEFAULT" to "Pixel", "DIGITAL_CLOCK_FLEX" to "Flex", "DIGITAL_CLOCK_CALLIGRAPHY" to "Calligraphy", "DIGITAL_CLOCK_GROWTH" to "Growth", "DIGITAL_CLOCK_HANDWRITTEN" to "Handwritten", "DIGITAL_CLOCK_INFLATE" to "Inflate", "DIGITAL_CLOCK_METRO" to "Metro", "DIGITAL_CLOCK_NUMBEROVERLAP" to "Overlap", "DIGITAL_CLOCK_WEATHER" to "Weather")
private fun useClock(s: Sys, d: Displays) = if (d.clock == "DEFAULT") s.set("secure", "lock_screen_custom_clock_face", null) else s.set("secure", "lock_screen_custom_clock_face", org.json.JSONObject().put("clockId", d.clock).apply { if (d.clockColor != 0) put("seedColor", d.clockColor) }
    .put("metadata", org.json.JSONObject().put("metadataSelectedColorId", "DEFAULT").put("metadataColorToneProgress", 75).put("appliedTimestamp", System.currentTimeMillis()))
    .put("axes", org.json.JSONArray().apply { listOf("wght" to d.weight, "wdth" to d.width, "ROND" to d.round).forEach { (k, v) -> put(org.json.JSONObject().put("key", k).put("value", v)) } }).toString())
/** Reads the clock Android uses now, also when it was picked in Android's own settings. */
private fun readClock(s: Sys, d: Displays) { val j = runCatching { org.json.JSONObject(s.get("secure", "lock_screen_custom_clock_face").orEmpty()) }.getOrNull(); d.clock = j?.optString("clockId").orEmpty().ifEmpty { "DEFAULT" }; d.clockColor = j?.optInt("seedColor", 0) ?: 0
    j?.optJSONArray("axes")?.let { a -> (0 until a.length()).map(a::getJSONObject).forEach { val v = it.optDouble("value", 0.0).roundToInt(); when (it.optString("key")) { "wght" -> d.weight = v.coerceIn(100, 1000); "wdth" -> d.width = v.coerceIn(25, 150); "ROND" -> d.round = v.coerceIn(0, 100) } } } }
@Composable fun ClockScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; val s = Sys.get(ctx); val d = Displays.get(ctx); val ok = mayWrite(); remember { readClock(s, d) }; val flex = d.clock == "DIGITAL_CLOCK_FLEX"
    // Dragging a slider changes the preview at once, and the lock screen shortly after.
    var due by remember { mutableIntStateOf(0) }; LaunchedEffect(due) { if (due > 0) { delay(400); useClock(s, d) } }
    Page("Lock screen clock", back, Modifier.growsFrom(route)) {
        gate(ok, true, "clock", open)
        item { Surface(Modifier.rise(0).fillMaxWidth().height(240.dp).semantics { contentDescription = "Preview of the clock" }, RoundedCornerShape(48.dp), Color(0xFF17483F), Color(0xFFB9F6E3)) { Box(contentAlignment = Alignment.Center) {
            val font = remember(d.weight, d.width, d.round, flex) { FontFamily(Font(R.font.google_sans_flex, variationSettings = if (flex) FontVariation.Settings(FontVariation.weight(d.weight), FontVariation.width(d.width.toFloat()), FontVariation.Setting("ROND", d.round.toFloat())) else FontVariation.Settings(FontVariation.weight(500)))) }
            if (flex || d.clock == "DEFAULT") Text("10\n08", style = TextStyle(fontFamily = font, fontSize = 96.sp, lineHeight = 88.sp)) else Text("Lock the phone to see ${Clocks.firstOrNull { it.first == d.clock }?.second ?: "it"}", Modifier.padding(32.dp), style = MaterialTheme.typography.titleLarge) } } }
        item { Heading("Style") }
        item { Choice(Clocks, d.clock, ok) { d.clock = it; useClock(s, d) } }
        if (flex) { item { Heading("Shape") }; item { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Amount("Weight", d.weight, 100..1000, "${d.weight}") { d.weight = it; due++ }; Amount("Width", d.width, 25..150, "${d.width}%") { d.width = it; due++ }; Amount("Roundness", d.round, 0..100, "${d.round}%") { d.round = it; due++ } } } }
        if (d.clock != "DEFAULT") item { ColorPick("Color", d.clockColor, "Follow the wallpaper") { d.clockColor = it; due++ } }
        item { Note("Android only uses this if it has that clock. If nothing changes, pick another style.") }
        if (ok) putBack(arrayOf("secure/lock_screen_custom_clock_face")) { readClock(s, d) }
        about("Only this setting.", "Essentials", ESS, open)
    }
}
@Composable fun AodScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val s = Sys.get(LocalContext.current); val ok = mayWrite(); val keys = listOf(Triple("doze_always_on", "Always-on display", "Time and icons while the screen is off"), Triple("doze_always_on_wallpaper_enabled", "Wallpaper", "A dimmed wallpaper behind the time, on Pixels that support it"), Triple("doze_tap_gesture", "Tap to check phone", "One tap wakes the screen"), Triple("doze_pulse_on_pick_up", "Lift to check phone", "Picking it up wakes the screen"))
    fun read(k: String) = s.int("secure", k, if (k == "doze_always_on") 0 else 1) == 1
    val now = remember { mutableStateMapOf<String, Boolean>().apply { keys.forEach { put(it.first, read(it.first)) } } }
    Page("Always-on display", back, Modifier.growsFrom(route)) {
        gate(ok, true, "aod", open)
        item { Column(Modifier.rise(0), Arrangement.spacedBy(3.dp)) { keys.forEachIndexed { i, (k, t, u) -> Toggle(i, keys.size, t, u, listOf(Icons.moon, Icons.home, Icons.pill, Icons.up)[i], now[k] == true) { if (ok && s.set("secure", k, if (it) "1" else "0")) now[k] = it } } } }
        item { Note("Android draws the always-on display itself, and moves it slightly so it doesn't wear out the screen. Leaving it on uses more battery.") }
        if (ok) putBack(keys.map { "secure/${it.first}" }.toTypedArray()) { keys.forEach { now[it.first] = read(it.first) } }
        about("Only these settings.", "Essentials", ESS, open)
    }
}
@Composable fun ShortsScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; val d = Displays.get(ctx)
    Page("Lock screen shortcuts", back, Modifier.growsFrom(route)) {
        item { Main(d.shorts, "Two buttons at the bottom of the lock screen", "shorts", open) { d.shorts = it } }
        item { Heading("Buttons") }
        item { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Pick(0, 2, "Left", actName(ctx, d.shortLeft), Icons.back) { open("act/shortleft") }; Pick(1, 2, "Right", actName(ctx, d.shortRight), Icons.next) { open("act/shortright") } } }
        item { Note("First set Android's own two shortcuts to None, in Settings, Wallpaper & style, Lock screen, Shortcuts. Otherwise they sit on top of each other.", whole = true) }
        item { Note("These leave when you touch anywhere else, and return the next time the screen turns on. Opening an app still asks you to unlock. Anyone holding the phone can use the other actions.") }
        about("Whether the phone is locked.", "Essentials", ESS, open)
    }
}
@Composable fun OffScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; val live = Capsule.get(ctx).live; var tried by remember { mutableStateOf(false) }
    Page("Screen-off widget", back, Modifier.growsFrom(route)) {
        item { Button({ if (live) tried = !OffWidget.pin(ctx) else open("capsetup/off") }, modifier = Modifier.rise(0).fillMaxWidth().heightIn(min = 64.dp), shapes = ButtonDefaults.shapes()) { Text(if (live) "Add it to the home screen" else "Quick setup first", style = MaterialTheme.typography.titleMedium) } }
        item { Note(if (tried) "Your home screen app doesn't support this button. Hold an empty spot on the home screen, tap Widgets, and look for PXLnation." else "One tap turns the screen off and locks the phone. Your fingerprint still unlocks it.") }
        about("Nothing. It only locks the phone.", "Essentials", ESS, open)
    }
}
@Composable fun BackScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val s = Sys.get(LocalContext.current); val ok = mayWrite(); fun read(k: String) = (s.float("secure", "back_gesture_inset_scale_$k", 1f) * 100).roundToInt()
    var l by remember { mutableIntStateOf(read("left")) }; var r by remember { mutableIntStateOf(read("right")) }; var due by remember { mutableIntStateOf(0) }
    LaunchedEffect(due) { if (due > 0) { delay(300); s.set("secure", "back_gesture_inset_scale_left", "${l / 100f}"); s.set("secure", "back_gesture_inset_scale_right", "${r / 100f}") } }
    fun say(v: Int) = if (v == 0) "Off" else "$v%"
    Page("Back gesture", back, Modifier.growsFrom(route)) {
        gate(ok, true, "backs", open)
        if (ok) item { Column { Heading("Quick sets"); Choices(listOf(50 to "Narrow", 100 to "Normal", 160 to "Wide"), if (l == r) l else -1) { l = it; r = it; due++ } } }
        item { Heading("How wide the edge is") }
        item { Column(Modifier.rise(0).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) { Amount("Left edge", l, 0..200, say(l)) { if (ok) { l = it; due++ } }; Amount("Right edge", r, 0..200, say(r)) { if (ok) { r = it; due++ } } } }
        item { Note(if (l == 0 && r == 0) "Both edges are off, so swiping back won't work anywhere. Apps' own back arrows still do." else "Wider is easier to hit. Narrower leaves more room for menus that slide in from the side.") }
        if (ok) putBack(arrayOf("secure/back_gesture_inset_scale_left", "secure/back_gesture_inset_scale_right")) { l = read("left"); r = read("right") }
        about("Only these two settings.", "Essentials", ESS, open)
    }
}
@Composable fun RateScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; val s = Sys.get(ctx); val d = Displays.get(ctx); val ok = Link.helper != null
    val all = remember { ctx.display.supportedModes.map { it.refreshRate.roundToInt() }.distinct().sorted().filter { it >= 48 } }
    fun use(v: Int) { setRate(ctx, v); d.rate = v }; val list = rememberApps(remember { d.rateApps.names().joinToString("\n") }); val picked = d.rateApps.names(); val live = Capsule.get(ctx).live
    Page("Refresh rate", back, Modifier.growsFrom(route)) {
        gate(ok, false, "rate", open)
        item { Heading("Screen speed") }
        item { Choice(listOf("0" to "Let Android decide") + all.map { "$it" to "$it Hz" }, "${d.rate}", ok) { use(it.toInt()) } }
        item { Note(if (all.size < 2) "This screen only has one speed." else "Higher is smoother and uses more battery. Letting Android decide is best for most people. This stays after the helper stops, but changing it needs the helper.") }
        if (all.size > 1) {
            item { Heading("Different speed in some apps") }
            if (!live) item { Pick(0, 1, "Needs a quick setup first", "PXLnation has to know which app is open", Icons.shield) { open("capsetup/rate") } } else {
                list.filter { it.first in picked }.forEach { (pkg, name) -> item(key = "r$pkg") { Column { Heading(name); Choices(all.map { it to "$it Hz" }, d.rateApps.color(pkg)) { d.rateApps = d.rateApps.put(pkg, it) } } } }
                item { Heading("Apps") }
                apps(list, picked.joinToString("\n")) { n -> val new = n.lines().filter { it.isNotEmpty() }; d.rateApps = (picked - new.toSet()).fold(d.rateApps) { a, p -> a.put(p, null) }.let { a -> (new - picked.toSet()).fold(a) { b, p -> b.put(p, all.last()) } } } }
        }
        about("Only this setting, and which app is in front while some apps have their own speed.", "Essentials", ESS, open)
    }
}
@Composable fun TextsScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val s = Sys.get(LocalContext.current); val ok = mayWrite(); val help = Link.helper != null; val anim = listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")
    var size by remember { mutableStateOf("${s.float("system", "font_scale", 1f)}") }; var bold by remember { mutableIntStateOf(s.int("secure", "font_weight_adjustment", 0)) }; var speed by remember { mutableStateOf("${s.float("global", anim[2], 1f)}") }
    Page("Text and animation", back, Modifier.growsFrom(route)) {
        gate(ok, true, "texts", open)
        item { Heading("Text size") }
        item { Choice(listOf("0.85", "1.0", "1.15", "1.3", "1.5", "1.8").map { it to "${(it.toFloat() * 100).roundToInt()}%" }, size, help) { if (s.set("system", "font_scale", it)) size = it } }
        // Changing the size rebuilds every screen, so it waits until you let go.
        if (help) item { var at by remember(size) { mutableIntStateOf((size.toFloat() * 100).roundToInt()) }; LaunchedEffect(at) { delay(700); val v = "${at / 100f}"; if (v.toFloat() != size.toFloat() && s.set("system", "font_scale", v)) size = v }
            Column(Modifier.padding(top = 12.dp).clip(RoundedCornerShape(24.dp))) { Amount("Exactly", at, 80..200, "$at%") { at = it / 5 * 5 } } }
        if (ok && !help) item { Note("Text size also needs the helper to be running.") }
        item { Heading("Text weight") }
        item { Choice(listOf("0" to "Normal", "100" to "Medium", "200" to "Strong", "300" to "Bold"), "$bold", ok) { if (s.set("secure", "font_weight_adjustment", it)) bold = it.toInt() } }
        if (ok) item { Column(Modifier.padding(top = 12.dp).clip(RoundedCornerShape(24.dp))) { Amount("Exactly", bold, -100..300, "${if (bold > 0) "+" else ""}$bold") { bold = it / 25 * 25; s.set("secure", "font_weight_adjustment", "$bold") } } }
        item { Heading("Animation length") }
        item { Choice(listOf("0.0" to "Off", "0.5" to "Half", "0.75" to "Short", "1.0" to "Normal", "1.5" to "Longer", "2.0" to "Double"), speed, ok) { v -> if (anim.map { s.set("global", it, v) }.all { it }) speed = v } }
        item { Note("Off also stops PXLnation's own movement.") }
        if (ok) putBack((listOf("system/font_scale", "secure/font_weight_adjustment") + anim.map { "global/$it" }).toTypedArray()) { size = "${s.float("system", "font_scale", 1f)}"; bold = s.int("secure", "font_weight_adjustment", 0); speed = "${s.float("global", anim[2], 1f)}" }
        about("Only these settings.", "Essentials", ESS, open)
    }
}
@Composable fun NightScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val d = Displays.get(LocalContext.current); val ok = mayWrite(); val list = rememberApps(remember { d.nightApps })
    Page("Dynamic night light", back, Modifier.growsFrom(route)) {
        gate(ok, true, "night", open)
        item { Main(d.night && ok, "Pauses night light in the apps you pick", "night", open) { if (ok) d.night = it } }
        item { Note("For photos, videos and maps, where true colors matter. Night light itself stays under your control in Android's settings.") }
        item { Heading("Pause night light in") }
        apps(list, d.nightApps) { d.nightApps = it }
        about("Which app is in front, while this is on. Not what the app shows. Nothing is saved or sent.", "Essentials", ESS, open)
    }
}
