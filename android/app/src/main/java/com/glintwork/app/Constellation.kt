@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import android.widget.FrameLayout
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlin.math.*

/** What the user chose for the notification cards. */
class DeckLook internal constructor(c: Context) {
    private val p = c.getSharedPreferences("cards", Context.MODE_PRIVATE)
    var on by Kept(p, "on", false); val look = Group(p, "deck")
    var style by look.keep("style", "wheel"); var back by look.keep("back", "same"); var glitter by look.keep("glitter", true); var light by look.keep("light", true); var dim by look.keep("dim", 60); /** Stardust on the front card. */ var dust by look.keep("dust", true)
    /** On the lock screen without unlocking first. What Android hides there stays hidden. */ var lock by Kept(p, "lock", false)
    /** How long Clear all has to be held, in tenths of a second, so a stray tap never empties everything. 0 is a tap. */ var hold by Kept(p, "hold", 10)
    var buzz by Kept(p, "buzz", 1); val apps = AppRule(p, "cards", "Apps with cards")
    /** What the chosen touch did before, so it comes back. */ private var was by Kept(p, "was", "")
    /** The touch on Skyline that opens the cards. */
    fun touch(nav: NavLook) = listOf("tap", "twice", "hold").firstOrNull { nav.act(it) == "cards" }
    fun use(nav: NavLook, key: String?) { val old = touch(nav); if (old == key) return
        if (old != null) nav.act(old, was.takeIf { it.startsWith("$old=") }?.substringAfter('=') ?: "none"); was = ""
        if (key != null) { was = "$key=${nav.act(key)}"; nav.act(key, "cards") } }
    /** Opens from Skyline, so that goes on as well. A touch that already does something is never taken without asking. */
    fun turn(nav: NavLook, to: Boolean) { on = to; if (!to) use(nav, null) else if (nav.gestures) { nav.on = true; if (touch(nav) == null && nav.act("twice") == "none") use(nav, "twice") } }
    fun body(c: Context, cap: CapLook) = when (back) { "black" -> 0xFF000000.toInt(); "white" -> -1; else -> cap.backColor(c, Capsule.get(c).song) }
    /** Skyline's light. On another background than Skyline's, the same color made for that one. */
    fun tint(nav: NavLook, white: Boolean, own: Int) = if (white || bright(nav.capBody)) own else if (nav.quiet) nav.capLight else nav.hue
    companion object { @Volatile private var one: DeckLook? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: DeckLook(c.applicationContext).also { one = it } } }
}
val DeckStyles = listOf("wheel" to "Wheel", "side" to "Side to side", "stack" to "Stack")

/** One notification as a card. */
class DeckNote(val n: NoteItem, val at: Long, /** Whether it may be dismissed. */ val can: Boolean, /** Leaves when it is opened. */ val auto: Boolean, val channel: String, val buttons: List<Pair<String, PendingIntent?>>, val icon: ImageVector? = null) { val key get() = n.key }

/** The cards on the stage, and the ones on their way out. */
class DeckFeed { class Leave(val n: DeckNote, val at: Int, /** Thrown this way, or 0 when it ended by itself. */ val from: Float)
    var notes by mutableStateOf(emptyList<DeckNote>()); private set
    val leaving = mutableStateMapOf<String, Leave>(); /** Stays in front, and Clear all leaves it alone. */ val kept = mutableStateListOf<String>()
    var heldOut by mutableStateOf<String?>(null)
    val live get() = notes.filter { it.key !in leaving && it.key != heldOut }.sortedBy { it.key !in kept }
    fun update(new: List<DeckNote>) { val now = live; now.forEachIndexed { i, n -> if (new.none { it.key == n.key }) leaving[n.key] = Leave(n, i, 0f) }; notes = new }
    fun throwOut(n: DeckNote, from: Float) { val i = live.indexOf(n); if (i >= 0) leaving[n.key] = Leave(n, i, from) }
}
/** What a touch on a card does. Everything is empty in a preview. */
class DeckHands(val close: () -> Unit = {}, val gone: () -> Unit = {}, val open: (DeckNote) -> Unit = {}, val press: (DeckNote, PendingIntent) -> Unit = { _, _ -> }, val reply: (DeckNote, String) -> Unit = { _, _ -> }, val dismiss: (List<DeckNote>) -> Unit = {}, val snooze: (DeckNote, Long) -> Unit = { _, _ -> }, val settings: (DeckNote, Boolean) -> Unit = { _, _ -> }, val tick: () -> Unit = {}, /** Everything was cleared. */ val done: () -> Unit = {}, /** The first picture is on the screen. */ val drawn: () -> Unit = {})

/** Where a card is, from how far it is from the middle one. All in pixels, [y] is its middle. */
private class DeckSpot(val x: Float, val y: Float, val h: Float, val s: Float, val rx: Float = 0f, val ry: Float = 0f, val r: Float = 0f, /** How dark it gets. */ val dim: Float, val o: Float, /** How much of its buttons shows. */ val f: Float, val lit: Float)
private class DeckPlan(val w: Float, val h: Float, val dp: Float, val tall: Float, val low: Float, val wide: Float, /** Only the cards, without room for Clear all and the pill. */ val small: Boolean, /** Where the cards end, from the bottom of the screen. */ val foot: Float) {
    /** Just above Clear all. */ private val base = if (small) h * .58f else (h - foot - tall / 2).coerceAtLeast(tall / 2 + 30 * dp)
    /** In the middle of the lower half, with room for the cards below. */ private val hub = if (small) h * .5f else min(h * .55f, h - foot - ((tall + low) / 2 + 120 * dp + low * .375f)).coerceAtLeast(tall / 2 + 30 * dp)
    private fun c(v: Float, a: Float = 0f, b: Float = 1f) = v.coerceIn(a, b)
    fun at(style: String, d: Float): DeckSpot { val a = abs(d); val s = sign(d)
        if (style == "side") return DeckSpot(s * (wide * .845f * min(a, 1f) + wide * .65f * max(0f, a - 1)), base + a * a * 7 * dp, tall, 1 - .12f * min(a, 2f), ry = -c(d, -2f, 2f) * 24, r = c(d, -2f, 2f) * 2, dim = .3f * min(a, 1f), o = c(2.6f - a), f = c(1 - a * .5f), lit = c(1 - a * .7f))
        if (style == "stack") { val k = max(0f, d); return if (d < 0) DeckSpot(0f, base - d * 170 * dp, tall, 1f, dim = 0f, o = c(1 + d * 1.6f), f = 1f, lit = 1f) else DeckSpot(0f, base - k * 27 * dp, tall, 1 - .065f * k, dim = .2f * min(k, 3f), o = c(3.7f - k), f = c(1 - k), lit = c(1 - k * .55f)) }
        val gap = (tall + low) / 2 + 10 * dp
        return DeckSpot(0f, hub + s * (gap * min(a, 1f) + 74 * dp * c(a - 1) + 36 * dp * c(a - 2) + 14 * dp * max(0f, a - 3)), tall + (low - tall) * min(a, 1f), 1 - .045f * min(a, 1f) - .1f * c(a - 1) - .1f * c(a - 2), rx = -s * (5 * min(a, 1f) + 13 * c(a - 1) + 12 * c(a - 2)), dim = .1f * min(a, 1f) + .3f * c(a - 1) + .25f * c(a - 2), o = c(3.5f - a), f = c(1 - a * 1.7f), lit = c(1 - a * .62f)) }
}

