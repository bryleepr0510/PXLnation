@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.content.Context
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.*

/** Everything about how the capsule looks, moves and behaves. Sizes are in dp or percent of the usual size. */
class CapLook internal constructor(c: Context) {
    private val p = c.getSharedPreferences("capsule", Context.MODE_PRIVATE)
    // Size and place
    val size = Group(p, "size")
    var wide by size.keep("wide", 100); var tall by size.keep("tall", 100); var dx by size.keep("dx", 0); var dy by size.keep("dy", 0)
    var round by size.keep("round", 100); var openWide by size.keep("open", 100); var openRound by size.keep("open.round", 40); var rest by size.keep("rest", "hidden")
    // Colors
    val paint = Group(p, "paint")
    var back by paint.keep("back", "black"); var own by paint.keep("own", 0xFF17483F.toInt()); var alpha by paint.keep("alpha", 100); var accent by paint.keep("accent", 0); var chargeColor by paint.keep("charge.color", 0)
    var line by paint.keep("line", 1); var lineColor by paint.keep("line.color", 0); var lineRuns by paint.keep("line.runs", false)
    var text by paint.keep("text", 100); var effect by paint.keep("effect", "none"); var blur by paint.keep("blur", 0)
    // Light under your finger
    var light by paint.keep("light", "sparkle"); var lightColor by paint.keep("light.color", 0); var lightSize by paint.keep("light.size", 100); var lightLevel by paint.keep("light.level", 80); var grain by paint.keep("light.grain", 13); var haloStyle by paint.keep("halo.style", "glow"); var holeSpin by paint.keep("halo.spin", 100); var holeKind by paint.keep("halo.hole", "vortex"); var halo by paint.keep("halo", 45); var haloLevel by paint.keep("halo.level", 85); var haloFit by paint.keep("halo.fit", 100); private var glowGlitter by paint.keep("halo.glitter", 60); private var ringsGlitter by paint.keep("halo.glitter.rings", 60); private var vortexGlitter by paint.keep("halo.glitter.vortex", 60); private var bandGlitter by paint.keep("halo.glitter.band", 60)
    /** Each light around the camera remembers its own amount of glitter. 0 turns it off for that one only. */
    var glitter: Int
        get() = if (haloStyle != "hole") glowGlitter else when (holeKind) { "rings" -> ringsGlitter; "band" -> bandGlitter; else -> vortexGlitter }
        set(v) { if (haloStyle != "hole") glowGlitter = v else when (holeKind) { "rings" -> ringsGlitter = v; "band" -> bandGlitter = v; else -> vortexGlitter = v } }
    var glitterSize by paint.keep("halo.glitter.size", 100); var haloBeats by paint.keep("halo.beats", true); var haloCalls by paint.keep("halo.calls", true); var haloColor by paint.keep("halo.color", 0); var lightEdge by paint.keep("light.edge", 70)
    // The edge moves with the music, and the open card's glitter with the phone. All of it starts off.
    private var dustPaint by paint.keep("shimmer.paint", "edges")
    /** Where Stardust takes its colors from. Nebula's, until you choose. */
    var shimmerPaint get() = if (dustPaint == "edges") edgePaint else dustPaint; set(v) { dustPaint = v }
    var edges by paint.keep("edge", "off"); var edgeForce by paint.keep("edge.force", 75); var edgePaint by paint.keep("edge.paint", "wall"); var edgeGlitter by paint.keep("edge.glitter", true); var shimmer by paint.keep("shimmer", "off"); /** Stardust on the open capsule, and the colors it had before it was switched off. */ var dustHere by paint.keep("shimmer.here", true); var dustWas by Kept(p, "shimmer.was", "ours"); val dusts get() = shimmer != "off" && dustHere; /** How bright the shimmer is, and how far it spreads from the camera. */ var shimmerForce by paint.keep("shimmer.force", 100); var shimmerReach by paint.keep("shimmer.reach", 100)
    // Motion. Bounce -1 follows the choice for the whole app.
    val motion = Group(p, "motion")
    var speed by motion.keep("speed", 100); var bounce by motion.keep("bounce", -1); var opens by motion.keep("opens", "grow"); var arrives by motion.keep("arrives", "grow")
    // Touch
    val touch = Group(p, "touch")
    var tap by touch.keep("tap", "cap:open"); var twice by touch.keep("twice", "none"); var hold by touch.keep("hold", "none")
    var left by touch.keep("left", "none"); var right by touch.keep("right", "none"); var down by touch.keep("down", "shade"); var buzz by touch.keep("buzz", 2); var always by touch.keep("always", true)
    // Behavior
    val ways = Group(p, "ways")
    var closes by ways.keep("closes", 8); var ownApp by ways.keep("own.app", false); var returns by ways.keep("returns", true); var paused by ways.keep("paused", 10); var landscape by ways.keep("landscape", false); var lock by ways.keep("lock", false); var circles by ways.keep("circles", 0)
    // Several things at once: when a second pill splits off, how the cards open, and the soft halo around them.
    // What may split off as something important, whether music keeps the capsule, how long a card that opened by itself stays, and what the capsule does about the app in front.
    val many = Group(p, "many"); var splits by many.keep("splits", "call,timer,live,record"); var stays by many.keep("music.stays", true); var nudgeFor by many.keep("nudge.for", 4); var split by many.keep("split", "matter"); var cards by many.keep("cards", "apart"); var clear by many.keep("clear", true); var nudge by many.keep("nudge", true)
    var haze by many.keep("haze", "many"); var hazeReach by many.keep("haze.reach", 13); var hazeLevel by many.keep("haze.level", 100); var hazeTint by many.keep("haze.tint", 14)
    // While the phone is locked: what a notification may say, what stays hidden, and whether touches count.
    val shut = Group(p, "lock"); var lockSay by shut.keep("say", "app"); var lockHide by shut.keep("hide", ""); var lockTouch by shut.keep("touch", true); var lockDown by shut.keep("down", 0)
    var order by ways.keep("order", Kinds.joinToString(",") { it.id }); val apps = AppRule(p, "cap", "Where the capsule shows")
    // Sides and music
    val sides = Group(p, "sides")
    var leftIs by sides.keep("left", "auto"); var rightIs by sides.keep("right", "auto"); var bars by sides.keep("bars", 4); var barStyle by sides.keep("style", "bars"); /** The line of a song on the open card, one of [SongBars]. */ var songBar by sides.keep("song", "meteor"); var barColor by sides.keep("color", 0); var react by sides.keep("react", 100)
    var cover by sides.keep("cover", "cookie"); var spin by sides.keep("spin", false)
    /** Every look and behavior above, saved under one name. */
    val whole = Group(p, "whole").adopt(size, paint, motion, touch, ways, sides, shut, many)
    // What it shows. Everything new starts off.
    var notes by Kept(p, "notes", false); var notesFor by Kept(p, "notes.for", 5); var notesOpen by Kept(p, "notes.open", false); var notesLay by Kept(p, "notes.lay", "middle"); /** The capsule shows pop-ups instead of Android. */ var replace by Kept(p, "replace", true); val replaces get() = replace && notes && calls && notesApps.mode == 0; val notesApps = AppRule(p, "notes", "Apps that pop up")
    var progress by Kept(p, "progress", false); var calls by Kept(p, "calls", true); var record by Kept(p, "record", false); var torch by Kept(p, "torch", false); var volume by Kept(p, "volume", false)
    // Your own apps, below everything else in the open capsule.
    var dock by Kept(p, "dock", false); var dockApps by Kept(p, "dock.apps", ""); var dockNames by Kept(p, "dock.names", true)
    /** What an app itself marks as live, such as a delivery, a ride or directions. */
    var live by Kept(p, "live", true)
    /** Android's own chip says the same as our pill. This turns it off for the apps we show, and [chipsOff] remembers which, to put them back. */
    var oneChip by Kept(p, "onechip", false); var chipsOff by Kept(p, "chips.off", "")
    var net by Kept(p, "net", false); var netOver by Kept(p, "net.over", 5)
    /** Short pop-ups that are on, one name per line. */
    var moments by Kept(p, "moments", ""); var momentColors: Picks by Kept(p, "moments.colors", ""); var momentTexts by Kept(p, "moments.texts", ""); var momentsFor by Kept(p, "moments.for", 3)

