@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.withContext

private const val BY = "By Sameera Sandakelum and contributors, MIT"
/** A short explanation. Longer than two lines, it folds until you tap it. [whole] is for warnings, which are never folded. */
@Composable fun Note(text: String, whole: Boolean = false) { val c = MaterialTheme.colorScheme; val m = MaterialTheme.motionScheme
    var all by rememberSaveable(text) { mutableStateOf(whole) }; var long by remember(text) { mutableStateOf(false) }
    Column(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).then(if (long && !whole) Modifier.clickable(onClickLabel = if (all) "Show less" else "Show more") { all = !all } else Modifier).padding(8.dp, 8.dp).animateContentSize(m.defaultSpatialSpec())) {
        Text(text, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = if (all) Int.MAX_VALUE else 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, onTextLayout = { if (it.hasVisualOverflow) long = true })
        if (long && !whole) Text(if (all) "Show less" else "Show more", Modifier.padding(top = 4.dp).clearAndSetSemantics { }, c.primary, style = MaterialTheme.typography.labelLarge)
    } }

@Composable fun PulseScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; val a = Alerts.get(ctx); val hears = Capsule.get(ctx).hears
    Page("Flashlight pulse", back, Modifier.growsFrom(route)) {
        item { SwitchCard(a.pulse && hears, if (a.pulse && hears) "On" else "Off", if (!hears) "Needs a quick setup first" else if (a.pulse) "The flashlight glows once when a notification arrives" else "", Modifier.rise(0)) { if (!hears) { a.pulse = true; open("capsetup/pulse") } else a.pulse = it } }
        item { Button({ a.flash(true) }, modifier = Modifier.rise(1).padding(top = 12.dp).fillMaxWidth().heightIn(min = 64.dp), shapes = ButtonDefaults.shapes()) { Text("Try it now", style = MaterialTheme.typography.titleMedium) } }
        item { Heading("How it glows", Modifier.rise(2)) }
        item { Column(Modifier.rise(3), Arrangement.spacedBy(3.dp)) {
            Toggle(0, 2, "Only when face down", if (a.pulseDown) "Lay the phone on its screen to use it" else "Any time, also in your hand", Icons.light, a.pulseDown) { a.pulseDown = it }
            Amount("Brightness", a.pulseLevel, 10..100, "${a.pulseLevel}%") { a.pulseLevel = it }
            Amount("Pulses", a.pulseTimes, 1..5, "${a.pulseTimes}") { a.pulseTimes = it }
            Amount("Speed", a.pulseSpeed, 50..200, "${a.pulseSpeed}%") { a.pulseSpeed = it }
            Pick(5, 6, "Which apps", a.pulseApps.say, Icons.grid) { open("rules/pulse") }
        } }
        item { Note("Only for notifications that make a sound or pop up. Do Not Disturb keeps it dark.") }
        about("That a notification arrived. Nothing is saved or sent.", "Essentials", BY, open)
    }
}

@Composable fun CallsScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; val a = Alerts.get(ctx)
    var may by remember { mutableStateOf(ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) }
    var no by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { may = it; a.calls = it; no = !it }
    Page("Call vibrations", back, Modifier.growsFrom(route)) {
        item { SwitchCard(a.calls && may, if (a.calls && may) "On" else "Off", if (no) "Android needs you to allow Phone for this. If it doesn't ask again, turn it on in PXLnation's app settings." else if (a.calls && may) "You feel when a call connects and ends" else "Android will ask to allow Phone", Modifier.rise(0)) { if (it && !may) ask.launch(Manifest.permission.READ_PHONE_STATE) else a.calls = it } }
        if (no) item { FilledTonalButton({ ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))) }, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 64.dp), shapes = ButtonDefaults.shapes()) { Text("Open app settings", style = MaterialTheme.typography.titleMedium) } }
        item { Column(Modifier.rise(1)) { Heading("When a call connects"); Choices(CallFeels, a.callStart) { a.callStart = it; feel(ctx, it) } } }
        item { Column(Modifier.rise(2)) { Heading("When a call ends"); Choices(CallFeels, a.callEnd) { a.callEnd = it; feel(ctx, it) } } }
        item { Note("When you call someone, the first one comes as dialing starts.") }
        about("Only whether a call is ringing, connected or over. Not who is calling.", "Essentials", BY, open)
    }
}

