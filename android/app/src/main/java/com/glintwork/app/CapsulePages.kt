@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyListScope
import android.appwidget.AppWidgetManager
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun clock() = TimerItem(Timing("ex", "Timer", android.os.SystemClock.elapsedRealtime() + 299_000, 0, false, emptyList(), null), 300_000)
private fun examples() = listOf("Music" to Example, "Two at once" to Show(listOf(Example.items[0], clock())), "Timer" to Show(listOf(clock())),
    "Message" to Show(listOf(NoteItem("ex", "note", "", "Sam", "Are we still on for lunch?", 0, null, emptyList(), null, null, null, null, app = "Messages"))), "Charging" to Show(listOf(PowerItem(Power(72, 38)))),
    "Long message" to Show(listOf(NoteItem("ex2", "note", "", "Dinner moved to half past seven", "", 0, null, emptyList(), null, null, null, null, app = "Messages"))))

val SplitKinds: List<Triple<String, String, () -> androidx.compose.ui.graphics.vector.ImageVector>> = listOf(Triple("call", "Calls", { Icons.call }), Triple("timer", "Timers", { Icons.timer }), Triple("live", "Deliveries, rides and directions", { Icons.next }), Triple("progress", "Downloads", { Icons.down }), Triple("record", "Screen recording", { Icons.record }))

/** What the stage shows. Kept here, so it stays the same when you move between the capsule's pages. */
private object OnStage { var which by mutableIntStateOf(0); var peek by mutableStateOf(false); var seen = 0L }

/** The same capsule as the real one, on a small stage. It uses every option as you change it. */
@Composable private fun Stage(k: CapLook, start: Int = 0, /** Off where only one example makes sense. */ picks: Boolean = true) {
    val all = remember { examples() }; var which by OnStage::which; var peek by OnStage::peek; val m = MaterialTheme.motionScheme; val quiet = remember { mutableStateOf(false) }
    // Fresh when you come from elsewhere, unchanged when you come from another page of the capsule.
    val stays = remember { android.os.SystemClock.uptimeMillis().let { val s = it - OnStage.seen < 1500; if (!s) { which = start; peek = false } else if (start != 0) which = start else if ((which == 5 || which == 1) && picks) which = 0; s } }; DisposableEffect(Unit) { onDispose { OnStage.seen = android.os.SystemClock.uptimeMillis() } }; LaunchedEffect(Unit) { while (true) { OnStage.seen = android.os.SystemClock.uptimeMillis(); kotlinx.coroutines.delay(1000) } }
    val buzz = LocalHapticFeedback.current; val show = arrange(all[which].second.items, k)
    // Changing how the open card looks opens it, so you can see the change.
    LaunchedEffect(Unit) { snapshotFlow { listOf(k.openWide, k.openRound, k.effect, k.opens, k.shimmer, k.shimmerForce, k.shimmerReach) }.collect { if (it != first.value) { if (first.value != null) peek = true; first.value = it } } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // A finger that starts on the preview belongs to it, so the page underneath stays put. The capsule inside hears each move first.
        val keep = Modifier.pointerInput(Unit) { awaitEachGesture { val from = awaitFirstDown(false).position; var slides = false; while (true) { val e = awaitPointerEvent(); if (e.changes.none { it.pressed }) break
            // A wobble during a tap is not a slide yet. This decides just before the page would.
            if (!slides) slides = (e.changes.first().position - from).getDistance() > viewConfiguration.touchSlop * .7f; if (slides) e.changes.forEach { if (it.positionChanged()) it.consume() } } } }
        val high by animateDpAsState(if (peek) (if (which == 1) 340.dp else 248.dp) else sized(if (which == 3 || which == 5) 178.dp else 122.dp, 200.dp), m.defaultSpatialSpec(), label = "stage"); val tall by animateDpAsState(44.dp * (k.tall / 100f), m.defaultSpatialSpec(), label = "tall"); val top by animateDpAsState((22 + k.dy).coerceAtLeast(4).dp, m.defaultSpatialSpec(), label = "top")
        Surface(Modifier.staysPut("capsule stage").then(if (stays) Modifier else Modifier.rise(0)).then(keep).fillMaxWidth().height(high).semantics { contentDescription = "Preview of the capsule" }, RoundedCornerShape(30.dp), Color(0xFF17483F)) { Box {
            CapTheme(k, show.song) { CompositionLocalProvider(LocalOpening provides if (stays) quiet else LocalOpening.current) { Island(show, k, true, peek, top, tall, Hands({ peek = !peek; buzz.performHapticFeedback(HapticFeedbackType.Confirm) }, { peek = false }, { peek = true }, {}, { peek = true }), out0 = stays) } }
            Box(Modifier.align(Alignment.TopCenter).padding(top = 37.dp).size(14.dp).background(Color(0xFF26302E), CircleShape))
            // Steps through the examples, so they need no room of their own.
            if (picks) Box(Modifier.align(Alignment.BottomStart).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, role = Role.Button, onClickLabel = "Show the next example") { which = (which + 1) % all.size }.padding(8.dp)) { Row(Modifier.background(Color(0xCC0C1614), CircleShape).padding(12.dp, 7.dp, 8.dp, 7.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Text(all[which].first, color = Color(0xFFD9FBEF), style = MaterialTheme.typography.labelMedium); CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color(0xFFD9FBEF)) { LineIcon(Icons.next, 12.dp) } } }
        } }
    }
}
private val first = mutableStateOf<List<Any>?>(null)

