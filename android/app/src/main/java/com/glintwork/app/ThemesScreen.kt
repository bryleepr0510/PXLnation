package com.glintwork.app

import android.content.Context
import android.content.Intent
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject

/** The whole look in one picture, drawn by the same code as the real thing: capsule, strip, pill and edge light. */
@Composable fun ThemeArt(looks: JSONObject, modifier: Modifier, lit: Boolean = false) { val c = LocalContext.current; val key = looks.toString(); val own = remember(key) { ThemeLooks(c, looks) }; val k = own.cap; val white = bright(k.backColor(c, null))
    val moves = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }; val app = LookChoice.get(c)
    BoxWithConstraints(modifier.clipToBounds().clearAndSetSemantics {}) { // A low, wide box shows everything smaller instead of cutting it off.
        val part = minOf(maxWidth / 250.dp, maxHeight / 166.dp); val wide = maxWidth / part; val high = maxHeight / part; val side = (wide - 250.dp) / 2 + 22.dp
        CapTheme(k, null, dark = !white) { val tint = MaterialTheme.colorScheme.primary; SideEffect { tint.toArgb().let { if (own.nav.tint != it) own.nav.tint = it } }; val hue = Color(own.nav.capLight)
            Box(Modifier.align(Alignment.Center).requiredSize(wide, high).graphicsLayer { scaleX = part; scaleY = part }.drawBehind { val base = if (white) lerp(hue, Color(0xFF8FB3A6), .55f) else lerp(hue, Color.Black, .74f)
                drawRect(Brush.linearGradient(listOf(base, lerp(base, Color.Black, if (white) .35f else .6f)), Offset.Zero, Offset(size.width * .5f, size.height))) }) {
                if (lit) { val g = own.x.glowLook; val d = LocalDensity.current.density; val paint = remember(key) { GlowPainter(g, own.nav, d * .7f) }; val t = remember { mutableFloatStateOf(.35f) }; if (moves) LaunchedEffect(Unit) { val s = withFrameNanos { it }; while (true) withFrameNanos { t.floatValue = ((it - s) / 1e6f % (g.total + 1500)) / g.total } }
                    Canvas(Modifier.fillMaxSize()) { val at = t.floatValue; if (at <= 1f) drawIntoCanvas { paint.draw(it.nativeCanvas, size.width, size.height, 24.dp.toPx(), at, g.tone(own.nav), !moves) } } }
                key(key) { AndroidView({ ThemeStrip(it, own) }, Modifier.align(Alignment.CenterEnd).width(64.dp).fillMaxHeight().padding(top = 26.dp, bottom = 12.dp))
                    AndroidView({ PillView(it, own.nav, true).apply { lift = 16f } }, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(60.dp)) { it.kick() } }
                // The song bar and a notification card, for themes that bring them along.
                if (own.sings) SongBar(k.songBar, { .62f }, lit && moves, 0f, Modifier.align(Alignment.TopStart).offset(side, 60.dp).width(150.dp), k, pose = !(lit && moves))
                if (own.has) DeckArt(own.deck, own.nav, k, Modifier.align(Alignment.TopStart).offset(side, 83.dp).size(150.dp, 42.dp))
                Island(Example, k, true, false, 12.dp, 42.dp, Hands({}, {}, {}, {}), out0 = true) } } } }

private class ThemeStrip(c: Context, private val own: ThemeLooks) : android.view.View(c) { private val ink = StripInk(own.x, own.nav, own.cap); private val moves = android.animation.ValueAnimator.areAnimatorsEnabled(); private val d = resources.displayMetrics.density
    override fun onDraw(g: android.graphics.Canvas) { val x = own.x; val w = (x.thick + 3) * d; val long = height * .62f; val t = android.os.SystemClock.uptimeMillis() % 600_000 / 1000f; val lens = if (x.stripLens) ink.round(w, x.lensForce, d) * .85f else 0f
        ink.draw(g, width - 20 * d, height / 2f, true, w, long, if (moves) long * .5f * kotlin.math.sin(t * .8f) else long * .2f, lens, d, 1f, x.stripMatch, x.stripSparkle, if (x.stripMatch) own.nav.hue else x.stripColor, moves); if (moves) postInvalidateDelayed(33) } }

