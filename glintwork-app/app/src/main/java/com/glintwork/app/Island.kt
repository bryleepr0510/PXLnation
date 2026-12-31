@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import kotlinx.coroutines.launch
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.graphics.TransformOrigin
import android.app.ActivityOptions
import android.app.PendingIntent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Everything the capsule shows at one moment, most important first. */
/** [own] is whether your own cards may show too. Never while the phone is locked. */
class Show(val items: List<Item>, val cam: Boolean = false, val mic: Boolean = false, val own: Boolean = true) {
    val first get() = items.firstOrNull()
    val dots get() = cam || mic
    val empty get() = items.isEmpty()
    /** What a swipe up sends away. Short pop-ups don't count, so they never bring back what you sent away. */
    val id get() = items.filter { it.kind !in passing }.joinToString("|") { if (it.kind == "net") "net" else it.id }
    val song get() = items.firstNotNullOfOrNull { (it as? SongItem)?.s }
    companion object { val passing = setOf("power", "moment", "volume", "note") }
}
/** Shown by "Try it" and in the preview. */
val Example = Show(listOf(SongItem(Song("example", "Your capsule", "Tap me to open and close", null, true, 0, 0, 1f, 0, null))))

/** The room around the capsule for the bounce. */
const val AIR = 14f
/** The widest closed capsule with these options, in dp. */
fun widest(k: CapLook) = (if (k.notes || k.moments.isNotBlank()) 280 else 236) * k.wide / 100f

/** What the capsule can ask its window to do. */
class Hands(val act: (String) -> Unit, val close: () -> Unit, val away: () -> Unit, val touch: () -> Unit, val pick: (Item) -> Unit = {}, val typing: (Boolean) -> Unit = {})

