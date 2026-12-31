@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package com.glintwork.app

import android.animation.ValueAnimator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.flow.drop
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable fun HiLightScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val light = HiLight.get(LocalContext.current); val hears = Capsule.get(LocalContext.current).hears
    val buzz = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    val running = Link.helper != null
    val none = light.has == HiLight.Has.No
    val extra = rememberMore(); var which by remember { mutableIntStateOf(0) }
    // The real lights follow every change, also a reset or a saved look.
    LaunchedEffect(Unit) { snapshotFlow { light.look.write().toString() }.drop(1).collect { light.send() } }
    Page("HiLight", back, Modifier.growsFrom(route)) {
        item { Ring(light, Modifier.rise(0)) }
        if (none) item {
            Surface(Modifier.rise(1).padding(top = 12.dp).fillMaxWidth(), RoundedCornerShape(36.dp), c.secondaryContainer, c.onSecondaryContainer) {
                Column(Modifier.padding(24.dp, 18.dp)) {
                    Text("Not on this phone", style = MaterialTheme.typography.titleLarge)
                    Text("${HiLight.ONLY_ON} You can still try the effects in the preview above.", style = MaterialTheme.typography.bodyLarge)
                }
            }
        } else if (!running) item { HelperCard(Modifier.rise(1).padding(top = 12.dp).growsFrom("setup/hilight")) { open("setup/hilight") } }
        item {
            val on = light.glowing
            Surface(Modifier.rise(2).padding(top = 12.dp).fillMaxWidth(), RoundedCornerShape(40.dp), c.surfaceContainer) {
                Row(Modifier.toggleable(on, enabled = !none, role = Role.Switch) {
                    if (none) Unit else if (!running) open("setup/hilight") else { light.set(it); buzz.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff) }
                }.heightIn(min = 80.dp).padding(24.dp, 12.dp, 16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (on) "On" else if (light.on && !none) "Paused" else "Off", style = MaterialTheme.typography.titleLarge)
                        val why = if (light.on && !running) "Waiting for the helper" else if (on && light.hushed) "Dark until quiet hours end" else ""
                        if (why.isNotEmpty()) Text(why, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(on, null, Modifier.graphicsLayer { scaleX = 1.2f; scaleY = 1.2f }.padding(end = 6.dp), enabled = !none, thumbContent = if (on) ({ LineIcon(Icons.check, SwitchDefaults.IconSize) }) else null,
                        colors = SwitchDefaults.colors(checkedTrackColor = Amber, checkedThumbColor = OnAmber, checkedIconColor = Amber))
                }
            }
        }
        item { Heading("Effect", Modifier.rise(3)) }
        item { Choices(Effect.entries.mapIndexed { i, e -> i to e.label }, light.effect, Modifier.rise(4)) { light.effect = it } }
        if (light.effect != Effect.RAINBOW.ordinal && light.each.isEmpty()) item { Box(Modifier.rise(5)) { ColorPick("Color", light.color, null) { light.color = it } } }
        item { val e = Effect.entries[light.effect]; Column(Modifier.rise(6).padding(top = 20.dp).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) {
            Amount("Brightness", light.level, 10..100, "${light.level}%") { light.level = it }
            if (e != Effect.SOLID) Amount("Speed", light.speed, 25..200, "${light.speed}%") { light.speed = it }
            if (e == Effect.COMET) Amount("Comet length", light.size, 1..8, "${light.size}") { light.size = it }
            if (e in listOf(Effect.COMET, Effect.CHASE, Effect.WAVE, Effect.RAINBOW)) Toggle(1, 3, "Other direction", "", Icons.loop, light.back) { light.back = it } } }
        more(extra) {
            if (light.effect != Effect.RAINBOW.ordinal) {
                if (light.each.isEmpty()) item { ColorPick("Fade to a second color", light.second, "None") { light.second = it } }
                item { Column(Modifier.padding(top = 16.dp)) { Toggle(0, 1, "A color for each light", "Tap a light below, then pick its color", Icons.drop, light.each.isNotEmpty()) { light.each = if (it) light.colors().joinToString(",") else "" } } }
                if (light.each.isNotEmpty()) { item { val now = light.colors(); Row(Modifier.fillMaxWidth().padding(top = 12.dp).selectableGroup(), Arrangement.SpaceBetween) { now.forEachIndexed { i, v ->
                        Box(Modifier.size(40.dp).clip(if (i == which) RoundedCornerShape(12.dp) else CircleShape).background(Color(v)).selectable(i == which, role = Role.RadioButton) { which = i }.semantics { contentDescription = "Light ${i + 1}" }, Alignment.Center) { if (i == which) CompositionLocalProvider(LocalContentColor provides if (bright(v)) Color(0xFF10211D) else Color.White) { LineIcon(Icons.check, 18.dp) } } } } }
                    item { ColorPick("Light ${which + 1}", light.colors()[which], null) { light.each = light.colors().also { a -> a[which] = it }.joinToString(",") } } }
            }
        }
        looks(light.look)
        item {
            Text("The lights glow until you turn this off, and dim a little after 20 seconds. Android's own HiLight effects, such as for calls, pause while it's on.",
                Modifier.rise(8).padding(8.dp, 16.dp, 8.dp, 0.dp), c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        if (!none) hiLightMore(light, hears, open)
        item { Heading("About this module") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                SegmentRow(0, 2, "Uses the helper", "Android doesn't let normal apps control these lights") { Blob(MaterialShapes.Cookie6Sided, 48.dp, c.primaryContainer, c.onPrimaryContainer, it) { LineIcon(Icons.shield, 22.dp) } }
                SegmentRow(1, 2, "Built on Pixel Halo", "By shashankanil, MIT license", onClick = { open("project/Pixel Halo") }) { Blob(MaterialShapes.Sunny, 48.dp, c.primaryContainer, c.onPrimaryContainer, it) { LineIcon(Icons.heart, 22.dp) } }
            }
        }
    }
}

