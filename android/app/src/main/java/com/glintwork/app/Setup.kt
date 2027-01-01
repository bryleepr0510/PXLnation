@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import kotlinx.coroutines.delay
import kotlin.concurrent.thread

/** Something is switched on but can't work until Android allows it. */
@Composable fun MissingCard(what: String, who: String, modifier: Modifier = Modifier, open: () -> Unit) { val c = MaterialTheme.colorScheme
    SpringCard(List(4) { 30.dp }, c.tertiaryContainer, modifier.fillMaxWidth(), c.onTertiaryContainer, open) { pressed ->
        Row(Modifier.heightIn(min = sized(60.dp, 72.dp)).padding(14.dp, sized(8.dp, 14.dp), 18.dp, sized(8.dp, 14.dp)), Arrangement.spacedBy(sized(12.dp, 16.dp)), Alignment.CenterVertically) {
            Blob(MaterialShapes.Cookie6Sided, sized(38.dp, 44.dp), c.tertiary, c.onTertiary, pressed) { LineIcon(Icons.shield, 22.dp) }
            Column(Modifier.weight(1f)) { Text("$who isn't finished", style = MaterialTheme.typography.titleMedium); Text("$what is still off. Tap to allow it", style = MaterialTheme.typography.bodyMedium) }
            LineIcon(Icons.next, 20.dp)
        } }
}