/** The capsule: a circle around the camera that stretches into a pill, then into a card. */
@Composable fun Island(show: Show, k: CapLook, shown: Boolean, open: Boolean, top: Dp, height: Dp, hands: Hands, cam: android.graphics.RectF? = null) {
    val m = MaterialTheme.motionScheme; val ctx = LocalContext.current; val density = LocalDensity.current; val c = MaterialTheme.colorScheme
    // Starts as the camera hole, so it seems to grow out of it.
    var born by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { born = true }
    val here = born && shown; val now by rememberUpdatedState(hands); val item = show.first
    // One direction may lead the other while it opens.
    var wideOpen by remember { mutableStateOf(open) }; var tallOpen by remember { mutableStateOf(open) }
    LaunchedEffect(open, here) { val on = open && here; when { on && k.opens == "side" -> { wideOpen = true; delay(110); tallOpen = true }; on && k.opens == "down" -> { tallOpen = true; delay(110); wideOpen = true }; else -> { wideOpen = on; tallOpen = on } } }
    var body by remember { mutableStateOf(200.dp) }
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(open) { if (open) detectTapGestures { now.close() } }) {
        val wide = minOf(maxWidth - 24.dp, 400.dp * (k.openWide / 100f)); val pill = minOf((item?.pill ?: 120).dp * (k.wide / 100f), maxWidth)
        val span = with(density) { val mid = (maxWidth / 2 + k.dx.dp).roundToPx(); val half = pill.roundToPx() / 2; if (here) (mid - half)..(mid + half) else 0..0 }
        val cap = remember { Capsule.get(ctx) }; LaunchedEffect(span) { cap.span = span }; DisposableEffect(Unit) { onDispose { cap.span = 0..0 } }
        // Without a camera in the middle, such as in the preview, an imagined one of the usual size takes its place.
        val eye = cam?.let { val mid = with(density) { maxWidth.toPx() / 2 }; android.graphics.RectF(it.left + mid, it.top, it.right + mid, it.bottom) } ?: with(density) { val x = maxWidth.toPx() / 2; val y = (top + height / 2).toPx(); val r = height.toPx() * .38f; android.graphics.RectF(x - r, y - r, x + r, y + r) }
        val closedRound = height / 2 * (k.round / 100f); val openRound = k.openRound.dp
        // Three numbers move everything, and the content follows them. So the capsule is never an empty box, and it can turn around at any moment.
        // On the way in they spring. On the way out they only settle, or the capsule would bounce smaller than itself and uncover the camera.
        val calm = m.slowEffectsSpec<Float>(); val lively = m.defaultSpatialSpec<Float>()
        @Composable fun part(on: Boolean, name: String) = animateFloatAsState(if (on) 1f else 0f, if (on) lively else calm, .0005f, name)
        /** 0 the camera hole, 1 the capsule */ val there = part(here, "there")
        /** 0 closed, 1 open: how wide */ val broad = part(wideOpen, "broad")
        /** 0 closed, 1 open: how tall */ val deep = part(tallOpen, "deep")
        /** How far a finger has pushed it up, 0 to 1. */ val pull = remember { Animatable(0f) }; val hand = rememberCoroutineScope()
        fun push(y: Float) { hand.launch { pull.snapTo((-y / with(density) { 90.dp.toPx() }).coerceIn(0f, 1f)) } }
        fun let() { hand.launch { pull.animateTo(0f, calm) } }
        val still by remember { derivedStateOf { deep.value < .1f } }
        val pillNow = animateDpAsState(pill, m.defaultSpatialSpec(), label = "pill"); val bodyNow = animateDpAsState(body, if (still) snap() else m.defaultSpatialSpec(), label = "body")
        val hole = with(density) { eye.width().toDp() }; val holeTop = with(density) { eye.top.toDp() }; val grows = k.arrives == "grow"
        fun size() = if (grows) there.value * (1f - .5f * pull.value * (1f - deep.value.coerceIn(0f, 1f))) else 1f
        fun tall() = deep.value * (1f - .4f * pull.value)
        fun wideNow() = lerp(hole, lerp(pillNow.value, wide, broad.value), size()).coerceIn(0.dp, maxWidth)
        fun highNow() = lerp(hole, height + bodyNow.value * tall(), size().coerceAtMost(1f)).coerceAtLeast(0.dp)
        fun topNow() = lerp(holeTop, top, size().coerceAtMost(1f))
        fun sideNow() = k.dx.dp * ((1f - broad.value) * size())
        fun roundNow() = lerp(hole / 2, lerp(closedRound, openRound, tall().coerceIn(0f, 1f)), size().coerceIn(0f, 1f)).coerceAtLeast(4.dp)
        // The camera is black too, so the last bit of the shape can melt into it.
        fun seen() = if (grows) (there.value * 8f).coerceIn(0f, 1f) else if (k.arrives == "drop") 1f else there.value.coerceIn(0f, 1f)
        fun fallen() = if (k.arrives == "drop") (there.value - 1f).coerceAtMost(.15f) - .5f * pull.value * (1f - deep.value.coerceIn(0f, 1f)) else if (grows) 0f else -.5f * pull.value * (1f - deep.value.coerceIn(0f, 1f))
        fun inside() = if (grows) ((size() - .55f) / .35f).coerceIn(0f, 1f) else 1f
        val lineIn by remember { derivedStateOf { deep.value < .5f && there.value > .2f } }; val cardIn by remember { derivedStateOf { deep.value > .002f } }
        var down by remember { mutableStateOf(false) }
        val press = animateFloatAsState(if (down) .94f else 1f, m.fastSpatialSpec(), label = "press")
        val back = animateColorAsState(Color(k.backColor(ctx, show.song)).copy(alpha = k.alpha / 100f), m.slowEffectsSpec(), label = "back")
        val part = if (k.lineRuns && !open) running(item) else null
        val say = item?.let { i -> when (i) { is SongItem -> "${i.s.title}, ${i.s.artist}"; is NoteItem -> "${i.name}, ${i.text}"; else -> if (i.short == i.name) i.name else "${i.name}, ${i.short}" } }.orEmpty() + if (show.dots && item !is DotsItem) ", " + DotsItem(show.cam, show.mic).name.lowercase() else ""
        // Opening, closing and pressing ask for the full screen speed. The bars inside ask for less.
        Box(Modifier.align(Alignment.TopCenter).offset { IntOffset(sideNow().roundToPx(), topNow().roundToPx()) }.preferredFrameRate(FrameRateCategory.High).graphicsLayer { scaleX = press.value; scaleY = press.value; alpha = seen(); translationY = fallen() * (height + top).toPx(); shape = RoundedCornerShape(roundNow()); clip = true }
            .layout { m, _ -> val it = m.measure(Constraints.fixed(wideNow().roundToPx(), highNow().roundToPx())); layout(it.width, it.height) { it.place(0, 0) } }
            .drawBehind { drawRect(back.value) }
            .cameraLight(k, if (k.haloColor != 0) Color(k.haloColor) else c.primary, eye, { with(density) { (maxWidth.toPx() - wideNow().toPx()) / 2 + sideNow().toPx() } }, { with(density) { topNow().toPx() } }, show.song?.playing == true && Sound.live, cam != null)
            .drawWithContent { drawContent(); capLine(k, roundNow().toPx(), part?.invoke(), c.primary) }
            .touchLight(k, if (k.lightColor != 0) Color(k.lightColor) else Color.White) { with(density) { roundNow().toPx() } }
            .pointerInput(open) { if (open) cardTouch(height, ::push, ::let) { now.close() } else pillTouch(k, { down = it }, ::push, ::let) { key ->
                if (key == "up") now.away() else now.act(k.act(key)); if (key != "down") Buzz.play(ctx, k.buzz) } }) {
            if (open && k.effect != "none") CapEffect(k.effect, c.primary, Modifier.matchParentSize())
            if (lineIn) Box(Modifier.align(Alignment.TopCenter).graphicsLayer { val a = (1f - tall() / .4f).coerceIn(0f, 1f) * inside(); alpha = a; scaleX = .8f + .2f * a; scaleY = scaleX; transformOrigin = TransformOrigin(.5f, .5f) }) {
                // The sides ride along with the edges, so nothing is cut off on the way.
                Row(Modifier.layout { m, _ -> val at = m.measure(Constraints.fixed(minOf(wideNow(), pillNow.value).coerceAtLeast(height).roundToPx(), height.roundToPx())); layout(at.width, at.height) { at.place(0, 0) } }.padding(horizontal = 6.dp).clearAndSetSemantics { contentDescription = say; onClick("Open") { now.act("cap:open"); true } }, Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    // Very large text would run into the camera, so the small line grows less than the open card does.
                    CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale.coerceAtMost(1.25f))) {
                        if (item != null) Closed(show, item, k, height - 10.dp, if (item.kind == "note" || item.kind == "moment") pill - height - 20.dp else (pill - 50.dp) / 2) }
                }
            }
            if (cardIn) Box(Modifier.align(Alignment.TopCenter).padding(top = height).graphicsLayer { val t = tall().coerceIn(0f, 1.1f); alpha = ((t - .3f) / .5f).coerceIn(0f, 1f) * inside(); scaleX = (wideNow() / wide).coerceIn(.3f, 1.05f); scaleY = scaleX; transformOrigin = TransformOrigin(.5f, 0f) }) {
                // Measured at its natural size, so large text makes the card taller instead of cutting it off.
                Column(Modifier.requiredWidth(wide).wrapContentHeight(Alignment.Top, true).onSizeChanged { body = with(density) { it.height.toDp() } }.padding(20.dp, 4.dp, 20.dp, 20.dp), Arrangement.spacedBy(16.dp)) { Opened(show, k, hands) }
            }
        }
        // Other things that are happening wait beside the capsule.
        val rest = if (open || !here) emptyList() else show.items.drop(1).filter { it.kind !in Show.passing }.take(k.circles)
        for (i in 0..1) AnimatedVisibility(i < rest.size, Modifier.align(Alignment.TopCenter).offset { IntOffset((sideNow() + wideNow() / 2 + height / 2 + 6.dp + (height + 6.dp) * i).roundToPx(), 0) }.padding(top = top), enter = fadeIn(m.defaultEffectsSpec()) + scaleIn(m.fastSpatialSpec(), .3f), exit = fadeOut(m.fastEffectsSpec()) + scaleOut(m.fastSpatialSpec(), .3f)) {
            var last by remember { mutableStateOf(rest.getOrNull(i)) }; rest.getOrNull(i)?.let { last = it }
            last?.let { o -> Box(Modifier.size(height).clip(CircleShape).drawBehind { drawRect(back.value) }.clickable { now.pick(o) }.semantics { contentDescription = "${o.name}, ${o.short}" }, Alignment.Center) { Face(o, k, height - 12.dp); Ring(o, height - 4.dp) } }
        }
    }
}

