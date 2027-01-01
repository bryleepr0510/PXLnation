@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A big on and off card, the same on every module's page. */
@Composable fun SwitchCard(on: Boolean, title: String, why: String, modifier: Modifier = Modifier, enabled: Boolean = true, change: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme; val buzz = LocalHapticFeedback.current; val page = LocalTitle.current
    Surface(modifier.fillMaxWidth(), RoundedCornerShape(40.dp), c.surfaceContainer) {
        Row(Modifier.toggleable(on, enabled = enabled, role = Role.Switch) { change(it); buzz.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff) }.semantics { contentDescription = listOf(page, why).filter { it.isNotEmpty() }.joinToString(". ") }.heightIn(min = 80.dp).padding(24.dp, 12.dp, 16.dp, 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                if (why.isNotEmpty()) Text(why, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            AmberSwitch(on, enabled, 1.2f)
        }
    }
}
@Composable fun AmberSwitch(on: Boolean, enabled: Boolean = true, size: Float = 1f) =
    Switch(on, null, Modifier.padding(horizontal = if (size > 1f) 6.dp else 0.dp).graphicsLayer { scaleX = size; scaleY = size }, enabled = enabled, thumbContent = if (on) ({ LineIcon(Icons.check, SwitchDefaults.IconSize) }) else null,
        colors = SwitchDefaults.colors(checkedTrackColor = Amber, checkedThumbColor = OnAmber, checkedIconColor = Amber))

/** A row with a switch. */
@Composable fun Toggle(i: Int, n: Int, title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, on: Boolean, modifier: Modifier = Modifier, change: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme; val buzz = LocalHapticFeedback.current
    SegmentRow(i, n, title, sub, modifier.semantics { role = Role.Switch; toggleableState = androidx.compose.ui.state.ToggleableState(on) }, { change(!on); buzz.performHapticFeedback(if (!on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff) }, trailing = { AmberSwitch(on) }) {
        Blob(MaterialShapes.Cookie7Sided, 48.dp, c.secondaryContainer, c.onSecondaryContainer, it) { LineIcon(icon, 22.dp) }
    }
}

/** Two permissions, one at a time. The page always shows the first one that is missing. */
@Composable fun CapsuleSetup(route: String, back: () -> Unit) {
    val x = LocalContext.current; val cap = Capsule.get(x); val c = MaterialTheme.colorScheme; val m = MaterialTheme.motionScheme; val buzz = LocalHapticFeedback.current
    var draws by remember { mutableStateOf(cap.live || cap.drawAllowed()) }
    var hears by remember { mutableStateOf(cap.hears || cap.hearAllowed()) }
    LaunchedEffect(Unit) { while (true) { draws = cap.live || cap.drawAllowed(); hears = cap.hears || cap.hearAllowed(); delay(400) } }
    var skip by rememberSaveable { mutableStateOf(false) }
    var tried by rememberSaveable { mutableIntStateOf(-1) }
    val what = route.substringAfter('/'); val music = what == "card"; val n = if (music || what == "glow") 2 else 1
    val lone = what == "pulse" || what == "snooze"
    val at = if (lone) (if (hears) 2 else 1) else if (!draws) 0 else if (n == 2 && !hears && !skip) 1 else 2
    var last by remember { mutableIntStateOf(at) }
    LaunchedEffect(at) { if (at > last) buzz.performHapticFeedback(HapticFeedbackType.Confirm); last = at }
    // Coming back with nothing changed usually means Android blocked the switch.
    var stuck by rememberSaveable { mutableIntStateOf(-1) }
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(life) {
        val see = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME && tried >= 0) stuck = tried }
        life.lifecycle.addObserver(see); onDispose { life.lifecycle.removeObserver(see) }
    }
    fun go(i: Intent) { cap.expect(at); runCatching { x.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }.onFailure { Link.log("cannot open $i") } }
    fun act() {
        tried = at; stuck = -1
        if (at == 0) { // Scrolls to PXLnation and lights it up.
            val me = Capsule.draws(x).flattenToString()
            go(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).putExtra(":settings:fragment_args_key", me).putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", me) }))
        } else go(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, Capsule.hearer(x).flattenToString()))
    }
    val steps = listOf(if (music) "Let it draw around the camera" else if (n == 2) "Let it draw on the screen's edge" else "Let it work over other apps", if (music) "Let it see music, timers and calls" else "Let it see notifications arrive").let { if (lone) it.drop(1) else it.take(n) }
    val (title, text) = when (at) {
        0 -> steps[0] to "On the next page, tap PXLnation, turn on the top switch, then tap Allow. Android's warning is the same for every app that asks for this. PXLnation can't read your screen."
        1 -> steps.last() to "On the next page, turn on the switch, then tap Allow. Android only shows " + (if (music) "music, timers and calls" else "this") + " to apps with notification access. PXLnation saves and sends nothing."
        else -> if (!music) (if (n == 2 && !hears) "One thing is missing" to "Without notification access, the edge can't light up for notifications." else "Ready to use" to "It's switched on. Go back to choose what it does.") else "Event Horizon is ready" to if (hears) "Play a song, start a timer or plug in your charger, and it grows out of the camera. Choose below what else it may show." else "Plug in your charger and it grows out of the camera. Music, timers and calls stay off until you allow notification access."
    }
    Page(if (at == 2) "All set" else if (music) "Set up Event Horizon" else "Quick setup", back, Modifier.growsFrom(route), foot = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (at < 2) FilledTonalButton({ if (at == 1 && !lone) skip = true else back() }, modifier = Modifier.weight(1f).heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text(if (at == 1 && !lone) "Skip" else "Not now", textAlign = TextAlign.Center) }
            Button({ if (at == 2) back() else act() }, modifier = Modifier.weight(1.7f).heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text(when (at) { 0 -> "Open Accessibility"; 1 -> "Open notification access"; else -> "Done" }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
        }
    }) {
        item {
            val p = animateFloatAsState(if (at == 2) 1f else ((if (lone) 0 else at) + .4f) / n, m.slowSpatialSpec(), label = "progress")
            LinearWavyProgressIndicator({ p.value.coerceIn(0f, 1f) }, Modifier.rise(0).fillMaxWidth().padding(8.dp, 8.dp, 8.dp, 12.dp), trackColor = c.surfaceContainerHigh)
        }
        item { Hero(at == 2, if (at == 2) Icons.check else if (at == 0) Icons.pill else if (music) Icons.note else Icons.light, Modifier.rise(1)) }
        item {
            Column(Modifier.rise(2).fillMaxWidth().padding(8.dp, 0.dp, 8.dp, 20.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                if (at < 2) if (n > 1) Text("Step ${at + 1} of 2", color = c.primary, style = MaterialTheme.typography.titleMedium)
                AnimatedContent(title to text, transitionSpec = { slideInHorizontally(m.defaultSpatialSpec()) { it / 3 } + fadeIn(m.defaultEffectsSpec()) togetherWith slideOutHorizontally(m.defaultSpatialSpec()) { -it / 3 } + fadeOut(m.fastEffectsSpec()) }, label = "now") { (t, s) ->
                    Column { Text(t, Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.headlineMedium); Text(s, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge) }
                }
            }
        }
        if (at < 2 && stuck == at) item {
            Surface(Modifier.padding(bottom = 16.dp).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, RoundedCornerShape(28.dp), c.secondaryContainer, c.onSecondaryContainer) {
                Column(Modifier.padding(20.dp, 16.dp)) {
                    Text("Switch gray, or \"Restricted setting\"?", style = MaterialTheme.typography.titleMedium)
                    Text("Android blocks this for apps from outside the Play Store. On the next page, tap the three dots at the top right, then Allow restricted settings. Then come back and try again.", Modifier.padding(top = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium)
                    FilledTonalButton({ go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", x.packageName, null))) }, shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors()) { Text("Open PXLnation's app info") }
                }
            }
        }
        if (at < 2) itemsIndexed(steps) { i, s -> Step(i, n, i + 1, i < at && !lone, s, "", lone || i == at, null, Modifier.padding(bottom = 3.dp)) }
        else {
            if (music && hears) item { val k = CapLook.get(x); Column(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(3.dp)) { Heading("What else it may show")
                Toggle(0, 3, "Calls", "Who is calling, answer and hang up", Icons.call, k.calls) { k.calls = it }
                Toggle(1, 3, "Notifications", "Read and reply from the capsule", Icons.bell, k.notes) { k.notes = it }
                Toggle(2, 3, "Downloads and progress", "Anything with a progress bar", Icons.down, k.progress) { k.progress = it } } }
            item { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Step(0, 3, null, true, "After a restart", if (music) "The capsule comes back by itself." else "It comes back by itself."); BackgroundRow(1, 3); SpeakRow(2, 3) } }
        }
    }
}
