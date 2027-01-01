@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath

@Composable fun HomeScreen(open: (String) -> Unit) { val across = if (LocalDensity.current.fontScale > 1.4f) 1 else 2; val cap = Capsule.get(LocalContext.current); val home = HomeTop.get(LocalContext.current)
    var missing by remember { mutableStateOf(cap.missing()) }; androidx.lifecycle.compose.LifecycleResumeEffect(cap.live, cap.hears, cap.on) { missing = cap.missing(); onPauseOrDispose { } }; val ctx = LocalContext.current; Page("PXLnation", null, action = {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    FilledTonalIconButton({ shareApp(ctx) }, IconButtonDefaults.shapes(), Modifier.size(sized(48.dp, 56.dp), sized(40.dp, 48.dp))) { Icon(Icons.share, "Share PXLnation") }
    }
}) {
    // Only while it needs you. Once it runs, it lives in Settings.
    val unset = Welcome.get(ctx).state == "skipped"
    if (Themes.get(ctx).trying.isNotEmpty()) item("try") { TryCard(Modifier.animateItem().padding(bottom = 8.dp)) }
    if (unset) item("welcome") { WelcomeCard(Modifier.animateItem().rise(0).growsFrom("welcome/card")) { open("welcome/card") } }
    if (!unset && Link.helper == null) item("helper") { HelperCard(Modifier.animateItem().rise(0).growsFrom("setup/card")) { open("setup/card") } }
    missing?.takeIf { !unset }?.let { what -> item("missing") { MissingCard(what, if (cap.on) "Event Horizon" else "Flare", Modifier.animateItem().padding(top = if (Link.helper == null) 8.dp else 0.dp).rise(0).growsFrom(if (cap.on) "capsetup/card" else "capsetup/glow")) { open(if (cap.on) "capsetup/card" else "capsetup/glow") } } }
    val top = home.routes.mapNotNull { r -> Findable.firstOrNull { it.first.route == r } }; val hero = top.any { it.first.route == "capsule" }
    if (hero) item("hero") { CapsuleHero(Modifier.animateItem().padding(top = 8.dp).rise(1), open) }
    // Two cards to a row, or one with very large text. The tight corners of four neighbors meet in the middle, like a clover.
    if (top.any { it.first.route == "edges" }) item("orbit") { OrbitHero(isOn("edges"), Modifier.animateItem().padding(top = if (hero) 6.dp else 8.dp).rise(2), open) }
    itemsIndexed(top.filter { it.first.route != "capsule" && it.first.route != "edges" }.chunked(across), { _, r -> r[0].first.route!! }) { row, pair ->
        Row(Modifier.animateItem().padding(top = if (row == 0 && !hero) 8.dp else 6.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(6.dp)) {
            pair.forEachIndexed { col, (m, s) -> TopCard(m, s, (row % 2 == 0) to (col == 0), Modifier.weight(1f).rise(row * 2 + col + 2), open) }
        }
    }
    item("groups") { Heading("All modules", Modifier.rise(6)) }
    itemsIndexed(Sections, { _, s -> s.id }) { i, s -> GroupRow(i, Sections.size, s, Modifier.animateItem().padding(bottom = 3.dp).rise(7), open) }
    item("choose") { ChooseRow(Modifier.animateItem().padding(top = 9.dp).rise(8), open) }
} }

/** Each section's own color. Amber is left out, because it means "on". */
private val Hues = mapOf( // light card, text on it, dark card, text on it
    "home" to longArrayOf(0xFFA9F0DB, 0xFF00382E, 0xFF0F5A4E, 0xFFB9F6E3), 
    "lights" to longArrayOf(0xFFFFD0C2, 0xFF5C1600, 0xFF8F3318, 0xFFFFDBD0), "capsule" to longArrayOf(0xFFBFE3FF, 0xFF00344F, 0xFF0B5680, 0xFFCDE8FF),
    "gestures" to longArrayOf(0xFFF3CDFA, 0xFF48105A, 0xFF722F86, 0xFFFAD9FF), "sound" to longArrayOf(0xFFCDEFA6, 0xFF1C3700, 0xFF3B6212, 0xFFDAF7B9),
    "apps" to longArrayOf(0xFFFFCDDB, 0xFF5E0A2B, 0xFF8C2A4C, 0xFFFFD9E3))

