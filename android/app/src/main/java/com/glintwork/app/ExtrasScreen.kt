@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import androidx.compose.ui.unit.sp
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext

private val EdgeStage = Color(0xFF17483F); private val EdgeMint = Color(0xFF8AD6C2)

/** On and off for modules that need Accessibility. Off and not set up yet leads to the guide. */
/** The switch of a module that needs the quick setup once. */
@Composable fun main(on: Boolean, guide: String, open: (String) -> Unit, hears: Boolean = true, alert: String = "", change: (Boolean) -> Unit): Flip {
    val cap = Capsule.get(LocalContext.current); val ready = cap.live && (hears || cap.hears)
    return Flip(on && ready, if (!ready) "Needs a quick setup first" else alert) { if (!ready) { change(true); open("capsetup/$guide") } else change(it) }
}
fun LazyListScope.about(can: String, project: String, by: String, open: (String) -> Unit) {
    item { Heading("About this module") }
    item {
        val c = MaterialTheme.colorScheme
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SegmentRow(0, 2, "What it can see", can) { Blob(MaterialShapes.Cookie6Sided, 48.dp, c.primaryContainer, c.onPrimaryContainer, it) { LineIcon(Icons.shield, 22.dp) } }
            SegmentRow(1, 2, "Built on ${project.substringBefore(" (")}", by, onClick = { open("project/$project") }) { Blob(MaterialShapes.Sunny, 48.dp, c.primaryContainer, c.onPrimaryContainer, it) { LineIcon(Icons.heart, 22.dp) } }
        }
    }
}
@Composable fun Pick(i: Int, n: Int, title: String, sub: String, icon: ImageVector, go: () -> Unit) { val c = MaterialTheme.colorScheme
    SegmentRow(i, n, title, sub, onClick = go) { Blob(MaterialShapes.Cookie7Sided, 48.dp, c.secondaryContainer, c.onSecondaryContainer, it) { LineIcon(icon, 22.dp) } } }