    fun act(key: String) = when (key) { "tap" -> tap; "twice" -> twice; "hold" -> hold; "left" -> left; "right" -> right; else -> down }
    fun act(key: String, v: String) = when (key) { "tap" -> tap = v; "twice" -> twice = v; "hold" -> hold = v; "left" -> left = v; "right" -> right = v; else -> down = v }
    fun rank(kind: String) = order.split(',').indexOf(kind).let { if (it < 0) 99 else it }

    fun backColor(c: Context, song: Song?): Int = when (back) {
        "wall" -> c.getColor(android.R.color.system_accent1_800); "cover" -> song?.tone ?: 0xFF000000.toInt(); "own" -> own; "white" -> -1; else -> 0xFF000000.toInt() }

    companion object { @Volatile private var one: CapLook? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: CapLook(c.applicationContext).also { one = it } } }
}

class Kind(val id: String, val name: String)
/** The first one that is happening is shown. Calls and pop-ups come first unless you change it. */
val Kinds = listOf(Kind("call", "Calls"), Kind("note", "Notifications"), Kind("volume", "Volume"), Kind("timer", "Timers"), Kind("record", "Screen recording"), Kind("music", "Music"), Kind("progress", "Downloads and progress"), Kind("torch", "Flashlight"), Kind("dots", "Camera and microphone"), Kind("net", "Network speed"))