@Composable fun ThemesScreen(route: String, open: (String) -> Unit) { val c = LocalContext.current; val all = Themes.get(c); var show by rememberSaveable { mutableStateOf("all") }; val across = (if (LocalDensity.current.fontScale > 1.3f) 1 else 2) * (if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp > 600) 2 else 1)
    LaunchedEffect(Unit) { all.look() }; val desk = remember { Community.live && Community.code(c).isNotEmpty() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null && all.take(u)) open("theme/open:") }
    if (all.refused) AlertDialog({ all.refused = false }, { Button({ all.refused = false }, ButtonDefaults.shapes()) { Text("OK") } }, title = { Text("That isn't a theme") }, text = { Text("PXLnation can't use this file, so nothing was changed. Ask for a theme made with Share as a file.") })
    val list = when (show) { "ours" -> Themes.Ours; "people" -> all.gallery; "mine" -> all.mine; else -> all.gallery + all.mine + Themes.Ours }
    Box { Page("Themes", null) {
        if (all.trying.isNotEmpty()) item("try") { TryCard(Modifier.animateItem().padding(bottom = 8.dp)) }
        item("show") { Choices(listOfNotNull("all" to "All", ("people" to "Community").takeIf { Community.live }, "ours" to "Ours", "mine" to "Yours"), show) { show = it } }
        if (all.said.isNotEmpty()) item("said") { Note(all.said) }
        if (list.isEmpty() && (show != "people" || all.said.isEmpty())) item("none") { Note(if (show == "mine") "Nothing here yet. Save your look, or open a theme someone sent you." else if (all.looking) "Looking for shared looks." else "No shared looks yet. Yours could be the first.", whole = true) }
        list.chunked(across).forEachIndexed { i, row -> item("row ${row[0].from}:${row[0].key}") { Row(Modifier.animateItem().padding(top = if (i == 0) 10.dp else 8.dp).rise(i), Arrangement.spacedBy(8.dp)) { row.forEach { t -> ThemeCard(t, Modifier.weight(1f)) { open("theme/${t.from}:${t.key}") } }; repeat(across - row.size) { Spacer(Modifier.weight(1f)) } } } }
        item("do") { /* Holding it opens the page for whoever looks at what comes in. It needs a code. */ Box(Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { if (Community.live) open("review/row") }) }) { Heading("Your own") } }
        if (desk) item("desk") { Box(Modifier.padding(bottom = 3.dp)) { Pick(0, 1, "Waiting for you", "Looks that people sent in", Icons.check) { open("review/row") } } }
        item("make") { Column(Modifier.animateItem(), Arrangement.spacedBy(3.dp)) { Pick(0, 2, "Make a theme from your look", "Name it, keep it or share it", Icons.heart) { open("maketheme/row") }
            Pick(1, 2, "Open a theme file", "One that someone sent you", Icons.down) { pick.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) } } }
        // Room to scroll everything out from under the button.
        if (Community.live) item("room") { Spacer(Modifier.height(72.dp)) }
    }
        if (Community.live) ExtendedFloatingActionButton({ open("sharelook/now") }, Modifier.align(Alignment.BottomEnd).padding(WindowInsets.navigationBars.asPaddingValues()).padding(end = 16.dp, bottom = 84.dp).growsFrom("sharelook/now"), containerColor = MaterialTheme.colorScheme.primary) { Text("Share your look", style = MaterialTheme.typography.titleMedium) }
    } }