/** What every part shares: the capsule's background, Skyline's light and glitter shining up from below. [at] is how far the light is from the middle, and how strong it is. */
private fun Modifier.lit(k: DeckLook, nav: NavLook, cap: CapLook, body: Int, tint: Int, time: FloatState, dim: () -> Float = { 0f }, round: Dp = 30.dp, /** How far a hold has come: the light swells with it. */ swell: () -> Float = { 0f }, /** How much Stardust takes over. */ hush: () -> Float = { 0f }, /** How much of its body and light it draws itself. While cards divide, the liquid does. */ own: () -> Float = { 1f }, at: () -> Offset = { Offset(0f, 1f) }) = drawWithCache { val ink = RuntimeShader(KIN); val dawn = RuntimeShader(HORIZON); val paint = Paint(); val white = bright(body); val dp = density; val small = min(1f, size.width / (300 * dp))
    onDrawWithContent { val mine = own(); if (mine > 0) drawRect(Color(body), alpha = mine); val (off, full) = at(); val lit = full * mine; val s = swell(); val on = k.light && cap.haloLevel > 0 && lit > .02f
        // A horizon below each card: a soft pool instead of the pill's outline.
        if (on && nav.horizon) { val far = (50 + cap.halo * .4f) * dp * (.45f + .55f * small) * (1 + .7f * s); dawn.setFloatUniform("mid", size.width / 2 + off, size.height + 4 * dp); dawn.setFloatUniform("far", far); dawn.setFloatUniform("flat_", 2.6f); dawn.setFloatUniform("power", .95f * cap.haloLevel / 100f * lit * (1 + 1.5f * s)); dawn.setFloatUniform("time", time.floatValue)
            dawn.setFloatUniform("hush", hush()); dawn.setFloatUniform("life", if (nav.alive && time.floatValue != 1f) .7f else 0f); dawn.setFloatUniform("slow", time.floatValue); dawn.setFloatUniform("glit", if (k.glitter) cap.glitter / 100f else 0f); dawn.setFloatUniform("grit", cap.glitterSize.coerceAtLeast(1) / 100f); dawn.setFloatUniform("dp", dp); dawn.setFloatUniform("pale", if (white) 1f else 0f); dawn.setColorUniform("tint", tint); paint.shader = dawn; drawIntoCanvas { it.nativeCanvas.drawRect(0f, max(0f, size.height - far * 1.2f), size.width, size.height, paint) } }
        else if (on) { ink.skyline(cap, dp, tint, white, cap.haloLevel / 100f * lit, time.floatValue, if (k.glitter) cap.glitter / 100f else 0f); ink.setFloatUniform("hush", hush()); ink.setFloatUniform("mid", size.width / 2 + off, size.height + 5 * dp); ink.setFloatUniform("half_", size.width * .15f); ink.setFloatUniform("r", 3.5f * dp); ink.setFloatUniform("far", (30 + cap.halo * .5f) * dp * (.5f + .5f * small))
            paint.shader = ink; drawIntoCanvas { it.nativeCanvas.drawRect(0f, max(0f, size.height - 110 * dp), size.width, size.height, paint) } }
        drawContent(); val dark = dim() * mine; if (dark > 0) drawRect(Color.Black, alpha = dark * if (white) .5f else 1f)
        val r = androidx.compose.ui.geometry.CornerRadius(round.toPx()); drawRoundRect((if (white) Color.Black else Color.White).copy(alpha = .1f * mine), cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(2 * dp))
        // No colored line: the light only rises from below, as it does from Skyline.
    } }
/** The numbers that Skyline gives its own light. */
private fun RuntimeShader.skyline(cap: CapLook, dp: Float, tint: Int, white: Boolean, power: Float, time: Float, glitter: Float) { setFloatUniform("hole", 9 * dp); setFloatUniform("power", power); setFloatUniform("time", time); setFloatUniform("glit", glitter); setFloatUniform("grit", cap.glitterSize.coerceAtLeast(1) / 100f); setFloatUniform("dp", dp)
    setFloatUniform("spin", if (cap.haloStyle == "hole") cap.holeSpin / 100f else 0f); setFloatUniform("ball", 0f, 0f); setFloatUniform("cut", 0f); setColorUniform("tint", tint); setFloatUniform("pale", if (white) 1f else 0f) }
/** A round button that is a small Skyline: its light goes all the way around. */
private fun Modifier.ringed(k: DeckLook, cap: CapLook, body: Int, tint: Int, time: FloatState, own: () -> Float) = drawWithCache { val ink = RuntimeShader(KIN); val paint = Paint(); val dp = density; val white = bright(body); val far = (10 + cap.halo * .34f) * dp
    onDrawBehind { if (k.light && cap.haloLevel > 0) { ink.skyline(cap, dp, tint, white, cap.haloLevel / 100f * own(), time.floatValue, if (k.glitter) cap.glitter / 100f * own() else 0f); ink.setFloatUniform("mid", size.width / 2, size.height / 2); ink.setFloatUniform("half_", (size.width - size.height) / 2); ink.setFloatUniform("r", size.height / 2); ink.setFloatUniform("far", far)
            paint.shader = ink; drawIntoCanvas { it.nativeCanvas.drawRect(-far, -far, size.width + far, size.height + far, paint) } }
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2); drawRoundRect(Color(body), cornerRadius = r); drawRoundRect((if (white) Color.Black else Color.White).copy(alpha = .1f * own()), cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(dp)) } }

/** While Clear all is held, its light and glitter pour out all around it, brighter and wider until everything clears. */
private fun Modifier.bloom(k: DeckLook, cap: CapLook, body: Int, tint: Int, time: FloatState, swell: () -> Float) = drawWithCache { val ink = RuntimeShader(KIN); val paint = Paint(); val dp = density; val white = bright(body)
    onDrawBehind { val s = swell(); if (s > .01f && k.light && cap.haloLevel > 0) { val far = (12 + 34 * s) * dp; ink.skyline(cap, dp, tint, white, (cap.haloLevel / 100f).coerceAtLeast(.5f) * (.25f * s + 1.35f * s * s), time.floatValue, if (k.glitter) cap.glitter / 100f else 0f); ink.setFloatUniform("mid", size.width / 2, size.height / 2); ink.setFloatUniform("half_", (size.width - size.height) / 2); ink.setFloatUniform("r", size.height / 2); ink.setFloatUniform("far", far)
        paint.shader = ink; drawIntoCanvas { it.nativeCanvas.drawRect(-far, -far, size.width + far, size.height + far, paint) } } } }