/** Springs for the capsule only. Colors and fades never bounce. */
private class CapMotion(val speed: Float, val bounce: Int) : MotionScheme {
    private val damp = if (bounce < 0) .8f else 1f - .62f * bounce / 100f
    private fun <T> at(stiff: Float): FiniteAnimationSpec<T> = spring(damp, stiff * speed * speed)
    private fun <T> soft(stiff: Float): FiniteAnimationSpec<T> = spring(1f, stiff * speed * speed)
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = at(380f); override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = at(800f); override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = at(200f)
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = soft(1600f); override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = soft(3800f); override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = soft(800f)
}

/** The app's theme with the capsule's own colors, text size and motion on top. */
/** [dark] forces a dark or light look, for pictures that stand on a card of their own. */
@Composable fun CapTheme(k: CapLook, song: Song?, dark: Boolean? = null, content: @Composable () -> Unit) {
    val c = LocalContext.current; val app = LookChoice.get(c)
    PXLnationTheme(app, dark = dark ?: !bright(k.backColor(c, song))) {
        val s = MaterialTheme.colorScheme; val own = k.accent; val nav = NavLook.get(c); SideEffect { if (dark == null) s.primary.toArgb().let { if (nav.tint != it) nav.tint = it } }
        val tint by androidx.compose.animation.animateColorAsState(if (own == 0) s.primary else Color(own), MaterialTheme.motionScheme.defaultEffectsSpec(), label = "accent")
        val colors = s.copy(primary = tint, onPrimary = if (own == 0) s.onPrimary else if (bright(own)) Color(0xFF10211D) else Color.White)
        val motion = if (k.speed == 100 && k.bounce < 0) MaterialTheme.motionScheme else remember(k.speed, k.bounce) { CapMotion(k.speed / 100f, k.bounce) }
        val d = LocalDensity.current; val text by androidx.compose.animation.core.animateFloatAsState(k.text / 100f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "text")
        MaterialExpressiveTheme(colorScheme = colors, motionScheme = motion) { CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * text), content = content) }
    }
}

