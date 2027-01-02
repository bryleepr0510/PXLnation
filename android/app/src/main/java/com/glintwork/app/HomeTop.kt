@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val Everything = Sections.flatMap { s -> s.modules.filter { it.route != null }.map { it to s } }
/** Also the ones that moved into another feature. */
val Findable = Everything + Merged.map { it to Sections[0] }

/** The modules on the home screen. Everyone can choose their own. */
class HomeTop private constructor(private val c: Context) {
    private var picked by Kept(c.getSharedPreferences("look", Context.MODE_PRIVATE), "home.top", "")
    /** Pixel pals stand in on phones without the lights. */
    private val first get() = listOf("capsule", "glow", "edges", "navpill", "constellation", "stardust", *(if (HiLight.get(c).has == HiLight.Has.No) arrayOf("pal", "scenes") else arrayOf("hilight", "pal")))
    /** A switch flipped off and on again saved the first cards of that time, which wasn't a choice. Cleared once, so anyone can still pick exactly those cards later. */
    private var tidied by Kept(c.getSharedPreferences("look", Context.MODE_PRIVATE), "home.tidied", false)
    init { if (!tidied) { val old = setOf("capsule", "glow", "edges", "scenes"); if (picked.split(',').toSet().let { it == old + "hilight" || it == old + "pal" }) picked = ""; tidied = true } }
    val routes: List<String> get() = if (picked.isEmpty()) first else picked.split(',').filter { r -> Findable.any { it.first.route == r } }
    fun set(route: String, on: Boolean) { picked = (routes - route + listOfNotNull(route.takeIf { on })).joinToString(",").ifEmpty { "none" } }
    companion object { @Volatile private var one: HomeTop? = null; fun get(c: Context) = one ?: HomeTop(c.applicationContext).also { one = it } }
}

/** Dark in both themes, so the lights show. A little lighter than the dark page behind it. */
val Night @Composable get() = if (MaterialTheme.colorScheme.background.luminance() < .5f) Color(0xFF1B2925) else Color(0xFF0C1614)

@Composable fun isOn(route: String): Boolean { val x = LocalContext.current; val live = Capsule.get(x).live
    return when (route) { "capsule" -> Capsule.get(x).showing; "glow" -> live && Extras.get(x).glow; "edges" -> live && Extras.get(x).edges; "navpill" -> live && NavLook.get(x).on; "constellation" -> live && Capsule.get(x).hears && DeckLook.get(x).on; "hilight" -> HiLight.get(x).glowing; "nebula" -> Capsule.get(x).showing && CapLook.get(x).let { it.edges != "off" }; "stardust" -> CapLook.get(x).dusts && Capsule.get(x).showing || CapLook.get(x).shimmer != "off" && DeckLook.get(x).dust && isOn("constellation"); "pal" -> live && More.get(x).pal; "wave" -> live && More.get(x).wave; "popups" -> Capsule.get(x).showing && CapLook.get(x).notes; else -> false } }

/** The capsule itself, drawn with the person's own choices. */
@Composable fun CapsuleHero(modifier: Modifier, open: (String) -> Unit) {
    val k = CapLook.get(LocalContext.current); val go = { open("capsule/home") }
    val on = isOn("capsule"); val beside = LocalDensity.current.fontScale <= 1.3f
    val art: @Composable (Modifier) -> Unit = { m -> Box(m.clearAndSetSemantics {}) {
        CapTheme(k, Example.song) { Island(Example, k, true, false, 24.dp, 44.dp, Hands({}, {}, {}, {}), out0 = true) }
        // The whole card is one button, so touches don't reach the capsule on it.
        Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null, onClick = go)) } }
    val words: @Composable (Modifier) -> Unit = { m -> Column(m) { Text("Event Horizon", style = MaterialTheme.typography.titleLarge); Text(if (on) "On. Around the camera" else "Around the camera", style = MaterialTheme.typography.bodyMedium) } }
    SpringCard(List(4) { 30.dp }, Color(0xFF17483F), modifier.fillMaxWidth().growsFrom("capsule/home"), Color(0xFFD9FBEF), go) { _ ->
        if (beside) Row(Modifier.heightIn(min = 92.dp), verticalAlignment = Alignment.CenterVertically) { art(Modifier.width(184.dp).height(92.dp)); words(Modifier.weight(1f).padding(end = 14.dp)) }
        else Column { art(Modifier.fillMaxWidth().height(92.dp)); words(Modifier.padding(18.dp, 0.dp, 18.dp, 16.dp)) }
    }
}

