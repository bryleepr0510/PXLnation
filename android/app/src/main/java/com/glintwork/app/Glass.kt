@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.content.Context
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.view.SurfaceControl
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** The sides of the screen bend what passes under them, like the rounded edge of a pane of glass. */
/**
 * Only in test builds for now. On a real Pixel 11 Pro, Android stopped updating its list of touchable windows while this was on,
 * so touches went to the app that was open before. It must not come back until that is solved on a real phone.
 */
val GlassReady = BuildConfig.DEBUG

class GlassLook private constructor(c: Context) {
    private val p = c.getSharedPreferences("edgeglass", Context.MODE_PRIVATE)
    var on by Kept(p, "on", false); val look = Group(p, "glass")
    /** In dp, and how much the middle of it is enlarged. */ var wide by look.keep("wide", 40); var force by look.keep("force", 50)
    var side by look.keep("side", "both")
    val apps = AppRule(p, "glass", "Glass edge")
    companion object { @Volatile private var one: GlassLook? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: GlassLook(c.applicationContext).also { one = it } } }
}

/**
 * Where the glass takes its picture from at [u], both from 0 to 1 across its width. Enlarged in the middle and gently squeezed on both sides.
 * It starts and ends exactly like the screen around it, so there is no visible border.
 */
fun glassFrom(u: Double, force: Double) = u + force / (4 * PI) * (sin(2 * PI * u) - sin(4 * PI * u) / 2)

/** The helper's part: Android shows a live copy of its own screen in narrow, stretched slices. The picture itself never reaches the helper or the app. */
internal class GlassPane(private val windows: Any, private val log: (String) -> Unit) {
    private class Slice(val copy: SurfaceControl, val left: Int, val right: Int, val start: Int, val band: Int)
    private val hand = Executors.newSingleThreadExecutor { Thread(it, "glass").apply { isDaemon = true } }
    private val sc = SurfaceControl::class.java; private val real = Float::class.javaPrimitiveType!!; private val whole = Int::class.javaPrimitiveType!!; private val flag = Boolean::class.javaPrimitiveType!!
    private val tx = SurfaceControl.Transaction::class.java
    private val matrix by lazy { tx.getMethod("setMatrix", sc, real, real, real, real) }
    private val mirror by lazy { windows.javaClass.getMethod("mirrorDisplay", whole, sc) }
    private val box = SurfaceControl.Builder::class.java.getMethod("setContainerLayer")
    /** On its own it is nowhere on the screen. The app hangs it into the place Android has for accessibility overlays. */
    val frame by lazy { SurfaceControl.Builder().setName("PXLnation glass").also { box.invoke(it) }.build().also { f -> SurfaceControl.Transaction().use { t -> t.setVisibility(f, true)
        // Screenshots stay straight. Our own tests switch this off to see the glass.
        if (System.getenv("GLASS_SHOT") == null) runCatching { tx.getMethod("setSkipScreenshot", sc, flag).invoke(t, f, true) }; t.apply() } } }
    /** Android lets go of a surface once it is sent as an answer, so the app gets a second handle and ours stays good. */
    fun handOver() = SurfaceControl().also { sc.getMethod("copyFrom", sc, String::class.java).invoke(it, frame, "glass") }
    private fun SurfaceControl() = sc.getDeclaredConstructor().apply { isAccessible = true }.newInstance() as SurfaceControl
    private var all = emptyList<SurfaceControl>(); private var slices = emptyList<Slice>(); private var shape = emptyList<Int>(); private var force = 0.0

    /** A [band] of 0 takes the glass away. Sizes are in pixels, [sides] is 1 for left, 2 for right and 3 for both. */
    fun show(band: Int, percent: Int, sides: Int, w: Int, top: Int, bottom: Int) { hand.execute { runCatching {
        val wants = if (band == 0) emptyList() else listOf(band, sides, w, top, bottom)
        if (wants != shape) { if (slices.isNotEmpty()) { if (wants.isEmpty()) bend(0.0); clear() }; if (wants.isNotEmpty()) build(band, sides, w, top, bottom); shape = wants; log("glass $wants") }
        if (wants.isNotEmpty()) bend(percent / 100.0)
    }.onFailure { clear(); shape = emptyList(); log("no glass: ${generateSequence(it) { e -> e.cause }.last()}") } } }