/** Keeps the outline moving with a song or timer. Read only while drawing. */
@Composable private fun running(i: Item?): (() -> Float?) {
    val at = remember(i?.id) { mutableStateOf(i?.part()) }
    LaunchedEffect(i) { while (true) { at.value = i?.part(); if (i !is SongItem && i !is TimerItem) break; delay(500) } }
    return { at.value }
}

private suspend fun PointerInputScope.cardTouch(top: Dp, push: (Float) -> Unit, let: () -> Unit, close: () -> Unit) { val far = 18.dp.toPx(); awaitEachGesture {
    // A row or button may have the first touch, but a swipe up closes the card from anywhere.
    val first = awaitFirstDown(false); val free = !first.isConsumed; var y = 0f; var up = false; var taken = false; var moved = false
    try { while (!up) { val e = awaitPointerEvent(); val c = e.changes.first(); y = c.position.y - first.position.y; if (c.isConsumed) break; up = e.changes.none { it.pressed }
        // Android can take the touch over halfway. That arrives as a used-up release, and must not count as a tap.
        taken = up && c.isConsumed
        if (!up && y < -viewConfiguration.touchSlop) moved = true
        // Taking the move also tells the row underneath that this is no tap.
        if (moved && !up) { push(y + viewConfiguration.touchSlop); c.consume() }
        // Ours now, or the tap would also count as one next to the card and open it again.
        if (up) c.consume() } } finally { if (moved) let() }
    if (up && !taken && (y < -far || (free && !moved && y <= far && first.position.y < top.toPx()))) close()
} }

