@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay

private fun page(x: Context, i: Intent) { runCatching { x.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }.onFailure { Link.log("cannot open $i") } }
/** Opens Android's Accessibility page at PXLnation. PXLnation comes back by itself once it is on. */
fun askDraw(x: Context) { val me = Capsule.draws(x).flattenToString(); Capsule.get(x).expect(0)
    page(x, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).putExtra(":settings:fragment_args_key", me).putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", me) })) }
fun askHear(x: Context) { Capsule.get(x).expect(1); page(x, Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, Capsule.hearer(x).flattenToString())) }

/** Shown after coming back with nothing changed, which usually means Android blocked the switch. */
@Composable fun BlockedCard() { val x = LocalContext.current; val c = MaterialTheme.colorScheme
    Surface(Modifier.padding(bottom = 16.dp).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, RoundedCornerShape(28.dp), c.secondaryContainer, c.onSecondaryContainer) {
        Column(Modifier.padding(20.dp, 16.dp)) {
            Text("Switch gray, or \"Restricted setting\"?", style = MaterialTheme.typography.titleMedium)
            Text("Android blocks this for apps from outside the Play Store. On the next page, tap the three dots at the top right, then Allow restricted settings. Then come back and try again.", Modifier.padding(top = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium)
            FilledTonalButton({ page(x, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", x.packageName, null))) }, shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors()) { Text("Open PXLnation's app info") }
        } } }

/** Everything Android has to allow, in the order the walkthrough asks for it. */
enum class Need(val short: String, val icon: () -> ImageVector) {
    Draw("Work over other apps", { Icons.pill }), Hear("See notifications arrive", { Icons.bell }), Light("Change the brightness", { Icons.light }),
    Stay("Keep running", { Icons.battery }), Helper("Start the helper", { Icons.shield });
    fun met(x: Context) = when (this) {
        Draw -> Capsule.get(x).run { live || drawAllowed() }; Hear -> Capsule.get(x).run { hears || hearAllowed() }
        Light -> mayLight(x); Stay -> free(x); Helper -> Link.helper != null }
}

/** What the walkthrough offers to switch on, by its name in the app. */
class Wish(val id: String, val name: String, val what: String, val icon: ImageVector, val needs: Set<Need>)
private val EventHorizon = Wish("capsule", "Event Horizon", "Music, calls and timers around the camera", Icons.pill, setOf(Need.Draw, Need.Hear))
private val Messages = Wish("notes", "Messages in Event Horizon", "Read and reply without leaving your app", Icons.bell, setOf(Need.Draw, Need.Hear))
private val OrbitWish = Wish("edges", "Orbit", "Slide along the edge to change the brightness", Icons.swipe, setOf(Need.Draw, Need.Light))
private val Skyline = Wish("navpill", "Skyline", "Your colors on the navigation pill", Icons.home, setOf(Need.Draw))
private val Flare = Wish("glow", "Flare", "The screen's edge lights up for notifications", Icons.light, setOf(Need.Draw, Need.Hear))
private val Pulsar = Wish("hilight", "Pulsar", "The HiLight on the back glows when something arrives", Icons.bolt, setOf(Need.Helper, Need.Hear))

/** The walkthrough someone sees when they open the app for the first time. Updates never start it. */
class Welcome private constructor(private val c: Context) {
    private val p = c.getSharedPreferences("welcome", Context.MODE_PRIVATE)
    /** new, skipped or done. */
    var state by Kept(p, "state", "")
    var at by Kept(p, "at", "hello"); private var later by Kept(p, "later", ""); private var left by Kept(p, "left", ""); private var chose by Kept(p, "chose", false)
    init { if (state.isEmpty()) { val fresh = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).run { firstInstallTime == lastUpdateTime } }.getOrDefault(false); state = if (fresh && !Need.Draw.met(c)) "new" else "done" } }
    val wishes get() = listOfNotNull(EventHorizon, Messages, OrbitWish, Skyline.takeIf { NavLook.get(c).gestures }, Flare, Pulsar.takeIf { HiLight.get(c).has == HiLight.Has.Yes })
    private fun real(w: Wish) = when (w.id) { "capsule" -> Capsule.get(c).on; "notes" -> Capsule.get(c).on && CapLook.get(c).notes; "edges" -> Extras.get(c).edges; "navpill" -> NavLook.get(c).on; "glow" -> Extras.get(c).glow; else -> HiLight.get(c).on }
    /** The first time everything is chosen. Later it shows what is on. */
    fun wants(w: Wish) = if (state != "done" && !chose) w.id !in left.split(',') else real(w)
    fun want(w: Wish, on: Boolean) { if (state != "done" && !chose) left = (left.split(',').filter { it.isNotEmpty() && it != w.id } + if (on) emptyList() else listOf(w.id)).joinToString(",") else put(w, on) }
    private fun put(w: Wish, on: Boolean) { when (w.id) { "capsule" -> Capsule.get(c).on = on; "notes" -> { CapLook.get(c).notes = on; if (on) Capsule.get(c).on = true }; "edges" -> Extras.get(c).edges = on; "navpill" -> NavLook.get(c).on = on; "glow" -> Extras.get(c).glow = on; else -> HiLight.get(c).set(on) } }
    /** Switches on what was chosen, before any permission, so each one starts working the moment Android allows it. */
    fun choose() { val all = wishes.map { it to wants(it) }; chose = true; at = "steps"; later = ""; all.forEach { (w, on) -> if (real(w) != on) put(w, on) } }
    val chosen get() = wishes.filter { wants(it) }
    /** The last two are for everyone: without them, things stop in the background or never start. */
    val needs get() = Need.entries.filter { n -> n == Need.Stay || n == Need.Helper || chosen.any { n in it.needs } }
    fun put(n: Need, off: Boolean) { later = (later.split(',').filter { it.isNotEmpty() && it != n.name } + if (off) listOf(n.name) else emptyList()).joinToString(",") }
    fun isLater(n: Need) = n.name in later.split(',')
    fun again() { later = ""; at = "pick" }
    /** What stops without this step, in the names people see. */
    fun without(n: Need): List<String> = when (n) {
        Need.Stay -> emptyList()
        Need.Helper -> listOfNotNull("Pulsar".takeIf { HiLight.get(c).has != HiLight.Has.No }, "glitter that moves to music", "per-app volume", "Cryo", "turning off Android's own pop-ups")
        else -> chosen.filter { n in it.needs }.map { it.name } }
    companion object { @Volatile private var one: Welcome? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: Welcome(c.applicationContext).also { one = it } } }
}
private fun sentence(l: List<String>) = l.let { if (it.size > 4) it.take(3) + "${it.size - 3} more" else it }.let { if (it.size < 2) it.joinToString() else it.dropLast(1).joinToString(", ") + " and " + it.last() }.replaceFirstChar { it.uppercase() }

/** On the main screen, until the walkthrough is finished. */
@Composable fun WelcomeCard(modifier: Modifier, open: () -> Unit) { val x = LocalContext.current; val w = Welcome.get(x); val c = MaterialTheme.colorScheme
    var n by remember { mutableIntStateOf(w.needs.count { !it.met(x) }) }; LifecycleResumeEffect(Link.helper) { n = w.needs.count { !it.met(x) }; if (n == 0) w.state = "done"; onPauseOrDispose { } }
    SpringCard(List(4) { 30.dp }, c.tertiaryContainer, modifier.fillMaxWidth(), c.onTertiaryContainer, open) { pressed ->
        Row(Modifier.heightIn(min = sized(60.dp, 72.dp)).padding(14.dp, sized(8.dp, 14.dp), 18.dp, sized(8.dp, 14.dp)), Arrangement.spacedBy(sized(12.dp, 16.dp)), Alignment.CenterVertically) {
            Blob(MaterialShapes.Cookie6Sided, sized(38.dp, 44.dp), c.tertiary, c.onTertiary, pressed) { LineIcon(Icons.shield, 22.dp) }
            Column(Modifier.weight(1f)) { Text("Finish setting up", style = MaterialTheme.typography.titleMedium); Text(if (n == 1) "One step left" else "$n steps left. Some features wait for them", style = MaterialTheme.typography.bodyMedium) }
            LineIcon(Icons.next, 20.dp)
        } } }

private class Ask(val title: String, val text: String, val leave: String, val stay: String, val act: () -> Unit)

@Composable fun WelcomeScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val x = LocalContext.current; val w = Welcome.get(x); val c = MaterialTheme.colorScheme; val m = MaterialTheme.motionScheme; val buzz = LocalHapticFeedback.current
    val first = w.state == "new"; var ask by remember { mutableStateOf<Ask?>(null) }
    // Only when the page opens, not when coming back from the helper's own page.
    var begun by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!begun && !first) { if (route != "welcome/card") w.again() else if (w.at == "hello") w.at = "pick" }; begun = true }
    // Android's pages change these outside the app, so keep looking while this page is open.
    var met by remember { mutableStateOf(Need.entries.filter { it.met(x) }.toSet()) }
    LaunchedEffect(Unit) { while (true) { met = Need.entries.filter { it.met(x) }.toSet(); delay(400) } }
    val needs = w.needs; val now = needs.firstOrNull { it !in met && !w.isLater(it) }
    val stage = if (w.at != "steps") w.at else if (now != null) now.name else "done"
    var tried by remember { mutableStateOf<Need?>(null) }; var stuck by remember { mutableStateOf<Need?>(null) }
    LifecycleResumeEffect(Unit) { stuck = tried; onPauseOrDispose { } }
    var before by remember { mutableIntStateOf(met.size) }; LaunchedEffect(met.size) { if (met.size > before) buzz.performHapticFeedback(HapticFeedbackType.Confirm); before = met.size }
    // Android says nothing when the brightness switch turns on, so this watches for it and leads back here.
    DisposableEffect(Unit) { val ops = x.getSystemService(AppOpsManager::class.java); val app = x.applicationContext
        val see = AppOpsManager.OnOpChangedListener { _, pack -> if (pack == app.packageName && Settings.System.canWrite(app)) Capsule.get(app).comeBack(app, 2) }
        ops.startWatchingMode(AppOpsManager.OPSTR_WRITE_SETTINGS, x.packageName, see); onDispose { ops.stopWatchingMode(see) } }
    fun leave() { w.state = if (needs.all { it.met(x) }) "done" else "skipped"; back() }
    fun skipAll() { val lost = w.wishes.filter { it.needs.any { n -> n !in met } }.map { it.name }
        ask = Ask("Skip setup for now?", (if (lost.isEmpty()) "" else sentence(lost) + " won't work until you finish it. ") + "You can pick it up again from the main screen.", "Skip setup", "Keep going") { leave() } }
    fun later(n: Need) { val lost = w.without(n)
        ask = Ask("Go on without this step?", if (n == Need.Stay) "Android may pause PXLnation to save battery, so things can stop or come late." else sentence(lost) + " won't work without it.", "Go on without it", "Go back") { stuck = null; w.put(n, true) } }
    fun act(n: Need) { tried = n; stuck = null
        when (n) { Need.Draw -> askDraw(x); Need.Hear -> askHear(x); Need.Light -> { Capsule.get(x).expect(2); askLight(x) }
            Need.Stay -> runCatching { @android.annotation.SuppressLint("BatteryLife") val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", x.packageName, null)); x.startActivity(i) }.onFailure { page(x, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            Need.Helper -> open("setup/welcome") } }
    BackHandler(first || w.at == "steps") { when { stage == "hello" -> skipAll(); w.at == "steps" && stage != "done" -> w.at = "pick"; w.at == "pick" && first -> w.at = "hello"; else -> leave() } }

    val say = when (stage) {
        "hello" -> "Welcome to PXLnation" to "Let's get everything working now, so you don't have to hunt for switches later. You choose what you want, and we go through what Android asks for, one step at a time."
        "pick" -> "What do you want to use?" to "Leave on what you like. You can change all of it later."
        "done" -> needs.count { it !in met }.let { n -> if (n == 0) "Everything is ready" to "Here is what you switched on." else "Ready to use" to (if (n == 1) "One step is" else "$n steps are") + " still open. Tap a step to do it now." }
        "Draw" -> "Let it work over other apps" to "On the next page, tap PXLnation, turn on the top switch, then tap Allow. Android's warning is the same for every app that asks for this. PXLnation can't read your screen."
        "Hear" -> "Let it see notifications arrive" to "On the next page, turn on the switch, then tap Allow. Music, timers and calls come the same way. PXLnation saves and sends nothing."
        "Light" -> "Let Orbit change the brightness" to "On the next page, turn on the switch. Then a slide along the edge does what pulling down the shade twice did."
        "Stay" -> "Keep it running" to "Android pauses apps to save battery. Tap Allow in the small window, so PXLnation is there when a song starts or a call comes in."
        else -> "Start the helper" to "A small part of PXLnation with the access Android keeps for developers. It runs only on your phone, without root. Pairing takes about 2 minutes, and every step is shown."
    }
    val main = when (stage) { "hello" -> "Get started"; "pick" -> "Continue"; "done" -> "Open PXLnation"; "Draw" -> "Open Accessibility"; "Hear" -> "Open notification access"; "Light" -> "Open the switch"; "Stay" -> "Allow it"; else -> "Set up the helper" }
    Page(if (stage == "hello") "PXLnation" else if (stage == "done") "All set" else "Setup", if (first) null else back, Modifier.growsFrom(route),
        action = if (first && stage != "done") ({ TextButton({ skipAll() }, shapes = ButtonDefaults.shapes()) { Text("Skip setup") } }) else null,
        foot = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val other = if (w.at == "steps" && now != null) "Later" else if (stage == "pick" && first) "Back" else null
            if (other != null) FilledTonalButton({ if (now != null && w.at == "steps") later(now) else w.at = "hello" }, modifier = Modifier.weight(1f).heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text(other, textAlign = TextAlign.Center) }
            Button({ when (stage) { "hello" -> w.at = "pick"; "pick" -> w.choose(); "done" -> leave(); else -> now?.let { act(it) } } }, modifier = Modifier.weight(1.7f).heightIn(min = tall(64.dp)), enabled = stage != "pick" || w.chosen.isNotEmpty(), shapes = ButtonDefaults.shapes()) { Text(main, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
        } }) {
        // Always the first item, or the list would stay scrolled past it when it appears.
        item("bar") { if (w.at != "steps") Spacer(Modifier.height(1.dp)) else { val p = animateFloatAsState(if (stage == "done") 1f else (needs.indexOf(now) + .3f) / needs.size, m.slowSpatialSpec(), label = "progress")
            LinearWavyProgressIndicator({ p.value.coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(8.dp, 8.dp, 8.dp, 12.dp), trackColor = c.surfaceContainerHigh) } }
        if (stage == "hello") item("art") { HelloArt(Modifier.rise(0)) }
        else if (stage == "Light") item("orbitart") { Surface(Modifier.padding(bottom = 16.dp).fillMaxWidth(), RoundedCornerShape(30.dp), Night) { Box(Modifier.height(148.dp), Alignment.CenterEnd) { OrbitArt(Modifier.fillMaxSize()); Text("Brightness,\nright at your\nthumb", Modifier.align(Alignment.CenterStart).padding(start = 22.dp), Color(0xFFE3F3EC), style = MaterialTheme.typography.titleLarge) } } }
        else if (stage != "pick") item("hero") { Hero(stage == "done", if (stage == "done") Icons.check else now?.icon?.invoke() ?: Icons.check, Modifier.rise(0)) }
        item("words") { Column(Modifier.rise(1).fillMaxWidth().padding(8.dp, 0.dp, 8.dp, 16.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            if (w.at == "steps" && now != null) Text("Step ${needs.indexOf(now) + 1} of ${needs.size}", color = c.primary, style = MaterialTheme.typography.titleMedium)
            AnimatedContent(say, transitionSpec = { slideInHorizontally(m.defaultSpatialSpec()) { it / 3 } + fadeIn(m.defaultEffectsSpec()) togetherWith slideOutHorizontally(m.defaultSpatialSpec()) { -it / 3 } + fadeOut(m.fastEffectsSpec()) }, label = "now") { (t, s) ->
                Column { Text(t, Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.headlineMedium); Text(s, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge) } }
        } }
        when (stage) {
            "hello" -> {}
            "pick" -> { val all = w.wishes; itemsIndexed(all, { _, s -> s.id }) { i, s -> Toggle(i, all.size, s.name, s.what, s.icon, w.wants(s), Modifier.padding(bottom = 3.dp).rise(i + 2)) { on ->
                w.want(s, on); if (s === Messages && on) w.want(EventHorizon, true); if (s === EventHorizon && !on) w.want(Messages, false) } } }
            "done" -> {
                val open = needs.filter { it !in met }
                itemsIndexed(open, { _, n -> "open" + n.name }) { i, n -> SegmentRow(i, open.size, n.short, if (n == Need.Stay) "Without it, things can stop in the background" else sentence(w.without(n)) + " won't work yet", Modifier.padding(bottom = 3.dp), { w.put(n, false) }) { Blob(MaterialShapes.Cookie7Sided, 44.dp, Amber, OnAmber, it) { LineIcon(n.icon(), 22.dp) } } }
                if (open.isNotEmpty()) item("gap") { Spacer(Modifier.height(12.dp)) }
                val good = w.chosen.filter { s -> s.needs.all { it in met } }
                itemsIndexed(good, { _, s -> s.id }) { i, s -> SegmentRow(i, good.size, s.name, Tries[s.id] ?: s.what, Modifier.padding(bottom = 3.dp)) { Blob(MaterialShapes.Circle, 44.dp, c.primary, c.onPrimary, it) { LineIcon(Icons.check, 22.dp) } } }
            }
            else -> {
                if (stuck == now && (now == Need.Draw || now == Need.Hear)) item("blocked") { BlockedCard() }
                // What this step is for, so nobody allows something without knowing why.
                val lost = now?.let { w.without(it) }.orEmpty()
                if (lost.isNotEmpty()) item("for") { Surface(Modifier.padding(bottom = 16.dp).fillMaxWidth(), RoundedCornerShape(24.dp), c.secondaryContainer, c.onSecondaryContainer) { Text((if (now == Need.Helper) "Recommended. Needed for " else "Needed for ") + sentence(lost).let { if (now == Need.Helper && !it.startsWith("Pulsar")) it.replaceFirstChar { ch -> ch.lowercase() } else it } + ".", Modifier.padding(18.dp, 14.dp), style = MaterialTheme.typography.titleMedium) } }
                itemsIndexed(needs, { _, n -> n.name }) { i, n -> Step(i, needs.size, i + 1, n in met, n.short, if (w.isLater(n) && n !in met) "Later" else "", n == now, null, Modifier.padding(bottom = 3.dp)) }
            }
        }
    }
    // The safe answer is the button that stands out.
    ask?.let { a -> AlertDialog({ ask = null }, { Button({ ask = null }, shapes = ButtonDefaults.shapes()) { Text(a.stay) } }, dismissButton = { TextButton({ ask = null; a.act() }, shapes = ButtonDefaults.shapes()) { Text(a.leave) } }, title = { Text(a.title, style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MaterialTheme.typography.titleLarge.fontFamily)) }, text = { Text(a.text, style = MaterialTheme.typography.bodyLarge) }) }
}

/** One thing to try for each, on the last page. */
private val Tries = mapOf("capsule" to "Play a song and it grows out of the camera", "notes" to "New messages open around the camera", "edges" to "Slide along the strip on the right edge", "navpill" to "Look at the bottom of your screen", "glow" to "It glows with your next notification", "hilight" to "Turn your phone over")

@Composable private fun HelloArt(modifier: Modifier) { val k = CapLook.get(LocalContext.current)
    Column(modifier.padding(bottom = 18.dp).clearAndSetSemantics {}, Arrangement.spacedBy(6.dp)) {
        Surface(Modifier.fillMaxWidth(), RoundedCornerShape(30.dp, 30.dp, 10.dp, 10.dp), Color(0xFF17483F)) { Box(Modifier.height(112.dp)) { CapTheme(k, Example.song) { Island(Example, k, true, false, 30.dp, 56.dp, Hands({}, {}, {}, {}), out0 = true) }; Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures {} }) } }
        Row(Modifier.height(104.dp), Arrangement.spacedBy(6.dp)) {
            Surface(Modifier.weight(1f).fillMaxHeight(), RoundedCornerShape(10.dp, 10.dp, 10.dp, 30.dp), Night) { Box(contentAlignment = Alignment.Center) { PillArt() } }
            Surface(Modifier.weight(1f).fillMaxHeight(), RoundedCornerShape(10.dp, 10.dp, 30.dp, 10.dp), Night) { Box { OrbitArt(Modifier.fillMaxSize()) } }
        } } }
