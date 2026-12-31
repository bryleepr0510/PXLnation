@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
package com.glintwork.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.media.AudioManager
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import android.widget.FrameLayout
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

val PanelPages = listOf(Triple("apps", "Apps", Icons.grid), Triple("tools", "Tools", Icons.gear), Triple("music", "Music", Icons.note), Triple("notes", "Notes", Icons.text))
private val Tools = listOf("flash", "shot", "lock", "recents", "shade", "quick", "power", "volume")

/** The panel that slides in from the side. It exists only while it is open. */
class Panel(private val s: AccessibilityService, private val k: More, private val doer: Doer) {
    private var host: FrameLayout? = null; private var owner: Owner? = null; private var out by mutableStateOf(false)
    val up get() = host != null && !out
    fun show() { if (up) return; hide(true); out = false; val o = Owner(); owner = o
        val v = object : FrameLayout(s) { override fun dispatchKeyEvent(e: KeyEvent): Boolean { if (e.keyCode == KeyEvent.KEYCODE_BACK) { if (e.action == KeyEvent.ACTION_UP) hide(); return true }; return super.dispatchKeyEvent(e) } }
        v.setViewTreeLifecycleOwner(o); v.setViewTreeSavedStateRegistryOwner(o)
        v.addView(ComposeView(s).apply { setContent { PixelationTheme(remember { LookChoice.get(s) }) { Body() } } })
        runCatching { float(s, v, LP.MATCH_PARENT, LP.MATCH_PARENT, Gravity.FILL, 0, 0, true, "side panel", true); host = v; o.registry.currentState = Lifecycle.State.RESUMED }.onFailure { Link.log("no panel: $it") } }
    /** Slides away first, unless it has to be gone [now]. */
    fun hide(now: Boolean = false) { if (!now) { out = true; return }; host?.let { runCatching { s.getSystemService(WindowManager::class.java).removeViewImmediate(it) } }; host = null; owner?.registry?.currentState = Lifecycle.State.DESTROYED; owner = null }
    private fun act(id: String) { hide(); host?.postDelayed({ doer.run(id) }, 180) ?: doer.run(id) }