@Composable fun CapsuleScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val x = LocalContext.current; val cap = Capsule.get(x); val k = CapLook.get(x); val cards = CapCards.get(x); val scope = rememberCoroutineScope()
    // Looked up again each time you come back from Android's settings.
    var deaf by remember { mutableStateOf(!cap.hears && !cap.hearAllowed()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(cap.hears) { deaf = !cap.hears && !cap.hearAllowed(); onPauseOrDispose { } }
    val tabs = rememberTabs(*CapTabs.map { it.second }.toTypedArray(), start = CapTabs.firstOrNull { it.first == route.substringAfter("cap/", if (route.startsWith("nebula/")) "edges" else if (route.startsWith("stardust/")) "tilt" else if (route.startsWith("popups/")) "shows" else "") }?.second)
    val flip = Flip(cap.showing, if (!cap.live) "Needs a quick setup first" else if (cap.on && deaf) "One step left. It can't show music or messages yet" else "") { if (!cap.live) { cap.on = true; open("capsetup/card") } else cap.on = it }
    Page("Event Horizon", back, Modifier.growsFrom(route), flip = flip, sub = "The capsule at the camera", tabs = tabs, group = k.whole, pin = { Stage(k) }) {
        if (cap.showing && deaf) item { Button({ open("capsetup/card") }, modifier = Modifier.padding(bottom = 4.dp).fillMaxWidth().heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text("Allow notification access", style = MaterialTheme.typography.titleMedium) } }
        CapTabs.forEach { (id, name) -> if (tabs.on(name)) { if (id == "light") item { FeatureCards(k, Modifier.padding(top = 2.dp)) { to -> tabs.now = CapTabs.indexOfFirst { it.first == to } } }
            if (id != "more") capPart(id, x, k, cap, emptyList(), emptyList(), open)
            if (id == "shows") { item { Heading("More to show") }; item { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Pick(0, 5, "Short pop-ups", k.moments.lines().count { it.isNotEmpty() }.let { if (it == 0) "Headphones, Wi-Fi, low battery and more" else "$it on" }, Icons.bell) { open("cap/moments") }
                Pick(1, 5, "Your cards", cards.all.size.let { if (it == 0) "Shortcuts, sliders, QR codes and more" else "$it in the capsule" }, Icons.heart) { open("cap/cards") }
                Pick(2, 5, "Apps in the capsule", if (!k.dock) "Off" else k.dockApps.lines().count { it.isNotEmpty() }.let { if (it == 0) "Choose your apps" else if (it == 1) "1 app" else "$it apps" }, Icons.grid) { open("cap/apps") }
                Pick(3, 5, "Camera and mic dots", "See when an app uses them", Icons.mic) { open("dots/row") }
                Pick(4, 5, "Hide icons", "Icons step aside for the capsule", Icons.back) { open("tidy/row") } } } }
            if (id == "more") {
                item { Column(Modifier.padding(top = 4.dp), Arrangement.spacedBy(3.dp)) {
                    Pick(0, 4, "Motion", "Speed, bounce and how it opens", Icons.next) { open("cap/motion") }
                    Pick(1, 4, "Several at once", "Second pill, live cards and soft blur", Icons.grid) { open("cap/many") }
                    Pick(2, 4, "On the lock screen", if (!k.lock) "Off" else when (k.lockSay) { "app" -> "On. Notifications show only the app"; "android" -> "On. Notifications follow Android"; else -> "On, without notifications" }, Icons.lock) { open("cap/lock") }
                    Pick(3, 4, "Behavior", "Closing, order and apps", Icons.gear) { open("cap/ways") } } }
                if (cap.showing) item { Button({ scope.launch { cap.example = false; delay(60); cap.example = true; delay(7000); cap.example = false } }, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text("Show an example at the camera", style = MaterialTheme.typography.titleMedium) } }
                looks(k.whole)
                item { Heading("How to use it") }
                item { Text("Tap to open, and tap outside to close. Swipe up to send it away until something new starts. You can change the other touches under Touch.", Modifier.padding(8.dp, 0.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
                about("What's playing, which timers run, who is calling, and notifications if you turn them on. It can't read your screen, and nothing is saved or sent.", "Expressive Cutout", "By Evan Koehler and contributors, GPLv3", open) } } }
    }
}
/** The parts of the page, in the order most people look for them. */
val CapTabs = listOf("light" to "Light", "look" to "Colors", "edges" to "Nebula", "tilt" to "Stardust", "size" to "Size", "sides" to "Sides", "shows" to "Shows", "touch" to "Touch", "more" to "More")

@Composable private fun Stack(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp), content = content)

@Composable fun CapPage(route: String, open: (String) -> Unit, back: () -> Unit) {
    val x = LocalContext.current; val k = CapLook.get(x); val cap = Capsule.get(x); val which = route.substringAfter('/')
    val title = when (which) { "motion" -> "Motion"; "ways" -> "Behavior"; "many" -> "Several at once"; "lock" -> "On the lock screen"; "moments" -> "Short pop-ups"; "apps" -> "Apps in the capsule"; "pick" -> "Choose apps"; else -> "Your cards" }
    val listed = if (which == "pick") rememberApps(remember { k.dockApps }) else emptyList(); val mine = k.dockApps.lines().filter { it.isNotEmpty() }
    val flip = if (which == "lock") Flip(k.lock, if (k.lock) "" else "The capsule hides while the phone is locked") { k.lock = it } else null
    Page(title, back, Modifier.growsFrom(route), flip = flip, sub = if (flip == null) "Event Horizon" else "", group = if (which == "many") k.many else if (which == "motion") k.motion else null, pin = if (which == "many") ({ Stage(k, 1) }) else if (which == "motion") ({ Stage(k) }) else null) { capPart(which, x, k, cap, mine, listed, open) }
}
/** The options of one part. The same whether it is a tab or a page of its own. */
fun LazyListScope.capPart(which: String, x: android.content.Context, k: CapLook, cap: Capsule, mine: List<String>, listed: List<Pair<String, String>>, open: (String) -> Unit) {
        when (which) {
            "apps" -> {
                if (k.dock && mine.isNotEmpty()) item { Box(Modifier.rise(0).padding(bottom = 12.dp).fillMaxWidth(), Alignment.Center) { CapTheme(k, null) { Surface(if (k.dockNames) Modifier.fillMaxWidth() else Modifier, RoundedCornerShape(32.dp), Color.Black) { Dock(k, Hands({}, {}, {}, {})) } } } }
                item { Toggle(0, 1, "Show my apps", "Last, when you open the capsule yourself", Icons.grid, k.dock) { k.dock = it; if (it && k.dockApps.isBlank()) open("cap/pick") } }
                if (k.dock) { item { Column { Heading("Style"); Choices(listOf(true to "With names", false to "Icons only"), k.dockNames) { k.dockNames = it } } }
                    item { Heading("Your apps") }
                    item { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { mine.forEachIndexed { i, a -> SegmentRow(i, mine.size + 1, actName(x, "app:$a").removePrefix("Open "), "", trailing = { Row { if (i > 0) Small(Icons.up, "Move up") { k.dockApps = mine.toMutableList().apply { removeAt(i); add(i - 1, a) }.joinToString("\n") }; TextButton({ k.dockApps = (mine - a).joinToString("\n") }) { Text("Remove") } } }) { AppFace(a, 40.dp) } }
                        Pick(mine.size, mine.size + 1, "Choose apps", "${mine.size} of $DOCK", Icons.grid) { open("cap/pick") } } } }
                item { Note("Tap the capsule or the camera to open it. Your apps don't show under a call or an alarm that opens by itself, or on the lock screen." + if (!k.always || k.tap != "cap:open") " Tap at the camera is changed under Touch." else "") }
            }
            "pick" -> { item { Note(if (mine.size >= DOCK) "That's all $DOCK. Turn one off to choose another." else "${mine.size} of $DOCK chosen", whole = true) }; apps(listed, k.dockApps) { if (it.lines().count { a -> a.isNotEmpty() } <= DOCK) k.dockApps = it } }
            "many" -> {
                item { Column { Heading("When a second pill splits off"); Choices(listOf("matter" to "Important", "always" to "Always", "never" to "Never"), k.split) { k.split = it }
                    Note(when (k.split) { "matter" -> "Only for the kinds you turn on below. Everything else waits in the cards."; "always" -> "For anything that happens next to something else."; else -> "Everything stays in one capsule." }) } }
                if (k.split == "matter") item { Column { Heading("What may split off"); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { val l = SplitKinds
                    fun set(id: String, on: Boolean) { k.splits = l.map { it.first }.filter { if (it == id) on else it in k.splits.split(',') }.joinToString(",") }
                    l.forEachIndexed { i, (id, n, icon) -> Toggle(i, l.size, n, if (id == "progress" && !k.progress || id == "record" && !k.record || id == "call" && !k.calls) "Off under Shows" else "", icon(), id in k.splits.split(',')) { set(id, it) } } } } }
                if (k.split != "never") item { Column(Modifier.padding(top = 12.dp)) { Toggle(0, 1, "Music keeps the capsule", if (k.stays) "Only a call takes its place" else "The newest thing takes its place, and music moves to the small pill", Icons.note, k.stays) { k.stays = it } } }
                if (k.split != "never") item { Column(Modifier.padding(top = 3.dp)) { Toggle(0, 1, "Make room for it", if (Link.helper == null) "Needs the helper. Until then it's a small circle with the minutes" else "Icons the capsule would cover step aside, and always come back", Icons.pill, k.clear) { k.clear = it } } }
                item { Column { Heading("When you open it"); Choices(listOf("apart" to "A card for each", "one" to "One card"), k.cards) { k.cards = it } } }
                item { Heading("Live updates") }
                item { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Toggle(0, 2, "Show live updates", "Deliveries, rides and directions, from apps that share them", Icons.next, k.live) { k.live = it }; Toggle(1, 2, "Open when nearly done", "Its card opens by itself once, for ${k.nudgeFor} seconds", Icons.up, k.nudge) { k.nudge = it } } }
                if (k.live && k.nudge) item { Column(Modifier.padding(vertical = 8.dp)) { Stack { Amount("How long it stays open", k.nudgeFor, 2..15, "${k.nudgeFor} s") { k.nudgeFor = it } } } }
                item { Column(Modifier.padding(top = 3.dp)) { Toggle(0, 1, "Hide Android's own chip", if (Link.helper == null) "Needs the helper" else "Turns off Live Updates for Clock and other apps your capsule shows. Android then treats them as normal notifications", Icons.pill, k.oneChip) { k.oneChip = it } } }
                item { Column { Heading("Soft blur around them"); Choices(listOf("many" to "Several", "always" to "Always", "off" to "Off"), k.haze) { k.haze = it } } }
                if (k.haze != "off") { item { Column(Modifier.padding(top = 12.dp)) { Stack { Amount("How far it reaches", k.hazeReach, 6..20, "${k.hazeReach}") { k.hazeReach = it }; Amount("Blur strength", k.hazeLevel, 50..200, "${k.hazeLevel}%") { k.hazeLevel = it }; Amount("Tint", k.hazeTint, 0..40, if (k.hazeTint == 0) "None" else "${k.hazeTint}%") { k.hazeTint = it } } } }
                    item { Note("The preview shows the tint only. The blur shows around the real capsule, and rests in Battery Saver and on the lock screen.") } }
                looks(k.many)
            }
            "size" -> {
                item { Heading("Closed") }
                item { Stack { Amount("Width", k.wide, 70..160, "${k.wide}%") { k.wide = it }; Amount("Height", k.tall, 80..140, "${k.tall}%") { k.tall = it }; Amount("Corners", k.round, 0..100, "${k.round}%") { k.round = it }
                    Amount("Left or right", k.dx, -60..60, if (k.dx == 0) "Middle" else "${k.dx}") { k.dx = it }; Amount("Up or down", k.dy, -12..40, if (k.dy == 0) "At the camera" else "${k.dy}") { k.dy = it } } }
                item { Heading("Open") }
                item { Stack { Amount("Width", k.openWide, 70..100, "${k.openWide}%") { k.openWide = it }; Amount("Corners", k.openRound, 8..56, "${k.openRound}") { k.openRound = it } } }
                item { Column { Heading("When nothing is happening"); Choices(listOf("hidden" to "Hide", "cards" to "Show my cards"), k.rest) { k.rest = it }; if (k.rest == "cards" && CapCards.get(x).all.isEmpty()) Note("Add a card first, under Shows, Your cards.") } }
                looks(k.size)
            }
            "light" -> {
                item { Column { Heading("Light around the camera"); Choices(listOf("glow" to "Soft glow", "hole" to "Black hole"), k.haloStyle) { k.haloStyle = it } } }
                if (k.haloStyle == "hole") item { Column { Heading("Which black hole"); Choices(HoleKinds, k.holeKind) { k.holeKind = it } } }
                if (k.halo > 0) item { ColorPick("Its color", k.haloColor, "Same as the accent") { k.haloColor = it } }
                item { Column(Modifier.padding(top = 10.dp)) { Stack { Amount("Size", k.halo, 0..100, if (k.halo == 0) "None" else "${k.halo}%") { k.halo = it }; if (k.halo > 0) { Amount("Strength", k.haloLevel, 20..100, "${k.haloLevel}%") { k.haloLevel = it }; Amount("Fit", k.haloFit, 80..125, "${k.haloFit}%") { k.haloFit = it } } } } }
                if (k.halo > 0 && k.haloStyle == "hole") item { Column(Modifier.padding(top = 12.dp)) { Stack { Amount("Spin", k.holeSpin, 0..250, if (k.holeSpin == 0) "Still" else "${k.holeSpin}%") { k.holeSpin = it } } } }
                if (k.halo > 0) item { Column(Modifier.padding(top = 12.dp)) { Stack { Amount("Glitter", k.glitter, 0..100, if (k.glitter == 0) "None" else "${k.glitter}%") { k.glitter = it }; if (k.glitter > 0) Amount("Glitter size", k.glitterSize, 60..180, "${k.glitterSize}%") { k.glitterSize = it } } } }
                if (k.halo > 0) item { Column(Modifier.padding(top = 12.dp)) { Stack { Toggle(0, 2, "Pulse with the music", "Follows the bass while the helper runs", Icons.note, k.haloBeats) { k.haloBeats = it }; Toggle(1, 2, "Pulse with calls", "Its own rhythm. PXLnation never listens to calls", Icons.call, k.haloCalls) { k.haloCalls = it } } } }
                item { Note("Glows out of the camera itself. If you see a gap or a bright ring around the camera, move Fit until it disappears.") }
                item { Column { Heading("Light under your finger"); Choices(TouchLights, k.light) { k.light = it } } }
                if (k.light != "none") { item { ColorPick("Light color", k.lightColor, "White") { k.lightColor = it } }
                    item { Column(Modifier.padding(top = 12.dp)) { Stack { Amount("Light size", k.lightSize, 40..200, "${k.lightSize}%") { k.lightSize = it }; Amount("Light strength", k.lightLevel, 10..100, "${k.lightLevel}%") { k.lightLevel = it }; if (k.light == "sparkle" || k.light == "bend") Amount("Sparkle size", k.grain, 8..40, "${k.grain / 10f}") { k.grain = it }; Amount("Glow on the nearest edge", k.lightEdge, 0..100, if (k.lightEdge == 0) "None" else "${k.lightEdge}%") { k.lightEdge = it } } } }
                    item { Note("Swipe your finger over the capsule in the preview to see it.") } }
            }
            "look" -> {
                item { Column { Heading("Background"); Choices(listOf("black" to "Black", "white" to "White", "wall" to "Wallpaper", "cover" to "Album cover", "own" to "Your color"), k.back) { k.back = it } } }
                if (k.back == "white") item { Note("Text, icons and glitter inside turn dark. The camera stays black, like a black hole.") }
                if (k.back == "own") item { ColorPick("Your background", k.own, null) { k.own = it } }
                item { ColorPick("Accent", k.accent, "Same as the app") { k.accent = it } }
                item { Heading("Details") }
                item { Stack { Amount("Opacity", k.alpha, 30..100, "${k.alpha}%") { k.alpha = it }; Amount("Text size", k.text, 85..130, "${k.text}%") { k.text = it }; Amount("Outline", k.line, 0..4, if (k.line == 0) "None" else "${k.line}") { k.line = it }
                    Amount("Blur behind the open card", k.blur, 0..100, if (k.blur == 0) "None" else "${k.blur}%") { k.blur = it } } }
                if (k.line > 0) { item { Column(Modifier.padding(top = 12.dp)) { Toggle(0, 1, "Outline shows progress", "It fills up with the song, timer or download", Icons.loop, k.lineRuns) { k.lineRuns = it } } }; item { ColorPick("Outline color", k.lineColor, "Automatic") { k.lineColor = it } } }
                item { Column { Heading("Effect while open"); Choices(CapEffects, k.effect) { k.effect = it } } }
                looks(k.paint)
            }
            "edges" -> {
                item { Column { Heading("Music edges"); Choices(EdgeStyles, k.edges) { k.edges = it }
                    Note(when (k.edges) { "off" -> "Bass moves the top edge, and voices and highs move the bottom."; "tide" -> "Waves of color, one behind the other. Each holds the beat a little longer."; "aurora" -> "Soft light, where each color drifts at its own pace."; "echo" -> "Every beat sends out a ring that fades."; else -> "Only the capsule itself moves." } + if (Link.helper == null) " It needs the helper to hear the music." else "") } }
                if (k.edges != "off") { item { Column(Modifier.padding(top = 12.dp)) { Stack { Amount("Strength", k.edgeForce, 20..150, "${k.edgeForce}%") { k.edgeForce = it } } } }
                    item { Column(Modifier.padding(top = 12.dp)) { Toggle(0, 1, "Glitter outside", if (k.halo == 0 || k.glitter == 0) "Turn on Glitter under Light first" else "The capsule's glitter carries on past the edge", Icons.drop, k.edgeGlitter) { k.edgeGlitter = it } } } }
                if (k.edges != "off") item { Column { Heading("Colors from"); Choices(EdgePaints, k.edgePaint) { k.edgePaint = it } } }
                item { Note("Rests in Battery Saver and when Android's animations are off.") }
            }
            "tilt" -> {
                item { Column { Heading("Tilt shimmer"); Choices(Shimmers, k.shimmer) { k.shimmer = it }; Note(if (k.shimmer == "off") "The open capsule's glitter changes color as the phone moves. Held still, it turns white again." else "Turns white again when you hold still. The preview sways by itself.") } }
                if (k.shimmer != "off") item { Column(Modifier.padding(top = 12.dp)) { Stack { Amount("Shimmer strength", k.shimmerForce, 20..200, "${k.shimmerForce}%") { k.shimmerForce = it }
                    Amount("Reach", k.shimmerReach, 0..200, if (k.shimmerReach == 0) "At the camera" else if (k.shimmerReach == 200) "Whole capsule" else "${k.shimmerReach}%") { k.shimmerReach = it } } } }
                if (k.shimmer == "ours") item { Column { Heading("Colors from"); Choices(EdgePaints, k.shimmerPaint) { k.shimmerPaint = it } } }
                item { Note("Rests in Battery Saver and when Android's animations are off.") }
            }
            "sides" -> {
                item { Column { Heading("Left"); Choices(SideKinds, k.leftIs) { k.leftIs = it } } }
                item { Column { Heading("Right"); Choices(SideKinds, k.rightIs) { k.rightIs = it } } }
                item { Column { Heading("Music bars"); Choices(BarStyles, k.barStyle) { k.barStyle = it } } }
                item { Column(Modifier.padding(top = 12.dp)) { Stack { Amount("How many", k.bars, 3..8, "${k.bars}") { k.bars = it }; Amount("How strongly they react", k.react, 50..150, "${k.react}%") { k.react = it } } } }
                item { ColorPick("Bar color", k.barColor, "Same as the accent") { k.barColor = it } }
                item { Column { Heading("Album cover"); Choices(CoverShapes, k.cover) { k.cover = it }; Spacer(Modifier.height(12.dp)); Toggle(0, 1, "Spin like a record", "While music plays", Icons.loop, k.spin) { k.spin = it } } }
                looks(k.sides)
            }
            "motion" -> {
                item { Heading("Feel") }
                item { Stack { Amount("Speed", k.speed, 50..200, "${k.speed}%") { k.speed = it }; Amount("Bounce", k.bounce, -1..100, if (k.bounce < 0) "Same as the app" else if (k.bounce == 0) "None" else "${k.bounce}%") { k.bounce = it } } }
                item { Column { Heading("How it opens"); Choices(listOf("grow" to "Grow", "side" to "Wide first", "down" to "Tall first"), k.opens) { k.opens = it } } }
                item { Column { Heading("How it arrives"); Choices(listOf("grow" to "Grow in", "drop" to "Drop in", "fade" to "Fade in"), k.arrives) { k.arrives = it } } }
                looks(k.motion)
            }
            "touch" -> {
                item { Heading("While it is closed") }
                item { val l = listOf(Triple("tap", "Tap", Icons.pill), Triple("twice", "Double tap", Icons.pill), Triple("hold", "Hold", Icons.lock), Triple("left", "Swipe left", Icons.back), Triple("right", "Swipe right", Icons.next), Triple("down", "Swipe down", Icons.down))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { l.forEachIndexed { i, (id, n, icon) -> Pick(i, l.size, n, if (k.act(id) == "cap:open") "Open the capsule" else actName(x, k.act(id)), icon) { open("act/cap.$id") } } } }
                item { Column(Modifier.padding(top = 16.dp)) { Toggle(0, 1, "Swipe to bring it back", "After you send the capsule away, swipe left or right at the camera", Icons.loop, k.returns) { k.returns = it } } }
                item { Note("Swipe up always sends the capsule away." + if (k.twice != "none") " A single tap now waits a moment, to see if a second one follows." else "") }
                if (listOf("tap", "twice", "hold", "left", "right", "down").none { k.act(it) == "cap:open" }) item { Note("Nothing opens the capsule now. Set one touch to Open the capsule.") }
                item { Column(Modifier.padding(top = 16.dp)) { Toggle(0, 1, "Also while it's hidden", "Tap, Hold and Double tap work at the camera even when nothing is showing", Icons.camera, k.always) { k.always = it } } }
                item { VibePick("Vibration", k.buzz) { k.buzz = it } }
                looks(k.touch)
            }
            "ways" -> {
                item { Heading("Time") }
                item { Stack { Amount("Open card closes after", k.closes, 0..30, if (k.closes == 0) "Never" else "${k.closes} s") { k.closes = it }; Amount("Paused music leaves after", k.paused, 0..60, if (k.paused == 0) "Never" else "${k.paused} s") { k.paused = it }
                    Amount("Circles beside it", k.circles, 0..2, if (k.circles == 0) "None" else "${k.circles}") { k.circles = it } } }
                item { Heading("Where") }
                item { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Toggle(0, 3, "When the phone is sideways", "It may cover part of a video", Icons.loop, k.landscape) { k.landscape = it }
                    Toggle(1, 3, "Hide what the open app shows", "In Spotify, for example, its song leaves the capsule until you go elsewhere", Icons.grid, k.ownApp) { k.ownApp = it }
                    Pick(2, 3, "Which apps", k.apps.say, Icons.grid) { open("rules/cap") } } }
                item { Heading("What goes first") }
                item { val l = k.order.split(',').filter { id -> Kinds.any { it.id == id } }.let { l -> l + Kinds.map { it.id }.filter { it !in l } }; Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { l.forEachIndexed { i, id -> val n = Kinds.first { it.id == id }.name
                    fun move(by: Int) { k.order = l.toMutableList().apply { removeAt(i); add(i + by, id) }.joinToString(",") }
                    key(id) { SegmentRow(i, l.size, n, "", trailing = { Row { if (i > 0) Small(Icons.up, "Move $n up") { move(-1) }; if (i < l.size - 1) Small(Icons.down, "Move $n down") { move(1) } } }) { Text("${i + 1}", Modifier.width(48.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.titleLarge) } } } } }
                looks(k.ways)
            }
            "lock" -> {
                if (k.lock) {
                    item { Column(Modifier.rise(2)) { Heading("What a notification may show"); Choices(listOf("app" to "App only", "android" to "Like Android", "none" to "Nothing"), k.lockSay) { k.lockSay = it }
                        Note(when (k.lockSay) { "app" -> "The app's icon and name. Never who wrote or what it says."; "android" -> "The text shows only where Android's own lock screen would show it, going by your phone's setting and the app's."; else -> "Notifications stay hidden until you unlock." } + if (!k.notes) " Notifications are off for the capsule. Turn them on under Shows." else "") } }
                    item { Heading("What else it shows", Modifier.rise(3)) }
                    item { val l = listOf(Triple("music", "Music", Icons.note), Triple("timer", "Timers", Icons.timer), Triple("power", "Charging", Icons.bolt), Triple("volume", "Volume", Icons.sound), Triple("torch", "Flashlight", Icons.light)); val off = k.lockHide.split(',').filter { it.isNotEmpty() }
                        val can = mapOf("music" to cap.music, "timer" to cap.timers, "power" to cap.charging, "volume" to k.volume, "torch" to k.torch)
                        Column(Modifier.rise(4), Arrangement.spacedBy(3.dp)) { l.forEachIndexed { i, (id, n, icon) -> Toggle(i, l.size, n, if (can[id] == true) "" else "Off under Shows", icon, id !in off) { v -> k.lockHide = (if (v) off - id else off + id).distinct().joinToString(",") } } } }
                    item { Heading("Touch and place") }
                    item { Toggle(0, 1, "Touch it while locked", "Music, volume, flashlight and timers. Anything else asks you to unlock", Icons.swipe, k.lockTouch) { k.lockTouch = it } }
                    item { Column(Modifier.padding(top = 3.dp)) { Stack { Amount("Lower on the lock screen", k.lockDown, 0..200, if (k.lockDown == 0) "Same place" else "${k.lockDown}") { k.lockDown = it } } } }
                }
                item { Note("Calls, downloads, replies, your cards and secret notifications never show while the phone is locked. Android's own call screen always stays clear.", whole = true) }
                looks(k.shut)
            }
            "shows" -> {
                val need = cap.live && !cap.hears
                fun hear(v: Boolean, set: (Boolean) -> Unit) { if (need) open("capsetup/card") else set(v) }
                val say = { s: String -> if (need) "Tap to allow notification access first" else s }
                item { Column(Modifier.rise(1), Arrangement.spacedBy(3.dp)) {
                    Toggle(0, 10, "Music", say("Song, controls and bars"), Icons.note, cap.music && !need) { v -> hear(v) { cap.music = it } }
                    Toggle(1, 10, "Timers", say("Time left, from your Clock app"), Icons.timer, cap.timers && !need) { v -> hear(v) { cap.timers = it } }
                    Toggle(2, 10, "Charging", "Battery level when you plug in", Icons.bolt, cap.charging) { cap.charging = it }
                    Toggle(3, 10, "Notifications", say("Read and reply from the capsule"), Icons.bell, k.notes && !need) { v -> hear(v) { k.notes = it } }
                    Toggle(4, 10, "Calls", say("Who is calling, answer and hang up"), Icons.call, k.calls && !need) { v -> hear(v) { k.calls = it } }
                    Toggle(5, 10, "Downloads and progress", say("Anything with a progress bar"), Icons.down, k.progress && !need) { v -> hear(v) { k.progress = it } }
                    Toggle(6, 10, "Flashlight", "While it's on, with a brightness slider", Icons.light, k.torch) { k.torch = it }
                    Toggle(7, 10, "Volume", "When you change it", Icons.sound, k.volume) { k.volume = it }
                    Toggle(8, 10, "Network speed", "While something downloads or uploads", Icons.wifi, k.net) { k.net = it }
                    Toggle(9, 10, "Screen recording", say("Time and Stop. Android's own red chip by the clock stays too"), Icons.record, k.record && !need) { v -> hear(v) { k.record = it } } } }
                if (k.notes) { item { Heading("Notifications") }
                    item { Column(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) { Text("Layout of long messages", Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.titleSmall); Choices(listOf("middle" to "Centered", "row" to "Beside the icon"), k.notesLay) { k.notesLay = it; OnStage.which = 5 } } }
                    item { Stack { Amount("Stay for", k.notesFor, 2..15, "${k.notesFor} s") { k.notesFor = it } } }
                    item { Column(Modifier.padding(top = 3.dp), Arrangement.spacedBy(3.dp)) { Toggle(0, 3, "Replace Android's pop-ups", if (Link.helper == null) "Needs the helper" else if (!k.calls) "Turn on Calls first, so you never miss one" else if (k.notesApps.mode != 0) "Only when all apps are allowed" else "Calls and messages show in the capsule only. Android's come back whenever the capsule can't show", Icons.pill, k.replace) { k.replace = it }; Toggle(1, 3, "Open by themselves", "Shows the whole message right away", Icons.up, k.notesOpen) { k.notesOpen = it }; Pick(2, 3, "Which apps", k.notesApps.say, Icons.grid) { open("rules/notes") } } }
                    item { Note("When Android shows its own pop-up, the capsule waits until it's gone. Notifications never appear in the capsule while the phone is locked.") } }
                if (k.net) { item { Heading("Network speed") }; item { Stack { Amount("Show it above", k.netOver, 1..50, "${k.netOver / 10f} MB/s") { k.netOver = it } } } }
            }
            "moments" -> {
                item { Stack { Amount("Stay for", k.momentsFor, 1..8, "${k.momentsFor} s") { k.momentsFor = it } } }
                MomentKinds.groupBy { it.group }.forEach { (g, l) -> item { Heading(g) }; item { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { l.forEachIndexed { i, a -> Toggle(i, l.size, a.title, "", a.icon, k.moments.has(a.id)) { k.moments = k.moments.with(a.id, it); if (it) cap.moment = null } } } } }
                val on = MomentKinds.filter { k.moments.has(it.id) }
                if (on.isNotEmpty()) { item { Heading("Your own words and colors") }
                    on.forEach { a -> item(key = "m${a.id}") { val now = k.momentTexts.lines().firstOrNull { it.substringBefore('\t') == a.id }?.substringAfter('\t').orEmpty()
                        Column { OutlinedTextField(now, { t -> val clean = t.replace("\n", " ").replace("\t", " ").take(30); k.momentTexts = (k.momentTexts.lines().filter { it.isNotEmpty() && it.substringBefore('\t') != a.id } + if (clean.isEmpty()) emptyList() else listOf("${a.id}\t$clean")).joinToString("\n") }, Modifier.fillMaxWidth().padding(top = 12.dp), label = { Text(a.title) }, placeholder = { Text(a.text) }, singleLine = true, shape = RoundedCornerShape(20.dp))
                            ColorPick("", k.momentColors.color(a.id) ?: 0, "Same as the capsule") { v -> k.momentColors = k.momentColors.put(a.id, v.takeIf { it != 0 }) } } } } }
            }
            else -> { val cards = CapCards.get(x)
                if (cards.all.isNotEmpty()) item { Column(Modifier.rise(1), Arrangement.spacedBy(3.dp)) { cards.all.forEachIndexed { i, d -> key(d.id) { Pick(i, cards.all.size, d.name, CardTypes.first { it.id == d.type }.name, d.icon) { open("capcard/${d.id}") } } } } }
                item { Heading("Add a card") }
                item { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { CardTypes.forEachIndexed { i, t -> Pick(i, CardTypes.size, t.name, t.about, t.icon) { val d = CapCard("c${System.currentTimeMillis()}", t.id, t.name, if (t.id == "keys") "flash\nshot\nlock" else ""); cards.save(d); open("capcard/${d.id}") } } } }
                item { Note("Open the capsule to see your cards. To reach them any time, go to Size and choose Show my cards.") }
            }
        }
}
@Composable private fun Small(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, go: () -> Unit) = IconButton(go, Modifier.size(48.dp).semantics { contentDescription = name }) { LineIcon(icon, 20.dp) }

@Composable fun CapCardPage(route: String, open: (String) -> Unit, back: () -> Unit) {
    val x = LocalContext.current; val cards = CapCards.get(x); val d = cards.all.firstOrNull { it.id == route.substringAfter('/') }; val c = MaterialTheme.colorScheme
    // Kept while the page leaves, after the card itself is gone.
    var last by remember { mutableStateOf(d) }; if (d != null) last = d; val now = last ?: return
    var bound by rememberSaveable { mutableIntStateOf(0) }
    val ready = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> if (bound != 0) { if (r.resultCode == android.app.Activity.RESULT_OK) cards.save(now.copy(data = "$bound")) else cards.host.deleteAppWidgetId(bound); bound = 0 } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> val id = bound; val info = if (id != 0) AppWidgetManager.getInstance(x).getAppWidgetInfo(id) else null
        if (r.resultCode != android.app.Activity.RESULT_OK || info == null) { if (id != 0) cards.host.deleteAppWidgetId(id); bound = 0 }
        else if (info.configure != null && info.widgetFeatures and android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL == 0) runCatching { ready.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).setComponent(info.configure).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)) }.onFailure { cards.save(now.copy(data = "$id")); bound = 0 }
        else { cards.save(now.copy(data = "$id")); bound = 0 } }
    Page(now.name.ifBlank { "Card" }, back, Modifier.growsFrom(route)) {
        if (now.type != "search") item { Surface(Modifier.rise(0).fillMaxWidth(), RoundedCornerShape(40.dp), c.surfaceContainer) { Box(Modifier.padding(20.dp)) { CardBody(now, Hands({}, {}, {}, {})) } } }
        item { var name by remember { mutableStateOf(now.name) }; OutlinedTextField(name, { name = it.take(24); cards.save(now.copy(name = name)) }, Modifier.fillMaxWidth().padding(top = 16.dp), label = { Text("Name") }, singleLine = true, shape = RoundedCornerShape(20.dp)) }
        when (now.type) {
            "note", "qr" -> item { var t by remember { mutableStateOf(now.data) }; OutlinedTextField(t, { t = it.take(1000); cards.save((cards.all.firstOrNull { a -> a.id == now.id } ?: now).copy(data = t)) }, Modifier.fillMaxWidth().padding(top = 12.dp), label = { Text(if (now.type == "qr") "Link or text" else "Text") }, minLines = if (now.type == "qr") 1 else 3, shape = RoundedCornerShape(20.dp)) }
            "keys" -> { val l = now.data.lines().filter { it.isNotEmpty() }
                item { Heading("Shortcuts") }
                item { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { l.forEachIndexed { i, a -> SegmentRow(i, l.size + 1, actName(x, a), "", trailing = { Row { if (i > 0) Small(Icons.up, "Move up") { cards.save(now.copy(data = l.toMutableList().apply { removeAt(i); add(i - 1, a) }.joinToString("\n"))) }; TextButton({ cards.save(now.copy(data = (l - a).joinToString("\n"))) }) { Text("Remove") } } }) { if (a.startsWith("app:")) AppFace(a.drop(4), 40.dp) else Blob(MaterialShapes.Cookie7Sided, 48.dp, c.secondaryContainer, c.onSecondaryContainer) { LineIcon(Acts.firstOrNull { it.id == a }?.icon ?: Icons.pill, 22.dp) } } }
                    if (l.size < 8) Pick(l.size, l.size + 1, "Add a shortcut", "An app or an action", Icons.heart) { open("act/card.${now.id}") } } } }
            "widget" -> item { Button({ bound = cards.host.allocateAppWidgetId(); runCatching { pick.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, bound)) }.onFailure { cards.host.deleteAppWidgetId(bound); bound = 0; Link.log("no widget picker: $it") } }, modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text(if (now.data.isEmpty()) "Choose a widget" else "Choose another widget", style = MaterialTheme.typography.titleMedium) } }
            "sliders" -> item { Note("The brightness slider appears while the helper is running.") }
        }
        item { Heading("Place") }
        item { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { val i = cards.all.indexOfFirst { it.id == now.id }
            FilledTonalButton({ cards.move(now, -1) }, enabled = i > 0, modifier = Modifier.weight(1f).heightIn(min = tall(56.dp)), shapes = ButtonDefaults.shapes()) { Text("Earlier") }; FilledTonalButton({ cards.move(now, 1) }, enabled = i >= 0 && i < cards.all.size - 1, modifier = Modifier.weight(1f).heightIn(min = tall(56.dp)), shapes = ButtonDefaults.shapes()) { Text("Later") } } }
        item { OutlinedButton({ d?.let { cards.drop(it) }; back() }, modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = tall(56.dp)), shapes = ButtonDefaults.shapes()) { Text("Remove this card") } }
    }
}
/** The most apps in the capsule. */ private const val DOCK = 10