@Composable fun Amount(title: String, value: Int, range: IntRange, say: String, set: (Int) -> Unit) {
    // A soft tick at both ends and at the value the app came with, so you can feel where it was.
    val buzz = androidx.compose.ui.platform.LocalHapticFeedback.current; var last by remember { mutableStateOf<Int?>(null) }
    val c = MaterialTheme.colorScheme
    val bar: @Composable (Modifier) -> Unit = { mod -> Slider(value.toFloat(), { val v = it.toInt(); if (v != last) { val moved = v != value; last = v; Kept.home = false; set(v)
            if (moved && (v == range.first || v == range.last || Kept.home)) buzz.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick) } }, mod.semantics { contentDescription = title; stateDescription = say }, valueRange = range.first.toFloat()..range.last.toFloat(), onValueChangeFinished = { last = null }) }
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(6.dp), c.surfaceContainer) {
        // One line: what it is and its value on the left, the slider beside it. With large text the slider goes below.
        if (!LocalRoomy.current) Row(Modifier.heightIn(min = 56.dp).padding(14.dp, 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.width(118.dp).clearAndSetSemantics {}) { Text(title, style = MaterialTheme.typography.titleMedium.copy(lineHeight = 18.sp)); Text(say, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
            bar(Modifier.weight(1f)) }
        else Column(Modifier.padding(20.dp, 12.dp)) { FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(title, Modifier.padding(end = 16.dp), style = MaterialTheme.typography.titleMedium); Text(say, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
            bar(Modifier) } }
}

@Composable fun EdgesScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; val x = Extras.get(ctx); val m = MaterialTheme.motionScheme
    val tabs = rememberTabs("Right side", "Left side", "Look", "How and when"); val waits = waitsForLight()
    Page("Orbit", back, Modifier.growsFrom(route), flip = main(x.edges, "edges", open, alert = if (waits) "One step left for brightness" else "") { x.edges = it }, sub = "Edge swipes", tabs = tabs, group = x.edgeLook, pin = {
            // Where the strips are, and beside it how one looks while you slide.
            Surface(Modifier.rise(0).fillMaxWidth().height(sized(136.dp, 200.dp)).semantics { contentDescription = "Preview of where the strips are, and of the strip while you slide" }, RoundedCornerShape(30.dp), Night) {
                Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(.42f), Alignment.Center) { BoxWithConstraints(Modifier.padding(vertical = 10.dp).fillMaxHeight().aspectRatio(.6f).clip(RoundedCornerShape(18.dp)).background(Color(0xFF050B0A)).border(2.dp, EdgeMint.copy(.35f), RoundedCornerShape(18.dp))) {
                    listOf(x.left, x.right).forEach { s ->
                        val h by animateDpAsState(maxHeight * (s.tall / 860f), m.fastSpatialSpec(), label = "h"); val w by animateDpAsState(if (s.on) 8.dp else 0.dp, m.fastSpatialSpec(), label = "w")
                        val y by animateDpAsState((maxHeight * (s.place / 1000f) - maxHeight * (s.tall / 1720f)), m.fastSpatialSpec(), label = "y")
                        Box(Modifier.align(if (s.id == "right") Alignment.TopEnd else Alignment.TopStart).offset(y = y).padding(horizontal = 5.dp + (x.inset / 4f).dp).size(w.coerceAtLeast(0.dp), h.coerceAtLeast(0.dp)).then(if (x.stripMatch) Modifier.background(Color(x.stripBody(NavLook.get(ctx))), CircleShape).border(1.5.dp, Color(NavLook.get(ctx).hue), CircleShape) else Modifier.background(Amber, CircleShape)))
                    }
                } }
                OrbitArt(Modifier.weight(.58f).fillMaxHeight(), true) }
            }
    }) {
        if (waits) item { LightRow(Modifier.padding(bottom = 8.dp)) }
        listOf(x.right to "Right side", x.left to "Left side").forEach { (s, name) -> if (tabs.on(name)) {
            // What the strip is for comes first.
            if (s.on && s.to == "bright") item { Note("Slide your finger along the strip to change the brightness. No need to pull down the shade.", whole = true) }
            item { Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Toggle(0, if (s.on) 6 else 1, "Use this side", if (s.on) "A strip near the edge" else "Off", if (s === x.left) Icons.swipeLeft else Icons.swipe, s.on) { s.on = it }
                if (s.on) {
                    Pick(1, 6, if (x.stripBy == "hold") "Press and hold" else "Swipe in", actName(ctx, s.act), Icons.next) { open("act/${s.id}") }
                    if (x.stripBy != "hold") Pick(2, 6, "Hold", actName(ctx, s.extra("hold")), Icons.lock) { open("act/g.${s.id}.hold") }
                    Pick(3, 6, "Double tap", actName(ctx, s.extra("twice")), Icons.pill) { open("act/g.${s.id}.twice") }
                    if (s.to == "acts") { Pick(3, 6, "Slide up", actName(ctx, s.extra("up")), Icons.up) { open("act/g.${s.id}.up") }; Pick(3, 6, "Slide down", actName(ctx, s.extra("down")), Icons.down) { open("act/g.${s.id}.down") } }
                    Amount("Position", s.place, 150..850, if (s.place < 380) "High" else if (s.place > 620) "Low" else "Middle") { s.place = it }
                    Amount("Length", s.tall, 80..200, "${(s.tall - 80) * 100 / 120}%") { s.tall = it }
                }
            } }
            if (s.on) item { Column { Heading("Slide along it"); Choices(listOf("bright" to "Brightness", "volume" to "Volume", "acts" to "Two actions", "none" to "Nothing"), s.to) { s.to = it } } }
        } }
        if (tabs.on("Look")) {
        item { Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { Toggle(0, 4, "Show the strips", if (x.seen) "A thin line on the edge" else "Hidden until you touch them", Icons.light, x.seen) { x.seen = it }
            Toggle(1, 4, "Match Skyline", if (x.stripMatch) "Its color and a soft glow" else "Off, so the strips have their own color", Icons.heart, x.stripMatch) { x.stripMatch = it }
            Toggle(2, 4, "Glitter", "The same as on the capsule and the pill", Icons.light, x.stripSparkle) { x.stripSparkle = it }
            Toggle(3, 4, "Lens", "The strip bulges around your finger while you use it", Icons.search, x.stripLens) { x.stripLens = it } } }
        if (x.stripSparkle) item { RestRow("Orbit and Skyline") }
        if (x.stripMatch) item { Column { Heading("Background"); Choices(listOf("same" to "Same as Skyline", "black" to "Black", "white" to "White"), x.stripBack) { x.stripBack = it } } }
        if (x.seen && !x.stripMatch) item { ColorPick("Color", x.stripColor, null) { x.stripColor = it } }
        if (x.stripLens || x.seen) item { Column(Modifier.padding(top = 12.dp).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) {
            if (x.stripLens) Amount("Lens strength", x.lensForce, 0..100, if (x.lensForce < 34) "Soft" else if (x.lensForce > 84) "Strong" else "Normal") { x.lensForce = it }
            if (x.seen) { Amount("Thickness", x.thick, 2..12, "${x.thick}") { x.thick = it }; Amount("Opacity", x.stripAlpha, 10..100, "${x.stripAlpha}%") { x.stripAlpha = it } }
             } }
        looks(x.edgeLook) }
        if (tabs.on("How and when")) {
        item { Column(Modifier.padding(top = 4.dp).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) {
            Toggle(0, if (x.inset > 0) 2 else 1, "Case friendly", "Moves the strips inward, for a case with a raised edge", Icons.shield, x.inset > 0) { x.inset = if (it) 14 else 0 }
            if (x.inset > 0) Amount("Distance from the edge", x.inset, 4..32, "${x.inset}") { x.inset = it } } }
        item { Column { Heading("How to use a strip"); Choices(listOf("hold" to "Press and hold", "swipe" to "Swipe in"), x.stripBy) { x.stripBy = it }
            Note(if (x.stripBy == "hold") "A quick swipe still goes back, just like everywhere else." else "On a strip, your swipe replaces Android's back swipe. Back still works above and below it.", whole = true) } }
        item { Column(Modifier.padding(top = 10.dp).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) {
            Amount("Touch area", x.touchWide, 12..48, "${x.touchWide}") { x.touchWide = it }
            if (x.stripBy != "hold") Amount("Swipe distance", x.reach, 12..70, if (x.reach < 22) "Short" else if (x.reach > 45) "Long" else "Normal") { x.reach = it } } }
        item { VibePick("Vibration", x.stripBuzz) { x.stripBuzz = it } }
        item { Heading("When") }
        item { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Toggle(0, 2, "When the phone is sideways", "", Icons.loop, x.stripSide) { x.stripSide = it }; Pick(1, 2, "Which apps", x.stripApps.say, Icons.grid) { open("rules/strip") } } }
        item { Text("Strips hide on the lock screen.", Modifier.padding(8.dp, 16.dp, 8.dp, 0.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
        about("Only touches on the strips. It can't read your screen.", "Edge Action (formerly EdgeVolume)", "By sudoflash01, GPLv3", open) }
    }
}