    @Composable private fun Body() { val m = MaterialTheme.motionScheme; val c = MaterialTheme.colorScheme; val seen = remember { MutableTransitionState(false) }; seen.targetState = !out
        LaunchedEffect(seen.isIdle, seen.currentState) { if (out && seen.isIdle && !seen.currentState) hide(true) }
        val pages = PanelPages.filter { it.first in k.pages.split(',') }.ifEmpty { PanelPages.take(1) }; var page by remember { mutableStateOf(pages[0].first) }
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(seen, enter = fadeIn(m.defaultEffectsSpec()), exit = fadeOut(m.fastEffectsSpec())) { Box(Modifier.fillMaxSize().background(Color.Black.copy(.35f)).clickable(remember { MutableInteractionSource() }, null) { hide() }.semantics { contentDescription = "Close the panel" }) }
            AnimatedVisibility(seen, Modifier.align(if (k.right) Alignment.CenterEnd else Alignment.CenterStart), slideInHorizontally(m.defaultSpatialSpec()) { if (k.right) it else -it } + fadeIn(m.fastEffectsSpec()), slideOutHorizontally(m.fastSpatialSpec()) { if (k.right) it else -it } + fadeOut(m.fastEffectsSpec())) {
                Surface(Modifier.safeDrawingPadding().imePadding().padding(12.dp).width(k.wide.dp).pointerInput(k.right) { var far = 0f; detectHorizontalDragGestures({ far = 0f }) { _, by -> far += by; if ((if (k.right) far else -far) > 90) hide() } }, RoundedCornerShape(36.dp), c.surfaceContainer) {
                    Column(Modifier.heightIn(max = 620.dp).padding(16.dp)) {
                        if (pages.size > 1) Row(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(6.dp)) { pages.forEach { (id, name, icon) -> ToggleButton(page == id, { page = id }, Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = name }, contentPadding = PaddingValues(0.dp)) { LineIcon(icon, 22.dp) } } }
                        AnimatedContent(page, transitionSpec = { (fadeIn(m.defaultEffectsSpec()) + scaleIn(m.defaultSpatialSpec(), .92f)) togetherWith fadeOut(m.fastEffectsSpec()) using SizeTransform(false) { _, _ -> m.defaultSpatialSpec() } }, label = "page") { p -> when (p) { "tools" -> ToolPage(); "music" -> MusicPage(); "notes" -> NotePage(); else -> AppPage() } }
                    } } } } }

    @Composable private fun AppPage() { val list = k.panelApps.lines().filter { it.isNotEmpty() }
        if (list.isEmpty()) Text("Pick your apps in PXLnation, under Side panel.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
        else Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { list.chunked(k.columns).forEach { row -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { row.forEach { AppCell(it, Modifier.weight(1f)) }; repeat(k.columns - row.size) { Spacer(Modifier.weight(1f)) } } } } }
    @Composable private fun AppCell(pkg: String, modifier: Modifier) { val icon by produceState<ImageBitmap?>(null, pkg) { value = withContext(Dispatchers.IO) { runCatching { s.packageManager.getApplicationIcon(pkg).toBitmap(128, 128).asImageBitmap() }.getOrNull() } }
        val name = remember(pkg) { runCatching { s.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault("Not installed") }
        Column(modifier.clip(RoundedCornerShape(20.dp)).clickable { act("app:$pkg") }.padding(4.dp, 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { Box(Modifier.size(48.dp)) { icon?.let { Image(it, null, Modifier.fillMaxSize()) } }; Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium) } }

    @Composable private fun ToolPage() = Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) { val a = s.getSystemService(AudioManager::class.java)
        var v by remember { mutableFloatStateOf(a.getStreamVolume(AudioManager.STREAM_MUSIC) / a.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()) }; Line(Icons.sound, "Media volume", v) { v = it; volume(s, it) }
        if (Link.helper != null) { var b by remember { mutableFloatStateOf(Bright.now(s)) }; Line(Icons.light, "Brightness", b) { b = it; Bright.set(it) } }
        var l by remember { mutableFloatStateOf(Extras.get(s).torch?.let { it.first / it.second.toFloat() } ?: 0f) }; Line(Icons.bolt, "Flashlight", l) { l = it; torch(s, it) }
        Spacer(Modifier.height(8.dp))
        Tools.chunked(4).forEach { row -> Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.spacedBy(8.dp)) { row.forEach { id -> val t = Acts.first { it.id == id }; FilledTonalIconButton({ act(id) }, modifier = Modifier.weight(1f).height(56.dp).semantics { contentDescription = t.name }, shapes = IconButtonDefaults.shapes()) { LineIcon(t.icon, 24.dp) } } } } }
    @Composable private fun Line(icon: androidx.compose.ui.graphics.vector.ImageVector, name: String, v: Float, set: (Float) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { LineIcon(icon, 22.dp); Slider(v, set, Modifier.weight(1f).semantics { contentDescription = name }) }

    @Composable private fun MusicPage() { val song = Capsule.get(s).song; val t = song?.control?.transportControls; val c = MaterialTheme.colorScheme
        if (song == null) Text("Play something and it shows up here.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)).background(c.secondaryContainer), Alignment.Center) { song.art?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: LineIcon(Icons.note, 48.dp) }
            Text(song.title, Modifier.padding(top = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium); Text(song.artist, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { FilledTonalIconButton({ t?.skipToPrevious() }, modifier = Modifier.size(56.dp).semantics { contentDescription = "Previous" }, shapes = IconButtonDefaults.shapes()) { LineIcon(Icons.previous, 24.dp) }
                FilledIconButton({ if (song.playing) t?.pause() else t?.play() }, modifier = Modifier.size(84.dp, 56.dp).semantics { contentDescription = if (song.playing) "Pause" else "Play" }, shapes = IconButtonDefaults.shapes()) { LineIcon(if (song.playing) Icons.pause else Icons.play, 26.dp) }
                FilledTonalIconButton({ t?.skipToNext() }, modifier = Modifier.size(56.dp).semantics { contentDescription = "Next" }, shapes = IconButtonDefaults.shapes()) { LineIcon(Icons.following, 24.dp) } } } }
    @Composable private fun NotePage() = OutlinedTextField(k.panelNote, { k.panelNote = it.take(4000) }, Modifier.fillMaxWidth().heightIn(200.dp, 420.dp), placeholder = { Text("Write anything. It stays on this phone.") }, shape = RoundedCornerShape(24.dp))
}

// Their pages

private const val OWN = "Our own work, made for PXLnation"
/** Says what the module sees. Nobody else's code is in these, so there is nobody to credit. */
fun androidx.compose.foundation.lazy.LazyListScope.ours(sees: String) = item { Column { Heading("About this module"); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { val c = MaterialTheme.colorScheme
    SegmentRow(0, 2, "What it can see", sees) { Blob(MaterialShapes.Cookie7Sided, 48.dp, c.primaryContainer, c.onPrimaryContainer, it) { LineIcon(Icons.shield, 22.dp) } }
    SegmentRow(1, 2, OWN, "No code from another project") { Blob(MaterialShapes.Sunny, 48.dp, c.primaryContainer, c.onPrimaryContainer, it) { LineIcon(Icons.heart, 22.dp) } } } } }
@Composable private fun Sliders(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.padding(top = 16.dp).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp), content = content)
@Composable private fun Stand(tall: Int, content: @Composable BoxScope.() -> Unit) = Surface(Modifier.rise(0).padding(bottom = 12.dp).fillMaxWidth().height(tall.dp), RoundedCornerShape(48.dp), Color(0xFF0C2621)) { Box(Modifier.fillMaxSize(), Alignment.Center, content = content) }

@Composable fun MovesScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val c = LocalContext.current; val k = More.get(c); val x = Extras.get(c)
    Page("Gesture Studio", back, Modifier.growsFrom(route)) {
        item { Main(k.moves, "Move the phone to run an action", "moves", open) { k.moves = it } }
        item { Heading("Movements") }
        itemsIndexed(MoveKinds) { i, (id, name, icon) -> Box(Modifier.padding(bottom = 3.dp)) { Pick(i, MoveKinds.size, name, actName(c, x.act("g.move.$id")), icon) { open("act/g.move.$id") } } }
        item { Note("Tapping the back is experimental. Thick cases and walking can confuse it. The corner spots don't pass touches on to the app underneath.") }
        item { Sliders { Amount("Sensitivity", k.ease, 0..100, if (k.ease < 35) "Firm" else if (k.ease > 65) "Light" else "Normal") { k.ease = it }; Amount("Corner size", k.corner, 24..80, "${k.corner}") { k.corner = it } } }
        item { VibePick("Vibration", k.moveBuzz) { k.moveBuzz = it } }
        item { Column { Heading("More places for actions"); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Pick(0, 3, "Edges", "Swipe, hold and double tap", Icons.swipe) { open("edges/row") }; Pick(1, 3, "Capsule", "Tap, hold and swipe", Icons.pill) { open("capsule/row") }; Pick(2, 3, "Volume buttons", "Hold and double press", Icons.sound) { open("keys/row") } } } }
        ours("The phone's movement, only while the screen is on and unlocked and a movement has an action. Nothing is saved.") } }