@Composable fun SnoozeScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; val a = Alerts.get(ctx); val hears = Capsule.get(ctx).hears; val list = a.kindList()
    fun app(p: String) = if (p == "android") "Android" else runCatching { ctx.packageManager.run { getApplicationLabel(getApplicationInfo(p, 0)).toString() } }.getOrDefault(p)
    LaunchedEffect(a.snooze, a.quiet, hears) { a.sweep?.invoke() }
    Page("Notification snoozing", back, Modifier.growsFrom(route)) {
        item { SwitchCard(a.snooze && hears, if (a.snooze && hears) "On" else "Off", if (!hears) "Needs a quick setup first" else if (a.snooze) "Hides the kinds you pick below" else "", Modifier.rise(0)) { if (!hears) { a.snooze = true; open("capsetup/snooze") } else a.snooze = it } }
        item { Column(Modifier.rise(1)) { Heading("For how long"); Choices(listOf(1 to "1 hour", 8 to "8 hours", 24 to "1 day", 168 to "1 week"), a.snoozeFor) { a.snoozeFor = it } } }
        item { Heading("System notifications seen so far") }
        if (list.isEmpty()) item { Note(if (a.snooze) "None yet. When Android shows one, such as \"USB debugging connected\", its kind appears here." else "Turn this on first. Kinds appear here as Android shows them.") }
        itemsIndexed(list, key = { _, k -> k.id }) { i, k -> Toggle(i, list.size, k.name, app(k.pkg), Icons.moon, a.isQuiet(k), Modifier.padding(bottom = 3.dp)) { a.setQuiet(k, it) } }
        item { Note("A snoozed notification is snoozed again if it returns. Android doesn't let apps snooze every one of its own notifications, so some may stay.") }
        about("Names of Android's own notification kinds, kept on this phone. Other apps' notifications are ignored here.", "Essentials", BY, open)
    }
}

@Composable fun AwakeScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val a = Alerts.get(LocalContext.current); val on = a.awake != 0L; val list = rememberApps(remember { a.awakeApps })
    var left by remember { mutableLongStateOf(0L) }
    LaunchedEffect(a.awake) { while (a.awake > 0) { left = ((a.awake - SystemClock.elapsedRealtime()) / 60_000 + 1).coerceAtLeast(1); delay(5_000) } }
    Page("Keep screen on", back, Modifier.growsFrom(route)) {
        item { Main(on, if (a.awake > 0) "$left min left" else "Until you lock the phone", "awake", open) { a.keep(it) } }
        item { Heading("For how long", Modifier.rise(2)) }
        item { Choices(listOf(5 to "5 min", 15 to "15 min", 30 to "30 min", 60 to "1 hour", 120 to "2 hours", 0 to "Until I lock it"), a.awakeFor, Modifier.rise(3)) { a.awakeFor = it; if (on) a.keep(true) } }
        item { Column(Modifier.padding(top = 12.dp).clip(RoundedCornerShape(24.dp))) { Amount("Exactly", a.awakeFor.coerceAtLeast(5), 5..240, if (a.awakeFor == 0) "Until I lock it" else if (a.awakeFor >= 60) "${a.awakeFor / 60} h ${a.awakeFor % 60} min" else "${a.awakeFor} min") { a.awakeFor = it / 5 * 5; if (on) a.keep(true) } } }
        item { Heading("Always on in these apps") }
        item { Toggle(0, 1, "Only while charging", "", Icons.bolt, a.awakePlugged) { a.awakePlugged = it } }
        item { Note("Locking the phone always ends it. A bright screen uses battery, so the shortest time that fits is best.", whole = true) }
        item { Heading("Apps") }
        apps(list, a.awakeApps) { a.awakeApps = it }
        about("Which app is in front, only while you have apps chosen here.", "Essentials", BY, open)
    }
}