/** Every action, then the apps on this phone. */
@Composable fun ActScreen(route: String, back: () -> Unit) {
    val key = route.substringAfter('/'); val ctx = LocalContext.current; val x = Extras.get(ctx); val c = MaterialTheme.colorScheme; val now = x.act(key)
    val apps by produceState(emptyList<Pair<String, String>>()) { value = withContext(Dispatchers.IO) { ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName to it.loadLabel(ctx.packageManager).toString() }.distinctBy { it.first }.sortedBy { it.second.lowercase() } } }
    @Composable fun row(i: Int, n: Int, id: String, name: String, lead: @Composable (Boolean) -> Unit) = SegmentRow(i, n, name, "", Modifier.padding(bottom = 3.dp).semantics { selected = now == id }, { x.act(key, id); back() }, { if (now == id) Blob(MaterialShapes.Cookie9Sided, 32.dp, Amber, OnAmber) { LineIcon(Icons.check, 18.dp) } }, lead)
    Page(if (key.startsWith("g.move.")) MoveKinds.firstOrNull { it.first == key.drop(7) }?.second ?: "Movement" else when (key) { "nav.tap" -> "Tap the pill"; "nav.twice" -> "Double tap the pill"; "nav.hold" -> "Hold the pill"; "up" -> "Hold volume up"; "down" -> "Hold volume down"; "left" -> "Left swipe"; "shortleft" -> "Left button"; "shortright" -> "Right button"; "g.tile1", "g.tile2", "g.tile3" -> "Tile action"; "g.keys.up2" -> "Double press up"; "g.keys.down2" -> "Double press down"; "g.left.hold", "g.right.hold" -> "Hold"; "g.left.twice", "g.right.twice" -> "Double tap"; "g.left.up", "g.right.up" -> "Slide up"; "g.left.down", "g.right.down" -> "Slide down"; "cap.tap" -> "Tap"; "cap.twice" -> "Double tap"; "cap.hold" -> "Hold"; "cap.left" -> "Swipe left"; "cap.right" -> "Swipe right"; "cap.down" -> "Swipe down"; else -> if (key.startsWith("card.")) "Add a shortcut" else "Right swipe" }, back, Modifier.growsFrom(route)) {
        val acts = if (key.startsWith("card.")) Acts.drop(1) else listOf(Act("cap:open", "Open the capsule", Icons.pill)) + Acts
        val mine = Looks.acts(ctx) + Rules.get(ctx).all.map { Act("rule:${it.id}", actName(ctx, "rule:${it.id}"), Icons.loop) }
        itemsIndexed(acts) { i, a -> row(i, acts.size, a.id, a.name) { Blob(MaterialShapes.Cookie7Sided, 48.dp, c.secondaryContainer, c.onSecondaryContainer, it) { LineIcon(a.icon, 22.dp) } } }
        if (mine.isNotEmpty()) { item { Heading("Your looks and rules") }; itemsIndexed(mine) { i, a -> row(i, mine.size, a.id, a.name) { Blob(MaterialShapes.Cookie7Sided, 48.dp, c.tertiaryContainer, c.onTertiaryContainer, it) { LineIcon(a.icon, 22.dp) } } } }
        item { Heading("Open an app") }
        itemsIndexed(apps, key = { _, a -> a.first }) { i, (pkg, name) -> row(i, apps.size, "app:$pkg", name) {
            val icon by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, pkg) { value = withContext(Dispatchers.IO) { runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull() } }
            Box(Modifier.size(48.dp), Alignment.Center) { icon?.let { b -> Image(b, null, Modifier.size(40.dp)) } }
        } }
    }
}