/** Tells a tap, double tap, hold and the four swipes apart. Only waits for a second tap when double tap does something. */
private suspend fun PointerInputScope.pillTouch(k: CapLook, down: (Boolean) -> Unit, push: (Float) -> Unit, let: () -> Unit, did: (String) -> Unit) = awaitEachGesture {
    val a = awaitFirstDown(); down(true); var x = 0f; var y = 0f; val slop = viewConfiguration.touchSlop
    /** 0 let go, 1 moved, 2 taken over by Android */
    suspend fun AwaitPointerEventScope.watch(): Int { while (true) { val e = awaitPointerEvent(); val c = e.changes.first(); x = c.position.x - a.position.x; y = c.position.y - a.position.y; if (e.changes.none { it.pressed }) return if (c.isConsumed) 2 else 0; if (abs(x) > slop || abs(y) > slop) return 1 } }
    val r = if (k.hold == "none") watch() else withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { watch() }
    if (r == 0) { down(false)
        if (k.twice == "none") { did("tap"); return@awaitEachGesture }
        val again = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) { awaitFirstDown() }
        did(if (again == null) "tap" else "twice"); return@awaitEachGesture }
    if (r == 2) { down(false); return@awaitEachGesture }
    if (r == null) { did("hold"); down(false); while (awaitPointerEvent().changes.any { it.pressed }) Unit; return@awaitEachGesture }
    if (y > slop && y > abs(x)) { down(false); did("down"); while (awaitPointerEvent().changes.any { it.pressed }) Unit; return@awaitEachGesture }
    var lost = false
    // It follows the finger on the way up, so you feel it leave.
    try { while (true) { val e = awaitPointerEvent(); val c = e.changes.first(); x = c.position.x - a.position.x; y = c.position.y - a.position.y; if (e.changes.none { it.pressed }) { lost = c.isConsumed; break }; push(if (-y > abs(x)) y + slop else 0f) } } finally { let() }
    down(false); val far = 18.dp.toPx()
    if (!lost) when { y < -far && -y > abs(x) -> did("up"); x < -far && k.left != "none" -> did("left"); x > far && k.right != "none" -> did("right") }
}

