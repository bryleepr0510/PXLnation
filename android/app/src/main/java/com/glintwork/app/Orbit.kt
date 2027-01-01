@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.animation.ValueAnimator
import android.os.SystemClock
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.viewinterop.AndroidView
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Android's own switch for changing the brightness. The helper doesn't need it. */
fun mayLight(c: Context) = Link.helper != null || Settings.System.canWrite(c)
fun askLight(c: Context) { runCatching { c.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.fromParts("package", c.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { Link.log("cannot open the brightness switch") } }
/** Whether a strip that is on changes the brightness. */
fun Extras.lights() = (right.on && right.to == "bright") || (left.on && left.to == "bright")

/** True while brightness still waits for that switch. Looks again when you come back from Android's page. */
@Composable fun waitsForLight(): Boolean { val x = LocalContext.current; var may by remember { mutableStateOf(mayLight(x)) }
    LifecycleResumeEffect(Link.helper) { may = mayLight(x); onPauseOrDispose { } }
    return !may && Extras.get(x).lights() }

@Composable fun LightRow(modifier: Modifier = Modifier) { val x = LocalContext.current; val c = MaterialTheme.colorScheme
    SegmentRow(0, 1, "Let Orbit change the brightness", "Turn on one switch on Android's next page, then come back", modifier, { askLight(x) }) { Blob(MaterialShapes.Cookie7Sided, 48.dp, c.primary, c.onPrimary, it) { LineIcon(Icons.light, 22.dp) } } }

/** How far the finger in the picture is, 0 to 1. It rests a moment at both ends, as a real one would. */
private fun slid(): Float { val w = .5f - .5f * cos(SystemClock.uptimeMillis() % 560_000 / 1000f * 2f * PI.toFloat() / 5.6f); return .12f + .8f * w * w * (3 - 2 * w) }

/** The strip while a finger slides along it. With [real] it follows the chosen options, otherwise it shows the look that matches Event Horizon. */
private class OrbitStrip(c: Context, private val real: Boolean) : android.view.View(c) {
    private val x = Extras.get(c); private val nav = NavLook.get(c); private val ink = StripInk(x, nav, CapLook.get(c)); private val moves = ValueAnimator.areAnimatorsEnabled()
    init { requestedFrameRate = 60f; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    override fun onDraw(g: android.graphics.Canvas) { val dp = resources.displayMetrics.density; val d = dp * (height / (150f * dp)).coerceIn(.55f, 1.15f)
        val match = !real || x.stripMatch; val w = (if (real) x.thick + 5 else 9) * d; val lens = if (!real || x.stripLens) ink.round(w, if (real) x.lensForce else 75, d) else 0f; val long = height * .76f
        ink.draw(g, width - (if (lens > 0) 30 else 14) * d, height / 2f, true, w, long, long * (.5f - (if (moves) slid() else .7f)) * 1.08f, lens, d, 1f, match, !real || x.stripSparkle, if (match) nav.hue else x.stripColor, moves)
        if (moves) postInvalidateOnAnimation() }
}

/** Orbit at work: the strip bulges around a finger that slides along it, the level follows, and so does the light. */
@Composable fun OrbitArt(modifier: Modifier, real: Boolean = false, light: Boolean = true) { val c = LocalContext.current; val x = Extras.get(c); val nav = NavLook.get(c); val moves = remember { ValueAnimator.areAnimatorsEnabled() }; var at by remember { mutableFloatStateOf(.7f) }
    if (moves) LaunchedEffect(Unit) { while (true) withFrameNanos { at = slid() } }
    val match = !real || x.stripMatch; val hue = Color(if (match) nav.hue else x.stripColor); val body = if (match) Color(nav.body) else Color(0xFF0E1413)
    Box(modifier.clearAndSetSemantics {}) {
        if (light) Canvas(Modifier.matchParentSize()) { drawRect(Brush.radialGradient(listOf(hue.copy(alpha = .05f + .34f * at), Color.Transparent), Offset(size.width, size.height / 2), size.height * 1.5f)) }
        key(real, if (real) listOf(x.thick, x.stripMatch, x.stripColor, x.stripSparkle, x.stripLens, x.lensForce) else 0) { AndroidView({ OrbitStrip(it, real) }, Modifier.matchParentSize()) }
        // The level, as it stands beside the finger.
        Canvas(Modifier.matchParentSize()) { val u = (size.height / 150f).coerceIn(.55f * density, 1.15f * density); val w = 42 * u; val h = size.height * .8f; val left = size.width - 78 * u - w; val top = (size.height - h) / 2; val r = CornerRadius(17 * u)
            for (i in 3 downTo 1) drawRoundRect(hue.copy(alpha = .09f), Offset(left - i * 2.4f * u, top - i * 2.4f * u), Size(w + i * 4.8f * u, h + i * 4.8f * u), CornerRadius((17 + i * 2.4f) * u))
            drawRoundRect(body, Offset(left, top), Size(w, h), r); if (match) drawRoundRect(hue, Offset(left, top), Size(w, h), r, style = Stroke(1.2f * u))
            val i = 7 * u; val a = Offset(left + i, top + i); val t = Size(w - 2 * i, h - 2 * i); val q = CornerRadius(11 * u); drawRoundRect(hue.copy(alpha = .16f), a, t, q)
            clipRect(top = a.y + t.height * (1 - at)) { drawRoundRect(hue, a, t, q) }
            val sun = Offset(left + w / 2, a.y + t.height - 15 * u); val ink = if (at * t.height > 15 * u) Color(0xFF0B1F1A) else Color(0xFFDCE8E4); drawCircle(ink, 3.4f * u, sun)
            for (n in 0 until 8) { val z = n * PI.toFloat() / 4; val f = 5.6f * u; val o = f + (.8f + 2f * at) * u; drawLine(ink, sun + Offset(cos(z) * f, sin(z) * f), sun + Offset(cos(z) * o, sin(z) * o), 1.5f * u, StrokeCap.Round) } }
    } }

/** Orbit gets a wide card of its own: it saves pulling down the shade twice. */
@Composable fun OrbitHero(on: Boolean, modifier: Modifier, open: (String) -> Unit) {
    val x = Extras.get(LocalContext.current); val beside = LocalDensity.current.fontScale <= 1.3f; val light = x.lights()
    val say = (if (on) "On. " else "") + if (light) "Brightness, right by your volume buttons" else "Edge swipes. Slide or hold along the sides"
    val words: @Composable (Modifier) -> Unit = { m -> Column(m) { Text("Orbit", style = MaterialTheme.typography.titleLarge); Text(say, style = MaterialTheme.typography.bodyMedium) } }
    SpringCard(List(4) { 30.dp }, Night, modifier.fillMaxWidth().growsFrom("edges/home"), Color(0xFFE3F3EC), { open("edges/home") }) { _ ->
        if (beside) Row(Modifier.heightIn(min = 92.dp), verticalAlignment = Alignment.CenterVertically) { words(Modifier.weight(1f).padding(18.dp, 12.dp, 8.dp, 12.dp)); OrbitArt(Modifier.width(156.dp).height(92.dp)) }
        else Column { OrbitArt(Modifier.align(Alignment.End).width(156.dp).height(92.dp), light = false); words(Modifier.padding(18.dp, 8.dp, 18.dp, 16.dp)) }
    }
}