/** The black hole around the camera, seen from above. */
val HoleKinds = listOf("rings" to "Fine rings", "vortex" to "Vortex", "band" to "Bright band")
val CapEffects = listOf("none" to "None", "pixels" to "Pixels", "halo" to "Halo", "waves" to "Waves", "rain" to "Rain", "dots" to "Dots")
/** A quiet moving background for the open card. Only drawn while the card is open. */
@Composable fun CapEffect(kind: String, color: Color, modifier: Modifier) {
    if (kind == "none") return
    val now = remember { mutableFloatStateOf(0f) }; val c = LocalContext.current; val moves = remember { android.animation.ValueAnimator.areAnimatorsEnabled() && !c.getSystemService(android.os.PowerManager::class.java).isPowerSaveMode }
    if (moves) LaunchedEffect(Unit) { val from = withFrameNanos { it }; paced(1) { now.floatValue = (it - from) / 1e9f } }
    Canvas(modifier) { effect(kind, color, now.floatValue) }
}
private fun noise(x: Int, y: Int) = ((x * 73856093 xor y * 19349663) * 83492791).let { (it ushr 8 and 0xFFFF) / 65535f }
private fun DrawScope.effect(kind: String, color: Color, t: Float) { when (kind) {
    "pixels" -> { val s = 16.dp.toPx(); for (x in 0..(size.width / s).toInt()) for (y in 0..(size.height / s).toInt()) { val a = (sin(t * (.6f + noise(x, y)) + noise(y, x) * 6.28f) * .5f + .5f).pow(3) * .22f; drawRoundRect(color.copy(alpha = a), Offset(x * s + 1.dp.toPx(), y * s + 1.dp.toPx()), Size(s - 2.dp.toPx(), s - 2.dp.toPx()), CornerRadius(3.dp.toPx())) } }
    "dots" -> { val s = 18.dp.toPx(); for (x in 0..(size.width / s).toInt()) for (y in 0..(size.height / s).toInt()) { val r = (sin(t * 1.4f - (x + y) * .5f) * .5f + .5f); drawCircle(color.copy(alpha = .20f), r * 3.dp.toPx() + .5f, Offset((x + .5f) * s, (y + .5f) * s)) } }
    "halo" -> { val r = size.width * (.55f + .08f * sin(t)); val at = Offset(size.width * (.5f + .25f * sin(t * .4f)), size.height * .95f); drawCircle(Brush.radialGradient(listOf(color.copy(alpha = .38f), Color.Transparent), at, r), r, at) }
    "waves" -> repeat(3) { i -> val w = Path(); val base = size.height * (.62f + .13f * i); w.moveTo(0f, size.height); for (n in 0..24) { val x = size.width * n / 24; w.lineTo(x, base + sin(n * .42f + t * (.8f + .3f * i) + i * 2) * 8.dp.toPx()) }; w.lineTo(size.width, size.height); w.close(); drawPath(w, color.copy(alpha = .10f)) }
    "rain" -> repeat(26) { i -> val x = noise(i, 3) * size.width; val v = .25f + .35f * noise(i, 7); val y = ((noise(i, 11) + t * v) % 1.2f - .1f) * size.height; drawLine(color.copy(alpha = .22f), Offset(x, y), Offset(x, y + 12.dp.toPx()), 2.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round) }
} }

/** The outline, or how far the song, timer or download has come. */
fun DrawScope.capLine(wide: Float, ink: Color, round: Float, part: Float?, accent: Color) {
    if (wide < .02f) return
    // Between automatic and a color of your own, both are there for a moment.
    val o = wide.dp.toPx(); val auto = if (part != null) accent else Color.White.copy(alpha = (.10f + .08f * (wide - 1)).coerceIn(.02f, 1f)); val color = if (ink.alpha <= 0f) auto else androidx.compose.ui.graphics.lerp(auto, ink.copy(alpha = 1f), ink.alpha)
    val r = CornerRadius((round - o / 2).coerceAtLeast(0f)); val box = androidx.compose.ui.geometry.RoundRect(o / 2, o / 2, size.width - o / 2, size.height - o / 2, r)
    if (part == null) { drawRoundRect(color, Offset(o / 2, o / 2), Size(size.width - o, size.height - o), r, Stroke(o)); return }
    val all = Path().apply { addRoundRect(box) }; val m = androidx.compose.ui.graphics.PathMeasure().apply { setPath(all, true) }; val done = Path(); m.getSegment(0f, m.length * part.coerceIn(0f, 1f), done)
    drawPath(all, color.copy(alpha = .2f), style = Stroke(o)); drawPath(done, color, style = Stroke(o, cap = androidx.compose.ui.graphics.StrokeCap.Round))
}