/** Left and right of the camera. */
@Composable private fun Closed(show: Show, i: Item, k: CapLook, size: Dp, room: Dp) {
    val c = MaterialTheme.colorScheme; val short = i.kind in Show.passing
    val l = if (short) "auto" else k.leftIs; val r = if (short) "auto" else k.rightIs
    Pop(i.kind + if (i is SongItem) i.id else "") { Box {
        Side(if (l == "auto") "icon" else l, i, k, size, room)
        // A small dot joins whatever else is showing.
        if (show.dots && i !is DotsItem) Box(Modifier.align(Alignment.TopEnd).size(Displays.get(LocalContext.current).dotSize.dp).border(1.5.dp, Color.Black, CircleShape).padding(1.dp).background(Color(Displays.get(LocalContext.current).run { if (show.cam) camColor else micColor }), CircleShape))
    } }
    Pop(if (i is SongItem) "song" else i.id) { Box(Modifier.padding(end = 6.dp)) { Side(if (r != "auto") r else if (i is SongItem) "bars" else "text", i, k, size, room) } }
}
val SideKinds = listOf("auto" to "Automatic", "icon" to "Picture", "bars" to "Music bars", "text" to "Main text", "name" to "Name", "ring" to "Progress ring", "clock" to "Clock", "battery" to "Battery", "none" to "Nothing")
@Composable private fun Side(what: String, i: Item, k: CapLook, size: Dp, room: Dp) { val c = MaterialTheme.colorScheme; val amber = i is PowerItem
    val tint = if (i.color != 0) Color(i.color).let { if (bright(i.color)) it else lerp(it, Color.White, .45f) } else if (amber) Amber else c.primary
    @Composable fun Say(t: String) = Text(t, Modifier.widthIn(max = room), tint, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
    when (what) {
        "none" -> Spacer(Modifier.size(size)); "icon" -> Face(i, k, size)
        "bars" -> if (i is SongItem) Bars(i.s.playing, i.id != Example.first?.id && Sound.live, k, if (k.barColor != 0) Color(k.barColor) else c.primary, Modifier.size((5 * k.bars).dp.coerceAtMost(40.dp), 18.dp)) else Side("text", i, k, size, room)
        "ring" -> Box(Modifier.size(size), Alignment.Center) { Ring(i, size); LineIcon(i.icon, size * .5f) }
        "name" -> Say(i.name)
        "clock" -> { var t by remember { mutableStateOf("") }; val x = LocalContext.current; LaunchedEffect(Unit) { while (true) { t = android.text.format.DateFormat.getTimeFormat(x).format(java.util.Date()); delay(60_000 - System.currentTimeMillis() % 60_000 + 20) } }; Say(t) }
        "battery" -> { val x = LocalContext.current; var t by remember { mutableStateOf("") }; LaunchedEffect(Unit) { while (true) { t = "${x.getSystemService(android.os.BatteryManager::class.java).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)}%"; delay(60_000) } }; Say(t) }
        else -> when (i) { is TimerItem -> Say(ticking(i.t)); is SongItem -> Say(i.name); is NetItem -> Say(i.short)
            is NoteItem -> { var t by remember(i) { mutableStateOf(i.short) }; if (i.since != null) LaunchedEffect(i) { while (true) { t = i.short; delay(1000) } }; Say(t) }; else -> Say(i.short) }
    } }
/** The picture or icon of something. */
@Composable private fun Face(i: Item, k: CapLook, size: Dp) { val c = MaterialTheme.colorScheme; val p = i.picture
    if (i is SongItem) Cover(i.s, size, k) else if (p != null) Image(p, null, Modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)
    else { val own = i.color != 0; val b = if (i is PowerItem) Amber else if (own) Color(i.color) else c.primary; Blob(MaterialShapes.Cookie7Sided, size, b, if (i is PowerItem) OnAmber else if (own) (if (bright(i.color)) Color(0xFF10211D) else Color.White) else c.onPrimary) { LineIcon(i.icon, size * .6f) } } }
@Composable private fun Ring(i: Item, size: Dp) { val at = running(i); val c = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(size)) { val p = at() ?: return@Canvas; val o = 2.5.dp.toPx(); val s = Size(this.size.width - o, this.size.height - o); drawArc(c.copy(alpha = .25f), 0f, 360f, false, Offset(o / 2, o / 2), s, style = Stroke(o)); drawArc(c, -90f, 360f * p, false, Offset(o / 2, o / 2), s, style = Stroke(o, cap = StrokeCap.Round)) } }

