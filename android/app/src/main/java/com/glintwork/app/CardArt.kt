package com.glintwork.app

import android.animation.ValueAnimator
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What a card on the main screen shows: the feature itself where it can be drawn small, otherwise a picture of what it does. [ink] and [paper] are the card's colors. */
@Composable fun CardArt(route: String, ink: Color, paper: Color, modifier: Modifier = Modifier) { val x = LocalContext.current; val high = sized(52.dp, 76.dp); val m = modifier.fillMaxWidth().height(high).clearAndSetSemantics {}
    when (route) {
        "pal" -> { val k = More.get(x); Box(m) { key(k.who) { AndroidView({ Pal(it, k, "idle", k.who) }, Modifier.size(high)) } } }
        "wave" -> { val k = More.get(x); Box(m) { key(k.shape, k.waveMatch) { AndroidView({ Wave(it, k, true, k.shape to "bottom") }, Modifier.fillMaxSize()) } } }
        "nebula" -> { val k = CapLook.get(x); Box(m, Alignment.Center) { CapTheme(k, Example.song) { Island(Example, k, true, false, 24.dp, high / 2, Hands({}, {}, {}, {}), out0 = true) } } }
        "constellation" -> DeckPreview(m, high.value / 185f, 200.dp)
        "widgets" -> { val two = remember { listOf("battery", "month").map { paintWidget(x, it, 200, 200).first.asImageBitmap() } }; Row(m, Arrangement.spacedBy(8.dp)) { two.forEach { Image(it, null, Modifier.size(high)) } } }
        else -> { val face = remember { x.resources.getFont(R.font.google_sans_flex) }; Canvas(m.clipToBounds()) { Sketch(this, ink, paper, face).draw(route) } }
    } }