@Composable private fun ThemeCard(t: Theme, modifier: Modifier, open: () -> Unit) = SpringCard(List(4) { 22.dp }, MaterialTheme.colorScheme.surfaceContainer, modifier.growsFrom("theme/${t.from}:${t.key}"), onClick = open) { Column {
    ThemeArt(t.looks, Modifier.fillMaxWidth().aspectRatio(1.3f)); Column(Modifier.padding(12.dp, 8.dp, 12.dp, 10.dp)) { Text(t.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(if (t.from == "gallery" || t.from == "mine" && t.by.isNotEmpty()) t.maker else t.made.substringBefore(',').ifEmpty { "On this phone" }, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) } } }

/** While you try a theme: keep it, or go back to what you had. */
@Composable fun TryCard(modifier: Modifier) { val all = Themes.get(LocalContext.current)
    Surface(modifier.fillMaxWidth(), RoundedCornerShape(28.dp), MaterialTheme.colorScheme.primaryContainer) { Column(Modifier.padding(18.dp, 14.dp, 14.dp, 12.dp)) { Text("You're trying ${all.trying}", style = MaterialTheme.typography.titleMedium); Text("Look around your phone, then decide.", style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { Button({ all.keep() }, ButtonDefaults.shapes(), Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Keep it") }; OutlinedButton({ all.undo() }, ButtonDefaults.shapes(), Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Undo") } } } } }

@Composable fun ThemeScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val c = LocalContext.current; val all = Themes.get(c); val t = remember(route) { all.find(route.removePrefix("theme/")) }
    if (t == null) { Page("Theme", back) { item { Note("This theme isn't here any more.", whole = true) } }; return }
    var sure by remember { mutableStateOf(false) }; var down by remember { mutableStateOf(false) }; var tell by remember { mutableStateOf(false) }; var told by rememberSaveable { mutableStateOf(false) }; val owner = remember { Community.live && Community.code(c).isNotEmpty() }; var says by remember { mutableStateOf("") }; val receipt = all.receipt(t); val kept = all.mine.any { it.name == t.name }; val now = all.trying == t.name
    val off = listOfNotNull("Event Horizon".takeIf { !Capsule.get(c).showing }, "Skyline".takeIf { !NavLook.get(c).on }, "Orbit".takeIf { !Extras.get(c).edges }, "Flare".takeIf { !Extras.get(c).glow }, "Constellation".takeIf { !DeckLook.get(c).on && t.looks.has("deck") })
    Page(t.name, back, Modifier.growsFrom(route), sub = if (t.by.isEmpty()) "" else "By ${t.by}", pin = { ThemeArt(t.looks, Modifier.fillMaxWidth().height(sized(250.dp, 270.dp)).clip(RoundedCornerShape(30.dp)).semantics { contentDescription = "Preview of ${t.name}" }, lit = true) }) {
        if (t.about.isNotEmpty()) item { Text(t.about, Modifier.padding(8.dp, 10.dp, 8.dp, 8.dp), style = MaterialTheme.typography.bodyLarge) }
        item { if (now) TryCard(Modifier.padding(top = 4.dp)) else Button({ all.tryOut(t) }, ButtonDefaults.shapes(), Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(min = tall(56.dp))) { Text("Try it", style = MaterialTheme.typography.titleMedium) } }
        item { Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { if (t.from != "ours") FilledTonalButton({ if (kept) sure = true else all.add(t) }, ButtonDefaults.shapes(), Modifier.weight(1f).heightIn(min = 48.dp)) { Text(if (kept) "Delete" else "Save for later") }
            FilledTonalButton({ sendTheme(c, t) }, ButtonDefaults.shapes(), Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Share as a file") } } }
        if (Community.live && t.from == "mine") item { FilledTonalButton({ if (receipt != null) down = true else open("sharelook/mine:${t.key}") }, ButtonDefaults.shapes(), Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 48.dp)) { Text(if (receipt != null) "Take it out of Community" else "Share to Community") } }
        if (receipt != null && says.isEmpty()) item { Note(if (all.gallery.any { it.id == receipt.optString("id") }) "Everyone can find this look in Community." else "You sent this to Community. It shows up there once it has been looked at.") }
        if (says.isNotEmpty()) item { Note(says) }
        item { Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(3.dp)) { val rows = listOfNotNull(("Made on" to t.made).takeIf { t.made.isNotEmpty() }, "Changes" to t.changes.joinToString(", "), "Leaves alone" to "Your apps, gestures, sounds and permissions", ("Turned off on your phone" to off.joinToString(", ") + ". You'll see the change once you turn them on.").takeIf { off.isNotEmpty() })
            rows.forEachIndexed { i, (a, b) -> Surface(Modifier.fillMaxWidth(), segmentShape(i, rows.size), MaterialTheme.colorScheme.surfaceContainer) { Column(Modifier.padding(16.dp, 10.dp)) { Text(a, style = MaterialTheme.typography.titleMedium); Text(b, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) } } } } }
        if (t.from == "gallery" && !told) item { TextButton({ tell = true }, ButtonDefaults.shapes(), Modifier.padding(top = 8.dp)) { Text(if (owner) "Remove from Community" else "Report this look") } }
    }
    if (tell) AlertDialog({ tell = false }, { Button({ tell = false; Community.go(c, { if (owner) Community.decide(Community.code(c), t.id, "remove") else Community.report(t.id) }) { r -> told = r.isSuccess; says = r.exceptionOrNull()?.let(Community::words) ?: if (owner) "It's out of Community." else "Thanks. Someone will look at it."; if (owner && r.isSuccess) all.forget(t.id, false) } }, ButtonDefaults.shapes()) { Text(if (owner) "Remove" else "Report") } }, dismissButton = { TextButton({ tell = false }, ButtonDefaults.shapes()) { Text("Cancel") } }, title = { Text(if (owner) "Remove ${t.name}?" else "Report ${t.name}?") }, text = { Text(if (owner) "Nobody can find it in Community any more. People who saved it keep their copy." else "For a name or sentence that is rude, hurtful or advertising.") })
    if (down && receipt != null) AlertDialog({ down = false }, { Button({ down = false }, ButtonDefaults.shapes()) { Text("Leave it there") } }, dismissButton = { TextButton({ down = false; val id = receipt.optString("id"); Community.go(c, { Community.takeDown(id, receipt.optString("key")) }) { r -> r.onSuccess { all.forget(id); says = "It's out of Community. Your copy is still here." }.onFailure { says = Community.words(it) } } }, ButtonDefaults.shapes()) { Text("Take it out") } }, title = { Text("Take ${t.name} out of Community?") }, text = { Text("Nobody can find it there any more. People who saved it keep their copy, and yours stays here.") })
    if (sure) AlertDialog({ sure = false }, { Button({ sure = false }, ButtonDefaults.shapes()) { Text("Keep it") } }, dismissButton = { TextButton({ sure = false; all.drop(t); back() }, ButtonDefaults.shapes()) { Text("Delete") } }, title = { Text("Delete ${t.name}?") }, text = { Text("It goes away from Yours. The look on your phone stays as it is.") }) }

private fun segmentShape(i: Int, n: Int): Shape { val (a, b) = (if (i == 0) 24.dp else 6.dp) to (if (i == n - 1) 24.dp else 6.dp); return RoundedCornerShape(a, a, b, b) }

@Composable fun MakeThemeScreen(route: String, back: () -> Unit) { val c = LocalContext.current; val all = Themes.get(c); val looks = all.now()
    var name by rememberSaveable { mutableStateOf("") }; var about by rememberSaveable { mutableStateOf("") }
    var maker by rememberSaveable { mutableStateOf("") }
    var made by rememberSaveable { mutableStateOf("${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}") }; var said by remember { mutableStateOf("") }
    fun theme(): Theme? = Themes.read(Theme(name, about, maker, made, all.now(), "mine").write(), "mine")
    val ok = name.isNotBlank()
    Page("Make a theme", back, Modifier.growsFrom(route), pin = { ThemeArt(looks, Modifier.fillMaxWidth().height(sized(170.dp, 200.dp)).clip(RoundedCornerShape(30.dp)).semantics { contentDescription = "Preview of your look" }, lit = true) }) {
        item { ThemeField(name, "Name", "Up to 30 letters", 30) { name = it; said = "" } }
        item { ThemeField(about, "What does it look like?", "One short sentence", 140, 3) { about = it; said = "" } }
        item { ThemeField(made, "Made on", "Filled in for you. Change or clear it if you like", 60) { made = it; said = "" } }
        item { ThemeField(maker, "Made by", "Optional. Leave it empty to stay anonymous", 30) { maker = it; said = "" } }
        item { Button({ theme()?.let { all.add(it); said = "Saved under Yours." } }, ButtonDefaults.shapes(), Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = tall(56.dp)), enabled = ok) { Text("Save", style = MaterialTheme.typography.titleMedium) } }
        item { Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { FilledTonalButton({ theme()?.let { sendTheme(c, it) } }, ButtonDefaults.shapes(), Modifier.weight(1f).heightIn(min = 48.dp), enabled = ok) { Text("Share as a file") } } }
        item { Note(said.ifEmpty { if (ok) "Only the look goes in. Your apps, gestures, sounds and permissions never do." else "Give it a name first." }, whole = true) }
    }
}