/** Something new springs in instead of appearing. */
@Composable private fun Pop(key: String, content: @Composable () -> Unit) {
    val a = remember { Animatable(1f) }
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(key) { if (first) first = false else { a.snapTo(.4f); a.animateTo(1f, spec) } }
    Box(Modifier.graphicsLayer { scaleX = a.value; scaleY = a.value }) { content() }
}

val CoverShapes = listOf("cookie" to "Cookie", "circle" to "Circle", "square" to "Square", "flower" to "Flower")
@Composable private fun Cover(s: Song, size: Dp, k: CapLook) {
    val c = MaterialTheme.colorScheme; val shape = when (k.cover) { "circle" -> MaterialShapes.Circle; "square" -> MaterialShapes.Square; "flower" -> MaterialShapes.Clover8Leaf; else -> MaterialShapes.Cookie9Sided }
    val turn = remember { mutableFloatStateOf(0f) }
    if (k.spin && s.playing && android.animation.ValueAnimator.areAnimatorsEnabled()) LaunchedEffect(Unit) { var last = withFrameNanos { it }; while (true) withFrameNanos { turn.floatValue = (turn.floatValue + (it - last) / 1e9f * 30) % 360; last = it } }
    Box(Modifier.preferredFrameRate(60f).graphicsLayer { rotationZ = turn.floatValue }) {
        if (s.art != null) Image(s.art, null, Modifier.size(size).clip(shape.toShape()), contentScale = ContentScale.Crop) else Blob(shape, size, c.primaryContainer, c.onPrimaryContainer) { LineIcon(Icons.note, size * .55f) } }
}

/** Redraws once a second, right when the number changes. */
@Composable private fun ticking(t: Timing): String {
    var text by remember(t) { mutableStateOf(t.text()) }
    if (t.zero != null) LaunchedEffect(t) { while (true) { text = t.text(); val into = t.left() % 1000; delay((if (t.up) 1000 - into else into).coerceIn(20, 1000)) } }
    return text
}