/** Drawn on a sheet 48 high and as wide as the card. */
private class Sketch(private val s: DrawScope, private val ink: Color, private val paper: Color, private val face: android.graphics.Typeface) { private val u = s.size.height / 48f; private val wide = s.size.width / u
    private val soft = ink.copy(alpha = .24f); private val mid = ink.copy(alpha = .55f); private val dark = Color(0xFF0E1715); private val mint = Color(0xFF8AD6C2)
    private fun box(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color = ink) = s.drawRoundRect(c, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u))
    private fun frame(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color = ink, t: Float = 2.4f) = s.drawRoundRect(c, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u), Stroke(t * u))
    private fun dot(x: Float, y: Float, r: Float, c: Color = ink) = s.drawCircle(c, r * u, Offset(x * u, y * u))
    private fun ring(x: Float, y: Float, r: Float, c: Color = ink, t: Float = 2.4f) = s.drawCircle(c, r * u, Offset(x * u, y * u), style = Stroke(t * u))
    private fun line(a: Float, b: Float, c: Float, d: Float, col: Color = ink, t: Float = 2.6f) = s.drawLine(col, Offset(a * u, b * u), Offset(c * u, d * u), t * u, StrokeCap.Round)
    private fun arc(x: Float, y: Float, r: Float, from: Float, by: Float, c: Color = ink, t: Float = 2.6f) = s.drawArc(c, from, by, false, Offset((x - r) * u, (y - r) * u), Size(2 * r * u, 2 * r * u), style = Stroke(t * u, cap = StrokeCap.Round))
    private fun path(c: Color, t: Float? = 2.6f, p: Path.() -> Unit) = s.scale(u, u, Offset.Zero) { drawPath(Path().apply(p), c, style = if (t == null) Fill else Stroke(t, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    private fun word(t: String, x: Float, y: Float, size: Float, c: Color = ink, weight: Int = 700, middle: Boolean = false) = s.drawIntoCanvas { it.nativeCanvas.drawText(t, x * u, y * u, Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; fontVariationSettings = "'wght' $weight, 'ROND' 100"; textSize = size * u; color = c.toArgb(); if (middle) textAlign = Paint.Align.CENTER }) }
    private fun app(x: Float, y: Float, w: Float, c: Color = ink) = box(x, y, w, w, w * .32f, c)
    private fun phone(x: Float, c: Color = ink): Unit = frame(x, 2f, 25f, 44f, 6f, c)
    private fun slider(y: Float, at: Float, from: Float = 22f, to: Float = 96f) { line(from, y, to, y, soft, 6f); line(from, y, from + (to - from) * at, y, ink, 6f) }
    private fun bolt(x: Float, y: Float, k: Float, c: Color) = path(c, null) { moveTo(x + 2 * k, y - 9 * k); lineTo(x - 6 * k, y + 2 * k); lineTo(x - .5f * k, y + 2 * k); lineTo(x - 2 * k, y + 9 * k); lineTo(x + 6 * k, y - 2 * k); lineTo(x + .5f * k, y - 2 * k); close() }
    private fun lock(x: Float, y: Float, c: Color) { arc(x, y - 3, 4f, 180f, 180f, c, 2.4f); box(x - 6, y - 2.5f, 12f, 9.5f, 2.8f, c) }
    fun draw(route: String) { when (route) {
        "popups" -> { box(0f, 6f, 112f, 36f, 18f, dark); dot(18f, 24f, 10f, mint); line(38f, 18f, 76f, 18f, Color.White, 4.4f); line(38f, 30f, 94f, 30f, Color.White.copy(alpha = .5f), 4.4f) }
        "icons" -> { arc(12f, 32f, 14f, 225f, 90f); arc(12f, 32f, 7f, 225f, 90f); dot(12f, 32f, 2.4f); for (i in 0..3) box(36f + i * 6, 29f - i * 4.6f, 4f, 5f + i * 4.6f, 1.6f, if (i < 3) ink else soft); frame(72f, 16f, 28f, 17f, 5f); box(75.500f, 19.5f, 15f, 10f, 2.4f); box(101.500f, 21f, 3f, 7f, 1.4f) }
        "barextras" -> { box(0f, 6f, wide, 5f, 2.5f, soft); box(0f, 6f, wide * .68f, 5f, 2.5f); word("10:08", 0f, 36f, 18f); word("1.2 MB/s", 52f, 36f, 14f, mid, 600) }
        "tidy" -> { word("10:08", 0f, 30f, 17f); for (i in 0..2) dot(54f + i * 9, 24f, 3f, ink.copy(alpha = .6f - i * .2f)); box(84f, 12f, 52f, 24f, 12f, dark); dot(110f, 24f, 7f, Color.Black); ring(110f, 24f, 8f, mint, 1.6f) }
        "dots" -> { box(0f, 10f, 84f, 28f, 14f, dark); ring(42f, 24f, 9f, mint, 1.6f); dot(17f, 24f, 5f, Color(0xFF59D97B)); dot(67f, 24f, 5f, Color(0xFFFF9D42)) }
        "edgeglass" -> { for (i in 0..4) { val y = 6f + i * 9; path(if (i == 2) ink else mid, 3.4f) { moveTo(2f, y); lineTo(74f, y); cubicTo(84f, y, 88f, 24 + (y - 24) * .3f, 100f, 24 + (y - 24) * .3f) } }; box(84f, 0f, 20f, 48f, 9f, soft) }
        "backs" -> { phone(8f); box(4f, 12f, 12f, 24f, 6f, soft); line(30f, 24f, 62f, 24f); line(34f, 20f, 30f, 24f); line(34f, 28f, 30f, 24f) }
        "keys" -> { frame(-14f, 2f, 36f, 52f, 8f); box(23f, 8f, 5f, 15f, 2.5f); box(23f, 26f, 5f, 15f, 2.5f, mid); arc(28f, 15f, 9f, -50f, 100f); arc(28f, 15f, 16f, -45f, 90f, mid); arc(28f, 15f, 23f, -40f, 80f, soft) }
        "moves" -> { s.rotate(16f, Offset(34 * u, 24 * u)) { frame(24f, 5f, 21f, 38f, 5f) }; arc(34f, 24f, 28f, 150f, 60f, mid); arc(34f, 24f, 28f, -30f, 60f, mid); arc(34f, 24f, 35f, 160f, 40f, soft); arc(34f, 24f, 35f, -20f, 40f, soft) }
        "panel" -> { frame(0f, 2f, 82f, 52f, 9f); box(38f, 8f, 38f, 40f, 9f, ink); for (i in 0..3) app(44f + i % 2 * 15, 14f + i / 2 * 15, 11f, if (i == 0) Amber else paper) }
        "fx" -> { for (i in 0..2) ring(30f, 24f, 12f + i * 7, ink.copy(alpha = .9f - i * .32f), 2.6f); bolt(30f, 24f, .85f, ink) }
        "pulse" -> { box(0f, 15f, 24f, 18f, 5f); box(22f, 11f, 9f, 26f, 4f); path(Amber.copy(alpha = .8f), null) { moveTo(35f, 13f); lineTo(92f, 2f); lineTo(92f, 46f); lineTo(35f, 35f); close() } }
        "calls" -> { phone(24f); dot(36.5f, 24f, 5f, Color(0xFF3CC36B)); for (i in 0..1) { arc(36.5f, 24f, 20f + i * 8, 155f, 50f, if (i == 0) ink else soft); arc(36.5f, 24f, 20f + i * 8, -25f, 50f, if (i == 0) ink else soft) } }
        "snooze" -> { box(0f, 15f, 62f, 27f, 10f, soft); dot(15f, 28.5f, 6f); line(28f, 25f, 50f, 25f, ink, 3.4f); line(28f, 33f, 42f, 33f, mid, 3.4f); word("z", 66f, 24f, 15f); word("z", 77f, 15f, 20f) }
        "clock" -> word("10:08", 0f, 42f, 46f, weight = 800)
        "aod" -> { box(0f, 0f, 92f, 60f, 12f, Color.Black); word("10:08", 46f, 30f, 24f, Color.White, 300, true); line(34f, 39f, 58f, 39f, Color.White.copy(alpha = .4f), 2.4f) }
        "shorts" -> { frame(0f, -18f, 92f, 64f, 12f); dot(18f, 30f, 10f); dot(74f, 30f, 10f); bolt(18f, 30f, .6f, paper); frame(69f, 26.5f, 10f, 8f, 2.4f, paper, 1.8f) }
        "off" -> { app(0f, 0f, 48f, dark); path(mint, null) { moveTo(28f, 11f); cubicTo(12f, 10f, 8f, 32f, 24f, 37f); cubicTo(31f, 39f, 37f, 34f, 38f, 29f); cubicTo(25f, 33f, 20f, 21f, 28f, 11f); close() } }
        "colors" -> listOf(0xFF17635A, 0xFFFFC23D, 0xFFF0806C, 0xFF7A4B9A).forEachIndexed { i, c -> dot(20f + i * 24, 24f, 19f, paper); dot(20f + i * 24, 24f, 16.5f, Color(c)) }
        "iconpack" -> { for (i in 0..2) app(i * 42f, 5f, 37f, if (i == 1) ink else soft); ring(18.5f, 23.5f, 8f); path(paper, 3f) { moveTo(53f, 18f); lineTo(60.5f, 25f); lineTo(68f, 18f); moveTo(53f, 30f); lineTo(68f, 30f) }; path(ink, null) { moveTo(97f, 15f); lineTo(112f, 23.5f); lineTo(97f, 32f); close() } }
        "shots" -> { s.drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFC23D), Color(0xFFF0806C), Color(0xFF7A4B9A)), Offset.Zero, Offset(84 * u, 48 * u)), Offset.Zero, Size(84 * u, 48 * u), CornerRadius(11 * u)); box(28f, 7f, 28f, 52f, 6f, Color.White); dot(42f, 12f, 1.6f, dark); box(33f, 18f, 18f, 9f, 3f, mint); line(34f, 33f, 49f, 33f, Color(0xFFC4CFCB), 2.6f) }
        "steps" -> for (i in 0..9) box(i * 9f, 40f - i * 3.8f, 6f, 6f + i * 3.8f, 3f, if (i < 6) ink else soft)
        "volumes" -> listOf(.8f to 0xFF3CC36B, .35f to 0xFFF0806C, .55f to 0xFF5B9BFF).forEachIndexed { i, (at, c) -> app(0f, 1f + i * 16.5f, 13f, Color(c)); slider(7.5f + i * 16.5f, at) }
        "volpanel" -> { box(0f, 0f, 27f, 48f, 13.5f, dark); box(5f, 5f, 17f, 38f, 8.5f, Color(0xFF2A3835)); box(5f, 20f, 17f, 23f, 8.5f, mint); word("62%", 36f, 32f, 22f) }
        "sounds" -> for (i in 0..13) { val h = 6 + 36 * kotlin.math.abs(sin(i * 1.27f + .5f)) * (1 - kotlin.math.abs(i - 6.5f) / 9); box(i * 7.4f, 24 - h / 2, 4.2f, h, 2.1f, if (i % 3 == 0) mid else ink) }
        "rate" -> { word("120", 0f, 38f, 42f, weight = 800); word("Hz", 76f, 38f, 18f, mid, 600) }
        "texts" -> { word("Aa", 0f, 40f, 18f, mid, 400); word("Aa", 28f, 40f, 30f, ink, 600); word("Aa", 72f, 40f, 46f, ink, 900) }
        "night" -> { box(0f, 0f, 92f, 48f, 12f, Color(0xFFEAF3FF)); s.clipRect(46 * u, 0f, 92 * u, 48 * u) { box(0f, 0f, 92f, 48f, 12f, Color(0xFFFFB45C)) }; line(14f, 18f, 78f, 18f, dark.copy(alpha = .7f), 3.4f); line(14f, 29f, 64f, 29f, dark.copy(alpha = .4f), 3.4f) }
        "awake" -> { frame(0f, 2f, 82f, 44f, 9f); dot(41f, 24f, 7f); for (i in 0 until 8) { val a = i * PI.toFloat() / 4; line(41 + cos(a) * 11, 24 + sin(a) * 11, 41 + cos(a) * 14.5f, 24 + sin(a) * 14.5f) } }
        "lock" -> { app(0f, 3f, 42f, soft); frame(10f, 13f, 22f, 22f, 7f, mid); dot(40f, 35f, 14f, paper); dot(40f, 35f, 12f); lock(40f, 34.5f, paper); app(64f, 3f, 42f, soft); ring(85f, 24f, 9f, mid) }
        "freeze" -> { app(0f, 2f, 44f, Color(0xFFD5EEFF)); for (i in 0 until 6) { val a = i * PI.toFloat() / 3; val d = Color(0xFF1A6C9C); line(22f, 24f, 22 + cos(a) * 14, 24 + sin(a) * 14, d); for (k in listOf(-.5f, .5f)) line(22 + cos(a) * 8, 24 + sin(a) * 8, 22 + cos(a + k) * 12, 24 + sin(a + k) * 12, d, 2.2f) }; app(60f, 2f, 44f, soft); ring(82f, 24f, 9f, mid) }
        "pause" -> { ring(24f, 24f, 20f, soft, 5f); arc(24f, 24f, 20f, -90f, 230f, ink, 5f); word("5", 24f, 32.5f, 24f, middle = true); app(62f, 5f, 38f, soft) }
        "pocket" -> { frame(20f, -4f, 24f, 40f, 6f, mid); path(ink, null) { moveTo(2f, 17f); lineTo(62f, 17f); lineTo(62f, 32f); quadraticTo(60f, 47f, 32f, 47f); quadraticTo(4f, 47f, 2f, 32f); close() }; path(paper, 1.8f) { moveTo(8f, 22f); lineTo(56f, 22f) } }
        "profiles" -> listOf(0xFF3CC36B to .7f, 0xFF5B9BFF to .3f).forEachIndexed { i, (c, at) -> app(0f, 2f + i * 25, 19f, Color(c)); slider(11.5f + i * 25, at, 30f) }
        "routines" -> { app(0f, 7f, 34f); bolt(17f, 24f, .9f, paper); line(42f, 24f, 62f, 24f); line(57f, 18f, 63f, 24f); line(57f, 30f, 63f, 24f); app(72f, 7f, 34f, soft); path(ink, null) { moveTo(84f, 16f); lineTo(97f, 24f); lineTo(84f, 32f); close() } }
        "tiles" -> for (i in 0..3) { val on = i == 0 || i == 3; box(i % 2 * 50f, i / 2 * 25.5f, 46f, 22.5f, if (on) 7f else 11f, if (on) ink else soft); dot(i % 2 * 50f + 11.5f, i / 2 * 25.5f + 11.2f, 4f, if (on) paper else mid); line(i % 2 * 50f + 21f, i / 2 * 25.5f + 11.2f, i % 2 * 50f + 35f, i / 2 * 25.5f + 11.2f, if (on) paper else mid, 2.6f) }
        "tilesets" -> { box(26f, 0f, 76f, 36f, 10f, soft); box(0f, 10f, 78f, 38f, 11f, paper); box(0f, 11f, 77f, 37f, 10f); for (i in 0..3) box(6f + i % 2 * 34, 16f + i / 2 * 14.5f, 30f, 12f, 5f, if (i == 0) Amber else paper.copy(alpha = .85f)) }
    } }
}

