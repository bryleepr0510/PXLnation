@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import kotlinx.coroutines.launch
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.graphics.TransformOrigin
import android.app.ActivityOptions
import android.app.PendingIntent
import android.os.SystemClock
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
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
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

/** Everything the capsule shows at one moment, most important first. [own] is whether your own cards may show too. Never while the phone is locked. */
/** [second] is what splits off into its own pill, and [roomy] whether the status icons make room for it. Otherwise it is a small circle. */
class Show(val items: List<Item>, val cam: Boolean = false, val mic: Boolean = false, val own: Boolean = true, val second: Item? = null, val roomy: Boolean = true) {
    val first get() = items.firstOrNull()
    val dots get() = cam || mic
    var locked = false
    /** Whether your apps come last. */ var dock = false
    val empty get() = items.isEmpty()
    /** What a swipe up sends away. Short pop-ups don't count, so they never bring back what you sent away. */
    val id get() = items.filter { it.kind !in passing }.joinToString("\n") { if (it.kind == "net") "net" else it.id }
    val song get() = items.firstNotNullOfOrNull { (it as? SongItem)?.s }
    /** Its call is over. */ var ending = false
    /** What the light at the camera does for a call. It only knows that there is one, never how it sounds. */
    val pulse get() = items.firstNotNullOfOrNull { (it as? NoteItem)?.takeIf { n -> n.kind == "call" } }.let { if (it == null) Pulse.None else if (ending) Pulse.End else if (it.since != null) Pulse.Talk else if (it.takes != null) Pulse.Ring else Pulse.None }
    companion object { val passing = setOf("power", "moment", "volume", "note") }
}
/** Worth a pill of its own while something else is going on. You choose which kinds. */
private fun Item.matters(k: CapLook) = (if (this is NoteItem && live) "live" else kind) in k.splits.split(',')
/** Numbers things in the order they turned up. The next song or a new second on a timer isn't something new, and neither is what was gone for a moment while Android reconnected. */
object Order { private val seen = HashMap<String, Int>(); private val gone = HashMap<String, Long>(); private var n = 0
    private fun name(i: Item) = if (i.kind == "music") "music" else i.id
    /** Music counts as the oldest of those that turn up together. */
    fun note(all: List<Item>) { val t = android.os.SystemClock.elapsedRealtime(); val now = all.sortedBy { it.kind != "music" }.map(::name).toSet()
        seen.keys.filter { it !in now }.forEach { gone.getOrPut(it) { t } }; seen.keys.removeAll { it in gone && t - gone.getValue(it) > 5_000 }; gone.keys.removeAll { it !in seen || it in now }
        now.forEach { seen.getOrPut(it) { ++n } } }
    fun of(i: Item) = seen[name(i)] ?: 0 }
/** Decides who gets the capsule and who splits off. Music keeps the capsule unless you want the newest there, and a call always takes it over. [held] is one you picked yourself. */
fun arrange(all: List<Item>, k: CapLook, cam: Boolean = false, mic: Boolean = false, own: Boolean = true, roomy: Boolean = true, held: String? = null): Show {
    val quiet = setOf("dots", "card", "net", "torch"); val real = all.filter { it.kind !in Show.passing && it.kind !in quiet }
    if (k.split == "never" || real.size < 2) return Show(all, cam, mic, own)
    val lead = real.firstOrNull { it.id == held } ?: real.firstOrNull { it.kind == "call" } ?: (if (k.stays) null else real.filter { it.matters(k) || it.kind == "music" }.maxByOrNull(Order::of)) ?: real.firstOrNull { it.kind == "music" } ?: real.first(); val rest = real - lead
    val second = rest.filter { it.matters(k) }.let { l -> if (k.stays) l.firstOrNull() else l.maxByOrNull(Order::of) } ?: if (k.split == "always") rest.first() else if (lead.matters(k)) rest.firstOrNull { it.kind == "music" } else null
    if (second == null) return Show(all, cam, mic, own)
    val short = all.filter { it.kind in Show.passing }; return Show(short + lead + second + (all - short.toSet() - lead - second), cam, mic, own, second, roomy)
}
/** Shown by "Try it" and in the preview. */
val Example = Show(listOf(SongItem(Song("example", "Your capsule", "Tap me to open and close", null, true, 110_000, 200_000, 0f, 0, null))))

/** The room around the capsule for the bounce. */
const val AIR = 14f
/** The widest closed capsule with these options, in dp. */
fun widest(k: CapLook) = MOST * k.wide / 100f
private const val MOST = 256
/** The most lines a message gets below the camera. */ private const val LINES = 5
/** The picture's share of the capsule's height. */ private const val FACE = .62f

/** What the capsule can ask its window to do. */
class Hands(val act: (String) -> Unit, val close: () -> Unit, val away: () -> Unit, val touch: () -> Unit, val pick: (Item) -> Unit = {}, val typing: (Boolean) -> Unit = {}, /** Opens only this one. */ val single: (Item) -> Unit = pick)