/** Bars that follow the real sound while the helper runs, and otherwise move with a gentle wave. They run for hours, so they ask for 60 Hz and not 120, and less while Battery Saver is on. */
@Composable fun Bars(playing: Boolean, real: Boolean, k: CapLook, color: Color, modifier: Modifier) {
    val now = remember { mutableFloatStateOf(0f) }; val power = LocalContext.current.getSystemService(android.os.PowerManager::class.java)
    val moves = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }
    val at = remember { FloatArray(4) }; val heard by rememberUpdatedState(real)
    if (playing && moves) LaunchedEffect(Unit) { var last = 0L; while (true) { withFrameNanos { if (last != 0L) now.floatValue += ((it - last) / 1e9f).coerceAtMost(.1f); last = it; if (heard) for (i in 0..3) { val to = Sound.level(i); at[i] += (to - at[i]) * if (to > at[i]) .55f else .2f } }; if (power.isPowerSaveMode) delay(70) } }
    val live = animateFloatAsState(if (playing) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "bars")
    Canvas(modifier.preferredFrameRate(60f)) {
        val n = k.bars; val gap = 2.5.dp.toPx(); val w = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f); val a = now.floatValue * 2 * PI
        // Bass on the left, highs on the right. More bars fill in between the four parts we hear.
        fun level(i: Int): Float { if (heard && moves) { val p = i * 3f / (n - 1).coerceAtLeast(1); val lo = p.toInt().coerceAtMost(3); val v = at[lo] + (at[(lo + 1).coerceAtMost(3)] - at[lo]) * (p - lo); return (.16f + .84f * v * k.react / 100f).coerceIn(.16f, 1f) }
            return (.55 + .28 * sin(a * (.9 + i * .23) + i * 1.7) + .17 * sin(a * 1.9 + i * 2.6)).toFloat().coerceIn(.2f, 1f) }
        when (k.barStyle) {
            "line" -> { val p = Path(); var last = size.height / 2; val mid = size.height / 2; repeat(n + 2) { j -> val x = size.width * j / (n + 1); val y = if (j == 0 || j == n + 1) mid else mid + (if (j % 2 == 0) 1 else -1) * mid * .9f * level(j - 1) * live.value; if (j == 0) p.moveTo(x, y) else { val px = size.width * (j - 1) / (n + 1); val mx = (px + x) / 2; p.cubicTo(mx, last, mx, y, x, y) }; last = y }; drawPath(p, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)) }
            "dots" -> repeat(n) { i -> val r = w / 2 * (.45f + .75f * level(i) * live.value); drawCircle(color, r, Offset(i * (w + gap) + w / 2, size.height / 2)) }
            "floor" -> repeat(n) { i -> val h = (w + (size.height * level(i) - w) * live.value).coerceAtLeast(w); drawRoundRect(color, Offset(i * (w + gap), size.height - h), Size(w, h), CornerRadius(w / 3)) }
            else -> repeat(n) { i -> val h = (w + (size.height * level(i) - w) * live.value).coerceAtLeast(w); drawRoundRect(color, Offset(i * (w + gap), (size.height - h) / 2), Size(w, h), CornerRadius(w / 2)) }
        }
    }
}
val BarStyles = listOf("bars" to "Bars", "floor" to "Rising", "dots" to "Dots", "line" to "Line")