@Composable fun WaveScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val c = LocalContext.current; val k = More.get(c)
    Page("Music edge", back, Modifier.growsFrom(route)) {
        gate(Link.helper != null, false, "wave", open)
        item { Stand(240) { Blend(k.shape to k.place, Modifier.fillMaxSize()) { now -> AndroidView({ Wave(it, k, true, now) }, Modifier.fillMaxSize().semantics { contentDescription = "Preview" }) } } }
        item { Main(k.wave, if (Link.helper == null) "Needs the helper to hear the music" else "Follows the music along the edge", "wave", open, false) { k.wave = it } }
        item { Column { Heading("Shape"); Choices(listOf("bars" to "Bars", "wave" to "Wave", "dots" to "Dots", "pixels" to "Pixels"), k.shape) { k.shape = it } } }
        item { Column { Heading("Where"); Choices(listOf("bottom" to "Bottom", "top" to "Top", "sides" to "Both sides", "all" to "All around"), k.place) { k.place = it } } }
        item { ColorPick("Bass color", k.waveColor, null) { k.waveColor = it } }
        item { ColorPick("Highs color", k.second, "Same as the bass") { k.second = it } }
        item { Sliders { Amount("Height", k.tall, 12..200, "${k.tall}") { k.tall = it }; Amount("How many", k.many, 6..64, "${k.many}") { k.many = it }; Amount("How strongly it moves", k.react, 40..200, "${k.react}%") { k.react = it }; Amount("Opacity", k.clear, 10..100, "${k.clear}%") { k.clear = it } } }
        looks(k.waveLook)
        ours("How loud the playing music app is, from bass to highs. Never what is said or sung, and nothing is recorded.") } }