private val flat = Place({ 0f }, { 0f }, { 0f }, { 0f }, { 30 * android.content.res.Resources.getSystem().displayMetrics.density }); private val NoEye = android.graphics.RectF()
/** The cards themselves: on the real screen, and small in the preview. */
@Composable fun DeckStage(feed: DeckFeed, k: DeckLook, out: Boolean, hands: DeckHands, modifier: Modifier = Modifier, /** A picture that turns by itself. */ show: Boolean = false, back: MutableState<(() -> Boolean)?>? = null) {
    val x = LocalContext.current; val cap = CapLook.get(x); val nav = NavLook.get(x); val song = Capsule.get(x).song; val body = k.body(x, cap); val white = bright(body); val scope = rememberCoroutineScope(); val still = !ValueAnimator.areAnimatorsEnabled()
    CapTheme(cap, song, dark = !white) { BoxWithConstraints(modifier) { val c = MaterialTheme.colorScheme; val tint = k.tint(nav, white, c.primary.toArgb()); val dens = LocalDensity.current; val dp = dens.density; val big = dens.fontScale.coerceIn(1f, 2f)
        val wide = min(constraints.maxWidth - (if (k.style == "side") 92 else 28) * dp, 420 * dp); 
        // Spaced by Skyline's light: Clear all floats where the glow has just faded out, and the cards begin a golden ratio's smaller step above it. A bigger glow makes more room.
        val root = (nav.below.third + nav.nudge) * dp; val reach = ((21 + cap.halo * .38f) * 1.12f).coerceIn(36f, 58f) * dp - nav.height * dp / 2; val bud = root + nav.height * dp / 2 + reach; val foot = bud + 48 * dp + reach / 1.618f
        val stage = remember(constraints, dens, k.style, show, foot) { DeckPlan(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), dp, (96 + 86 * big) * dp, (34 + 86 * big) * dp, wide, show, foot) }
        val m = MaterialTheme.motionScheme; val glide = m.defaultSpatialSpec<Float>(); val fast = m.fastSpatialSpec<Float>(); val effects = m.defaultEffectsSpec<Float>(); val fastEffects = m.fastEffectsSpec<Float>()
        val open = remember { Animatable(if (show) 1f else 0f) }; val pos = remember { Animatable(0f) }; val near by remember { derivedStateOf { pos.value.roundToInt() } }
        var typing by remember { mutableStateOf<String?>(null) }; var menu by remember { mutableStateOf<Pair<DeckNote, String>?>(null) }
        val drag = remember { Animatable(0f) }; val stir = remember { mutableIntStateOf(0) }
        val snapPos = remember { kotlinx.coroutines.channels.Channel<Float>(kotlinx.coroutines.channels.Channel.CONFLATED) }
        val snapDrag = remember { kotlinx.coroutines.channels.Channel<Float>(kotlinx.coroutines.channels.Channel.CONFLATED) }
        LaunchedEffect(Unit) { launch { for (v in snapPos) pos.snapTo(v) }; launch { for (v in snapDrag) drag.snapTo(v) } }
        val live = feed.live; val now by rememberUpdatedState(live)
        var undo by remember { mutableStateOf<Triple<DeckNote, Int, Job>?>(null) }
        fun commitUndo() { undo?.let { (u, _, j) -> j.cancel(); feed.heldOut = null; undo = null; hands.dismiss(listOf(u)) } }
        fun go(to: Int, v: Float = 0f) { stir.intValue++; val goal = to.coerceIn(0, max(0, now.size - 1)).toFloat(); scope.launch { if (still) pos.snapTo(goal) else pos.animateTo(goal, glide, v) } }
        fun away(n: DeckNote, from: Float) { menu = null; val idx = now.indexOf(n).coerceAtLeast(0); commitUndo(); feed.heldOut = n.key; feed.throwOut(n, from); scope.launch { drag.snapTo(0f) }
            val j = scope.launch { delay(3500); if (undo?.first?.key == n.key) { feed.heldOut = null; undo = null; hands.dismiss(listOf(n)) } }
            undo = Triple(n, idx, j) }
        DisposableEffect(Unit) { onDispose { commitUndo() } }
        /** Skyline's pill, where everything comes from. */ val seed = with(dens) { nav.width.dp.toPx() }; val thin = nav.height * dp; val many = live.count { it.can && it.key !in feed.kept }; val low = constraints.maxHeight < 480 * dp; var bare by remember { mutableStateOf(IntSize((300 * dp).toInt(), (90 * dp).toInt())) }
        // Divides out of Skyline like a cell, with the capsule's own speed and bounce.
        val lively = glide as? SpringSpec<Float>; val split = remember(dp) { Divide(dp, sqrt((lively?.stiffness ?: 380f) / 380f), lively?.dampingRatio ?: .8f).apply { rest(show) } }; val goo = remember { Goo() }; val dawn = remember { Dawn() }; DisposableEffect(Unit) { onDispose { if (!show) Sky.veil = 0f } }
        fun aims(): List<Aim> { val l = ArrayList<Aim>(); val mid = constraints.maxWidth / 2f; val n = now; if (n.isEmpty() && feed.leaving.isEmpty()) l += Aim("", mid, stage.at("stack", 0f).y, bare.width.toFloat(), bare.height.toFloat(), 0f)
            n.forEachIndexed { i, it -> val d = i - pos.value; if (abs(d) < 2.6f) { val s = stage.at(k.style, d); l += Aim(it.key, mid + s.x, s.y, wide * s.s, s.h * s.s, when { abs(d) < .5f -> 0f; abs(d) < 1.5f -> .085f; abs(d) < 2.5f -> .15f; else -> .2f }, chained = k.style == "wheel" || abs(d) < .5f) } }
            l.sortBy { it.y }; if (n.any { it.can && it.key !in feed.kept } && !low) l += Aim("clear", mid, constraints.maxHeight - bud - 24 * dp, 66 * dp, 48 * dp, .27f, true); return l }
        LaunchedEffect(out) { if (show) return@LaunchedEffect; if (still) { if (!out) { repeat(2) { withFrameNanos { } }; hands.drawn() }; split.rest(!out) } else { /* Begins once the first picture is on the screen, so none of it is lost while the cards are being built. */ if (!out) { repeat(2) { withFrameNanos { } }; hands.drawn(); repeat(2) { withFrameNanos { } } }
            split.run(out, Drop(constraints.maxWidth / 2f, constraints.maxHeight - root, seed, thin, thin / 2, 1f), ::aims) }; if (out) hands.gone() }
        // The card you look at stays the one you look at, whatever arrives or leaves around it.
        val looked = remember { mutableStateOf<String?>(null) }; val order = live.map { it.key }
        LaunchedEffect(order) { val i = order.indexOf(looked.value); if (i > 0 || near >= order.size) go(if (i > 0) i else order.size - 1); if (order.isEmpty() && undo == null && feed.leaving.isNotEmpty() && !show) { delay(420); hands.close() } }
        LaunchedEffect(out) { if (out) commitUndo() }
        LaunchedEffect(near, order) { looked.value = order.getOrNull(near) }
        LaunchedEffect(Unit) { snapshotFlow { near }.drop(1).collect { if (!show) hands.tick() } }
        LaunchedEffect(show, order.size) { if (show && !still) { var way = 1; while (true) { delay(1900); if (near + way !in order.indices) way = -way; go(near + way) } } }
        // The same glitter and the same rest as on Skyline.
        val drift = remember { Drift().apply { time.floatValue = 1f } }; val time = drift.time; val dusty = cap.shimmer != "off" && k.dust && !still; val lean = rememberLean(dusty, show || Tempo.staged); val rests = Extras.get(x).rests; val saver = remember { x.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode }
        if (!still && !saver && k.light && k.glitter && cap.glitter > 0) LaunchedEffect(rests) { val idle = Idle { rests && !show }; while (true) { withFrameNanos { }; idle.tick(); time.floatValue = idle.t; if (idle.sleeps) { val was = stir.intValue; snapshotFlow { stir.intValue }.first { it != was }; idle.wake() } else delay(20) } }
        SideEffect { back?.value = { if (menu != null) { menu = null; true } else if (typing != null) { typing = null; true } else false } }
        val ime = WindowInsets.ime; val room by animateFloatAsState(if (typing != null) 1f else 0f, glide, label = "typing")

        Box(Modifier.fillMaxSize().drawBehind { if (!show) { drawRect(Color(0xFF020A08), alpha = (k.dim / 100f * split.dim.floatValue).coerceIn(0f, 1f))
            // Keeps Skyline's place while it moves on top of the cards, or Android's own pill would flash through.
            if (nav.on && !nav.quiet && !out) drawRoundRect(Color(nav.capBody), Offset((size.width - seed) / 2, size.height - root - thin / 2), androidx.compose.ui.geometry.Size(seed, thin), androidx.compose.ui.geometry.CornerRadius(thin / 2)) } }.then(if (show) Modifier else Modifier
            .pointerInput(k.style, typing) { if (typing != null) return@pointerInput; val side = k.style == "side"; val step = when (k.style) { "side" -> -250 * dp; "stack" -> 120 * dp; else -> -150 * dp }
                awaitEachGesture { val d = awaitFirstDown(false); stir.intValue++; var from = pos.value; val foot = d.position.y > size.height - 34 * dp; val speed = VelocityTracker(); var sum = Offset.Zero; var page: Boolean? = null; var held: DeckNote? = null; var crossed = false; speed.addPosition(d.uptimeMillis, d.position)
                    while (true) { val e = awaitPointerEvent(); val p = e.changes.firstOrNull { it.id == d.id } ?: break
                        if (!p.pressed) { if (page == null) { if (foot && p.isConsumed) hands.close(); break }; val v = speed.calculateVelocity()
                            if (page) { val vCard = (if (side) v.x else v.y) / step; val base = pos.value; val projected = (base + vCard * .24f).roundToInt(); val to = if (abs(vCard) > 1.2f && projected == base.roundToInt()) base.roundToInt() + sign(vCard).toInt() else projected; go(to, vCard) }
                            else { val far = drag.value; val quick = if (side) v.y else v.x; val n = held
                                if (side && far > 90 * dp) hands.close() else if (n != null && n.can && (if (side) far < -90 * dp || quick < -900 * dp && far < 0 else abs(far) > 110 * dp || abs(quick) > 900 * dp && far * quick > 0)) away(n, far) else scope.launch { if (still) drag.snapTo(0f) else drag.animateTo(0f, glide, quick) } }
                            break }
                        if (page == null && p.isConsumed) break; sum += p.positionChange(); speed.addPosition(p.uptimeMillis, p.position)
                        if (page == null) { if (sum.getDistance() < viewConfiguration.touchSlop) continue; menu = null
                            // Starts on Android's own pill, so it is a swipe home.
                            if (foot) { p.consume(); hands.close(); break }
                            page = (abs(sum.x) > abs(sum.y)) == side; sum *= 1 - viewConfiguration.touchSlop / sum.getDistance(); from = pos.value; scope.launch { drag.snapTo(0f) }; held = now.getOrNull(pos.value.roundToInt()) }
                        p.consume()
                        if (page) { val last = (now.size - 1).coerceAtLeast(0).toFloat(); var to = from + (if (side) sum.x else sum.y) / step; if (to < 0) to *= .3f; if (to > last) to = last + (to - last) * .3f; snapPos.trySend(to) }
                        // One that can't be dismissed only gives a little.
                        else { val dVal = (if (side) sum.y else sum.x) * if (held?.can == true || side && sum.y > 0) 1f else .22f
                            val past = held?.can == true && (if (side) dVal < -90 * dp else abs(dVal) > 110 * dp)
                            if (past != crossed) { crossed = past; hands.tick() }
                            snapDrag.trySend(dVal) } } } }
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close") { if (menu != null) menu = null else if (typing != null) typing = null else hands.close() })) {
            if (split.moving.value) Spacer(Modifier.fillMaxSize().zIndex(-50f).drawBehind { drawIntoCanvas { split.t.floatValue; if (Sky.veil > 0 && nav.horizon && !nav.quiet) { val lit = Sky.veil; val open = if (split.closing) 1 - Skins.soft(split.t.floatValue / .5f) else Skins.soft(split.t.floatValue / .5f); dawn.draw(it.nativeCanvas, size.width / 2, size.height - root, size.width, size.height, 1e5f, dp, cap, cap.halo.toFloat(), 0f, open, 0f, cap.haloLevel / 100f * (cap.halo / 3f).coerceIn(0f, 1f) * lit, cap.glitter.coerceIn(0, 100) / 100f * lit, cap.glitterSize.coerceAtLeast(1) / 100f, Sky.time, nav.capLight, if (nav.alive) 1f else 0f) }
                split.draw(it.nativeCanvas, goo, body, if (nav.quiet) body else nav.capBody, tint, if (k.light) (cap.haloLevel / 100f).coerceAtMost(1f) else 0f, if (!k.glitter || cap.glitter == 0) 0 else if (white) 0xFF14352B.toInt() else -1, cap.glitterSize / 100f) } })
            val all = live.mapIndexed { i, n -> Triple(n, i, null as DeckFeed.Leave?) } + feed.leaving.values.map { Triple(it.n, it.at, it) }
            for ((n, i, left) in all) if (left != null || abs(i - near) <= 4) key(n.key) {
                val at = remember { Animatable(i.toFloat()) }; LaunchedEffect(i) { if (still) at.snapTo(i.toFloat()) else at.animateTo(i.toFloat(), glide) }
                val gone = remember { Animatable(0f) }; LaunchedEffect(left) { if (left == null) gone.snapTo(0f) else { if (still) gone.snapTo(1f) else gone.animateTo(1f, fast); withTimeoutOrNull(1500) { snapshotFlow { feed.notes.any { it.key == n.key } }.first { !it } }; feed.leaving.remove(n.key) } }
                val front = left == null && i == near; val writing = typing == n.key; val hide by animateFloatAsState(if (typing != null && !writing) 0f else 1f, effects, label = "others")
                fun where() = stage.at(k.style, at.value - pos.value)
                val order1 = if (k.style == "stack") -i.toFloat() else -abs(i - near).toFloat()
                Box(Modifier.align(Alignment.TopCenter).zIndex(order1).requiredWidth(with(dens) { wide.toDp() })
                    .layout { m, cs -> val h = (where().h + if (writing) room * 34 * dp else 0f).roundToInt(); val p = m.measure(cs.copy(minHeight = h, maxHeight = h)); layout(p.width, h) { p.place(0, 0) } }
                    .graphicsLayer { val s = where(); val q = gone.value; val side = k.style == "side"; val own = split.own.floatValue
                        val shift = if (left != null) left.from else if (front) drag.value else 0f; val fly = if (left == null || left.from == 0f) 0f else sign(left.from) * q * 460 * dp; val push = shift + fly
                        val rest = if (writing) min(s.y, this@BoxWithConstraints.constraints.maxHeight - ime.getBottom(this) - size.height / 2 - 20 * dp) else s.y
                        // While it divides, the card goes where the liquid is. It takes over its body little by little, so there is no moment where one turns into the other.
                        val drop = if (split.moving.value && left == null) { split.t.floatValue; split.drops[n.key] } else null
                        translationX = (drop?.let { it.x - this@BoxWithConstraints.constraints.maxWidth / 2f } ?: s.x) + if (side) 0f else push; translationY = (drop?.y ?: rest) - size.height / 2 + if (side) min(push, 0f) else 0f
                        val z = s.s * if (left?.from == 0f) 1 - .12f * gone.value else 1f; scaleX = if (drop == null) z else z + (drop.w / size.width - z) * own; scaleY = if (drop == null) z else z + (drop.h / size.height - z) * own; rotationX = s.rx * own; rotationY = s.ry * own; rotationZ = s.r * own + if (side) 0f else push / dp * .025f; cameraDistance = 14f
                        alpha = (s.o * hide * (1 - gone.value) * (1 - abs(shift) / (520 * dp))).coerceIn(0f, 1f); shape = RoundedCornerShape(30.dp); clip = true }
                    .lit(k, nav, cap, body, tint, time, { where().dim }, hush = { if (dusty && front) lean.e.floatValue * (min(split.own.floatValue, where().lit) * 2 - 1).coerceIn(0f, 1f) else 0f }, own = { split.own.floatValue }) { val s = where(); Offset(-s.x * .8f, s.lit) }
                    .then(if (dusty && front) Modifier.shimmer(cap, lean, drift, { min(split.own.floatValue, where().lit) }, flat, NoEye, androidx.compose.ui.geometry.Rect(14f, 6f, 2000f, 34f), .5f, song) { -where().x * .8f } else Modifier)
                    .then(if (show) Modifier.clearAndSetSemantics {} else Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = if (front) "Open" else "Show") { if (writing) return@clickable; if (menu != null) menu = null else if (!front) go(i) else hands.open(n) }
                        .semantics { customActions = listOfNotNull(CustomAccessibilityAction("Next card") { go(i + 1); true }, CustomAccessibilityAction("Previous card") { go(i - 1); true }, if (n.can) CustomAccessibilityAction("Dismiss") { away(n, 1f); true } else null) })) {
                    Box(Modifier.graphicsLayer { alpha = split.words(if (split.moving.value) aims().firstOrNull { it.key == n.key } else null, front || k.style == "wheel" && abs(i - near) == 1) }) { Card(n, n.key in feed.kept, front && !show, writing, { where().f }, with(dens) { stage.tall.toDp() }, hands, { menu = if (menu == null) n to it else null }, { typing = n.key }, { typing = null }) } } }
            val emptyShow = live.isEmpty() && feed.leaving.isEmpty() && !show
            val emptyAlpha by animateFloatAsState(if (emptyShow) 1f else 0f, effects, label = "emptyAlpha")
            val emptyScale by animateFloatAsState(if (emptyShow) 1f else .9f, glide, label = "emptyScale")
            if (emptyShow || emptyAlpha > .01f) Box(Modifier.align(Alignment.TopCenter).onSizeChanged { bare = it }.graphicsLayer { val drop = if (split.moving.value) { split.t.floatValue; split.drops[""] } else null; translationY = (drop?.y ?: stage.at("stack", 0f).y) - size.height / 2; if (!split.moving.value) { scaleX = emptyScale; scaleY = emptyScale; alpha = emptyAlpha }; shape = RoundedCornerShape(30.dp); clip = true }.lit(k, nav, cap, body, tint, time, own = { split.own.floatValue }).padding(22.dp, 20.dp, 26.dp, 26.dp)) { Row(Modifier.graphicsLayer { alpha = split.words(if (split.moving.value) aims().firstOrNull { it.key.isEmpty() } else null, true) }, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Blob(MaterialShapes.Cookie7Sided, 44.dp, c.primaryContainer, c.onPrimaryContainer) { LineIcon(Icons.check, 23.dp) }; Text("Nothing waiting for you", color = c.onSurface, style = MaterialTheme.typography.titleMedium) } }
            val full = remember { mutableFloatStateOf(0f) }; /** Everything cleared: the button bursts and is gone. */ val burst = remember { Animatable(0f) }; var hint by remember { mutableStateOf(false) }; var asked by remember { mutableIntStateOf(0) }; LaunchedEffect(asked) { if (asked > 0) { hint = true; delay(1700); hint = false } }
            fun clear() { menu = null; hint = false; scope.launch { val l = now.filter { it.can && it.key !in feed.kept }; l.forEachIndexed { i, n -> if (!still && i < 6) delay(if (i == 0) 0 else 45); feed.throwOut(n, if (i % 2 == 0) 1f else -1f) }; hands.dismiss(l) } }
            if (!show && (many > 0 || burst.value > 0f)) Box((if (low) Modifier.align(Alignment.BottomEnd).padding(end = 49.dp, bottom = 30.dp) else Modifier.align(Alignment.BottomCenter).padding(bottom = (bud / dp).dp)).zIndex(60f).graphicsLayer { val own = split.own.floatValue; val drop = if (split.moving.value) { split.t.floatValue; split.drops["clear"] } else null; val seen = if (low || !split.moving.value) own else if (split.closing) 1 - Skins.soft(split.t.floatValue / .15f) else Skins.soft(((drop?.q ?: 0f) - .7f) / .25f); alpha = seen * (1 - room).coerceIn(0f, 1f)
                    if (low) { translationY = (1 - own) * 24 * dp; val z = .35f + .65f * own; scaleX = z; scaleY = z } else if (drop != null) { translationY = drop.y - (this@BoxWithConstraints.constraints.maxHeight - bud - 24 * dp); scaleX = 1 + (drop.w / (66 * dp) - 1) * own; scaleY = 1 + (drop.h / (48 * dp) - 1) * own } }.size(66.dp, 48.dp).graphicsLayer { val z = 1 + .14f * full.floatValue + .3f * burst.value; scaleX = z; scaleY = z; alpha = 1 - burst.value; clip = false; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha }.bloom(k, cap, body, tint, time) { full.floatValue }.then(if (nav.horizon) Modifier.clip(CircleShape).lit(k, nav, cap, body, tint, time, round = 24.dp, swell = { full.floatValue }) { Offset(0f, split.own.floatValue) } else Modifier.ringed(k, cap, body, tint, time) { split.own.floatValue }.clip(CircleShape))
.drawWithContent { drawContent(); val f = full.floatValue; if (f > 0) { val w = (1 + 2.2f * f) * dp; val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                    // The whole button heats up evenly, also when the light is switched off, so a hold always shows.
                    drawRoundRect(Brush.radialGradient(0f to Color(tint).copy(alpha = .62f * f * f), 1f to Color(tint).copy(alpha = .22f * f), center = Offset(size.width / 2, size.height), radius = size.width * .7f), cornerRadius = r)
                    drawRoundRect(Color(tint).copy(alpha = .25f + .75f * f), Offset(w / 2, w / 2), androidx.compose.ui.geometry.Size(size.width - w, size.height - w), r, style = androidx.compose.ui.graphics.drawscope.Stroke(w)) } }
                .pointerInput(typing, k.hold) { if (typing != null) return@pointerInput
                    awaitEachGesture { val d = awaitFirstDown(); d.consume(); stir.intValue++; val need = k.hold * 100L; if (need == 0L) { val up = waitForUpOrCancellation(); if (up != null) { up.consume(); clear() }; return@awaitEachGesture }
                        // Counted by the clock, so it takes just as long when Android's animations are off.
                        val from = d.uptimeMillis; val run = scope.launch { var beat = 0; while (true) { withFrameNanos { }; val f = ((android.os.SystemClock.uptimeMillis() - from) / need.toFloat()).coerceAtMost(1f); full.floatValue = f; val b = (f * 4).toInt(); if (b in (beat + 1)..3) { beat = b; hands.tick() }; if (f >= 1) break } }
                        val left = need - (android.os.SystemClock.uptimeMillis() - from); var away = false
                        withTimeoutOrNull(left.coerceAtLeast(1)) { while (true) { val p = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; p.consume(); if (!p.pressed || p.position.x < -24 * dp || p.position.y < -24 * dp || p.position.x > size.width + 24 * dp || p.position.y > size.height + 24 * dp) break }; away = true }
                        run.cancel(); if (away) { asked++; scope.launch { val a = Animatable(full.floatValue); if (!still) a.animateTo(0f, fast) { full.floatValue = value }; full.floatValue = 0f } }
                        else { full.floatValue = 1f; hands.done(); scope.launch { if (!still) { burst.snapTo(.01f); burst.animateTo(1f, effects) }; full.floatValue = 0f; burst.snapTo(0f) }; clear(); while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break } } } }
                .semantics { role = Role.Button; contentDescription = "Clear all"; onClick("Clear all notifications") { clear(); true } }, Alignment.Center) { CompositionLocalProvider(LocalContentColor provides c.onSurface) { LineIcon(Icons.sweep, 22.dp) } }
            AnimatedVisibility(undo != null && !show, (if (low) Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 30.dp) else Modifier.align(Alignment.BottomCenter).padding(bottom = (bud / dp + 60).dp)).zIndex(66f), enter = fadeIn(fastEffects) + scaleIn(fast, .85f), exit = fadeOut(fastEffects) + scaleOut(fast, .9f)) {
                Row(Modifier.clip(RoundedCornerShape(20.dp)).lit(k, nav, cap, body, tint, time, round = 20.dp).clickable { undo?.let { (_, idx, j) -> j.cancel(); feed.heldOut = null; undo = null; go(idx) } }.padding(16.dp, 9.dp, 16.dp, 11.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Text("Dismissed", color = c.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    Text("Undo", color = Color(tint), style = MaterialTheme.typography.labelLarge)
                }
            }
            AnimatedVisibility((hint || full.floatValue > .12f) && burst.value == 0f && many > 0 && undo == null, (if (low) Modifier.align(Alignment.BottomEnd).padding(end = 30.dp, bottom = 92.dp) else Modifier.align(Alignment.BottomCenter).padding(bottom = (bud / dp + 60).dp)).zIndex(65f), enter = fadeIn(fastEffects) + scaleIn(fast, .8f), exit = fadeOut(fastEffects) + scaleOut(fast, .9f)) { Box(Modifier.clip(RoundedCornerShape(20.dp)).lit(k, nav, cap, body, tint, time, round = 20.dp).padding(16.dp, 9.dp, 16.dp, 11.dp)) { Text("Hold to clear all", color = c.onSurface, style = MaterialTheme.typography.labelLarge) } }
            // The small menu sits just above its card, where the thumb already is.
            val shown = remember { MutableTransitionState(false) }; shown.targetState = menu != null; var last by remember { mutableStateOf<Pair<DeckNote, String>?>(null) }; if (menu != null) last = menu
            if (!show) Box(Modifier.align(Alignment.TopCenter).zIndex(70f).requiredWidth(with(dens) { wide.toDp() }).layout { me, cs -> val p = me.measure(cs); val s = stage.at(k.style, 0f); val top = s.y - s.h / 2; layout(p.width, p.height) { p.place(0, (top - p.height - 8 * dp).roundToInt().coerceAtLeast((36 * dp).roundToInt())) } }, Alignment.CenterEnd) {
                AnimatedVisibility(shown, enter = fadeIn(m.fastEffectsSpec()) + scaleIn(m.fastSpatialSpec(), .6f, TransformOrigin(.9f, 1f)), exit = fadeOut(m.fastEffectsSpec()) + scaleOut(m.fastSpatialSpec(), .8f, TransformOrigin(.9f, 1f))) { val (n, what) = last ?: return@AnimatedVisibility
                    Column(Modifier.width(IntrinsicSize.Max).widthIn(min = 200.dp).clip(RoundedCornerShape(26.dp)).lit(k, nav, cap, body, tint, time, round = 26.dp).padding(7.dp, 7.dp, 7.dp, 18.dp)) {
                        @Composable fun Row1(name: String, icon: ImageVector, go: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).clickable(role = Role.Button) { menu = null; go() }.heightIn(min = 48.dp).padding(8.dp, 5.dp, 18.dp, 5.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Blob(MaterialShapes.Cookie7Sided, 36.dp, c.primaryContainer, c.onPrimaryContainer) { LineIcon(icon, 19.dp) }; Text(name, color = c.onSurface, style = MaterialTheme.typography.bodyLarge) }
                        if (what == "snooze") listOf("15 minutes" to 15, "1 hour" to 60, "3 hours" to 180).forEach { (name, min) -> Row1(name, Icons.timer) { feed.throwOut(n, 1f); hands.snooze(n, min * 60_000L) } }
                        else { Row1(if (n.key in feed.kept) "Don't keep" else "Keep this one", Icons.heart) { if (!feed.kept.remove(n.key)) feed.kept.add(n.key) }; Row1("Notification settings", Icons.bell) { hands.settings(n, true) }; Row1("App info", Icons.gear) { hands.settings(n, false) } } } } }
        } } }
}