/** The capsule: a circle around the camera that stretches into a pill, then into a card. */
@Composable fun Island(show: Show, k: CapLook, shown: Boolean, open: Boolean, top: Dp, height: Dp, hands: Hands, cam: android.graphics.RectF? = null, /** Off in a preview. */ real: Boolean = false, soft: SoftBlur? = null, /** Already out, so it doesn't grow out of the camera again. */ out0: Boolean = false) {
    val m = MaterialTheme.motionScheme; val ctx = LocalContext.current; val density = LocalDensity.current; val c = MaterialTheme.colorScheme
    // Starts as the camera hole, so it seems to grow out of it.
    var born by remember { mutableStateOf(out0) }
    LaunchedEffect(Unit) { born = true }
    val here = born && shown; val now by rememberUpdatedState(hands); val item = show.first
    // One direction may lead the other while it opens.
    var wideOpen by remember { mutableStateOf(open) }; var tallOpen by remember { mutableStateOf(open) }
    LaunchedEffect(open, here) { val on = open && here; when { on && k.opens == "side" -> { wideOpen = true; delay(110); tallOpen = true }; on && k.opens == "down" -> { tallOpen = true; delay(110); wideOpen = true }; else -> { wideOpen = on; tallOpen = on } } }
    var body by remember { mutableStateOf(200.dp) }
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(open) { if (open) detectTapGestures { now.close() } }) {
        val wide by animateDpAsState(minOf(maxWidth - 24.dp, 400.dp * (k.openWide / 100f)), m.defaultSpatialSpec(), label = "openWide")
        // The capsule is as wide as what it says, with the camera in the middle. Words that don't fit beside the camera get an area of their own below it.
        val says = item?.takeIf { it.kind == "note" || it.kind == "moment" }?.name?.let { if (' ' in it) it else it.replace(Regex("([@/_])"), "$1\u200B") }; /* An address breaks at a sign, not inside a word. */ val row = k.notesLay == "row"; val lens = cam?.let { with(density) { it.width().toDp() } } ?: (height * .66f)
        val small = androidx.compose.ui.unit.Density(density.density, density.fontScale.coerceAtMost(1.25f)); val measure = androidx.compose.ui.text.rememberTextMeasurer(); val plain = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, lineHeight = 19.sp)
        fun wideOf(t: String, s: androidx.compose.ui.text.TextStyle) = with(small) { measure.measure(t, s, maxLines = 1, softWrap = false, density = small).size.width.toDp() + 1.dp }
        val from = (item as? NoteItem)?.app.orEmpty().takeIf { it != item?.name }.orEmpty(); val scale = k.wide / 100f
        // A clock gets another digit now and then.
        val counted by produceState(item?.let(::shape).orEmpty(), item) { value = item?.let(::shape).orEmpty(); if (item is TimerItem || (item as? NoteItem)?.since != null) while (true) { delay(1000); value = shape(item) } }
        // Without the helper nothing can step aside, so a message stays between the icons on both sides and grows down instead.
        val hub = remember { Capsule.get(ctx) }; val clear = if (!real || hub.makesRoom) maxWidth else with(density) { ((maxWidth / 2 + k.dx.dp).toPx() - hub.iconsEnd(ctx)).toDp() * 2 }.coerceIn(139.dp, 156.dp)
        val fit = remember(clear, item, counted, small, plain, row, lens, height, maxWidth, scale, k.left, k.right, k.leftIs, k.rightIs, k.bars) {
            val most = minOf(MOST.dp * scale, maxWidth); val face = height * FACE
            if (item == null) Fit(minOf(120.dp * scale, most), 0.dp, plain, 0.dp) else {
                val brief = item.kind in Show.passing || says != null
                fun side(what: String): Dp = when (what) { "none", "icon", "ring" -> face; "bars" -> if (item is SongItem) (5 * k.bars).dp.coerceAtMost(40.dp) else wideOf(counted, plain); "name" -> wideOf(item.name, plain); "clock" -> wideOf("00:00 AM", plain); "battery" -> wideOf("100%", plain); else -> wideOf(if (item is SongItem) item.name else counted, plain) }
                val a = side(if (brief || k.leftIs == "auto") "icon" else k.leftIs); val b = side(if (brief || k.rightIs == "auto") (if (item is SongItem) "bars" else "text") else k.rightIs)
                val snug = (lens / 2 + 12.dp + maxOf(a + 8.dp, b + 14.dp)) * 2
                if (says == null || snug <= 176.dp) Fit(minOf(maxOf(snug, 139.dp) * scale, most), 0.dp, plain, b) else {
                    val most = minOf(most, clear); val edge = 16.dp; val beside = if (row) BADGE + 12.dp else 0.dp; val room = most - edge * 2 - beside - 2.dp // A hair less than there is, so rounding never costs a word.
                    // One line if it can be, a little smaller if that helps. Longer words get more lines and then smaller letters, and only what is still too long ends in dots.
                    fun laid(t: androidx.compose.ui.text.TextStyle, lines: Int, wide: Dp = room) = with(small) { measure.measure(says, t, maxLines = lines, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = wide.roundToPx().coerceAtLeast(1)), density = small) }
                    val single = (listOf(15f, 14f) + if (' ' in says) emptyList() else listOf(13f, 12f)).map { plain.copy(fontSize = it.sp) }.firstOrNull { wideOf(says, it) <= room }
                    val style = single ?: listOf(Triple(15f, 19f, 2), Triple(14f, 18f, 3), Triple(13f, 17f, LINES)).map { (size, line, n) -> plain.copy(fontSize = size.sp, lineHeight = line.sp) to n }.let { l -> l.firstOrNull { (t, n) -> laid(t, LINES + 1).lineCount <= n } ?: l.last() }.first
                    val lines = laid(style, LINES + 1).lineCount
                    // As narrow as it gets without another line, so the lines end up about equally long and no word is left alone.
                    var wide = room; if (single == null && lines <= LINES) { var lo = room * .5f; repeat(6) { val mid = (lo + wide) / 2; if (laid(style, LINES + 1, mid).lineCount <= lines) wide = mid else lo = mid } }
                    val at = laid(style, LINES, wide).size
                    val w = with(small) { at.width.toDp() } + 1.dp; val head = if (from.isEmpty()) 0.dp else with(small) { 16.sp.toDp() } + 2.dp; val tall = with(small) { at.height.toDp() } + head
                    Fit((w + beside + edge * 2).coerceIn(minOf(176.dp, most), most), AREA + maxOf(tall, if (row) BADGE else 0.dp) + 12.dp, style, w) } } }
        val low = fit.low; val pill = fit.pill
        /** How much a word beside the camera needs the light dimmed behind it. Music has bars there, so it keeps all of it. */
        val besideWord = animateFloatAsState(if (low > 0.dp || item == null || item is SongItem) 0f else 1f, m.defaultEffectsSpec(), label = "besideWord"); val wordWide = animateDpAsState(fit.words, m.defaultSpatialSpec(), label = "wordWide")
        val span = with(density) { val mid = (maxWidth / 2 + k.dx.dp).roundToPx(); val half = pill.roundToPx() / 2; if (here) (mid - half)..(mid + half) else 0..0 }
        val cap = remember { Capsule.get(ctx) }; LaunchedEffect(span) { cap.span = span }; DisposableEffect(Unit) { onDispose { cap.span = 0..0 } }
        // Without a camera in the middle, such as in the preview, an imagined one of the usual size takes its place.
        val eye = cam?.let { val mid = with(density) { maxWidth.toPx() / 2 }; android.graphics.RectF(it.left + mid, it.top, it.right + mid, it.bottom) } ?: with(density) { val x = maxWidth.toPx() / 2; val y = (top + height / 2).toPx(); val r = height.toPx() * .33f; android.graphics.RectF(x - r, y - r, x + r, y + r) }
        // A changed option glides too. The place left or right only does in the preview, because the real window moves at once.
        val full = maxWidth
        val roundTo = animateFloatAsState(k.round / 100f, m.defaultEffectsSpec(), label = "round"); val openRoundTo = animateDpAsState(k.openRound.dp, m.defaultEffectsSpec(), label = "openRound"); val aside = animateDpAsState(k.dx.dp, if (real) snap() else m.defaultSpatialSpec(), label = "aside")
        val lineWide = animateFloatAsState(k.line.toFloat(), m.defaultEffectsSpec(), label = "line"); val lineInk = animateColorAsState(if (k.lineColor != 0) Color(k.lineColor) else Color.Transparent, m.defaultEffectsSpec(), label = "ink")
        fun closedRound() = height / 2 * roundTo.value
        fun openRound() = openRoundTo.value
        // Three numbers move everything, and the content follows them. So the capsule is never an empty box, and it can turn around at any moment.
        // On the way in they spring. On the way out they only settle, or the capsule would bounce smaller than itself and uncover the camera.
        val calm = m.slowEffectsSpec<Float>(); val lively = m.defaultSpatialSpec<Float>().let { s -> if (Tempo.slow != 1f && s is SpringSpec) spring<Float>(s.dampingRatio, s.stiffness * Tempo.slow * Tempo.slow, .0005f) else s }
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
        val lowNow = animateDpAsState(low, if (low > 0.dp) m.defaultSpatialSpec() else m.defaultEffectsSpec(), label = "low")
        fun size() = if (grows) there.value * (1f - .5f * pull.value * (1f - deep.value.coerceIn(0f, 1f))) else 1f
        fun tall() = deep.value * (1f - .4f * pull.value)
        fun wideNow() = lerp(hole, lerp(pillNow.value, wide, broad.value), size()).coerceIn(0.dp, maxWidth)
        fun highNow() = lerp(hole, height + lowNow.value * (1f - tall().coerceIn(0f, 1f)) + bodyNow.value * tall(), size().coerceAtMost(1f)).coerceAtLeast(0.dp)
        fun topNow() = lerp(holeTop, top, size().coerceAtMost(1f))
        fun sideNow() = aside.value * ((1f - broad.value) * size())
        fun roundNow() = lerp(hole / 2, lerp(closedRound() + 6.dp * roundTo.value * (lowNow.value / 24.dp).coerceIn(0f, 1f), openRound(), tall().coerceIn(0f, 1f)), size().coerceIn(0f, 1f)).coerceAtLeast(4.dp)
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
        // Full speed only while something moves. Resting, the glow and the bars share a slower beat.
        var busy by remember { mutableStateOf(true) }; LaunchedEffect(open, shown, show.second?.id, pill, item?.id) { busy = true; delay(1200); busy = false }; val pace = if (busy || open) Modifier.preferredFrameRate(FrameRateCategory.High) else Modifier.preferredFrameRate(REST)
        // The second pill grows out of the capsule's end, and flows back into it when it's over or a card opens.
        val twin = if (open || !here) null else show.second; var other by remember { mutableStateOf(twin) }; if (twin != null) other = twin
        val slowly = remember(lively) { (lively as? SpringSpec<Float>)?.let { spring<Float>((it.dampingRatio - .06f).coerceAtLeast(.3f), it.stiffness * .42f) } ?: lively }
        val apart = animateFloatAsState(if (twin != null) 1f else 0f, if (twin != null) slowly else calm, .0005f, "apart"); val gap = 8.dp; val end = 8.dp
        val spare = maxWidth / 2 - k.dx.dp - pill / 2 - gap - end; val need = other?.let { height + if (it.kind == "music") 42.dp else ((14 + 9 * it.short.length.coerceIn(3, 9)) * density.fontScale.coerceIn(1f, 1.15f)).dp } ?: height
        // Too little room for a word means a small circle. It stays on the right, so it never covers the clock.
        val asPill = show.roomy && spare >= (if (other?.kind == "music") height + 38.dp else need - 6.dp); val pairWide = animateDpAsState(if (asPill) minOf(need, spare) else height, m.defaultSpatialSpec(), label = "pair")
        fun pairW() = lerp(height, pairWide.value, apart.value.coerceIn(0f, 1.1f)).coerceAtLeast(1.dp)
        /** The capsule's left end, and the second pill's. */ fun mainX() = (maxWidth - wideNow()) / 2 + sideNow()
        fun pairX(): Dp { val p = apart.value; return mainX() + wideNow() - height * (1f - p) + gap * p }
        val others = (if (k.cards == "apart") show.items.drop(1).filter { it !is CardItem && it !is DotsItem }.take(4) else emptyList()).let { if (show.dock && k.dockApps.isNotBlank()) it + AppsItem else it }
        var tail by remember { mutableIntStateOf(0) }
        /** How far a card has dropped. All of them hang on the opening itself, one a little after the other, so they follow your finger too. */
        fun fall(i: Int) = ((tall() - .3f - .1f * i) / .4f).coerceIn(0f, 1f) + (tall() - 1f).coerceIn(0f, .04f)
        // The halo hugs everything that is out at once.
        val hazy = here && !show.locked && (k.haze == "always" || k.haze == "many" && (twin != null || open && others.isNotEmpty()))
        if (k.haze != "off") Haze(k, hazy, soft) { with(density) {
            val x = mainX().toPx(); val y = topNow().toPx(); val l = x; var r = x + wideNow().toPx(); val b = y + highNow().toPx()
            if (apart.value > .02f) { r = maxOf(r, (pairX() + pairW()).toPx()) }
            androidx.compose.ui.geometry.Rect(l, y, r, b + if (others.isEmpty()) 0f else tail * fall(others.size - 1).coerceAtMost(1f)) to roundNow().toPx() } }
        if (real) {
            // The window is as wide as the screen while there are two pills, but only the pills themselves take touches.
            val screen = androidx.compose.ui.platform.LocalView.current; val h = with(density) { height.roundToPx() }; val y = with(density) { top.roundToPx() }; val across = with(density) { maxWidth.roundToPx() }; val slack = with(density) { 6.dp.roundToPx() }
            val two = twin?.let { with(density) { val a = (maxWidth / 2 + k.dx.dp - pill / 2).roundToPx(); val b = a + pill.roundToPx(); val w = (if (asPill) minOf(need, spare) else height).roundToPx(); val g = gap.roundToPx(); b + g to b + g + w } }
            val deepPx = with(density) { low.roundToPx() }
            LaunchedEffect(open, span, two, across, h, y, deepPx) { val area = if (open) null else android.graphics.Region(span.first - slack - k.circles * (h + slack), 0, span.last + slack + k.circles * (h + slack), y + h + deepPx + slack).apply { two?.let { (a, b) -> op(a - slack, 0, b + slack, y + h + slack, android.graphics.Region.Op.UNION) } }
                runCatching { screen.rootSurfaceControl?.setTouchableRegion(area) } }
        }
        val alive = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }; val split = remember { Bonds() }; val sparkle = (k.haloLevel / 100f).coerceAtMost(1f) * if (k.halo > 0) 1f else 0f; var once by remember { mutableStateOf(false) }
        split.parts = { with(density) { val h = height.toPx(); val y = top.toPx() + h / 2; val w = wideNow().toPx(); val x = mainX().toPx(); val pw = pairW().toPx(); listOf(Drop(x + w / 2, y, w, h, closedRound().toPx(), 1f), Drop(pairX().toPx() + pw / 2, y, pw, h, closedRound().toPx(), 1f, 9.dp.toPx())) } }
        LaunchedEffect(twin != null) { if ((twin != null || once) && alive) { once = true; split.run(twin != null, true, .36f, density.density) } }
        // The same for the cards that come out from under the first one.
        val drops = remember { Bonds() }; val sizes = remember { mutableStateMapOf<String, androidx.compose.ui.unit.IntSize>() }; var opened by remember { mutableStateOf(false) }; val several = open && others.isNotEmpty(); val below by rememberUpdatedState(others)
        fun size(i: Int, full: Float) = minOf(.86f + .14f * fall(i), if (full > 0) with(density) { wideNow().toPx() } / full else 1f)
        drops.parts = { with(density) { val x = maxWidth.toPx() / 2; val w = wideNow().toPx(); val y = topNow().toPx(); val h = highNow().toPx(); val l = arrayListOf(Drop(x + sideNow().toPx(), y + h / 2, w, h, roundNow().toPx(), 1f)); var at = y + h
            below.forEachIndexed { i, o -> val s = sizes[o.id] ?: return@forEachIndexed; val z = size(i, s.width.toFloat()); val from = at + 8.dp.toPx() - (1f - fall(i)) * 64.dp.toPx() - pull.value * 24.dp.toPx(); l += Drop(x, from + s.height * z / 2, s.width * z, s.height * z, minOf(openRound(), 32.dp).toPx() * z, 1f, 20.dp.toPx() * ((fall(i) - .1f) * 5f).coerceIn(0f, 1f)); at += s.height + 8.dp.toPx() }; l } }
        LaunchedEffect(several) { if ((several || opened) && alive) { opened = several; drops.run(several, false, .4f, density.density) } }
        val out by remember { derivedStateOf { apart.value > .01f } }
        if (out) other?.let { o ->
            SplitPill(o, apart.value, split, k, back, c, m, pace, ::pairX, top, ::pairW, height, ::closedRound, lineWide.value, lineInk.value, ctx, now, asPill, need, spare, density)
        }
        // Each thing that is happening gets a card of its own. They drop out from under the first one.
        if (cardIn && drops.live.value) Canvas(Modifier.fillMaxSize()) { drops.draw(drawContext.canvas.nativeCanvas, density.density, back.value.toArgb(), back.value.alpha, c.primary.toArgb()) }
        if (cardIn && others.isNotEmpty()) Column(Modifier.align(Alignment.TopCenter).offset { IntOffset(0, (topNow() + highNow()).roundToPx()) }.width(wide).onSizeChanged { tail = it.height }.pointerInput(Unit) { cardTouch(0.dp, ::push, ::let) { now.close() } }) {
            others.forEachIndexed { i, o -> key(o.id) { val slim = o is AppsItem && !k.dockNames
                Box(Modifier.padding(top = 8.dp).then(if (slim) Modifier.align(Alignment.CenterHorizontally) else Modifier.fillMaxWidth()).onSizeChanged { sizes[o.id] = it }.graphicsLayer { translationY = -(1f - fall(i)) * 64.dp.toPx() - pull.value * 24.dp.toPx(); alpha = (fall(i) * if (alive) 8f else 1.6f).coerceIn(0f, 1f); scaleX = size(i, this.size.width); scaleY = scaleX; transformOrigin = TransformOrigin(.5f, 0f); shape = RoundedCornerShape(minOf(openRound(), 32.dp)); clip = true }
                    .glints(drops, i + 1, false, k, back).drawWithContent { drawContent(); capLine(lineWide.value * (1f - drops.tie.floatValue), lineInk.value, minOf(openRound(), 32.dp).toPx(), null, c.primary) }.pointerInput(Unit) { detectTapGestures {} }.padding(if (o is AppsItem) 0.dp else 16.dp)) { Live(o, k, hands) } } }
        }
        // The edge that moves with the music lies behind the capsule and only reaches outward.
        val moves = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }; val drift = remember { Drift() }; val edged = k.edges != "off" && moves
        val place = remember(density, full, height) { Place({ with(density) { (full.toPx() - wideNow().toPx()) / 2 + sideNow().toPx() } }, { with(density) { topNow().toPx() } }, { with(density) { wideNow().toPx() } }, { with(density) { highNow().toPx() } }, { with(density) { roundNow().toPx() } }) }
        val dances = edged && here && show.song?.playing == true && (open || item is SongItem) && (!real || Sound.live || Tempo.staged); val tune = rememberTune(dances, real && !Tempo.staged)
        if (edged) Edges(k, tune, drift, place, eye, { back.value }, show.song, Modifier.align(Alignment.TopCenter).offset { IntOffset(sideNow().roundToPx(), topNow().roundToPx() - PadY.roundToPx()) }.graphicsLayer { scaleX = press.value; scaleY = press.value; alpha = seen() * inside(); translationY = fallen() * (height + top).toPx() }
            .layout { m, _ -> val it = m.measure(Constraints.fixed(wideNow().roundToPx() + PadX.roundToPx() * 2, highNow().roundToPx() + PadY.roundToPx() * 2)); layout(it.width, it.height) { it.place(0, 0) } })
        val edging = animateFloatAsState(if (dances) 1f else 0f, m.defaultEffectsSpec(), label = "edging"); val lean = rememberLean(k.dusts && open && here && moves, !real || Tempo.staged)
        // Opening, closing and pressing ask for the full screen speed. The bars inside ask for less.
        Box(Modifier.align(Alignment.TopCenter).offset { IntOffset(sideNow().roundToPx(), topNow().roundToPx()) }.then(pace).graphicsLayer { scaleX = press.value; scaleY = press.value; alpha = seen(); translationY = fallen() * (height + top).toPx(); shape = RoundedCornerShape(roundNow()); clip = true }
            .layout { m, _ -> val it = m.measure(Constraints.fixed(wideNow().roundToPx(), highNow().roundToPx())); layout(it.width, it.height) { it.place(0, 0) } }
            .drawBehind { drawRect(back.value) }
            .drawWithContent { drawContent(); if (part != null || edging.value < .99f) capLine(lineWide.value * (1f - maxOf(split.tie.floatValue, drops.tie.floatValue)) * (if (part != null) 1f else 1f - edging.value), lineInk.value, roundNow().toPx(), part?.invoke(), c.primary) }
            .touchLight(k, if (k.lightColor != 0) Color(k.lightColor) else if (bright(back.value.toArgb())) c.primary else Color.White) { with(density) { roundNow().toPx() } }
            .pointerInput(open) { if (open) cardTouch(height, ::push, ::let) { now.close() } else pillTouch(k, { down = it }, ::push, ::let) { key ->
                if (key == "up") now.away() else now.act(k.act(key)); if (key != "down") Buzz.play(ctx, k.buzz) } }) {
            // On a layer of its own, so the rest of the capsule isn't drawn again each time it moves.
            Box(Modifier.matchParentSize().cameraLight(k, if (k.haloColor != 0) Color(k.haloColor) else c.primary, eye, { with(density) { (full.toPx() - wideNow().toPx()) / 2 + sideNow().toPx() } }, { with(density) { topNow().toPx() } }, show.song?.playing == true && Sound.live, cam != null, show.pulse, drift, { if (k.edgeGlitter) edging.value * 34.dp.value * density.density else 0f }, { val e = lean.e.floatValue * (tall() * 2 - 1).coerceIn(0f, 1f); val r = reachOf(k, e, eye.width() / 2, density.density); Triple(e, r.x, r.y) }))
            // A see-through shade behind words. It fades in below the camera, so the light and its glitter carry on softly behind them.
            Box(Modifier.matchParentSize().drawBehind {
                val ink = back.value.copy(alpha = 1f); fun soft(a: Float) = arrayOf(0f to ink.copy(alpha = 0f), .3f to ink.copy(alpha = a * .16f), .65f to ink.copy(alpha = a * .7f), 1f to ink.copy(alpha = a))
                val under = maxOf(if (low > 0.dp) (lowNow.value / low).coerceIn(0f, 1f) else 0f, tall().coerceIn(0f, 1f)) * SHADE; val y = (height - 8.dp).toPx()
                if (under > .01f) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(*soft(under), startY = y, endY = (height + AREA + 4.dp).toPx()), Offset(0f, y), Size(size.width, (size.height - y).coerceAtLeast(0f)))
                val by = besideWord.value * (1f - tall().coerceIn(0f, 1f)) * SHADE; val x = size.width / 2 + (lens / 2 + 1.dp).toPx()
                if (by > .01f) drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(*soft(by), startX = x, endX = maxOf(x + 8.dp.toPx(), size.width - (wordWide.value + 15.dp).toPx())), Offset(x, 0f), Size((size.width - x).coerceAtLeast(0f), size.height)) })
            if (k.dusts && cardIn) { val sung = show.first is SongItem; val up = height.value
                Box(Modifier.matchParentSize().shimmer(k, lean, drift, ::tall, place, eye, if (sung) androidx.compose.ui.geometry.Rect(84f, up + 4f, 300f, up + 64f) else androidx.compose.ui.geometry.Rect(8f, up, 2000f, 2000f), if (sung) .68f else .55f, show.song)) }
            if (open) Blend(k.effect, Modifier.matchParentSize()) { CapEffect(it, c.primary, Modifier.fillMaxSize()) }
            if (lineIn) Box(Modifier.align(Alignment.TopCenter).graphicsLayer { val a = (1f - tall() / .4f).coerceIn(0f, 1f) * inside(); alpha = a; scaleX = .8f + .2f * a; scaleY = scaleX; transformOrigin = TransformOrigin(.5f, .5f) }) {
                // The sides ride along with the edges, so nothing is cut off on the way.
                Row(Modifier.layout { m, _ -> val at = m.measure(Constraints.fixed(minOf(wideNow(), pillNow.value).coerceAtLeast(height).roundToPx(), height.roundToPx())); layout(at.width, at.height) { at.place(0, 0) } }.padding(horizontal = 8.dp).clearAndSetSemantics { contentDescription = say; onClick("Open") { now.act("cap:open"); true } }, Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    // Very large text would run into the camera, so the small line grows less than the open card does.
                    CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale.coerceAtMost(1.25f))) {
                        if (item != null) Closed(show, item, k, height * FACE, pill / 2 - lens / 2 - 18.dp, low > 0.dp) }
                }
                // The area where words live: plain black below the light, with the same space on every side.
                if (low > 0.dp && says != null) CompositionLocalProvider(LocalDensity provides small) {
                    Row(Modifier.align(Alignment.TopCenter).padding(top = height + AREA).requiredWidth(pill - 32.dp).graphicsLayer { alpha = (lowNow.value / low).coerceIn(0f, 1f) }.clearAndSetSemantics {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        if (row) Box { Face(item, k, BADGE); if (show.dots) Dot(show, Modifier.align(Alignment.TopEnd)) }
                        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp), if (row) Alignment.Start else Alignment.CenterHorizontally) {
                            if (from.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { if (!row) Face(item, k, 16.dp); Text(from, color = c.onSurfaceVariant, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium) }
                            Text(says, color = c.onSurface, textAlign = if (row) androidx.compose.ui.text.style.TextAlign.Start else androidx.compose.ui.text.style.TextAlign.Center, maxLines = LINES, overflow = TextOverflow.Ellipsis, style = fit.style) } } }
            }
            if (cardIn) Box(Modifier.align(Alignment.TopCenter).padding(top = height).graphicsLayer { val t = tall().coerceIn(0f, 1.1f); alpha = ((t - .3f) / .5f).coerceIn(0f, 1f) * inside(); scaleX = (wideNow() / wide).coerceIn(.3f, 1.05f); scaleY = scaleX; transformOrigin = TransformOrigin(.5f, 0f) }) {
                // Measured at its natural size, so large text makes the card taller instead of cutting it off.
                Column(Modifier.requiredWidth(wide).wrapContentHeight(Alignment.Top, true).onSizeChanged { body = with(density) { it.height.toDp() } }.padding(16.dp, 4.dp, 16.dp, 16.dp), Arrangement.spacedBy(16.dp)) { Opened(if (others.isEmpty()) show else Show(show.items - others.toSet(), show.cam, show.mic, show.own), k, hands) }
            }
        }
        // Other things that are happening wait beside the capsule.
        val rest = if (open || !here || show.second != null) emptyList() else show.items.drop(1).filter { it.kind !in Show.passing }.take(k.circles)
        ExtraCircles(rest, ::sideNow, ::wideNow, height, top, back, k, now, m)
    }
}