/** The chosen live wallpaper across the whole card, darker below so the name stays readable. */
@Composable fun cosmos(moves: Boolean): Modifier { val c = LocalContext.current; val look = HomeLook.get(c); val power = remember { Saver(c.getSystemService(android.os.PowerManager::class.java)) }; val t = remember { mutableFloatStateOf(0f) }; val scene = remember(look.scene) { Scene(look.scene, look.tints(), look.size / 100f, look.count) }; val glide = remember { Glide() }
    if (moves) LaunchedEffect(Unit) { paced(1, power, 3) { t.floatValue += glide.tick(it) * look.pace / 100f } }
    return Modifier.drawBehind { val at = t.floatValue; drawIntoCanvas { scene.glide(glide, look.tints(), look.size / 100f, look.count); scene.draw(it.nativeCanvas, size.width, size.height, at, 0f) }
        drawRect(Brush.verticalGradient(.3f to Color.Transparent, 1f to Color.Black.copy(alpha = .72f))) } }

/** Stardust fills its whole card, like a small sky with the camera in it. The words below stay easy to read. */
@Composable fun DustArt() { val k = CapLook.get(LocalContext.current); CapTheme(k, null, dark = true) { val d = LocalDensity.current.density; var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(1, 1)) }; val lean = rememberLean(ValueAnimator.areAnimatorsEnabled(), true); val drift = remember { Drift() }; val high = sized(38.dp, 54.dp)
    val at = remember { Place({ 0f }, { 0f }, { size.width.toFloat() }, { size.height.toFloat() }, { -1f }) }; val cam = remember(size, high) { RectF(size.width / 2f - 11 * d, (high.value - 11) * d, size.width / 2f + 11 * d, (high.value + 11) * d) }; val words = high.value + 24
    Box(Modifier.fillMaxSize().onSizeChanged { size = it }.clearAndSetSemantics {}.cameraLight(k, if (k.haloColor != 0) Color(k.haloColor) else MaterialTheme.colorScheme.primary, cam, { 0f }, { 0f }, false, false, drift = drift)
        .shimmer(k, lean, drift, { 1f }, at, cam, androidx.compose.ui.geometry.Rect(0f, words, 2000f, 2000f), .5f, null)) } }