@Composable fun ThemeField(v: String, label: String, help: String, most: Int, lines: Int = 1, set: (String) -> Unit) = OutlinedTextField(v, { set(it.take(most)) }, Modifier.padding(top = 8.dp).fillMaxWidth(), label = { Text(label) }, supportingText = { Text(help) }, singleLine = lines == 1, maxLines = lines, shape = RoundedCornerShape(18.dp), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences))

/** Hands the theme to another app as a small file. */
private fun sendTheme(c: Context, t: Theme) { runCatching { val dir = java.io.File(c.cacheDir, "themes").apply { deleteRecursively(); mkdirs() }; val f = java.io.File(dir, t.name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "theme" } + ".pxltheme.json").apply { writeText(t.write().toString(1)) }
    val u = androidx.core.content.FileProvider.getUriForFile(c, c.packageName + ".files", f); val i = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); i.clipData = android.content.ClipData.newRawUri(t.name, u)
    c.startActivity(Intent.createChooser(i, null)) }.onFailure { Link.log("no theme file: $it") } }

/** The three places that are always one tap away. */
@Composable fun BottomBar(now: String, go: (String) -> Unit) { val spots = listOf(Triple("home", "Home", Icons.home), Triple("themes/root", "Themes", Icons.drop), Triple("settings/root", "Settings", Icons.gear))
    // The chosen name is written in the secondary color, which our own colors leave at Android's purple.
    MaterialTheme(MaterialTheme.colorScheme.copy(secondary = MaterialTheme.colorScheme.primary)) { ShortNavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) { spots.forEach { (r, name, icon) -> ShortNavigationBarItem(now == r, { go(r) }, { Icon(icon, null, Modifier.size(22.dp)) }, { Text(name) }) } } } }