@Composable fun FxScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val k = More.get(LocalContext.current); val live = Capsule.get(LocalContext.current).live
    Page("Charging and unlock effects", back, Modifier.growsFrom(route)) {
        item { Main(k.plug || k.unlock, "Plays once, then it's gone", "fx", open) { k.plug = it; k.unlock = it } }
        if (live) item { Button({ k.try1?.invoke() }, modifier = Modifier.rise(2).padding(top = 12.dp).fillMaxWidth().heightIn(min = 64.dp), shapes = ButtonDefaults.shapes()) { Text("Try it now", style = MaterialTheme.typography.titleMedium) } }
        item { Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(3.dp)) { Toggle(0, 2, "When charging starts", "", Icons.bolt, k.plug) { k.plug = it }; Toggle(1, 2, "When I unlock", "", Icons.lock, k.unlock) { k.unlock = it } } }
        item { Column { Heading("Effect"); Choices(FxKinds, k.fx) { k.fx = it; k.try1?.invoke() } } }
        if (k.fx == "liquid") item { Note("Liquid rises to your battery level.") }
        item { ColorPick("Color", k.fxColor, null) { k.fxColor = it } }
        item { Sliders { Amount("Length", k.fxFor, 6..40, "${k.fxFor / 10f} s") { k.fxFor = it }; Amount("Size", k.fxSize, 50..200, "${k.fxSize}%") { k.fxSize = it }; Amount("Strength", k.fxClear, 20..100, "${k.fxClear}%") { k.fxClear = it } } }
        item { Note("Stays off in Battery Saver, and when Android's animations are off.") }
        looks(k.fxLook)
        ours("When charging starts and when the phone is unlocked.") } }

@Composable fun PalScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val k = More.get(LocalContext.current); var mood by remember { mutableStateOf("happy") }
    Page("Pixel pals", back, Modifier.growsFrom(route)) {
        item { Stand(240) { Blend(k.who, Modifier.size(150.dp), true) { who -> Blend(mood) { AndroidView({ x -> Pal(x, k, it, who) }, Modifier.size(150.dp)) } } } }
        item { Main(k.pal, "Lives at the top of your screen", "pal", open) { k.pal = it } }
        item { Column { Heading("Moods"); Choices(listOf("idle" to "Resting", "dance" to "Music", "eat" to "Charging", "hungry" to "Low battery", "sleep" to "Night", "happy" to "Petted"), mood) { mood = it } } }
        item { Column { Heading("Who"); Choices(PalKinds, k.who) { k.who = it } } }
        item { ColorPick(if (k.who == "tux") "Eye color" else "Color", k.palColor, null) { k.palColor = it } }
        item { Sliders { Amount("Size", k.palSize, 20..96, "${k.palSize}") { k.palSize = it }; Amount("Left or right", k.palX, 0..100, "${k.palX}%") { k.palX = it }; Amount("Lower on the screen", k.palY, 0..300, "${k.palY}") { k.palY = it }; Amount("Energy", k.lively, 0..100, if (k.lively < 35) "Sleepy" else if (k.lively > 65) "Playful" else "Normal") { k.lively = it } } }
        item { Column(Modifier.padding(top = 16.dp)) { Toggle(0, 1, "Tap to pet", "Off lets touches go through to the app underneath", Icons.heart, k.pet) { k.pet = it } } }
        looks(k.palLook)
        ours("Whether music plays, the battery level and the time.") } }

