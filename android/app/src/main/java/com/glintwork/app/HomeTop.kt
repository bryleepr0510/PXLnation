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

/** The modules on the home screen. Everyone can choose their own. */
class HomeTop private constructor(private val c: Context) {
    private var picked by Kept(c.getSharedPreferences("look", Context.MODE_PRIVATE), "home.top", "")
    /** Pixel pals stand in on phones without the lights. */
    private val first get() = listOf("capsule", "glow", "edges", "navpill", if (HiLight.get(c).has == HiLight.Has.No) "pal" else "hilight")
    /** A switch flipped off and on again saved the first cards of that time, which wasn't a choice. Cleared once, so anyone can still pick exactly those cards later. */
    private var tidied by Kept(c.getSharedPreferences("look", Context.MODE_PRIVATE), "home.tidied", false)
    init { if (!tidied) { val old = setOf("capsule", "glow", "edges", "scenes"); if (picked.split(',').toSet().let { it == old + "hilight" || it == old + "pal" }) picked = ""; tidied = true } }
    val routes: List<String> get() = if (picked.isEmpty()) first else picked.split(',').filter { r -> Everything.any { it.first.route == r } }
    fun set(route: String, on: Boolean) { picked = (routes - route + listOfNotNull(route.takeIf { on })).joinToString(",").ifEmpty { "none" } }
    companion object { @Volatile private var one: HomeTop? = null; fun get(c: Context) = one ?: HomeTop(c.applicationContext).also { one = it } }
}

/** Dark in both themes, so the lights show. A little lighter than the dark page behind it. */
private val Night @Composable get() = if (MaterialTheme.colorScheme.background.luminance() < .5f) Color(0xFF1B2925) else Color(0xFF0C1614)

@Composable private fun isOn(route: String): Boolean { val x = LocalContext.current; val live = Capsule.get(x).live
    return when (route) { "capsule" -> Capsule.get(x).showing; "glow" -> live && Extras.get(x).glow; "edges" -> live && Extras.get(x).edges; "navpill" -> live && NavLook.get(x).on; "hilight" -> HiLight.get(x).glowing; else -> false } }