@Composable fun PocketScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val a = Alerts.get(LocalContext.current)
    Page("Pocket mode", back, Modifier.growsFrom(route)) {
        item { Main(a.pocket, "Blocks touches while the phone is covered", "pocket", open) { a.pocket = it } }
        item { Heading("What happens", Modifier.rise(2)) }
        item { Column(Modifier.rise(3), Arrangement.spacedBy(3.dp)) { listOf("Covered for ${a.pocketWait} s" to "The screen goes black and ignores touches", (if (a.pocketSleep == 0) "Still covered" else "Still covered ${a.pocketSleep} s later") to (if (a.pocketSleep == 0) "It stays black" else "The phone locks"), "Covered by mistake?" to "Uncover the top, or hold anywhere for 3 seconds").forEachIndexed { i, (t, s) ->
            SegmentRow(i, 3, t, s) { Blob(MaterialShapes.Cookie7Sided, 48.dp, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, it) { LineIcon(listOf(Icons.shield, Icons.lock, Icons.back)[i], 22.dp) } } } } }
        item { Column(Modifier.padding(top = 16.dp).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) { Amount("Wait before it starts", a.pocketWait, 1..10, "${a.pocketWait} s") { a.pocketWait = it }; Amount("Then lock after", a.pocketSleep, 0..30, if (a.pocketSleep == 0) "Never" else "${a.pocketSleep} s") { a.pocketSleep = it } } }
        item { Column(Modifier.padding(top = 12.dp)) { Toggle(0, 1, "Only on the lock screen", "Never covers an app you are using", Icons.lock, a.pocketLock) { a.pocketLock = it } } }
        item { Note("It stays out of the way during calls.") }
        about("Only whether something is right in front of the screen, and only while the screen is on.", "Essentials", BY, open)
    }
}

@Composable fun VolumesScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; val v = AppVolumes.get(ctx); val on = v.on && Link.helper != null
    val apps by produceState(emptyList<Pair<String, String>>()) { value = withContext(Dispatchers.IO) { ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName to it.loadLabel(ctx.packageManager).toString() }.distinctBy { it.first }.filter { it.first != ctx.packageName }.sortedWith(compareBy({ it.first !in v.levels }, { it.second.lowercase() })) } }
    LaunchedEffect(Unit) { snapshotFlow { v.levels }.drop(1).collect { v.send() } }
    Page("Per-app volume", back, Modifier.growsFrom(route)) {
        item { SwitchCard(on, if (on) "On" else "Off", if (Link.helper == null) "Needs the helper first. Tap to start." else if (on) "Apps you turn down stay down" else "", Modifier.rise(0)) { if (Link.helper == null) { v.on = true; open("setup/volumes") } else { v.on = it; v.send() } } }
        looks(v.mix)
        item { Heading("Apps") }
        itemsIndexed(apps, key = { _, a -> a.first }) { i, (pkg, name) ->
            val icon by produceState<ImageBitmap?>(null, pkg) { value = withContext(Dispatchers.IO) { runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull() } }
            val level = v.levels[pkg] ?: 100
            Surface(Modifier.fillMaxWidth().padding(bottom = 3.dp), RoundedCornerShape(if (i == 0) 24.dp else 6.dp, if (i == 0) 24.dp else 6.dp, if (i == apps.lastIndex) 24.dp else 6.dp, if (i == apps.lastIndex) 24.dp else 6.dp), MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.padding(16.dp, 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp), Alignment.Center) { icon?.let { Image(it, null, Modifier.size(40.dp)) } }
                    Column(Modifier.weight(1f)) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); Text(if (level == 0) "Muted" else "$level%", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
                        Slider(level.toFloat(), { v.set(pkg, it.toInt()) }, Modifier.semantics { contentDescription = "$name volume" }, enabled = on, valueRange = 0f..100f)
                    }
                    FilledTonalIconToggleButton(level == 0, { v.set(pkg, if (it) 0 else 100) }, Modifier.size(48.dp).semantics { contentDescription = "Mute $name" }, enabled = on) { LineIcon(Icons.mute, 22.dp) }
                }
            }
        }
        item { Note("100% follows the phone's own volume. Apps can only be turned down from there, not up.") }
        about("Which apps are playing sound, while an app is turned down.", "Essentials", BY, open)
    }
}