@Composable fun PanelScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val c = LocalContext.current; val k = More.get(c); val list = rememberApps(remember { k.panelApps }); val live = Capsule.get(c).live
    Page("Side panel", back, Modifier.growsFrom(route)) {
        item { Main(k.panel, "Swipe in from the handle, or give any gesture the action Side panel", "panel", open) { k.panel = it } }
        if (live && k.panel) item { Button({ k.flip?.invoke() }, modifier = Modifier.rise(2).padding(top = 12.dp).fillMaxWidth().heightIn(min = 64.dp), shapes = ButtonDefaults.shapes()) { Text("Open it", style = MaterialTheme.typography.titleMedium) } }
        item { Column { Heading("Side"); Choices(listOf(false to "Left", true to "Right"), k.right) { k.right = it } } }
        item { Column { Heading("Pages"); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { val now = k.pages.split(',').filter { it.isNotEmpty() }; PanelPages.forEachIndexed { i, (id, name, icon) -> Toggle(i, PanelPages.size, name, "", icon, id in now) { on -> k.pages = PanelPages.map { it.first }.filter { if (it == id) on else it in now }.joinToString(",") } } } } }
        item { Sliders { Amount("Width", k.wide, 220..380, "${k.wide}") { k.wide = it }; Amount("Apps in a row", k.columns, 2..5, "${k.columns}") { k.columns = it } } }
        item { Column { Heading("Handle"); Toggle(0, 1, "Show a handle", "Without it, open the panel with a gesture", Icons.swipe, k.handle) { k.handle = it } } }
        if (k.handle) { item { ColorPick("Handle color", k.handleColor, null) { k.handleColor = it } }
            item { Sliders { Amount("Position", k.handleAt, 0..100, "${k.handleAt}%") { k.handleAt = it }; Amount("Length", k.handleTall, 48..240, "${k.handleTall}") { k.handleTall = it }; Amount("Opacity", k.handleClear, 5..100, "${k.handleClear}%") { k.handleClear = it } } } }
        looks(k.panelLook)
        item { Heading("Apps in the panel") }
        apps(list, k.panelApps) { k.panelApps = it }
        ours("Only what you put in it, and the song that is playing. Your note stays on this phone.") } }

/** The capsule's own notifications, with a page of their own because people look for them by this name. */
@Composable fun PopScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val c = LocalContext.current; val k = CapLook.get(c); val cap = Capsule.get(c)
    Page("Pop-ups", back, Modifier.growsFrom(route)) {
        item { Main(k.notes && cap.on, "Notifications grow out of the capsule", "popups", open, false) { k.notes = it; if (it) cap.on = true } }
        item { Column(Modifier.padding(top = 16.dp)) { Toggle(0, 1, "Open right away", "Shows the whole message and lets you reply", Icons.down, k.notesOpen) { k.notesOpen = it } } }
        item { Sliders { Amount("Time shown", k.notesFor, 2..20, "${k.notesFor} s") { k.notesFor = it } } }
        item { Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(3.dp)) { Pick(0, 2, "Which apps", k.notesApps.say, Icons.grid) { open("rules/notes") }; Pick(1, 2, "Colors and effects", "Shared with the capsule", Icons.drop) { open("cap/look") } } }
        item { Note("Android's own pop-up still appears too. To see only this one, open an app's notification settings in Android and turn off Pop on screen.") }
        about("The app, title and text of new notifications, only to show them. Nothing is saved or sent.", "Expressive Cutout", "By Evan Koehler and contributors, GPLv3", open) } }