/** The eight lights, drawn with the same math as the real ones. */
@Composable private fun Ring(light: HiLight, modifier: Modifier) {
    val moving = remember { ValueAnimator.areAnimatorsEnabled() }
    val now = remember { mutableLongStateOf(1500L) }
    if (moving) LaunchedEffect(Unit) { while (true) withFrameNanos { now.longValue = System.currentTimeMillis() } }
    val dim = animateFloatAsState(if (light.glowing || light.has == HiLight.Has.No) 1f else .35f, MaterialTheme.motionScheme.slowEffectsSpec(), label = "dim")
    Surface(modifier.fillMaxWidth().height(248.dp).semantics { contentDescription = "Preview of the eight HiLight lights" }, RoundedCornerShape(48.dp), Color(0xFF0A1F1C)) {
        Canvas(Modifier.fillMaxSize()) {
            val cols = Effects.render(Effect.entries[light.effect], light.colors(), .35f + .65f * light.brightness, now.longValue, light.speed, light.size, light.back)
            val far = 78.dp.toPx(); val r = 13.dp.toPx()
            cols.forEachIndexed { i, rgb ->
                val a = i * PI / 4 - PI / 2
                val at = center + Offset((far * cos(a)).toFloat(), (far * sin(a)).toFloat())
                val col = Color(rgb)
                drawCircle(Brush.radialGradient(listOf(col.copy(alpha = .55f * dim.value), Color.Transparent), at, r * 2.6f), r * 2.6f, at, blendMode = BlendMode.Plus)
                drawCircle(Color(0xFF16302B), r, at); drawCircle(col.copy(alpha = dim.value), r, at, blendMode = BlendMode.Plus)
            }
            drawCircle(Color(0xFF1C3631), 40.dp.toPx()); drawCircle(Color(0xFFE3F3E6), 18.dp.toPx(), alpha = .85f)
        }
    }
}

/** A circle that turns into a cookie when picked. */
@Composable fun Dot(name: String, color: Color, on: Boolean, pick: () -> Unit) {
    val m = MaterialTheme.motionScheme
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val p = animateFloatAsState(if (on) 1f else 0f, m.defaultSpatialSpec(), label = "morph")
    val pop = animateFloatAsState(if (on) 1f else 0f, m.fastSpatialSpec(), label = "check")
    val press = animateFloatAsState(if (pressed) .86f else 1f, m.fastSpatialSpec(), label = "press")
    Box(Modifier.size(60.dp).selectable(on, src, null, role = Role.RadioButton, onClick = pick).semantics { contentDescription = name }, Alignment.Center) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { scaleX = press.value; scaleY = press.value }) {
            rotate(p.value * 40) { scale(size.width, size.height, Offset.Zero) { drawPath(morph.toPath(p.value.coerceIn(0f, 1f)).asComposePath(), color) } }
        }
        Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) { CompositionLocalProvider(LocalContentColor provides Color(0xFF1B1200)) { LineIcon(Icons.check, 26.dp) } }
    }
}