@Composable private fun BoxScope.SplitPill(
    o: Item, apart: Float, split: Bonds, k: CapLook, back: androidx.compose.runtime.State<Color>,
    c: ColorScheme, m: MotionScheme, pace: Modifier, pairX: () -> Dp, top: Dp, pairW: () -> Dp,
    height: Dp, closedRound: () -> Dp, lineWide: Float, lineInk: Color, ctx: android.content.Context,
    now: Hands, asPill: Boolean, need: Dp, spare: Dp, density: androidx.compose.ui.unit.Density
) {
    // They divide like a cell: a membrane holds them together, gets thinner and lets go.
    if (split.live.value) Canvas(Modifier.fillMaxSize()) { split.draw(drawContext.canvas.nativeCanvas, density.density, back.value.toArgb(), back.value.alpha, c.primary.toArgb()) }
    var pressed by remember { mutableStateOf(false) }; val squeeze = animateFloatAsState(if (pressed) .92f else 1f, m.fastSpatialSpec(), label = "squeeze")
    Box(Modifier.offset { IntOffset(pairX().roundToPx(), top.roundToPx()) }.then(pace).graphicsLayer { scaleX = squeeze.value; scaleY = squeeze.value; shape = RoundedCornerShape(closedRound()); clip = true }
        .layout { me, _ -> val it = me.measure(Constraints.fixed(pairW().roundToPx(), height.roundToPx())); layout(it.width, it.height) { it.place(0, 0) } }
        .glints(split, 1, true, k, back).drawWithContent { drawContent(); capLine(lineWide * (1f - split.tie.floatValue), lineInk, closedRound().toPx(), null, c.primary) }
        .pointerInput(o) { detectTapGestures(onPress = { pressed = true; tryAwaitRelease(); pressed = false }) { Buzz.play(ctx, k.buzz); now.single(o) } }
        .clearAndSetSemantics { contentDescription = if (o.short == o.name) o.name else "${o.name}, ${o.short}"; role = Role.Button; onClick("Open") { now.single(o); true } }) {
        CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale.coerceAtMost(1.15f))) {
            Row(Modifier.fillMaxHeight().wrapContentWidth(Alignment.Start, unbounded = true).width(if (asPill) minOf(need, spare) else height).padding(horizontal = if (asPill) 5.dp else 0.dp).graphicsLayer { alpha = ((apart - .45f) / .4f).coerceIn(0f, 1f) }, if (asPill) Arrangement.SpaceBetween else Arrangement.Center, Alignment.CenterVertically) {
                if (!asPill && o.part() != null) Box(contentAlignment = Alignment.Center) { Ring(o, height - 6.dp); Inside(o, true) { Face(o, k, height - 16.dp) } } else if (!asPill) Inside(o, false) { Face(o, k, height * FACE) } else Face(o, k, height * FACE)
                if (asPill) Box(Modifier.padding(end = 6.dp)) { Side(if (o.kind == "music") "bars" else "text", o, k, height * FACE, (spare - height - 8.dp).coerceAtLeast(20.dp)) } } } }
}