@Composable fun TopCard(m: Module, s: Section, place: Pair<Boolean, Boolean>, modifier: Modifier, open: (String) -> Unit) {
    val x = LocalContext.current; val r = m.route!!; val route = "$r/home"; val on = isOn(r); val (card, ink) = hue(s); val spec = MaterialTheme.motionScheme.slowEffectsSpec<Color>()
    val shows = r == "glow" || r == "hilight" || r == "navpill" || r == "constellation" || r == "nebula" || r == "stardust" || r == "wave" || r == "scenes" || r == "pal"
    val plain = Plain[r]
    val bg by animateColorAsState(if (shows) Night else if (on) Amber else card, spec, label = "card"); val fg by animateColorAsState(if (shows) Color(0xFFE3F3EC) else if (on) OnAmber else ink, spec, label = "ink")
    val (upper, left) = place; val tight = if (upper) (if (left) 2 else 3) else (if (left) 1 else 0)
    val moves = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }; val t = remember { mutableFloatStateOf(0f) }
    if ((r == "glow" || r == "hilight") && moves) LaunchedEffect(Unit) { val from = withFrameNanos { it }; while (true) withFrameNanos { t.floatValue = (it - from) / 1e9f } }
    val d = LocalDensity.current.density; val look = Extras.get(x).glowLook; val painter = remember(d) { GlowPainter(look, NavLook.get(x), d * .55f) }
    val art = if (r == "scenes") cosmos(moves) else if (r != "glow") Modifier else Modifier.drawBehind { val span = look.total / 1000f + .6f; val at = if (moves) (t.floatValue % span) / (span - .6f) else .5f; painter.clock = t.floatValue
        drawIntoCanvas { painter.draw(it.nativeCanvas, size.width, size.height, 30.dp.toPx(), at.coerceAtMost(1f), look.tone(NavLook.get(x)), !moves) } }
    SpringCard(List(4) { if (it == tight) 10.dp else 30.dp }, bg, modifier.fillMaxHeight().growsFrom(route), fg, { open(route) }) { pressed ->
        // The box keeps the card from stretching the picture, so the pill stays above the name.
        if (r == "navpill") Box { PillArt() } else if (r == "stardust") DustArt()
        Column(art.fillMaxWidth().heightIn(min = sized(108.dp, 148.dp)).padding(sized(14.dp, 16.dp)), Arrangement.SpaceBetween) {
            if (r == "navpill") Spacer(Modifier.height(sized(38.dp, 56.dp))) else if (r == "stardust") Spacer(Modifier.height(sized(52.dp, 76.dp))) else if (r == "hilight") Lights(HiLight.get(x)) { if (moves) (t.floatValue * 1000).toLong() + 1500 else 1500L } else if (r == "glow" || r == "scenes") Spacer(Modifier.height(sized(40.dp, 56.dp))) else CardArt(r, fg, bg)
            Column(Modifier.padding(top = sized(6.dp, 14.dp))) {
                Text(m.name, style = MaterialTheme.typography.titleLarge)
                Text(if (on) (if (plain != null) "On. $plain" else "On") else plain ?: m.what, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** The person's own pill, drawn by the same code as the real one. */
@Composable fun PillArt() { val k = NavLook.get(LocalContext.current)
    val state = listOf(k.style, k.one, k.two, k.three, k.wide, k.thick, k.power, k.moves, k.rim, k.follows, k.match)
    val big = LocalRoomy.current
    androidx.compose.ui.viewinterop.AndroidView({ PillView(it, k, true).apply { lift = if (big) 54f else 26f; narrow = 128f } }, Modifier.fillMaxWidth().height(sized(56.dp, 100.dp)).clearAndSetSemantics {}) { v -> state.size; v.kick() } }

/** The eight lights, in the colors and movement chosen for them. */
@Composable private fun Lights(light: HiLight, ms: () -> Long) = Canvas(Modifier.size(sized(42.dp, 56.dp))) {
    val far = size.width * .357f; val r = size.width * .0714f
    Effects.render(Effect.entries[light.effect], light.colors(), .35f + .65f * light.brightness, ms(), light.speed, light.size, light.back).take(8).forEachIndexed { i, rgb ->
        val a = i * PI / 4 - PI / 2; val at = center + Offset((far * cos(a)).toFloat(), (far * sin(a)).toFloat()); val col = Color(rgb or (0xFF shl 24))
        drawCircle(Brush.radialGradient(listOf(col.copy(alpha = .6f), Color.Transparent), at, r * 2.6f), r * 2.6f, at, blendMode = BlendMode.Plus)
        drawCircle(Color(0xFF16302B), r, at); drawCircle(col, r, at, blendMode = BlendMode.Plus)
    }
    drawCircle(Color(0xFF1C3631), size.width * .196f)
}

/** One of the six groups, in its own color and shape, with a taste of what is inside. */
@Composable fun GroupRow(i: Int, n: Int, s: Section, modifier: Modifier, open: (String) -> Unit) { val (card, ink) = hue(s); val all = s.modules.filter { it.route != null }
    SegmentRow(i, n, s.name, all.take(2).joinToString { it.name } + " and ${all.size - 2} more", modifier.growsFrom("section/${s.id}/row"), { open("section/${s.id}/row") }) { Blob(s.shape, 50.dp, card, ink, it) { LineIcon(s.icon, 24.dp) } } }

@Composable fun ChooseRow(modifier: Modifier, open: (String) -> Unit) { val c = MaterialTheme.colorScheme
    SegmentRow(0, 1, "Choose your main screen", "Pick which features sit at the top", modifier.growsFrom("topset/row"), { open("topset/row") }) { Blob(androidx.compose.material3.MaterialShapes.Cookie9Sided, 48.dp, c.secondaryContainer, c.onSecondaryContainer, it) { LineIcon(Icons.heart, 22.dp) } } }

@Composable fun MoreScreen(route: String, open: (String) -> Unit, back: () -> Unit) = Page("All modules", back, Modifier.growsFrom(route)) {
    itemsIndexed(Sections) { i, s -> GroupRow(i, Sections.size, s, Modifier.padding(bottom = 3.dp).rise(i), open) }
    item { ChooseRow(Modifier.rise(7).padding(top = 12.dp), open) }
}

@Composable fun TopPickScreen(route: String, back: () -> Unit) { val h = HomeTop.get(LocalContext.current)
    Page("Your main screen", back, Modifier.growsFrom(route)) {
        item { Text("Turn on what you use most. Everything else stays in the groups below.", Modifier.rise(0).padding(horizontal = 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge) }
        Sections.forEachIndexed { at, s -> val all = s.modules.filter { it.route != null }
            item { Heading(s.name, Modifier.rise(at + 1)) }
            itemsIndexed(all) { i, m -> Toggle(i, all.size, m.name, m.what, m.icon ?: s.icon, m.route in h.routes, Modifier.padding(bottom = 3.dp)) { h.set(m.route!!, it) } } }
    }
}