@Composable fun SongRow(s: Song, touch: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val from = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.pointerInput(s.id) { detectTapGestures { s.control?.sessionActivity?.go(from); touch() } }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Pop(s.id) { Cover(s, 64.dp, CapLook.get(from)) }
            Column(Modifier.weight(1f)) {
                Text(s.title, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                if (s.artist.isNotEmpty()) Text(s.artist, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (s.length > 0) {
            var at by remember(s.id) { mutableFloatStateOf(s.progress() ?: 0f) }
            LaunchedEffect(s) { while (true) { at = s.progress() ?: 0f; delay(500) } }
            val wave by animateFloatAsState(if (s.playing) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "wave")
            LinearWavyProgressIndicator({ at }, Modifier.fillMaxWidth().clearAndSetSemantics {}, color = c.primary, trackColor = c.surfaceContainerHigh, amplitude = { wave.coerceIn(0f, 1f) })
        }
        if (s.control != null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            val t = s.control.transportControls
            Key(Icons.previous, "Previous", 1f, false, touch) { t.skipToPrevious() }
            Key(if (s.playing) Icons.pause else Icons.play, if (s.playing) "Pause" else "Play", 1.6f, true, touch, s.playing) { if (s.playing) t.pause() else t.play() }
            Key(Icons.following, "Next", 1f, false, touch) { t.skipToNext() }
        }
    }
}

/** A control that widens and squares its corners while pressed. */
@Composable fun RowScope.Key(icon: ImageVector, name: String, weight: Float, strong: Boolean, touch: () -> Unit, square: Boolean = false, act: () -> Unit) {
    val m = MaterialTheme.motionScheme; val c = MaterialTheme.colorScheme; val buzz = LocalHapticFeedback.current
    val src = remember { MutableInteractionSource() }; val pressed by src.collectIsPressedAsState()
    val w by animateFloatAsState(if (pressed) weight * 1.35f else weight, m.fastSpatialSpec(), label = "width")
    val r by animateDpAsState(if (pressed) 12.dp else if (square) 18.dp else 28.dp, m.fastSpatialSpec(), label = "corner")
    Surface({ buzz.performHapticFeedback(HapticFeedbackType.Confirm); touch(); runCatching(act) }, Modifier.weight(w.coerceAtLeast(.4f)).height(56.dp).semantics { contentDescription = name; role = Role.Button }, shape = RoundedCornerShape(r.coerceAtLeast(0.dp)),
        color = if (strong) c.primary else c.secondaryContainer, contentColor = if (strong) c.onPrimary else c.onSecondaryContainer, interactionSource = src) {
        Box(contentAlignment = Alignment.Center) { AnimatedContent(icon, transitionSpec = { scaleIn(m.fastSpatialSpec(), .5f) + fadeIn(m.fastEffectsSpec()) togetherWith fadeOut(m.fastEffectsSpec()) }, label = "icon") { LineIcon(it, 26.dp) } }
    }
}

@Composable fun TimerRow(t: Timing, touch: () -> Unit) {
    val c = MaterialTheme.colorScheme; val from = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.pointerInput(t.id) { detectTapGestures { t.open?.go(from); touch() } }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Blob(MaterialShapes.Cookie7Sided, 56.dp, c.primaryContainer, c.onPrimaryContainer) { LineIcon(Icons.timer, 28.dp) }
            Column(Modifier.weight(1f)) {
                Text(ticking(t), color = if (t.zero == null) c.onSurfaceVariant else c.onSurface, style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"))
                Text(listOf(if (t.up) "Stopwatch" else "Timer", if (t.zero == null) "paused" else "", t.label.takeIf { it.isNotEmpty() && !it.equals("timer", true) && !it.equals("stopwatch", true) }.orEmpty()).filter { it.isNotEmpty() }.joinToString(", "),
                    color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (t.actions.isNotEmpty()) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            t.actions.take(3).forEach { (name, go) -> FilledTonalButton({ touch(); go.go(from, t.id.contains("clock")) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(8.dp)) { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        }
    }
}

@Composable fun PowerRow(p: Power) {
    val c = MaterialTheme.colorScheme
    val fill by animateFloatAsState(p.percent / 100f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "charge")
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Blob(MaterialShapes.Cookie7Sided, 56.dp, Amber, OnAmber) { LineIcon(Icons.bolt, 28.dp) }
            Column {
                Text("${p.percent}%", color = c.onSurface, style = MaterialTheme.typography.headlineMedium)
                Text(p.minutes?.let { "Full in about ${if (it >= 60) "${it / 60} h ${it % 60} min" else "$it min"}" } ?: "Charging", color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        LinearWavyProgressIndicator({ fill.coerceIn(0f, 1f) }, Modifier.fillMaxWidth().clearAndSetSemantics {}, color = Amber, trackColor = c.surfaceContainerHigh)
    }
}

/** While the phone is locked, only a [safe] button that opens nothing works without unlocking first. */
fun PendingIntent.go(c: android.content.Context, safe: Boolean = false) {
    if (!(safe && !isActivity) && Locked.now(c)) return Locked.ask(c, "a button") { go(c, true) }
    runCatching { send(c, 0, null, null, null, null, ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()) }.onFailure { Link.log("capsule cannot open: $it") }
}