    private fun build(band: Int, sides: Int, w: Int, top: Int, bottom: Int) {
        val t = SurfaceControl.Transaction(); val made = mutableListOf<SurfaceControl>(); val cut = mutableListOf<Slice>(); all = made
        val n = (band / 7).coerceIn(6, 16)
        for (right in listOf(false, true)) if (sides and (if (right) 2 else 1) != 0) { val start = if (right) w - band else 0
            repeat(n) { i -> val l = start + i * band / n; val r = start + (i + 1) * band / n
                val cell = SurfaceControl.Builder().setName("PXLnation glass $i").setParent(frame).also { box.invoke(it) }.build(); made += cell
                val copy = SurfaceControl()
                check(mirror.invoke(windows, 0, copy) == true && copy.isValid) { "Android gave no copy" }; made += copy
                // One pixel under the next slice, so no gap can show between them.
                t.setCrop(cell, Rect(l, top, minOf(r + 1, start + band), bottom)); t.setLayer(cell, i); t.setVisibility(cell, true); t.reparent(copy, cell); t.setVisibility(copy, true)
                cut += Slice(copy, l, r, start, band) } }
        slices = cut; force = 0.0; set(t, 0.0); t.apply()
    }
    private fun set(t: SurfaceControl.Transaction, f: Double) = slices.forEach { s -> val a = s.start + glassFrom((s.left - s.start) / s.band.toDouble(), f) * s.band; val b = s.start + glassFrom((s.right - s.start) / s.band.toDouble(), f) * s.band
        val k = ((s.right - s.left) / (b - a)).toFloat(); matrix.invoke(t, s.copy, k, 0f, 0f, 1f); t.setPosition(s.copy, (s.left - a * k).toFloat(), 0f) }
    /** The glass swells and flattens, and never pops in or out. */
    private fun bend(to: Double) { val from = force; if (from == to) return; val steps = 18
        for (i in 1..steps) { val u = i / steps.toDouble(); force = from + (to - from) * u * u * (3 - 2 * u); SurfaceControl.Transaction().use { set(it, force); it.apply() }; Thread.sleep(16) }; force = to }
    private fun clear() { SurfaceControl.Transaction().use { t -> all.forEach { if (it.isValid) t.reparent(it, null) }; t.apply() }; all.forEach { it.release() }; all = emptyList(); slices = emptyList(); force = 0.0 }
}

private const val PANE = """
uniform shader picture; uniform float w; uniform float band; uniform float force; uniform float2 sides;
float from(float u) { return u + force / 12.56637 * (sin(6.283185 * u) - sin(12.56637 * u) * 0.5); }
half4 main(float2 p) {
    float x = p.x;
    if (sides.x > 0.5 && x < band) x = from(x / band) * band;
    else if (sides.y > 0.5 && x > w - band) x = w - band + from((x - w + band) / band) * band;
    return picture.eval(float2(x, p.y));
}"""

@Composable fun GlassScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val k = GlassLook.get(LocalContext.current); val c = MaterialTheme.colorScheme
    Page("Glass edge", back, Modifier.growsFrom(route)) {
        gate(Link.helper != null, false, "edgeglass", open)
        item { val pane = remember { RuntimeShader(PANE) }; val m = MaterialTheme.motionScheme
            val wide by animateFloatAsState(k.wide.toFloat(), m.defaultSpatialSpec()); val force by animateFloatAsState(k.force / 100f, m.defaultSpatialSpec())
            val go by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(5200, easing = LinearEasing)))
            Box(Modifier.rise(0).padding(bottom = 12.dp).fillMaxWidth().height(220.dp).clip(RoundedCornerShape(36.dp)).background(c.secondaryContainer).semantics { contentDescription = "Preview of a list scrolling under the glass" }
                .graphicsLayer { pane.setFloatUniform("w", size.width); pane.setFloatUniform("band", wide.dp.toPx()); pane.setFloatUniform("force", force.coerceIn(0f, .8f)); pane.setFloatUniform("sides", if (k.side != "right") 1f else 0f, if (k.side != "left") 1f else 0f)
                    renderEffect = RenderEffect.createRuntimeShaderEffect(pane, "picture").asComposeRenderEffect() }) {
                Column(Modifier.wrapContentHeight(androidx.compose.ui.Alignment.Top, unbounded = true).graphicsLayer { translationY = -(go * 2 * 68).dp.toPx() }.padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp)) { repeat(7) { i ->
                    Row(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp)).background(c.surfaceBright).padding(horizontal = 8.dp), Arrangement.spacedBy(12.dp), androidx.compose.ui.Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(if (i % 2 == 0) c.primary else c.tertiary))
                        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { Box(Modifier.width(120.dp).height(10.dp).clip(CircleShape).background(c.onSurface)); Box(Modifier.width(180.dp).height(8.dp).clip(CircleShape).background(c.outlineVariant)) }
                        Box(Modifier.size(28.dp).clip(RoundedCornerShape(10.dp)).background(c.tertiaryContainer)) } } } } }
        item { Main(k.on, if (Link.helper == null) "Needs the helper to bend other apps" else "The sides bend what passes under them", "edgeglass", open) { k.on = it } }
        item { Column { Heading("Where"); Choices(listOf("both" to "Both sides", "left" to "Left", "right" to "Right"), k.side) { k.side = it } } }
        item { Sliders { Amount("Width", k.wide, 16..48, "${k.wide}") { k.wide = it }; Amount("Strength", k.force, 15..65, "${k.force}%") { k.force = it } } }
        item { Column { Heading("When"); Pick(0, 1, "Which apps", k.apps.say, Icons.grid) { open("rules/edgeglass") } } }
        item { Note("It rests in full screen apps, when the phone is sideways, on the lock screen and in Battery Saver. Your screenshots stay straight.", whole = true) }
        looks(k.look)
        ours("Which app is in front, if you choose apps. Android bends its own screen, and the picture never reaches PXLnation.")
    }
}