val GlowColors = listOf(0 to "App's own color", 0xFFFFC23D.toInt() to "Amber", 0xFF3FD6B4.toInt() to "Mint", 0xFF6FA8FF.toInt() to "Blue", 0xFFFF7A66.toInt() to "Coral", 0xFFC58BFF.toInt() to "Violet", -1 to "White")
@Composable fun GlowScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val x = Extras.get(LocalContext.current); val cap = Capsule.get(LocalContext.current); val k = x.glowLook; val tabs = rememberTabs("Look", "Shape", "When")
    fun show() { if (cap.live) { x.flashColor = 0; x.flashes++ } }
    // The real edge shows each change, once you pause.
    LaunchedEffect(Unit) { snapshotFlow { k.g.write().toString() }.drop(1).collectLatest { kotlinx.coroutines.delay(350); show() } }
    Page("Flare", back, Modifier.growsFrom(route), flip = main(x.glow, "glow", open, false) { x.glow = it }, sub = "Edge lighting", tabs = tabs, group = k.g, pin = { GlowPreview(k) }) {
        if (tabs.on("Look")) {
        item { Column(Modifier.rise(3)) { Heading("Look"); Choices(listOf(true to "Match Event Horizon", false to "Its own look"), k.match) { k.match = it }; if (k.match) Note("The same color, glow and glitter. Change them in Event Horizon, and Flare follows.") } }
        item { Column(Modifier.rise(3)) { Heading("Movement"); Choices(GlowMoves, k.move) { k.move = it } } }
        if (k.match) item { Column(Modifier.rise(3)) { Heading("Edge"); Choices(listOf("soft" to "Soft", "liquid" to "Liquid"), k.edge) { k.edge = it } } }
        else item { Column(Modifier.rise(3)) { Heading("Surface"); Choices(Surfaces, k.kind) { k.kind = it } } }
        if (k.match || k.kind != "line") item { Column(Modifier.padding(top = 12.dp).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) { Amount("How far it reaches in", k.deep, 12..120, "${k.deep}") { k.deep = it }; if (!k.match && k.kind == "sparkle") { Amount("How many sparkles", k.much, 10..100, "${k.much}%") { k.much = it }; Amount("Sparkle size", k.grain, 8..50, "${k.grain / 10f}") { k.grain = it } } } }
        if (k.match) item { val x = androidx.compose.ui.platform.LocalContext.current; Column(Modifier.padding(top = 12.dp)) { Toggle(0, 1, "Glitter", if (CapLook.get(x).glitter == 0) "Turn on Glitter in Event Horizon first" else "White specks drifting off the edge", Icons.drop, k.glitter) { k.glitter = it } } }
        if (!k.match) item { Box(Modifier.rise(4)) { ColorPick("Color", k.color, "App's own color") { k.color = it } } }
        if (cap.live) item { Button({ show() }, modifier = Modifier.rise(2).padding(top = 12.dp).fillMaxWidth().heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text("Try it now", style = MaterialTheme.typography.titleMedium) } }
        looks(k.g) }
        if (tabs.on("Shape")) {
        item { Heading("Size and speed", Modifier.rise(5)) }
        item { Column(Modifier.rise(6).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) {
            if (!k.match && k.kind != "soft") Amount(if (k.kind == "line") "Width" else "Bright edge", k.wide, 1..16, "${k.wide}") { k.wide = it }; if (!k.match && k.kind == "line") Amount("Glow", k.soft, 0..100, if (k.soft == 0) "None" else "${k.soft}%") { k.soft = it }
            Amount("Brightness", k.level, 20..100, "${k.level}%") { k.level = it }; Amount("Speed", k.speed, 50..200, "${k.speed}%") { k.speed = it } } }
            item { Column { Heading("Where"); Choices(listOf("all" to "All around", "sides" to "Sides", "top" to "Top", "bottom" to "Bottom"), k.where) { k.where = it } } }
            if (!k.match) item { ColorPick("Blend into", k.second, "One color only") { k.second = it } }
            item { Heading("Fine tuning") }
            item { Column(Modifier.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) {
                if (k.move == "run" || k.move == "comet") Amount("Length of the light", k.long, 0..100, "${k.long}%") { k.long = it }
                Amount("Times", k.times, 1..5, "${k.times}") { k.times = it }; Amount("Distance from the edge", k.inset, 0..24, "${k.inset}") { k.inset = it }
                Amount("Corners", k.round, 0..80, if (k.round == 0) "Match the screen" else "${k.round}") { k.round = it } } }
        }
        if (tabs.on("When")) {
        item { Column(Modifier.padding(top = 4.dp), Arrangement.spacedBy(3.dp)) { val n = if (x.glowDark) 3 else 2
            Toggle(0, n, "Light on the lock screen", "While the screen is on but still locked", Icons.lock, x.glowLocked) { x.glowLocked = it }
            Toggle(1, n, "Light a dark screen", "When the screen is off, only the light shows, then it goes dark again", Icons.moon, x.glowDark) { x.glowDark = it }
            if (x.glowDark) Pick(2, 3, "Dark screen options", "How long, how bright, and when it stays dark", Icons.gear) { open("dark/row") } } }
            item { Column(Modifier.padding(top = 3.dp)) { Pick(0, 1, "Which apps", x.glowApps.say, Icons.grid) { open("rules/glow") } } }
        item { Text("It lights only for notifications that make a sound or pop up. Do Not Disturb keeps it dark.", Modifier.padding(8.dp, 16.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
        about("That a notification arrived, and its app's color. Nothing is saved or sent.", "Essentials", "By Sameera Sandakelum and contributors, MIT", open) }
    }
}
/** The edge light while the screen is off. */
@Composable fun DarkScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current; val x = Extras.get(c); val live = Capsule.get(c).live
    Page("Dark screen options", back, Modifier.growsFrom(route), sub = "Flare", flip = Flip(x.glowDark, if (x.glow) "" else "Flare is off, so nothing lights up") { x.glowDark = it }) {
        if (live) item { Column(Modifier.rise(2).padding(top = 12.dp)) { Button({ DarkLight.preview(c) }, modifier = Modifier.fillMaxWidth().heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text("Try it with the screen off", style = MaterialTheme.typography.titleMedium) }; Note("This locks your phone. The light follows a moment later.") } }
        item { Heading("The light", Modifier.rise(3)) }
        item { Column(Modifier.rise(4).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) {
            Amount("How long", x.darkFor, 0..15, if (x.darkFor == 0) "As usual" else "${x.darkFor} s") { x.darkFor = it }
            Amount("Brightness", x.darkLevel, 10..100, "${x.darkLevel}%") { x.darkLevel = it }
            Amount("Wait before the next one", x.darkGap, 5..120, "${x.darkGap} s") { x.darkGap = it } } }
        item { Heading("When it stays dark", Modifier.rise(5)) }
        item { Column(Modifier.rise(6), Arrangement.spacedBy(3.dp)) {
            Toggle(0, 3, "In a pocket or face down", "One quick look at the sensors when a notification arrives", Icons.moon, x.darkSense) { x.darkSense = it }
            Toggle(1, 3, "Without a charger", "Lights only while the phone is charging", Icons.bolt, x.darkPlugged) { x.darkPlugged = it }
            Pick(2, 3, "Apps that may light it", x.darkApps.say, Icons.grid) { open("rules/dark") } } }
        item { Box(Modifier.padding(top = 12.dp)) { Hours("While you sleep", if (x.darkQuiet) "The screen stays dark between these times" else "", x.darkQuiet, x.darkFrom, x.darkUntil, { x.darkQuiet = it }, { x.darkFrom = it }, { x.darkUntil = it }) } }
        item { Note("It also stays dark in Battery Saver, during calls and alarms, and for anything Do Not Disturb hides. Movement, color and width come from the Flare page. A touch ends the light.") }
        looks(x.darkLook)
    }
}
/** The top of a small phone, lit by the same code as the real edge. */
@Composable private fun GlowPreview(k: GlowLook) {
    val moves = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }; val t = remember { mutableFloatStateOf(0f) }; val clock = remember { mutableFloatStateOf(0f) }; val glide = remember { Glide() }
    // Each new movement starts from its beginning. A new speed carries on from where the light is.
    LaunchedEffect(k.move) { if (moves) { var rest = 0f; t.floatValue = 0f; while (true) withFrameNanos { val dt = glide.tick(it); clock.floatValue = (clock.floatValue + dt) % 600f; if (rest > 0f) { rest -= dt; if (rest <= 0f) t.floatValue = 0f } else { t.floatValue = (t.floatValue + dt * 1000f / k.total).coerceAtMost(1f); if (t.floatValue >= 1f) rest = .5f } } } }
    val d = androidx.compose.ui.platform.LocalDensity.current.density
    Surface(Modifier.rise(0).fillMaxWidth().height(sized(136.dp, 200.dp)).semantics { contentDescription = "Preview of the edge light" }, RoundedCornerShape(30.dp), EdgeStage) { Box(contentAlignment = Alignment.Center) {
        val nav = NavLook.get(LocalContext.current)
        Blend(Triple(if (k.match) "match ${k.edge}" else k.kind, k.move, k.where), Modifier.padding(vertical = 8.dp).fillMaxHeight().aspectRatio(1.9f).clip(RoundedCornerShape(24.dp)).background(Color(0xFF07120F))) { now -> val painter = remember(d) { GlowPainter(k, nav, d * .5f, glide, now) }
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { val at = t.floatValue; painter.clock = clock.floatValue
                drawIntoCanvas { painter.draw(it.nativeCanvas, size.width, size.height, glide.num("round", (if (k.round > 0) k.round.dp * .5f else 28.dp).toPx()).coerceAtLeast(0f), at, glide.color("color", k.tone(nav)), !moves) } } }
    } }
}