@Composable private fun BoxScope.ExtraCircles(
    rest: List<Item>, sideNow: () -> Dp, wideNow: () -> Dp, height: Dp, top: Dp,
    back: androidx.compose.runtime.State<Color>, k: CapLook, now: Hands, m: MotionScheme
) {
    for (i in 0..1) AnimatedVisibility(i < rest.size, Modifier.align(Alignment.TopCenter).offset { IntOffset((sideNow() + wideNow() / 2 + height / 2 + 6.dp + (height + 6.dp) * i).roundToPx(), 0) }.padding(top = top), enter = fadeIn(m.defaultEffectsSpec()) + scaleIn(m.fastSpatialSpec(), .3f), exit = fadeOut(m.fastEffectsSpec()) + scaleOut(m.fastSpatialSpec(), .3f)) {
        var last by remember { mutableStateOf(rest.getOrNull(i)) }; rest.getOrNull(i)?.let { last = it }
        last?.let { o -> Box(Modifier.size(height).clip(CircleShape).drawBehind { drawRect(back.value) }.clickable { now.pick(o) }.semantics { contentDescription = "${o.name}, ${o.short}" }, Alignment.Center) { Face(o, k, height - 12.dp); Ring(o, height - 4.dp) } }
    }
}

/** The glitter that bounces around inside what just split off. It lies behind the words, so it is never taken for a part of them. */
private fun Modifier.glints(b: Bonds, i: Int, across: Boolean, k: CapLook, back: androidx.compose.runtime.State<Color>) = drawBehind { drawRect(back.value); if (k.glitter > 0 && k.halo > 0) b.glitter(drawContext.canvas.nativeCanvas, i, size.width, size.height, density, across, if (bright(back.value.toArgb())) 0xFF14352B.toInt() else -1, k.glitterSize / 100f) }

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
@Composable private fun Closed(show: Show, i: Item, k: CapLook, size: Dp, room: Dp, /** The words have their area under the camera. */ below: Boolean) {
    val c = MaterialTheme.colorScheme; val short = i.kind in Show.passing
    val l = if (short) "auto" else k.leftIs; val r = if (short) "auto" else k.rightIs
    // Words are never behind the camera.
    if (i.kind == "note" || i.kind == "moment") { if (!below) Aside(show, i, k, size, room); return }
    Pop(i.kind + if (i is SongItem) i.id else "") { Box {
        Blend(l, grow = true) { Side(if (it == "auto") "icon" else it, i, k, size, room) }
        // A small dot joins whatever else is showing.
        if (show.dots && i !is DotsItem) Dot(show, Modifier.align(Alignment.TopEnd))
    } }
    Pop(if (i is SongItem) "song" else i.id) { Box(Modifier.padding(end = 6.dp)) { Blend(r, grow = true) { Side(if (it != "auto") it else if (i is SongItem) "bars" else "text", i, k, size, room) } } }
}
/** How a message fits: how wide the capsule gets, how far it reaches below the camera, and the letters. */
private class Fit(val pill: Dp, val low: Dp, val style: androidx.compose.ui.text.TextStyle, val words: Dp)
private val BADGE = 32.dp
/** Free space between the capsule's first line and the words below the camera. */ private val AREA = 6.dp
/** How strongly the light is dimmed behind words. */ private const val SHADE = .64f
/** What an item says, with every digit the same, so the width doesn't tremble while it counts. */
private fun shape(i: Item): String = if (i is NetItem) "00.0 MB/s" else i.short.let { if (it.endsWith("%")) "100%" else if (i is NoteItem && i.kind != "call" && i.kind != "record" && i.since == null) it else it.replace(Regex("\\d"), "0") }
/** A message or pop-up whose words fit beside the camera. */
@Composable private fun Aside(show: Show, i: Item, k: CapLook, size: Dp, room: Dp) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Pop(i.kind) { Box { Face(i, k, size); if (show.dots) Dot(show, Modifier.align(Alignment.TopEnd)) } }
        Pop(i.id) { Text(i.name, Modifier.padding(end = 6.dp).widthIn(max = room), MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge) } }
}
/** An app's flat sign, small on a badge in its own color. */
@Composable fun Sign(i: NoteItem, size: Dp) { val c = MaterialTheme.colorScheme; val p = i.picture ?: return
    Blob(MaterialShapes.Cookie7Sided, size, if (i.color != 0) Color(onBlack(i.color)) else c.primary, if (i.color != 0) Color(0xFF10211D) else c.onPrimary) { Image(p, null, Modifier.size(size * .56f), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(if (i.color != 0) Color(0xFF10211D) else c.onPrimary)) } }