@Composable private fun Card(d: DeckNote, kept: Boolean, front: Boolean, writing: Boolean, f: () -> Float, tall: Dp, hands: DeckHands, menu: (String) -> Unit, write: () -> Unit, done: () -> Unit) { val c = MaterialTheme.colorScheme; val n = d.n
    val ago = remember(d) { val now = System.currentTimeMillis(); if (d.at <= 0) "" else if (now - d.at < 60_000) "now" else android.text.format.DateUtils.getRelativeTimeSpanString(d.at, now, android.text.format.DateUtils.MINUTE_IN_MILLIS, android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE).toString() }
    // Always as tall as the front card, so nothing moves inside while the card shrinks.
    Column(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, true).then(if (writing) Modifier else Modifier.requiredHeight(tall).wrapContentHeight(Alignment.Top, true).height(tall)).padding(18.dp, 14.dp, 16.dp, 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (d.icon != null) Blob(MaterialShapes.Cookie7Sided, 44.dp, Color(n.color), Color(0xFF10211D)) { LineIcon(d.icon, 23.dp) } else if (n.flat) Sign(n, 44.dp) else if (n.picture != null) Image(n.picture, null, Modifier.size(44.dp).clip(CircleShape), contentScale = ContentScale.Crop) else Blob(MaterialShapes.Cookie7Sided, 44.dp, c.primaryContainer, c.onPrimaryContainer) { LineIcon(n.icon, 23.dp) }
            Column(Modifier.weight(1f)) { Text(n.name, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium); val sub = listOf(if (kept) "Kept" else "", n.app.takeIf { it != n.name }.orEmpty(), ago).filter { it.isNotEmpty() }.joinToString(" · "); if (sub.isNotEmpty()) Text(sub, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
            @Composable fun Tool(icon: ImageVector, name: String, what: String) = Box(Modifier.size(40.dp, 48.dp).clip(CircleShape).then(if (front && !writing) Modifier.clickable(role = Role.Button) { menu(what) }.semantics { contentDescription = name } else Modifier), Alignment.Center) { CompositionLocalProvider(LocalContentColor provides c.onSurfaceVariant) { LineIcon(icon, 21.dp) } }
            Row { if (d.can) Tool(Icons.timer, "Snooze", "snooze"); Tool(Icons.dots, "More", "more") } }
        if (n.text.isNotEmpty()) Text(n.text, Modifier.padding(top = 8.dp), c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        n.progress?.let { LinearWavyProgressIndicator({ it }, Modifier.padding(top = 10.dp).fillMaxWidth().clearAndSetSemantics {}, color = c.primary, trackColor = c.surfaceContainerHigh) }
        if (writing) { var text by remember { mutableStateOf("") }; LetGo(done); Spacer(Modifier.height(10.dp)); Typing("Reply to ${n.name}", text, { text = it }, ImeAction.Send, true) { if (text.isNotBlank()) { hands.reply(d, text); done() } } }
        else { Spacer(Modifier.weight(1f)); val some = d.buttons.take(if (n.reply != null) 1 else 2)
            if (some.isNotEmpty() || n.reply != null) Row(Modifier.fillMaxWidth().graphicsLayer { alpha = f() }, Arrangement.spacedBy(8.dp)) {
                // The capsule's own buttons, which change shape under the finger. The main one is where the thumb is.
                @Composable fun Do(name: String, main: Boolean, go: () -> Unit) { val size = Modifier.weight(1f).heightIn(min = 48.dp).then(if (front) Modifier else Modifier.clearAndSetSemantics {}); val call = name == n.ends || name == n.takes
                    Button({ go() }, modifier = size, shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(8.dp), colors = if (name == n.ends) ButtonDefaults.buttonColors(EndCall, Color.White) else if (name == n.takes) ButtonDefaults.buttonColors(TakeCall, Color.White) else if (main) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()) {
                        if (call) { Box(if (name == n.ends) Modifier.rotate(135f) else Modifier) { LineIcon(Icons.call, 20.dp) }; Spacer(Modifier.width(6.dp)) }; Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
                some.forEachIndexed { i, (name, go) -> Do(name, n.reply == null && i == some.size - 1) { if (front) go?.let { hands.press(d, it) } } }
                // Under the thumb, as in the capsule.
                if (n.reply != null) Do("Reply", true) { if (front) write() } } }
    } }

/** The cards over whatever is on the screen. The window is there only while they are. */
class Deck(private val s: AccessibilityService, private val scope: CoroutineScope, private val locked: () -> Boolean, private val lift: () -> Unit, /** Tells Skyline that the cards are up. */ private val spread: (Boolean) -> Unit) {
    private val k = DeckLook.get(s); private val feed = DeckFeed(); private var host: FrameLayout? = null; private var owner: Owner? = null; private var out by mutableStateOf(false)
    private val back = mutableStateOf<(() -> Boolean)?>(null); private var job: Job? = null
    private var since = 0L; /** Another app came to the front. Android tells about the one underneath a little late, which is no reason to close. */ fun passed() { if (android.os.SystemClock.uptimeMillis() - since > 900) hide() }
    /** True from the first touch until the last card is gone. */ var up by mutableStateOf(false); private set
    fun flip() { if (up && !out) hide() else show() }
    private suspend fun read() = withContext(Dispatchers.IO) { CapsuleListener.now?.cards(locked()).orEmpty() }
    /** Something arrived, changed or left. */
    fun changed() { if (!up || out) return; job?.cancel(); job = scope.launch { delay(60); feed.update(read()) } }
    fun show() { if (!k.on) { Link.log("cards are off"); return }; if (CapsuleListener.now == null) { Link.log("no cards: notification access is off"); return }; if (up && out) drop(); if (up) return
        up = true; since = android.os.SystemClock.uptimeMillis(); out = false; job?.cancel(); scope.launch { val l = read(); if (!up) return@launch; feed.leaving.clear(); feed.update(emptyList()); feed.leaving.clear(); feed.update(l); place() } }
    private fun place() { val o = Owner(); owner = o
        val v = object : FrameLayout(s) { override fun dispatchKeyEvent(e: KeyEvent): Boolean { if (e.keyCode == KeyEvent.KEYCODE_BACK) { if (e.action == KeyEvent.ACTION_UP && back.value?.invoke() != true) hide(); return true }; return super.dispatchKeyEvent(e) } }
        v.setViewTreeLifecycleOwner(o); v.setViewTreeSavedStateRegistryOwner(o); v.addView(ComposeView(s).apply { setContent { DeckStage(feed, k, out, hands, Modifier.fillMaxSize(), back = back) } })
        runCatching { float(s, v, LP.MATCH_PARENT, LP.MATCH_PARENT, Gravity.FILL, 0, 0, true, "notification cards", true).let { it.softInputMode = LP.SOFT_INPUT_ADJUST_NOTHING; s.getSystemService(WindowManager::class.java).updateViewLayout(v, it) }; host = v; o.registry.currentState = Lifecycle.State.RESUMED; spread(true); Link.log("cards: ${feed.notes.size}") }.onFailure { Link.log("no cards: $it"); host = v; drop() } }
    /** Sinks back into the pill first, unless it has to be gone [now]. */
    fun hide(now: Boolean = false) { if (!up) return; if (now || host == null) drop() else if (!out) { out = true; spread(false)
        // From here on touches go to what is below, so Skyline can open the cards again while they still sink away.
        host?.let { v -> runCatching { (v.layoutParams as LP).let { it.flags = it.flags or LP.FLAG_NOT_TOUCHABLE or LP.FLAG_NOT_FOCUSABLE; s.getSystemService(WindowManager::class.java).updateViewLayout(v, it) } } } } }
    private fun drop() { host?.let { runCatching { s.getSystemService(WindowManager::class.java).removeViewImmediate(it) } }; host = null; owner?.registry?.currentState = Lifecycle.State.DESTROYED; owner = null; back.value = null; out = false; up = false; spread(false) }
    /** Opens something else, so the cards make room first. Android's unlock screen would be behind them, too. */
    private fun leave(go: () -> Unit) { hide(locked()); go() }
    private val hands = DeckHands({ hide() }, { drop() }, { d -> if (d.n.open == null) return@DeckHands; leave { d.n.open.go(s); if (d.auto && !locked()) CapsuleListener.now?.dismiss(listOf(d.key)) } },
        { d, go -> Link.log("card button for ${d.n.pkg}"); if (go.isActivity || locked()) leave { go.go(s) } else go.go(s) }, { d, t -> d.n.answer(s, t) }, { l -> CapsuleListener.now?.dismiss(l.map { it.key }) }, { d, ms -> CapsuleListener.now?.let { runCatching { it.snoozeNotification(d.key, ms) }.onFailure { e -> Link.log("no snooze: $e") } } },
        { d, own -> leave { val i = if (own) Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, d.n.pkg).putExtra(Settings.EXTRA_CHANNEL_ID, d.channel) else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${d.n.pkg}")); Locked.ask(s, "settings") { runCatching { s.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { Link.log("no settings: $it") } } } }, { Buzz.play(s, k.buzz) }, { if (k.buzz > 0) Buzz.play(s, 3) }, { if (up && !out) lift() })
}

/** Made up, for previews. */
val DeckExamples by lazy { fun one(key: String, icon: ImageVector, color: Long, name: String, app: String, text: String, vararg button: String) = DeckNote(NoteItem(key, "note", "", name, text, color.toInt(), null, emptyList(), null, null, null, null, app = app), 0, true, true, "", button.map { it to null }, icon)
    listOf(one("a", Icons.text, 0xFF8AD9C3, "Sam", "Messages", "Are we still on for lunch? I found a place by the river.", "Mark as read", "Reply"), one("b", Icons.bell, 0xFFFFC76B, "Two stops away", "Deliveries", "Your package arrives between 7:00 and 7:30.", "Track"), one("c", Icons.timer, 0xFF8FB6FF, "Dinner with Alex", "Calendar", "Tonight at half past seven.", "Snooze", "Directions"), one("d", Icons.call, 0xFFC9A6FF, "Missed call", "Phone", "Mom", "Message", "Call back"), one("e", Icons.text, 0xFFFFB3A3, "Climbing group", "Messages", "Noa: who brings the rope on Sunday?", "Mark as read", "Reply")) }

/** A small phone with the cards on it, in the chosen style and look. */
@Composable fun DeckPreview(modifier: Modifier, part: Float = .5f, tall: Dp = 420.dp) { val k = DeckLook.get(LocalContext.current); val feed = remember { DeckFeed().apply { update(DeckExamples) } }
    Box(modifier.clipToBounds().clearAndSetSemantics {}, Alignment.BottomCenter) { val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density * part, 1f)) { DeckStage(feed, k, false, remember { DeckHands() }, Modifier.requiredSize(400.dp, tall), true) } } }

/** A card of someone's look for a small picture: its background, its light and glitter, and nothing to read. */
@Composable fun DeckArt(k: DeckLook, nav: NavLook, cap: CapLook, modifier: Modifier) { val x = LocalContext.current; val body = when (k.back) { "black" -> 0xFF000000.toInt(); "white" -> -1; else -> cap.backColor(x, null) }; val white = bright(body); val ink = if (white) Color.Black else Color.White; val time = remember { mutableFloatStateOf(1f) }
    Box(modifier.clip(RoundedCornerShape(14.dp)).lit(k, nav, cap, body, k.tint(nav, white, nav.capLight), time, round = 14.dp)) { Row(Modifier.padding(10.dp, 9.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Box(Modifier.size(18.dp).background(Color(nav.capLight), androidx.compose.foundation.shape.CircleShape))
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { Box(Modifier.size(52.dp, 5.dp).background(ink.copy(alpha = .85f), RoundedCornerShape(3.dp))); Box(Modifier.size(84.dp, 4.dp).background(ink.copy(alpha = .45f), RoundedCornerShape(2.dp))) } } } }

@Composable fun ConstellationScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val x = LocalContext.current; val k = DeckLook.get(x); val nav = NavLook.get(x); val tabs = rememberTabs("Look", "Touch", "When"); LaunchedEffect(Unit) { nav.measure(x) }
    Page("Constellation", back, Modifier.growsFrom(route), flip = main(k.on, "constellation", open) { k.turn(nav, it) }, sub = "Notification cards", tabs = tabs, group = k.look, pin = { Box(Modifier.rise(0).fillMaxWidth().height(sized(212.dp, 250.dp)).clip(RoundedCornerShape(30.dp)).background(Color(0xFF0C2621))) { DeckPreview(Modifier.fillMaxSize(), if (LocalRoomy.current) .6f else .53f, 400.dp) } }) {
        if (tabs.on("Look")) {
            item { Column { Heading("Style"); Choices(DeckStyles, k.style) { k.style = it }; Note(when (k.style) { "side" -> "Slide left or right. Flick a card up to dismiss it."; "stack" -> "The next cards wait behind. Slide up or down, flick sideways to dismiss."; else -> "Slide up or down to turn the wheel. Flick a card sideways to dismiss it." }, whole = true) } }
            item { Column { Heading("Cards"); Choices(listOf("same" to "Same as Event Horizon", "black" to "Black", "white" to "White"), k.back) { k.back = it } } }
            item { Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(3.dp)) { Toggle(0, if (k.light) 2 else 1, "Light from Skyline", "Its color shines up onto the cards", Icons.light, k.light) { k.light = it }; if (k.light) Toggle(1, 2, "Glitter", if (CapLook.get(x).glitter == 0) "Turn on Glitter in Event Horizon first" else "The same fine specks as on Skyline", Icons.drop, k.glitter) { k.glitter = it } } }
            item { Column(Modifier.padding(top = 12.dp)) { val cap = CapLook.get(x); Pick(0, 1, "Stardust", if (cap.shimmer != "off" && k.dust) "On. The glitter changes color as you tilt" else "Off. Glitter that changes color as you tilt", Icons.drop) { open("stardust/cards") } } }
            item { Sliders { Amount("Darken behind", k.dim, 0..85, if (k.dim == 0) "Off" else "${k.dim}%") { k.dim = it } } }
            looks(k.look) }
        if (tabs.on("Touch")) { val now = k.touch(nav)
            if (!nav.gestures) item { Note("Cards open from Skyline, which needs Gesture navigation. Your phone uses three buttons. Until you switch, give one of Orbit's touches the action Notification cards.", whole = true) }
            else { item { Column { Heading("Opens from Skyline"); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { listOf("tap" to "Tap", "twice" to "Double tap", "hold" to "Press and hold").forEachIndexed { i, (id, name) -> val does = nav.act(id)
                    Toggle(i, 3, name, if (now == id) "Opens the cards" else if (does != "none") "Now: ${actName(x, does)}. Choosing this replaces it" else if (id == "hold") "May get in the way of Circle to Search" else "", Icons.pill, now == id) { k.use(nav, if (it) id else null); if (it) { k.on = true; nav.on = true } } } }
                    if (now == null) Note("Choose a touch. Until then, nothing opens the cards.", whole = true) } }
                item { Column { Heading("Skyline"); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Toggle(0, 2, "Show Skyline's look", if (nav.quiet) "Off. Android's own pill stays as it is, and only the touch works" else "Your own look for the pill", Icons.drop, !nav.quiet) { nav.quiet = !it }; Pick(1, 2, "Open Skyline", if (nav.on) "On" else "Off. The cards need it", Icons.pill) { open("navpill/cards") } } } } }
            item { Note("You can also give this to Orbit, the camera or a tile: choose the action Notification cards there.") }
            item { Column { Heading("Clear all"); Sliders { Amount("Hold to clear", k.hold, 0..30, if (k.hold == 0) "One tap" else "${k.hold / 10f} s".replace(".0 ", " ")) { k.hold = it } }; Note(if (k.hold == 0) "One tap dismisses everything. Easy to do by accident." else "Keep holding while the button glows brighter. Let go early and nothing is dismissed.", whole = true) } }
            item { VibePick("Vibration", k.buzz) { k.buzz = it } } }
        if (tabs.on("When")) {
            item { Column(Modifier.padding(top = 4.dp), Arrangement.spacedBy(3.dp)) { Toggle(0, 2, "On the lock screen", if (!k.lock) "Asks you to unlock first" else if (!nav.lock) "Turn on Skyline's own lock screen switch, too" else "Without unlocking. What Android hides there stays hidden", Icons.lock, k.lock) { k.lock = it }; Pick(1, 2, "Which apps", k.apps.say, Icons.grid) { open("rules/cards") } } }
            item { RestRow("Skyline, Orbit and the cards") }
            ours("Your notifications, only while the cards are open. Nothing is saved or sent. It can't read your screen.") }
    } }