@Composable fun KeysScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current; val x = Extras.get(ctx)
    Page("Button remap", back, Modifier.growsFrom(route), flip = main(x.keys, "keys", open) { x.keys = it }) {
        item { Heading("Hold", Modifier.rise(2)) }
        item { Column(Modifier.rise(3), Arrangement.spacedBy(3.dp)) {
            Pick(0, 2, "Volume up", actName(ctx, x.up), Icons.up) { open("act/up") }; Pick(1, 2, "Volume down", actName(ctx, x.down), Icons.down) { open("act/down") } } }
        item { Heading("Double press") }
        item { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Pick(0, 2, "Volume up", actName(ctx, x.act("g.keys.up2")), Icons.up) { open("act/g.keys.up2") }; Pick(1, 2, "Volume down", actName(ctx, x.act("g.keys.down2")), Icons.down) { open("act/g.keys.down2") } } }
        item { Heading("Feel") }
        item { Column(Modifier.clip(RoundedCornerShape(24.dp))) { Amount("How long to hold", x.holdFor, 300..1000, "${x.holdFor / 1000f} s") { x.holdFor = it / 50 * 50 } } }
        item { VibePick("Vibration", x.keyBuzz) { x.keyBuzz = it } }
        item { Note("A short press still changes the volume. With a double press set, it waits a moment for the second one. Holding no longer slides it all the way. The buttons work as usual during calls, alarms and in the camera, and when the screen is off.") }
        about("Button presses, and keys on a connected keyboard, while this is on. It only looks at the volume buttons, and saves nothing.", "Essentials", "By Sameera Sandakelum and contributors, MIT", open)
    }
}
@Composable fun StepsScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val x = Extras.get(LocalContext.current)
    Page("Volume steps", back, Modifier.growsFrom(route), flip = main(x.steps, "steps", open) { x.steps = it }) {
        item { Heading("Steps per press", Modifier.rise(2)) }
        item { Column(Modifier.rise(3).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) { Amount("Phone speaker", x.stepSize, 1..10, "${x.stepSize}") { x.stepSize = it }
            Amount("Headphones", x.stepPhones, 0..10, if (x.stepPhones == 0) "Same as the speaker" else "${x.stepPhones}") { x.stepPhones = it } } }
        item { Text("For music and videos. Hold a button to keep going. Calls, alarms and the camera keep the normal steps.", Modifier.padding(8.dp, 16.dp, 8.dp, 0.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
        about("Button presses, and keys on a connected keyboard, while this is on. It only looks at the volume buttons, and saves nothing.", "Essentials", "By Sameera Sandakelum and contributors, MIT", open)
    }
}