/** Camera or microphone in use. */
@Composable private fun Dot(show: Show, at: Modifier) { val d = Displays.get(LocalContext.current)
    Box(at.size(d.dotSize.dp).border(1.5.dp, Color.Black, CircleShape).padding(1.dp).background(Color(if (show.cam) d.camColor else d.micColor), CircleShape)) }
val SideKinds = listOf("auto" to "Automatic", "icon" to "Picture", "bars" to "Music bars", "text" to "Main text", "name" to "Name", "ring" to "Progress ring", "clock" to "Clock", "battery" to "Battery", "none" to "Nothing")
@Composable private fun Side(what: String, i: Item, k: CapLook, size: Dp, room: Dp) { val c = MaterialTheme.colorScheme
    val ownColor = if (i is PowerItem) k.chargeColor else i.color
    val tint = Color(if (ownColor != 0) (if (bright(c.surface.toArgb())) onWhite(ownColor) else onBlack(ownColor)) else c.primary.toArgb())
    @Composable fun Say(t: String) = Text(t, Modifier.widthIn(max = room), tint, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
    when (what) {
        "none" -> Spacer(Modifier.size(size)); "icon" -> Face(i, k, size)
        "bars" -> if (i is SongItem) { val ink by animateColorAsState(if (k.barColor != 0) Color(k.barColor) else c.primary, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "bar"); val long by animateDpAsState((5 * k.bars).dp.coerceAtMost(40.dp), MaterialTheme.motionScheme.defaultSpatialSpec(), label = "bars")
            Blend(k.barStyle to k.bars) { (style, n) -> Bars(i.s.playing, i.id != Example.first?.id && Sound.live, k, ink, Modifier.size(long.coerceAtLeast(1.dp), 18.dp), style, n) } } else Side("text", i, k, size, room)
        "ring" -> Box(Modifier.size(size), Alignment.Center) { Ring(i, size); LineIcon(i.icon, size * .5f) }
        "name" -> Say(i.name)
        "clock" -> { var t by remember { mutableStateOf("") }; val x = LocalContext.current; LaunchedEffect(Unit) { while (true) { t = android.text.format.DateFormat.getTimeFormat(x).format(java.util.Date()); delay(60_000 - System.currentTimeMillis() % 60_000 + 20) } }; Say(t) }
        "battery" -> { val x = LocalContext.current; var t by remember { mutableStateOf("") }; LaunchedEffect(Unit) { while (true) { t = "${x.getSystemService(android.os.BatteryManager::class.java).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)}%"; delay(60_000) } }; Say(t) }
        else -> when (i) { is TimerItem -> Say(ticking(i.t)); is SongItem -> Say(i.name); is NetItem -> Say(i.short)
            is NoteItem -> { var t by remember(i) { mutableStateOf(i.short) }; if (i.since != null) LaunchedEffect(i) { while (true) { t = i.short; delay(1000) } }; Say(t) }; else -> Say(i.short) }
    } }
/** The picture or icon of something. */
@Composable private fun Face(i: Item, k: CapLook, size: Dp) { val c = MaterialTheme.colorScheme; val p = i.picture
    if (i is SongItem) Cover(i.s, size, k) else if (i is NoteItem && i.flat && p != null) Sign(i, size) else if (p != null) Image(p, null, Modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)
    else { val ownColor = if (i is PowerItem) k.chargeColor else i.color; val own = ownColor != 0; val b = if (own) ownColor else c.primary.toArgb(); val fg = if (own) (if (bright(ownColor)) 0xFF10211D.toInt() else -1) else c.onPrimary.toArgb(); Blob(MaterialShapes.Cookie7Sided, size, Color(b), Color(fg)) { LineIcon(i.icon, size * .6f) } } }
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
@Composable private fun Cover(s: Song, size: Dp, k: CapLook) = Blend(k.cover, grow = true) { cut ->
    val c = MaterialTheme.colorScheme; val shape = when (cut) { "circle" -> MaterialShapes.Circle; "square" -> MaterialShapes.Square; "flower" -> MaterialShapes.Clover8Leaf; else -> MaterialShapes.Cookie9Sided }
    val turn = remember { mutableFloatStateOf(0f) }
    if (k.spin && s.playing && android.animation.ValueAnimator.areAnimatorsEnabled()) LaunchedEffect(Unit) { var last = 0L; paced { if (last != 0L) turn.floatValue = (turn.floatValue + ((it - last) / 1e9f).coerceAtMost(.1f) * 30) % 360; last = it } }
    Box(Modifier.preferredFrameRate(REST).graphicsLayer { rotationZ = turn.floatValue }) {
        if (s.art != null) Image(s.art, null, Modifier.size(size).clip(shape.toShape()), contentScale = ContentScale.Crop) else Blob(shape, size, c.primaryContainer, c.onPrimaryContainer) { LineIcon(Icons.note, size * .55f) } }
}

/** What fits in the small circle: minutes, or seconds near the end, or percent. Pictures stay pictures. */
fun tiny(i: Item): String? { if (i is SongItem || i is NoteItem && i.kind == "call" && i.picture != null) return null
    Regex("^(\\d+):(\\d\\d)(?::(\\d\\d))?$").find(i.short)?.let { val (a, b, c) = it.destructured; return if (c.isNotEmpty()) "${a}h" else if (a.toInt() > 0) "${a}m" else "${b.toInt()}s" }
    return i.short.takeIf { it.length <= 4 && it.any(Char::isDigit) } }
@Composable private fun Inside(i: Item, ring: Boolean, face: @Composable () -> Unit) {
    val text by produceState(tiny(i), i) { while (true) { value = tiny(i); if (value == null) break; delay(500) } }
    text?.let { Text(it, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontFeatureSettings = "tnum", fontSize = (if (it.length <= 2) 15f else if (it.length == 3) (if (ring) 11.5f else 14f) else if (ring) 9.5f else 12f).let { n -> n / LocalDensity.current.fontScale }.sp)) } ?: face()
}