@Composable fun hue(s: Section): Pair<Color, Color> {
    val c = MaterialTheme.colorScheme
    if (LookChoice.get(LocalContext.current).wallpaper) return when (Sections.indexOf(s) % 3) { // Three, so no card has its own color beside, above or below it.
        0 -> c.primaryContainer to c.onPrimaryContainer; 1 -> c.tertiaryContainer to c.onTertiaryContainer; else -> c.primary to c.onPrimary }
    val h = Hues.getValue(s.id); val at = if (c.background.luminance() < .5f) 2 else 0
    return Color(h[at]) to Color(h[at + 1])
}

@Composable fun SectionScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val s = Sections.first { it.id == route.split("/")[1] }
    Page(s.name, back, Modifier.growsFrom(route)) {
        item { Text(s.about, Modifier.rise(0).padding(horizontal = 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge) }
        item { Spacer(Modifier.height(10.dp)) }
        itemsIndexed(s.modules) { i, m ->
            SegmentRow(i, s.modules.size, m.name, m.what,
                Modifier.padding(bottom = 3.dp).rise(i + 2).growsFrom("${m.route ?: "none/${m.name}"}/row"), m.route?.let { r -> { open("$r/row") } }) {
                val (card, ink) = hue(s); Blob(s.shape, 48.dp, card, ink, it) { LineIcon(m.icon ?: s.icon, 22.dp) }
            }
        }
        val from = s.modules.mapNotNull { it.from }.distinct()
        item { Heading("Built on the work of", Modifier.rise(s.modules.size + 2)) }
        itemsIndexed(from) { i, name ->
            SegmentRow(i, from.size, name, "See everyone behind it", Modifier.padding(bottom = 3.dp).rise(s.modules.size + 3 + i), { open("project/$name") }) {
                Blob(MaterialShapes.Sunny, 48.dp, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, it) { LineIcon(Icons.heart, 22.dp) }
            }
        }
    }
}

private val motionAbout = listOf("Quick and steady, with almost no bounce.", "The Android 18 feel, with a light bounce.", "Extra spring in every tap.")