/** Shows whether the helper is running, and opens setup. */
@Composable fun HelperCard(modifier: Modifier = Modifier, open: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val light = HiLight.get(LocalContext.current); val m = MaterialTheme.motionScheme
    val on = Link.helper != null
    val paired = remember(on) { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(on) { paired.value = Wireless.paired(context) }
    SpringCard(List(4) { 30.dp }, c.secondaryContainer, modifier.fillMaxWidth(), c.onSecondaryContainer, open) { pressed ->
        Row(Modifier.heightIn(min = sized(60.dp, 72.dp)).padding(14.dp, sized(8.dp, 14.dp), 18.dp, sized(8.dp, 14.dp)), Arrangement.spacedBy(sized(12.dp, 16.dp)), Alignment.CenterVertically) {
            Blob(MaterialShapes.Cookie9Sided, sized(38.dp, 44.dp), c.primary, c.onPrimary, pressed) {
                AnimatedContent(on, transitionSpec = { scaleIn(m.fastSpatialSpec()) togetherWith fadeOut(m.fastEffectsSpec()) }, label = "state") { LineIcon(if (it) Icons.check else Icons.wifi, 22.dp) }
            }
            Column(Modifier.weight(1f)) {
                Text(if (on) "Helper is running" else if (paired.value) "Helper is not running" else "Set up the helper", style = MaterialTheme.typography.titleMedium)
                Text(if (on) (if (light.glowing) "Pulsar is using it" else "Ready when a module needs it") else if (paired.value) "Tap to start it again" else if (light.has == HiLight.Has.No) "Music glitter and per-app volume need it. About 2 minutes" else "Pulsar, music glitter and per-app volume need it. About 2 minutes", style = MaterialTheme.typography.bodyMedium)
            }
            LineIcon(Icons.next, 20.dp)
        }
    }
}

private const val NOTIFY = "android.permission.POST_NOTIFICATIONS"
private val needed = listOfNotNull(NOTIFY, if (Build.VERSION.SDK_INT >= 37) LOCAL else null)
private fun missing(c: Context) = needed.filter { c.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

/** Every step of setup, in order. The page always shows the first one that isn't done. */
private enum class Stage(val short: String, val icon: () -> ImageVector) {
    Allow("Allow two permissions", { Icons.bell }),
    Wifi("Connect to Wi-Fi", { Icons.wifi }),
    Developer("Turn on Developer options", { Icons.grid }),
    Wireless("Turn on Wireless debugging", { Icons.wifi }),
    Window("Ask Android for a code", { Icons.lock }),
    Code("Type the code", { Icons.lock }),
    Start("Start the helper", { Icons.shield }),
    Done("Done", { Icons.check })
}

private class Now(val title: String, val text: String, val button: String, val act: () -> Unit)

/** Shown instead of the steps, so nobody goes through setup for a feature their phone doesn't have. */
@Composable private fun NotNeeded(route: String, back: () -> Unit, anyway: () -> Unit) = Page("No setup needed", back, Modifier.growsFrom(route), foot = {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = anyway, modifier = Modifier.weight(1f).heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text("Set up anyway", textAlign = TextAlign.Center) }
        Button(onClick = back, modifier = Modifier.weight(1.7f).heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text("Go back", style = MaterialTheme.typography.titleMedium) }
    }
}) {
    item { Hero(false, Icons.light, Modifier.rise(0)) }
    item {
        Column(Modifier.rise(1).padding(8.dp, 0.dp)) {
            Text("This phone doesn't have HiLight", style = MaterialTheme.typography.headlineMedium)
            Text("${HiLight.ONLY_ON} Setup is only worth it if you want one of the other modules marked Needs the helper, such as per-app volume.",
                Modifier.padding(top = 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable fun SetupScreen(route: String, back: () -> Unit) {
    val light = HiLight.get(LocalContext.current)
    var anyway by rememberSaveable { mutableStateOf(false) }
    if (route == "setup/hilight" && light.has == HiLight.Has.No && Link.helper == null && !anyway) NotNeeded(route, back) { anyway = true } else Steps(route, light, back)
}

@Composable private fun Steps(route: String, light: HiLight, back: () -> Unit) {
    val c = LocalContext.current
    val buzz = LocalHapticFeedback.current
    val running = Link.helper != null
    var lacks by remember { mutableStateOf(missing(c)) }
    var notify by remember { mutableStateOf(Wireless.canNotify(c)) }
    var wifi by remember { mutableStateOf(Wireless.wifi(c)) }
    var dev by remember { mutableStateOf(Wireless.developer(c)) }
    var paired by remember { mutableStateOf(Wireless.paired(c)) }
    var again by rememberSaveable { mutableStateOf(false) }
    var refused by remember { mutableStateOf(false) }
    var looked by remember { mutableStateOf(false) }
    // Settings change outside the app, so keep looking while this page is open.
    // Listening before local network is allowed makes Android show its own device picker, which only confuses.
    val canListen = LOCAL !in lacks
    DisposableEffect(canListen) { if (canListen) Wireless.watch(c); onDispose { if (canListen) Wireless.unwatch() } }
    LaunchedEffect(Unit) { while (true) { lacks = missing(c); notify = Wireless.canNotify(c); wifi = Wireless.wifi(c); dev = Wireless.developer(c); paired = Wireless.paired(c); if (lacks.isEmpty()) refused = false; delay(500) } }
    // Hearing whether Wireless debugging is on takes a moment. Don't ask for something that is already done.
    LaunchedEffect(canListen) { looked = false; delay(1800); looked = true }
    LaunchedEffect(running) { if (running) { Wireless.step = Wireless.Step.Idle; Wireless.problem = ""; again = false } }

    val resume = paired && !again
    // Without Developer options, Android closes the Wireless debugging page at once and says nothing. Coming straight back gives it away.
    var bounced by rememberSaveable { mutableStateOf(false) }
    var opened by remember { mutableIntStateOf(0) }
    val life = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(opened) { if (opened > 0) { delay(2000); if (life.currentState.isAtLeast(Lifecycle.State.RESUMED) && !Wireless.on) { bounced = true; Wireless.saidDeveloper = false } } }
    val busy = Wireless.step == Wireless.Step.Working
    val stage = when {
        running -> Stage.Done
        lacks.isNotEmpty() || !notify -> Stage.Allow
        !wifi -> Stage.Wifi
        !resume && (Wireless.codeShown || busy) -> Stage.Code
        Wireless.on || busy -> if (resume) Stage.Start else Stage.Window
        bounced || !dev && !Wireless.saidDeveloper && !resume -> Stage.Developer
        else -> Stage.Wireless
    }
    val steps = if (resume) listOfNotNull(Stage.Allow, Stage.Wifi, Stage.Developer.takeIf { bounced }, Stage.Wireless, Stage.Start) else listOf(Stage.Allow, Stage.Wifi, Stage.Developer, Stage.Wireless, Stage.Window, Stage.Code)
    val checking = !looked && (stage == Stage.Developer || stage == Stage.Wireless)
    var last by remember { mutableStateOf(stage) }
    LaunchedEffect(stage) { if (stage > last) buzz.performHapticFeedback(HapticFeedbackType.Confirm); last = stage }

    // Settings gets its own window, so the PXLnation icon always leads back to this page.
    fun open(i: Intent) { runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }.onFailure { Link.log("cannot open $i") } }
    fun guide(action: String? = null) { c.startForegroundService(Intent(c, PairService::class.java).setAction(action)) }
    fun debugging() { opened++; open(Wireless.settings(c)) }
    fun developer() { Wireless.saidDeveloper = true; bounced = false; guide("developer"); open(Wireless.aboutPhone()) }
    fun start() {
        Wireless.problem = ""; Wireless.step = Wireless.Step.Working
        thread { val bad = Wireless.startHelper(c.applicationContext, 6000); Wireless.problem = bad.orEmpty(); Wireless.step = if (bad == null) Wireless.Step.Idle else Wireless.Step.Failed }
    }
    LaunchedEffect(Wireless.problem) { if (Wireless.problem == Wireless.FORGOTTEN) again = true }
    // Already paired and only Wireless debugging was off: once it is on, nothing is left to ask.
    var went by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(stage, went) { if (went && stage == Stage.Start && !busy) { went = false; start() } }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        lacks = missing(c)
        // After two refusals Android stops asking, so the only way left is the app's settings page.
        refused = lacks.any { p -> activity(c)?.shouldShowRequestPermissionRationale(p) != true }
    }
    val now = when (stage) {
        Stage.Allow -> {
            val what = when { lacks.size > 1 -> "two permissions"; LOCAL in lacks -> "nearby devices"; else -> "notifications" }
            val why = when { lacks.size > 1 -> "Android asks twice. Tap Allow both times. Nearby devices lets your phone connect to itself. Notifications are where you type the code."
                LOCAL in lacks -> "It lets your phone connect to itself. PXLnation doesn't connect to your other devices."
                else -> if (resume) "PXLnation uses them to help you after a restart." else "You type the pairing code into a notification, so setup can't work without them." }
            if (lacks.isEmpty()) Now("Turn on $what", why, "Open notification settings") { open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)) }
            else if (refused) Now("Allow $what", "$why On the next page, tap Permissions, then ${if (LOCAL in lacks) "Nearby devices" else "Notifications"}, then Allow. Then come back here.", "Open app settings") { open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null))) }
            else Now("Allow $what", why, "Allow") { ask.launch(lacks.toTypedArray()) }
        }
        Stage.Wifi -> Now("Connect to Wi-Fi", "Wireless debugging only works on Wi-Fi. Mobile data isn't enough.", "Open Wi-Fi settings") { open(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        Stage.Developer -> Now("Turn on Developer options", (if (bounced) "Android closed the page, so Developer options must still be off. " else "") + "On the next page, tap Build number 7 times. It's at the bottom. Enter your PIN if Android asks. Then come back here.", "Open About phone") { developer() }
        Stage.Wireless -> Now("Turn on Wireless debugging", "On the next page, use the switch at the top. If Android asks about your Wi-Fi network, tick Always allow, then tap Allow." + if (resume) " Then come back here." else "", "Open Wireless debugging") { went = resume; if (!resume) guide(); debugging() }
        Stage.Window -> Now("Ask Android for a code", "On the next page, tap Pair device with pairing code. Leave the code window open. PXLnation then pops up at the top, ready for the code.", "Open Wireless debugging") { guide(); open(Wireless.settings(c)) }
        Stage.Code -> if (busy) Now("Checking the code", "This takes a few seconds.", "One moment") {} else
            Now("Type the code", "Tap Enter code on the PXLnation notification at the top of the screen, then type the 6 digits. Gone? Swipe down from the top to find it.", "Go back to the code") { guide(); open(Wireless.settings(c)) }
        Stage.Start -> Now(if (busy) "Starting the helper" else "Start the helper", "Your phone is already paired, so you don't need a code.", if (busy) "One moment" else "Start the helper") { start() }
        Stage.Done -> Now("", "", "Done", back)
    }
    Page(if (running) "All set" else if (resume) "Start the helper" else "Pair your phone", back, Modifier.growsFrom(route), foot = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val (other, does) = when { stage == Stage.Developer && !bounced -> "It's already on" to { Wireless.saidDeveloper = true }; stage == Stage.Start || resume && Wireless.problem.isNotEmpty() -> "Pair again" to { Wireless.problem = ""; again = true }; else -> "Not now" to back }
            if (!running) FilledTonalButton(onClick = does, modifier = Modifier.weight(1f).heightIn(min = tall(64.dp)), enabled = !busy && !checking, shapes = ButtonDefaults.shapes()) { Text(other, textAlign = TextAlign.Center) }
            Button(onClick = now.act, modifier = Modifier.weight(1.7f).heightIn(min = tall(64.dp)), enabled = !busy && !checking, shapes = ButtonDefaults.shapes()) { Text(if (checking) "Checking" else now.button, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
        }
    }) {
        val at = steps.indexOf(stage)
        item {
            val p = animateFloatAsState(if (running) 1f else (at + .4f) / steps.size, MaterialTheme.motionScheme.slowSpatialSpec(), label = "progress")
            LinearWavyProgressIndicator({ p.value.coerceIn(0f, 1f) }, Modifier.rise(0).fillMaxWidth().padding(8.dp, 8.dp, 8.dp, 12.dp), trackColor = MaterialTheme.colorScheme.surfaceContainerHigh)
        }
        item { Hero(running, stage.icon(), Modifier.rise(1)) }
        if (Wireless.problem.isNotEmpty() && !running && !busy) item {
            val col = MaterialTheme.colorScheme
            Surface(Modifier.fillMaxWidth().padding(bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.shapes.extraLarge, col.errorContainer, col.onErrorContainer) {
                Text(Wireless.problem, Modifier.padding(20.dp, 16.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
        if (running && light.has == HiLight.Has.No) item {
            Text("This phone doesn't have HiLight, so nothing uses the helper yet. You can stop it below.", Modifier.rise(1).padding(8.dp, 0.dp, 8.dp, 16.dp), style = MaterialTheme.typography.titleMedium)
        }
        if (running) item {
            Column(Modifier.rise(2), Arrangement.spacedBy(3.dp)) {
                Step(0, 4, null, true, "The helper is running", "Only PXLnation can use it, and only for a short, fixed list of actions.")
                Step(1, 4, null, true, "After a restart", "Leave Wireless debugging on and it can come back by itself on your home Wi-Fi. Turn it off and you'll switch it on once after each restart.")
                BackgroundRow(2, 4)
                SegmentRow(3, 4, "Stop the helper", "Pulsar pauses until you start it again", onClick = { Link.stopped = true; thread { runCatching { Link.helper?.stop() } } }) { Blob(MaterialShapes.Cookie7Sided, 44.dp, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, it) { LineIcon(Icons.moon, 22.dp) } }
            }
        } else {
            item {
                val m = MaterialTheme.motionScheme
                Column(Modifier.rise(2).fillMaxWidth().padding(8.dp, 0.dp, 8.dp, 20.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text("Step ${at + 1} of ${steps.size}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                    AnimatedContent(now.title to now.text, transitionSpec = { slideInHorizontally(m.defaultSpatialSpec()) { it / 3 } + fadeIn(m.defaultEffectsSpec()) togetherWith slideOutHorizontally(m.defaultSpatialSpec()) { -it / 3 } + fadeOut(m.fastEffectsSpec()) }, label = "now") { (title, text) ->
                        Column {
                            Text(title, Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.headlineMedium)
                            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
            itemsIndexed(steps, key = { _, s -> s.name }) { i, s ->
                val unsure = s == Stage.Developer && i < at && !dev && !Wireless.on && !Wireless.codeShown
                Step(i, steps.size, i + 1, i < at && !unsure, s.short, if (unsure) "Page didn't open? Tap here to turn this on first." else "", i == at, if (unsure) ({ developer() }) else null, Modifier.padding(bottom = 3.dp))
            }
            item {
                Text(if (light.has == HiLight.Has.Unsure) "This phone is newer than this version of PXLnation, so we can't tell yet whether it has HiLight. Setup will find out." else if (resume) "The helper stops when the phone restarts, so it needs starting again."
                    else "Pairing happens on this phone. No computer or root needed. It gives PXLnation's helper the access Android keeps for developers, so only pair apps you trust.",
                    Modifier.padding(8.dp, 16.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

private fun activity(c: Context): Activity? { var x = c; while (x is ContextWrapper) { if (x is Activity) return x; x = x.baseContext }; return null }

@Composable fun Step(i: Int, n: Int, number: Int?, done: Boolean, title: String, text: String, now: Boolean = false, open: (() -> Unit)? = null, modifier: Modifier = Modifier) = SegmentRow(i, n, title, text, modifier.semantics { if (done && number != null) stateDescription = "Done" }, open) {
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val (bg, fg) = if (done) c.primary to c.onPrimary else if (now) Amber to OnAmber else c.secondaryContainer to c.onSecondaryContainer
    Blob(if (now) MaterialShapes.Cookie7Sided else MaterialShapes.Circle, 44.dp, bg, fg) {
        AnimatedContent(done, transitionSpec = { scaleIn(m.fastSpatialSpec()) + fadeIn(m.fastEffectsSpec()) togetherWith fadeOut(m.fastEffectsSpec()) }, label = "step") {
            if (it) LineIcon(Icons.check, 22.dp) else Text("${number ?: ""}", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Keeps turning and changing shape while you pair, and settles when it worked. */
@Composable fun Hero(done: Boolean, icon: ImageVector, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val shapes = remember { listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Sunny, MaterialShapes.Clover4Leaf) }
    val morphs = remember { shapes.indices.map { Morph(shapes[it], shapes[(it + 1) % shapes.size]) } }
    val turn = rememberInfiniteTransition(label = "hero").animateFloat(0f, 360f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "turn")
    val at = remember { Animatable(0f) }
    val slow = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(done, slow) { if (!done) while (true) { delay(1400); at.animateTo(at.value.toInt() + 1f, slow) } }
    val pop = animateFloatAsState(if (done) 1.12f else 1f, slow, label = "pop")
    Box(modifier.fillMaxWidth().height(152.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }, Alignment.Center) {
        Canvas(Modifier.size(132.dp)) {
            val v = at.value; val i = v.toInt(); val f = (v - i).coerceIn(0f, 1f)
            rotate(turn.value) { scale(size.width, size.height, Offset.Zero) { drawPath(morphs[i % 3].toPath(f).asComposePath(), if (done) Amber else c.primaryContainer) } }
        }
        CompositionLocalProvider(LocalContentColor provides if (done) OnAmber else c.onPrimaryContainer) { AnimatedContent(icon, transitionSpec = { scaleIn(slow) + fadeIn() togetherWith fadeOut() }, label = "icon") { LineIcon(it, 60.dp) } }
    }
}