/** Redraws once a second, right when the number changes. */
@Composable private fun ticking(t: Timing): String {
    var text by remember(t) { mutableStateOf(t.text()) }
    if (t.zero != null) LaunchedEffect(t) { while (true) { text = t.text(); val into = t.left() % 1000; delay((if (t.up) 1000 - into else into).coerceIn(20, 1000)) } }
    return text
}

/** Bars that follow the real sound while the helper runs, and otherwise move with a gentle wave. They run for hours, so they ask for 60 Hz and not 120, and less while Battery Saver is on. */
@Composable fun Bars(playing: Boolean, real: Boolean, k: CapLook, color: Color, modifier: Modifier, style: String = k.barStyle, n: Int = k.bars) {
    val now = remember { mutableFloatStateOf(0f) }; val x = LocalContext.current; val power = remember { Saver(x.getSystemService(android.os.PowerManager::class.java)) }
    val moves = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }
    val at = remember { FloatArray(4) }; val heard by rememberUpdatedState(real)
    if (playing && moves) LaunchedEffect(Unit) { var last = 0L; paced(1, power, 4) { val dt = if (last == 0L) .025f else ((it - last) / 1e9f).coerceAtMost(.1f); now.floatValue += dt; last = it; if (heard) for (i in 0..3) { val to = Sound.level(i); at[i] += (to - at[i]) * toward(if (to > at[i]) .8f else .36f, dt) } } }
    val live = animateFloatAsState(if (playing) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "bars")
    Canvas(modifier.preferredFrameRate(REST).graphicsLayer { }) {
        val gap = 2.5.dp.toPx(); val w = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f); val a = now.floatValue * 2 * PI
        // Bass on the left, highs on the right. More bars fill in between the four parts we hear.
        fun level(i: Int): Float { if (heard && moves) { val p = i * 3f / (n - 1).coerceAtLeast(1); val lo = p.toInt().coerceAtMost(3); val v = at[lo] + (at[(lo + 1).coerceAtMost(3)] - at[lo]) * (p - lo); return (.16f + .84f * v * k.react / 100f).coerceIn(.16f, 1f) }
            return (.55 + .28 * sin(a * (.9 + i * .23) + i * 1.7) + .17 * sin(a * 1.9 + i * 2.6)).toFloat().coerceIn(.2f, 1f) }
        when (style) {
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
    /** Where a finger holds the song, and when you last let go. */ var held by remember(s.id) { mutableStateOf<Float?>(null) }; var sent by remember(s.id) { mutableLongStateOf(0L) }; var at by remember(s.id) { mutableFloatStateOf(s.progress() ?: 0f) }
    // The player needs a moment to answer. Until then the line stays where you left it.
    LaunchedEffect(s) { if (SystemClock.uptimeMillis() - sent < 1500) sent = 0; while (true) { if (held == null && SystemClock.uptimeMillis() - sent > 1500) at = s.progress() ?: 0f; delay(500) } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.pointerInput(s.id) { detectTapGestures { s.control?.sessionActivity?.go(from); touch() } }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Pop(s.id) { Cover(s, HEAD, CapLook.get(from)) }
            Column(Modifier.weight(1f)) {
                Text(s.title, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                if (held != null) Text("${clock(at * s.length)} of ${clock(s.length.toFloat())}", color = c.primary, maxLines = 1, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontFeatureSettings = "tnum"))
                else if (s.artist.isNotEmpty()) Text(s.artist, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (s.length > 0) {
            Seek(s, at, held != null) { f, done -> touch(); at = f; if (done) { s.control?.transportControls?.seekTo((f * s.length).toLong()); sent = SystemClock.uptimeMillis(); held = null } else held = f }
        }
        if (s.control != null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            val t = s.control.transportControls
            Key(Icons.previous, "Previous", 1f, false, touch) { t.skipToPrevious() }
            Key(if (s.playing) Icons.pause else Icons.play, if (s.playing) "Pause" else "Play", 1.6f, true, touch, s.playing) { if (s.playing) t.pause() else t.play() }
            Key(Icons.following, "Next", 1f, false, touch) { t.skipToNext() }
        }
    }
}

private fun clock(ms: Float): String { val s = (ms / 1000).toLong(); return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }

/** The song's line. Slide or tap to move through the song, if its app allows that. A swipe up still closes the card. */
@Composable private fun Seek(s: Song, at: Float, held: Boolean, move: (Float, Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme; val m = MaterialTheme.motionScheme; val buzz = LocalHapticFeedback.current; val now by rememberUpdatedState(move); val here by rememberUpdatedState(at); val right = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Ltr
    val grip by animateFloatAsState(if (held) 1f else 0f, m.fastSpatialSpec(), label = "grip")
    Box(Modifier.fillMaxWidth().height(20.dp).semantics { contentDescription = "Song position"; stateDescription = "${clock(at * s.length)} of ${clock(s.length.toFloat())}"; progressBarRangeInfo = ProgressBarRangeInfo(at, 0f..1f); if (s.seeks) setProgress { now(it.coerceIn(0f, 1f), true); true } }
        .then(if (!s.seeks) Modifier else Modifier.pointerInput(s.id, right) { fun part(x: Float) = (x / size.width).coerceIn(0f, 1f).let { if (right) it else 1f - it }
            awaitEachGesture { val down = awaitFirstDown(); var x = down.position.x
                val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { e, _ -> e.consume(); x = e.position.x }
                if (drag == null) { val up = currentEvent.changes.firstOrNull { it.id == down.id }; if (up != null && !up.pressed && !up.isConsumed) { up.consume(); buzz.performHapticFeedback(HapticFeedbackType.ContextClick); now(part(up.position.x), true) }; return@awaitEachGesture }
                buzz.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate); now(part(x), false)
                horizontalDrag(drag.id) { it.consume(); x = it.position.x; now(part(x), false) }; currentEvent.changes.firstOrNull { it.id == drag.id }?.let { x = it.position.x; it.consume() }
                buzz.performHapticFeedback(HapticFeedbackType.GestureEnd); now(part(x), true) } }), Alignment.CenterStart) {
        SongBar(CapLook.get(LocalContext.current).songBar, { here }, s.playing, grip, Modifier.clearAndSetSemantics {})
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
                Text(ticking(t), color = if (t.zero == null) c.onSurfaceVariant else c.onSurface, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"))
                Text(listOf(if (t.up) "Stopwatch" else "Timer", if (t.zero == null) "paused" else "", t.label.takeIf { it.isNotEmpty() && !it.equals("timer", true) && !it.equals("stopwatch", true) }.orEmpty()).filter { it.isNotEmpty() }.joinToString(", "),
                    color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (t.actions.isNotEmpty()) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            t.actions.take(3).forEach { (name, go) -> FilledTonalButton({ touch(); go.go(from, t.id.contains("clock")) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(8.dp)) { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        }
    }
}

@Composable fun PowerRow(p: Power, k: CapLook) {
    val c = MaterialTheme.colorScheme
    val bg = if (k.chargeColor != 0) k.chargeColor else c.primary.toArgb()
    val fg = if (k.chargeColor != 0) (if (bright(k.chargeColor)) 0xFF10211D.toInt() else -1) else c.onPrimary.toArgb()
    val line = if (k.chargeColor != 0) (if (bright(c.surface.toArgb())) onWhite(k.chargeColor) else onBlack(k.chargeColor)) else c.primary.toArgb()
    val fill by animateFloatAsState(p.percent / 100f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "charge")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Blob(MaterialShapes.Cookie7Sided, 56.dp, Color(bg), Color(fg)) { LineIcon(Icons.bolt, 28.dp) }
            Column {
                Text("${p.percent}%", color = c.onSurface, style = MaterialTheme.typography.titleLarge)
                Text(p.minutes?.let { "Full in about ${if (it >= 60) "${it / 60} h ${it % 60} min" else "$it min"}" } ?: "Charging", color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        LinearWavyProgressIndicator({ fill.coerceIn(0f, 1f) }, Modifier.fillMaxWidth().clearAndSetSemantics {}, color = Color(line), trackColor = c.surfaceContainerHigh)
    }
}

/** While the phone is locked, only a [safe] button that opens nothing works without unlocking first. */
fun PendingIntent.go(c: android.content.Context, safe: Boolean = false) {
    if (!(safe && !isActivity) && Locked.now(c)) return Locked.ask(c, "a button") { go(c, true) }
    runCatching { send(c, 0, null, null, null, null, ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()) }.onFailure { Link.log("capsule cannot open: $it") }
}