/** The capsule itself, drawn with the person's own choices. */
@Composable fun CapsuleHero(modifier: Modifier, open: (String) -> Unit) {
    val k = CapLook.get(LocalContext.current); val go = { open("capsule/home") }
    SpringCard(listOf(36.dp, 36.dp, 36.dp, 36.dp), Color(0xFF17483F), modifier.fillMaxWidth().growsFrom("capsule/home"), Color(0xFFD9FBEF), go) { _ ->
        Column {
            Box(Modifier.fillMaxWidth().height(104.dp).clearAndSetSemantics {}) {
                CapTheme(k, Example.song) { Island(Example, k, true, false, 30.dp, 44.dp, Hands({}, {}, {}, {}), out0 = true) }
                // The whole card is one button, so touches don't reach the capsule on it.
                Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null, onClick = go))
            }
            Column(Modifier.padding(20.dp, 0.dp, 20.dp, 20.dp)) {
                Text("Capsule", style = MaterialTheme.typography.titleLarge)
                Text(if (isOn("capsule")) "On. Music, calls and timers around the camera" else "Music, calls and timers around the camera", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable fun TopCard(m: Module, s: Section, place: Pair<Boolean, Boolean>, modifier: Modifier, open: (String) -> Unit) {
    val x = LocalContext.current; val r = m.route!!; val route = "$r/home"; val on = isOn(r); val (card, ink) = hue(s); val spec = MaterialTheme.motionScheme.slowEffectsSpec<Color>()
    val shows = r == "glow" || r == "hilight" || r == "navpill"
    val bg by animateColorAsState(if (shows) Night else if (on) Amber else card, spec, label = "card"); val fg by animateColorAsState(if (shows) Color(0xFFE3F3EC) else if (on) OnAmber else ink, spec, label = "ink")
    val (upper, left) = place; val tight = if (upper) (if (left) 2 else 3) else (if (left) 1 else 0)
    val moves = remember { android.animation.ValueAnimator.areAnimatorsEnabled() }; val t = remember { mutableFloatStateOf(0f) }
    if (shows && r != "navpill" && moves) LaunchedEffect(Unit) { val from = withFrameNanos { it }; while (true) withFrameNanos { t.floatValue = (it - from) / 1e9f } }
    val d = LocalDensity.current.density; val look = Extras.get(x).glowLook; val painter = remember(d) { GlowPainter(look, d * .55f) }
    val art = if (r != "glow") Modifier else Modifier.drawBehind { val span = look.total / 1000f + .6f; val at = if (moves) (t.floatValue % span) / (span - .6f) else .5f; painter.clock = t.floatValue
        drawIntoCanvas { painter.draw(it.nativeCanvas, size.width, size.height, 36.dp.toPx(), at.coerceAtMost(1f), if (look.color != 0) look.color else 0xFFFFC23D.toInt(), !moves) } }
    SpringCard(List(4) { if (it == tight) 12.dp else 36.dp }, bg, modifier.fillMaxHeight().growsFrom(route), fg, { open(route) }) { pressed ->
        // The box keeps the card from stretching the picture, so the pill stays above the name.
        if (r == "navpill") Box { PillArt() }
        Column(art.fillMaxWidth().heightIn(min = 148.dp).padding(16.dp), Arrangement.SpaceBetween) {
            if (r == "navpill") Spacer(Modifier.height(56.dp)) else if (r == "hilight") Lights(HiLight.get(x)) { if (moves) (t.floatValue * 1000).toLong() + 1500 else 1500L } else Blob(s.shape, 56.dp, if (shows) Amber else fg, if (shows) OnAmber else bg, pressed) { LineIcon(m.icon ?: s.icon, 26.dp) }
            Column(Modifier.padding(top = 14.dp)) {
                Text(m.name, style = MaterialTheme.typography.titleLarge)
                Text(if (on) "On" else m.what, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** The person's own pill, drawn by the same code as the real one. */
@Composable private fun PillArt() { val k = NavLook.get(LocalContext.current)
    val state = listOf(k.style, k.one, k.two, k.three, k.wide, k.thick, k.power, k.moves, k.rim, k.follows, k.match)
    androidx.compose.ui.viewinterop.AndroidView({ PillView(it, k, true).apply { lift = 54f; narrow = 128f } }, Modifier.fillMaxWidth().height(100.dp).clearAndSetSemantics {}) { v -> state.size; v.kick() } }

/** The eight lights, in the colors and movement chosen for them. */
@Composable private fun Lights(light: HiLight, ms: () -> Long) = Canvas(Modifier.size(56.dp)) {
    val far = 20.dp.toPx(); val r = 4.dp.toPx()
    Effects.render(Effect.entries[light.effect], light.colors(), .35f + .65f * light.brightness, ms(), light.speed, light.size, light.back).take(8).forEachIndexed { i, rgb ->
        val a = i * PI / 4 - PI / 2; val at = center + Offset((far * cos(a)).toFloat(), (far * sin(a)).toFloat()); val col = Color(rgb or (0xFF shl 24))
        drawCircle(Brush.radialGradient(listOf(col.copy(alpha = .6f), Color.Transparent), at, r * 2.6f), r * 2.6f, at, blendMode = BlendMode.Plus)
        drawCircle(Color(0xFF16302B), r, at); drawCircle(col, r, at, blendMode = BlendMode.Plus)
    }
    drawCircle(Color(0xFF1C3631), 11.dp.toPx())
}

@Composable fun MoreCard(modifier: Modifier, open: (String) -> Unit) {
    val c = MaterialTheme.colorScheme; val top = HomeTop.get(LocalContext.current).routes
    SpringCard(List(4) { 36.dp }, c.surfaceContainer, modifier.fillMaxWidth().growsFrom("more/card"), c.onSurface, { open("more/card") }) { pressed ->
        Row(Modifier.padding(16.dp, 16.dp, 20.dp, 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Blob(androidx.compose.material3.MaterialShapes.Clover4Leaf, 56.dp, c.primaryContainer, c.onPrimaryContainer, pressed) { LineIcon(Icons.grid, 26.dp) }
            Column(Modifier.weight(1f)) { Text("More modules", style = MaterialTheme.typography.titleLarge); Text("${Everything.count { it.first.route !in top }} more, from widgets to app lock", color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
            LineIcon(Icons.next, 20.dp)
        }
    }
}

@Composable fun MoreScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val across = if (LocalDensity.current.fontScale > 1.4f) 1 else 2; val c = MaterialTheme.colorScheme
    Page("More modules", back, Modifier.growsFrom(route)) {
        itemsIndexed(Sections.chunked(across), { _, r -> r[0].id }) { row, pair ->
            Row(Modifier.padding(top = if (row == 0) 0.dp else 8.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) {
                pair.forEachIndexed { col, s -> SectionCard(s, (row % 2 == 0) to (col == 0), Modifier.weight(1f).rise(row * 2 + col), open) }
            }
        }
        item { SegmentRow(0, 1, "Choose your home screen", "Pick which modules sit on the first page", Modifier.rise(8).padding(top = 16.dp).growsFrom("topset/row"), { open("topset/row") }) {
            Blob(androidx.compose.material3.MaterialShapes.Cookie9Sided, 48.dp, c.secondaryContainer, c.onSecondaryContainer, it) { LineIcon(Icons.heart, 22.dp) } } }
    }
}

@Composable fun TopPickScreen(route: String, back: () -> Unit) { val h = HomeTop.get(LocalContext.current)
    Page("Your home screen", back, Modifier.growsFrom(route)) {
        item { Text("Turn on what you use most. Everything else stays under More modules.", Modifier.rise(0).padding(horizontal = 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge) }
        Sections.forEachIndexed { at, s -> val all = s.modules.filter { it.route != null }
            item { Heading(s.name, Modifier.rise(at + 1)) }
            itemsIndexed(all) { i, m -> Toggle(i, all.size, m.name, m.what, m.icon ?: s.icon, m.route in h.routes, Modifier.padding(bottom = 3.dp)) { h.set(m.route!!, it) } } }
    }
}