@Composable fun SettingsScreen(route: String, look: LookChoice, open: (String) -> Unit, back: () -> Unit) {
    val c = MaterialTheme.colorScheme; val ctx = LocalContext.current; val names = Credits.get(ctx).total
    // Each row shows what is chosen now, so most visits end here.
    Page("Settings", null) {
        item { Heading("Appearance", Modifier.rise(0)) }
        item { SegmentRow(0, 1, "App look", "${Motions[look.motion]} motion, ${if (look.wallpaper) "wallpaper" else "PXLnation"} colors, ${if (look.roomy) "comfortable" else "compact"}", Modifier.rise(1).growsFrom("look/row"), { open("look/row") }) {
            Blob(MaterialShapes.Cookie9Sided, 48.dp, c.primaryContainer, c.onPrimaryContainer, it) { LineIcon(Icons.drop, 22.dp) } } }
        item { Heading("Access", Modifier.rise(2)) }
        item { SegmentRow(0, 4, "Setup", "Go through every step again", Modifier.rise(2).padding(bottom = 3.dp).growsFrom("welcome/row"), { open("welcome/row") }) {
            Blob(MaterialShapes.Cookie7Sided, 48.dp, c.tertiaryContainer, c.onTertiaryContainer, it) { LineIcon(Icons.check, 22.dp) } } }
        item { SegmentRow(1, 4, "Helper", if (Link.helper != null) "Running" else "Not running. Some modules need it", Modifier.rise(3).padding(bottom = 3.dp).growsFrom("setup/row"), { open("setup/row") }) {
            Blob(MaterialShapes.Cookie7Sided, 48.dp, c.tertiaryContainer, c.onTertiaryContainer, it) { LineIcon(if (Link.helper != null) Icons.check else Icons.wifi, 22.dp) } } }
        item { BackgroundRow(2, 4, Modifier.rise(4).padding(bottom = 3.dp)) }
        item { SegmentRow(3, 4, "Android permissions", "Opens Android's page for PXLnation", Modifier.rise(4), { runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", ctx.packageName, null))) } }) {
            Blob(MaterialShapes.Cookie6Sided, 48.dp, c.tertiaryContainer, c.onTertiaryContainer, it) { LineIcon(Icons.shield, 22.dp) } } }
        item { Heading("Your setup", Modifier.rise(5)) }
        item { SegmentRow(0, 2, "Backup", "Save or restore how you set things up", Modifier.rise(6).padding(bottom = 3.dp).growsFrom("backup/row"), { open("backup/row") }) {
            Blob(MaterialShapes.Cookie9Sided, 48.dp, c.secondaryContainer, c.onSecondaryContainer, it) { LineIcon(Icons.down, 22.dp) } } }
        item { SegmentRow(1, 2, "Updates", Updates.get(ctx).let { u -> u.found?.let { "Version ${it.name} is ready" } ?: "Version ${u.name}" }, Modifier.rise(7).growsFrom("updates/row"), { open("updates/row") }) {
            Blob(MaterialShapes.Clover4Leaf, 48.dp, c.secondaryContainer, c.onSecondaryContainer, it) { LineIcon(Icons.grid, 22.dp) } } }
        item { Heading("About", Modifier.rise(8)) }
        item { SegmentRow(0, 2, "Share PXLnation", "Send the download link to a friend", Modifier.rise(8).padding(bottom = 3.dp), { shareApp(ctx) }) {
            Blob(MaterialShapes.Cookie7Sided, 48.dp, c.secondaryContainer, c.onSecondaryContainer, it) { LineIcon(Icons.share, 22.dp) } } }
        item { SegmentRow(1, 2, "Credits", "$names names behind this app", Modifier.rise(8).growsFrom("credits/row"), { open("credits/row") }) {
            Blob(MaterialShapes.Sunny, 48.dp, c.secondaryContainer, c.onSecondaryContainer, it) { LineIcon(Icons.heart, 22.dp) } } }
    }
}

/** Only the link and a line of text. The picture in the chat comes from the web page, docs/index.html. */
private fun shareApp(c: android.content.Context) { val say = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
    .putExtra(android.content.Intent.EXTRA_TITLE, "PXLnation").putExtra(android.content.Intent.EXTRA_SUBJECT, "PXLnation").putExtra(android.content.Intent.EXTRA_TEXT, "PXLnation makes your Pixel yours. It's free: https://bryleepr0510.github.io/PXLnation/")
    runCatching { c.startActivity(android.content.Intent.createChooser(say, null)) } }

private val Motions = listOf("Calm", "Expressive", "Bouncy")

@Composable fun LookScreen(route: String, look: LookChoice, back: () -> Unit) {
    var there by remember { mutableStateOf(false) }
    val buzz = LocalHapticFeedback.current
    Page("App look", back, Modifier.growsFrom(route), pin = { Stage(there, Modifier.rise(1)) { there = !there } }) {
        item { Heading("Motion", Modifier.rise(0)) }
        item {
            Picker(Motions, look.motion, Modifier.rise(2).padding(top = 12.dp)) {
                look.motion = it; there = !there; buzz.performHapticFeedback(HapticFeedbackType.Confirm)
            }
        }
        item {
            Column(Modifier.rise(3).padding(8.dp, 16.dp, 8.dp, 0.dp), Arrangement.spacedBy(4.dp)) {
                Text(motionAbout[look.motion], style = MaterialTheme.typography.titleMedium)
                Text("If animations are off in Android settings, they stay off here.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item { Column(Modifier.rise(4)) { Heading("Size"); Picker(listOf("Compact", "Comfortable"), if (look.roomy) 1 else 0, Modifier) { look.roomy = it == 1; buzz.performHapticFeedback(HapticFeedbackType.Confirm) }; Note("Comfortable makes everything in this app larger. Large text in Android's settings does the same.") } }
        item { Heading("Colors", Modifier.rise(4)) }
        item {
            Column(Modifier.rise(5).selectableGroup(), Arrangement.spacedBy(3.dp)) {
                listOf(Triple("PXLnation", "Pine and mint", false), Triple("Wallpaper", "Match the rest of your phone", true)).forEachIndexed { i, (t, s, wall) ->
                    val on = look.wallpaper == wall
                    val pop = animateFloatAsState(if (on) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "check")
                    SegmentRow(i, 2, t, s, Modifier.semantics { selected = on; role = Role.RadioButton }, { look.wallpaper = wall; buzz.performHapticFeedback(HapticFeedbackType.Confirm) }, trailing = {
                        Box(Modifier.size(32.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.background(Amber, CircleShape), Alignment.Center) {
                            CompositionLocalProvider(LocalContentColor provides OnAmber) { LineIcon(Icons.check, 18.dp) }
                        }
                    }) { pressed ->
                        val c = MaterialTheme.colorScheme
                        val (bg, fg) = if (wall) c.secondaryContainer to c.onSecondaryContainer else Color(0xFF0F5A4E) to Color(0xFFA9F0DB)
                        Blob(MaterialShapes.Cookie9Sided, 48.dp, bg, fg, pressed) { LineIcon(if (wall) Icons.drop else Icons.grid, 22.dp) }
                    }
                }
            }
        }
    }
}

/** A shape that crosses the card with the chosen spring, so you can compare the three. */
@Composable private fun Stage(there: Boolean, modifier: Modifier, play: () -> Unit) {
    val morph = remember { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf) }
    val p = animateFloatAsState(if (there) 1f else 0f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "stage")
    val c = MaterialTheme.colorScheme
    SpringCard(List(4) { 48.dp }, c.primaryContainer, modifier.fillMaxWidth().height(sized(120.dp, 184.dp)).semantics { contentDescription = "Play the motion preview" }, c.onPrimaryContainer, play) {
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize()) {
                val s = size.height * .58f; val pad = 32.dp.toPx()
                translate(pad + (size.width - s - 2 * pad) * p.value, size.height * .1f) {
                    rotate(180 * p.value, Offset(s / 2, s / 2)) { scale(s, s, Offset.Zero) { drawPath(morph.toPath(p.value.coerceIn(0f, 1f)).asComposePath(), c.onPrimaryContainer) } }
                }
            }
            Text("Tap to play", Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).clearAndSetSemantics {}, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Connected buttons. The pressed one widens and pushes its neighbors aside. */
@Composable fun Picker(names: List<String>, now: Int, modifier: Modifier, pick: (Int) -> Unit) {
    val m = MaterialTheme.motionScheme
    Row(modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(4.dp)) {
        names.forEachIndexed { i, name ->
            val on = i == now
            val src = remember { MutableInteractionSource() }
            val pressed by src.collectIsPressedAsState()
            val w by animateFloatAsState(if (pressed) 1.55f else if (on) 1.25f else 1f, m.fastSpatialSpec(), label = "width")
            fun end(outer: Boolean) = if (pressed) 14.dp else if (on || outer) 28.dp else 8.dp
            val l by animateDpAsState(end(i == 0), m.fastSpatialSpec(), label = "l")
            val r by animateDpAsState(end(i == names.lastIndex), m.fastSpatialSpec(), label = "r")
            val c = MaterialTheme.colorScheme
            Surface(selected = on, onClick = { pick(i) }, modifier = Modifier.weight(w.coerceAtLeast(.5f)).heightIn(min = sized(48.dp, 56.dp)).semantics { role = Role.RadioButton },
                shape = RoundedCornerShape(l.coerceAtLeast(0.dp), r.coerceAtLeast(0.dp), r.coerceAtLeast(0.dp), l.coerceAtLeast(0.dp)),
                color = if (on) c.primary else c.surfaceContainer, contentColor = if (on) c.onPrimary else c.onSurface, interactionSource = src) {
                Box(Modifier.padding(horizontal = 8.dp), Alignment.Center) {
                    Text(name, textAlign = TextAlign.Center, maxLines = 1, autoSize = TextAutoSize.StepBased(11.sp, 15.sp, .5.sp), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
