/*
 * Widgets follow Tonal (https://github.com/reewaaz/tonal), Copyright (c) 2026 Riwaj, MIT. Layouts adapted from WidgetPainters.kt.
 * System colors follow ColorBlendr (https://github.com/Mahmud0808/ColorBlendr), Copyright (C) DrDisagree and contributors, GPLv3. Format from ThemeOverlayPackage.kt.
 * Live wallpapers are our own drawing; the idea comes from Essentials (https://github.com/sameerasw/essentials), Copyright (c) 2026 sameerasw.com, MIT.
 * See BORROWED.md. Changed 2026-12-29: redrawn with our own shapes and colors.
 */
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.app.DatePickerDialog
import android.app.PendingIntent
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.*
import android.graphics.*
import android.os.BatteryManager
import android.os.Bundle
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.widget.RemoteViews
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.*

class HomeLook private constructor(c: Context) {
    private val p = c.getSharedPreferences("homelook", Context.MODE_PRIVATE)
    var note by Kept(p, "note", ""); var event by Kept(p, "event", "New Year"); var day by Kept(p, "event.day", "${LocalDate.of(LocalDate.now().year + 1, 1, 1)}")
    var seed by Kept(p, "seed", ""); var style by Kept(p, "seed.style", "TONAL_SPOT")
    var scene by Kept(p, "scene", "blooms"); var tint by Kept(p, "tint", "pine")
    /** Each widget keeps its own look. 0 means the phone's own colors. */
    class Skin(p: android.content.SharedPreferences, val id: String) { val look = Group(p, "skin.$id"); var back by look.keep("back", 0); var ink by look.keep("ink", 0); var clear by look.keep("clear", 100); var round by look.keep("round", 26); var bold by look.keep("bold", 0) }
    private val skins = Papers.associate { it.first to Skin(p, it.first) }; fun skin(id: String) = skins.getValue(id)
    val paper = Group(p, "paper"); var pace by paper.keep("pace", 100); var size by paper.keep("size", 100); var count by paper.keep("count", 5); var taps by paper.keep("taps", true); var saver by paper.keep("saver", true); var depth by paper.keep("depth", 40); var always by paper.keep("always", false)
    var one by paper.keep("c1", 0); var two by paper.keep("c2", 0); var three by paper.keep("c3", 0); var four by paper.keep("c4", 0)
    fun tints(): IntArray { val c = Tints[tint] ?: Tints.getValue("pine"); return intArrayOf(one, two, three, four).let { m -> IntArray(4) { if (m[it] != 0) m[it] else c[it] } } }
    companion object { @Volatile private var one: HomeLook? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: HomeLook(c.applicationContext).also { one = it } } }
}

// Widgets

/** Colors that follow the phone's theme, light and dark. */
private class Ink(c: Context, skin: HomeLook.Skin) {
    private val dark = c.resources.configuration.uiMode and 48 == 32
    private fun of(light: Int, night: Int, c: Context) = c.getColor(if (dark) night else light)
    private val base = of(android.R.color.system_primary_container_light, android.R.color.system_surface_container_dark, c)
    val card = (if (skin.back != 0) skin.back else base).let { (it and 0xFFFFFF) or ((skin.clear * 255 / 100) shl 24) }
    val text = if (skin.ink != 0) skin.ink else if (skin.back != 0) (if (bright(skin.back)) 0xFF10211D.toInt() else -1) else of(android.R.color.system_on_primary_container_light, android.R.color.system_on_surface_dark, c)
    val strong = if (skin.ink != 0) skin.ink else of(android.R.color.system_primary_light, android.R.color.system_primary_dark, c); val onStrong = if (skin.ink != 0) (if (bright(skin.ink)) 0xFF10211D.toInt() else -1) else of(android.R.color.system_on_primary_light, android.R.color.system_on_primary_dark, c)
}
private class Art(c: Context, val g: Canvas, val w: Float, val h: Float, private val skin: HomeLook.Skin) {
    val ink = Ink(c, skin); private val font = c.resources.getFont(R.font.google_sans_flex); val u = min(w, h) / 100f
    fun pen(size: Float, color: Int, bold: Int = 700, at: Paint.Align = Paint.Align.LEFT) = Paint(3).apply { typeface = font; fontVariationSettings = "'wght' ${(bold + skin.bold).coerceIn(100, 1000)}, 'ROND' 100"; textSize = size; this.color = color; textAlign = at }
    fun fill(color: Int) = Paint(1).apply { this.color = color }
    fun card() = g.drawRoundRect(0f, 0f, w, h, skin.round * u, skin.round * u, fill(ink.card))
    fun shape(s: RoundedPolygon, x: Float, y: Float, size: Float, color: Int) { val m = Matrix().apply { setScale(size, size); postTranslate(x - size / 2, y - size / 2) }; g.drawPath(s.toPath().apply { transform(m) }, fill(color)) }
    fun mid(t: String, x: Float, y: Float, p: Paint) = g.drawText(t, x, y - (p.ascent() + p.descent()) / 2, p)
}
private fun battery(c: Context) = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)).let { i -> (i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0) * 100 / (i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1) to ((i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0) }
fun paintWidget(c: Context, kind: String, w: Int, h: Int): Pair<Bitmap, String> {
    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val a = Art(c, Canvas(b), w.toFloat(), h.toFloat(), HomeLook.get(c).skin(kind)); val u = a.u; val k = a.ink; val look = HomeLook.get(c); val today = LocalDate.now(); val lang = Locale.getDefault()
    val say = when (kind) {
        "battery" -> { val (n, on) = battery(c); val x = a.w / 2; val y = a.h / 2; val r = 38 * u
            a.shape(MaterialShapes.Cookie12Sided.normalized(), x, y, 98 * u, k.card)
            val ring = Paint(1).apply { style = Paint.Style.STROKE; strokeWidth = 8 * u; strokeCap = Paint.Cap.ROUND; color = k.strong; alpha = 50 }
            a.g.drawCircle(x, y, r - 4 * u, ring); ring.alpha = 255; if (n > 0) a.g.drawArc(x - r + 4 * u, y - r + 4 * u, x + r - 4 * u, y + r - 4 * u, -90f, 3.6f * n, false, ring)
            a.mid("$n", x, y - if (on) 3 * u else 0f, a.pen(30 * u, k.text, 800, Paint.Align.CENTER)); if (on) a.mid("Charging", x, y + 16 * u, a.pen(8 * u, k.text, 600, Paint.Align.CENTER)); "Battery $n percent" + if (on) ", charging" else "" }
        "month" -> { a.card(); val first = today.withDayOfMonth(1); val start = WeekFields.of(lang).firstDayOfWeek; val skip = Math.floorMod(first.dayOfWeek.value - start.value, 7); val rows = (skip + today.lengthOfMonth() + 6) / 7
            val pad = 9 * u; val col = (a.w - 2 * pad) / 7; val top = 34 * u; val row = (a.h - top - 5 * u) / rows; val size = min(9 * u, row * .62f)
            a.mid(today.month.getDisplayName(TextStyle.FULL_STANDALONE, lang).replaceFirstChar { it.titlecase(lang) }, pad + col * .2f, 15 * u, a.pen(14 * u, k.text, 800))
            repeat(7) { a.mid(start.plus(it.toLong()).getDisplayName(TextStyle.NARROW_STANDALONE, lang), pad + col * (it + .5f), 28 * u, a.pen(7 * u, k.strong, 800, Paint.Align.CENTER)) }
            (1..today.lengthOfMonth()).forEach { d -> val i = skip + d - 1; val x = pad + col * (i % 7 + .5f); val y = top + row * (i / 7 + .5f); val now = d == today.dayOfMonth; if (now) a.shape(MaterialShapes.Cookie9Sided.normalized(), x, y, min(row * 1.25f, 17 * u), k.strong); a.mid("$d", x, y, a.pen(size, if (now) k.onStrong else k.text, if (now) 800 else 600, Paint.Align.CENTER)) }
            java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL).format(today) }
        "countdown" -> { val n = runCatching { ChronoUnit.DAYS.between(today, LocalDate.parse(look.day)) }.getOrDefault(0); val x = a.w / 2; val y = a.h / 2
            a.shape(MaterialShapes.Sunny.normalized(), x, y, 100 * u, k.strong); a.mid("${abs(n)}", x, y - 6 * u, a.pen(if (abs(n) > 999) 24 * u else 34 * u, k.onStrong, 800, Paint.Align.CENTER))
            val t = if (n == 0L) "today" else if (abs(n) == 1L) (if (n > 0) "day to go" else "day ago") else if (n > 0) "days to go" else "days ago"; a.mid(t, x, y + 15 * u, a.pen(8 * u, k.onStrong, 700, Paint.Align.CENTER)); "${look.event}: ${abs(n)} $t" }
        else -> { a.card(); val pad = 12 * u; val pen = android.text.TextPaint(a.pen(12 * u, k.text, 600)); val t = look.note.ifEmpty { "Write a note in PXLnation" }
            val l = android.text.StaticLayout.Builder.obtain(t, 0, t.length, pen, (a.w - 2 * pad).toInt().coerceAtLeast(1)).setMaxLines(((a.h - 2 * pad) / (pen.fontMetrics.run { descent - ascent })).toInt().coerceAtLeast(1)).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
            a.g.translate(pad, max(pad, (a.h - l.height) / 2)); l.draw(a.g); "Note: $t" }
    }
    return b to say
}
abstract class Paper(private val kind: String) : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = ids.forEach { draw(c, m, it) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = draw(c, m, id)
    private fun draw(c: Context, m: AppWidgetManager, id: Int) { val o = m.getAppWidgetOptions(id); val d = c.resources.displayMetrics.density
        fun px(key: String) = (o.getInt(key, 140).coerceIn(60, 420) * d).toInt()
        val (b, say) = paintWidget(c, kind, px(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), px(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT))
        m.updateAppWidget(id, RemoteViews(c.packageName, R.layout.widget_paper).apply { setImageViewBitmap(R.id.paper, b); setContentDescription(R.id.paper, say); setOnClickPendingIntent(R.id.paper, PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)) }) }
}
class PaperBattery : Paper("battery"); class PaperMonth : Paper("month"); class PaperCount : Paper("countdown"); class PaperNote : Paper("note")
val Papers = listOf(Triple("battery", "Battery", PaperBattery::class.java), Triple("month", "Calendar", PaperMonth::class.java), Triple("countdown", "Countdown", PaperCount::class.java), Triple("note", "Note", PaperNote::class.java))
fun redrawWidgets(c: Context, only: String? = null) { val m = AppWidgetManager.getInstance(c); Papers.filter { only == null || it.first == only }.forEach { (_, _, t) -> val ids = m.getAppWidgetIds(ComponentName(c, t)); if (ids.isNotEmpty()) c.sendBroadcast(Intent(c, t).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)) } }

@Composable fun WidgetsScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current; val look = HomeLook.get(c); val m = remember { AppWidgetManager.getInstance(c) }; val date = runCatching { LocalDate.parse(look.day) }.getOrDefault(LocalDate.now())
    Page("Widgets", back, Modifier.growsFrom(route)) {
        item { Heading("Tap one to add it") }
        itemsIndexed(Papers.chunked(2)) { row, two -> Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).rise(row), Arrangement.spacedBy(12.dp)) { two.forEach { (id, name, type) ->
            val art = remember(look.note, look.event, look.day, "${look.skin(id).look.write()}") { paintWidget(c, id, 420, 420) }
            SpringCard(List(4) { 36.dp }, MaterialTheme.colorScheme.surfaceContainer, Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "Add the $name widget" }, MaterialTheme.colorScheme.onSurface, { m.requestPinAppWidget(ComponentName(c, type), null, null) }) { Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) { Image(art.first.asImageBitmap(), null, Modifier.size(120.dp)); Text(name, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium) } } } } }
        item { Heading("Change how they look") }
        itemsIndexed(Papers) { i, (id, name, _) -> Pick(i, Papers.size, name, if (look.skin(id).look.changed) "Your colors" else "Follows the phone", Icons.drop) { open("skin/$id") } }
        item { Heading("Note") }
        item { OutlinedTextField(look.note, { look.note = it.take(400); redrawWidgets(c, "note") }, Modifier.fillMaxWidth(), label = { Text("Text on the note widget") }, minLines = 2, shape = RoundedCornerShape(24.dp)) }
        item { Heading("Countdown") }
        item { OutlinedTextField(look.event, { look.event = it.take(60); redrawWidgets(c, "countdown") }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, shape = RoundedCornerShape(24.dp)) }
        item { FilledTonalButton({ DatePickerDialog(c, { _, y, mo, d -> look.day = "${LocalDate.of(y, mo + 1, d)}"; redrawWidgets(c, "countdown") }, date.year, date.monthValue - 1, date.dayOfMonth).show() }, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG).format(date), style = MaterialTheme.typography.titleMedium) } }
        item { Note("Hold a widget on the home screen to resize it. They refresh about every half hour, and the battery one right away while PXLnation's Accessibility service is on.") }
        about("Battery level and today's date. Your note stays on this phone.", "Tonal", "By Riwaj and contributors, MIT", open)
    }
}

@Composable fun SkinScreen(route: String, back: () -> Unit) {
    val c = LocalContext.current; val id = route.substringAfter('/'); val home = HomeLook.get(c); val s = home.skin(id); val now = "${s.look.write()}"
    LaunchedEffect(now) { kotlinx.coroutines.delay(300); redrawWidgets(c, id) }
    Page("${Papers.first { it.first == id }.second} widget", back, Modifier.growsFrom(route), group = s.look, pin = { val art = remember(now) { paintWidget(c, id, 640, 640).first }; Box(Modifier.rise(0).fillMaxWidth().padding(vertical = 4.dp), Alignment.Center) { Image(art.asImageBitmap(), "Preview", Modifier.size(sized(150.dp, 200.dp))) } }) {
        if (id != "countdown") item { ColorPick("Background", s.back, "Follow the phone") { s.back = it } }
        item { ColorPick(if (id == "countdown") "Shape" else "Text and accents", s.ink, "Follow the phone") { s.ink = it } }
        item { Column(Modifier.padding(top = 16.dp).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) {
            if (id != "countdown") Amount("Background opacity", s.clear, 0..100, "${s.clear}%") { s.clear = it }
            if (id == "month" || id == "note") Amount("Roundness", s.round, 0..50, "${s.round * 2}%") { s.round = it }
            Amount("Text weight", s.bold, -400..200, if (s.bold == 0) "Normal" else if (s.bold < 0) "Lighter" else "Bolder") { s.bold = it / 50 * 50 } } }
        looks(s.look)
    }
}

// System colors

private const val THEME = "theme_customization_overlay_packages"; private const val CUT = "android.theme.customization."
private val Seeds = listOf("17483F" to "Pine", "1B6EF3" to "Blue", "6750A4" to "Violet", "B3265E" to "Berry", "C0392B" to "Red", "D9730D" to "Orange", "E0A800" to "Amber", "4C7A1E" to "Leaf", "00838F" to "Teal", "5F6368" to "Gray")
private val Styles = listOf("TONAL_SPOT" to "Calm", "VIBRANT" to "Vivid", "EXPRESSIVE" to "Expressive", "FRUIT_SALAD" to "Playful", "SPRITZ" to "Muted", "MONOCHROMATIC" to "Black and white")
@Composable fun ColorsScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current; val s = Sys.get(c); val look = HomeLook.get(c); val ok = mayWrite()
    // Show what Android uses now, also when it was picked somewhere else.
    LaunchedEffect(Unit) { val j = runCatching { JSONObject(s.get("secure", THEME).orEmpty()) }.getOrNull(); val style = j?.optString(CUT + "theme_style").orEmpty()
        look.style = style.takeIf { x -> Styles.any { it.first == x } } ?: "TONAL_SPOT"; val seed = j?.optString(CUT + "system_palette").orEmpty().removePrefix("#").uppercase().takeLast(6)
        look.seed = if (j?.optString(CUT + "color_source") == "preset") seed.takeIf { x -> x.length == 6 && x.toLongOrNull(16) != null }.orEmpty() else "" }
    // Other choices in this setting, such as fonts and icon shapes, are kept.
    fun use(seed: String, style: String) { val j = runCatching { JSONObject(s.get("secure", THEME).orEmpty()) }.getOrDefault(JSONObject()).put(CUT + "color_source", "preset").put(CUT + "theme_style", style).put(CUT + "system_palette", seed).put(CUT + "accent_color", seed).put("_applied_timestamp", System.currentTimeMillis())
        if (s.set("secure", THEME, "$j")) { look.seed = seed; look.style = style } }
    Page("System colors", back, Modifier.growsFrom(route)) {
        gate(ok, true, "colors", open)
        item { Heading("Color") }
        item { Column(Modifier.fillMaxWidth().rise(0), Arrangement.spacedBy(8.dp)) { Seeds.chunked(5).forEach { line -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { line.forEach { (hex, name) -> val on = look.seed == hex
            SpringCard(List(4) { if (on) 18.dp else 36.dp }, androidx.compose.ui.graphics.Color(hex.toLong(16) or 0xFF000000), Modifier.weight(1f).height(64.dp).semantics(mergeDescendants = true) { contentDescription = name; role = Role.RadioButton; selected = on }, androidx.compose.ui.graphics.Color.White, if (!ok) null else ({ use(hex, look.style) })) { Box(Modifier.fillMaxSize(), Alignment.Center) { if (on) LineIcon(Icons.check, 28.dp) } } } } } } }
        if (ok) item { var mix by remember(look.seed) { mutableIntStateOf(if (look.seed.isEmpty()) 0 else look.seed.toLong(16).toInt() or (255 shl 24)) }; var due by remember { mutableIntStateOf(0) }
            // Every change recolors the whole phone, so it waits until you stop.
            LaunchedEffect(due) { if (due > 0) { kotlinx.coroutines.delay(600); use("%06X".format(mix and 0xFFFFFF), look.style) } }
            ColorPick("Any other color", mix, null) { mix = it; due++ } }
        item { Heading("Style") }
        item { Choice(Styles, look.style, ok) { if (look.seed.isEmpty()) look.style = it else use(look.seed, it) } }
        item { Note(if (look.seed.isEmpty()) "Pick a color to use it across Android and in apps that follow the phone's colors." else "Changing your wallpaper or its colors in Android's settings replaces this.") }
        if (ok) putBack(arrayOf("secure/$THEME")) { look.seed = "" }
        about("Only this setting.", "ColorBlendr", "By DrDisagree and contributors, GPLv3", open)
    }
}

// Themed icons

@Composable fun IconPackScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current; val app = "app.lawnchair.lawnicons"; val here = remember { c.packageManager.getLaunchIntentForPackage(app) }
    Page("Themed icons", back, Modifier.growsFrom(route)) {
        item { Note("Lawnicons draws thousands of icons in one matching style. It is its own free app, so PXLnation sends you there instead of copying it.") }
        item { Button({ c.startActivity((here ?: Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/LawnchairLauncher/lawnicons/releases"))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, modifier = Modifier.padding(top = 16.dp).rise(0).fillMaxWidth().heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text(if (here != null) "Open Lawnicons" else "See Lawnicons on GitHub", style = MaterialTheme.typography.titleMedium) } }
        item { Note("It works in home screen apps that accept icon packs, such as Lawnchair. The Pixel home screen doesn't. There, use Android's own: hold an empty spot, then Wallpaper & style, Home screen, Icons.") }
        about("Only whether Lawnicons is installed.", "Lawnicons", "By the Lawnchair team and contributors, Apache 2.0", open)
    }
}

// Live wallpapers

private val Scenes = listOf("blooms" to "Blooms", "drift" to "Drift", "rings" to "Rings", "rain" to "Rain", "snow" to "Snow", "pixels" to "Pixels")
private val Tints = mapOf("pine" to intArrayOf(0xFF10211D.toInt(), 0xFF17483F.toInt(), 0xFF8FD9C4.toInt(), 0xFFFFC23D.toInt()), "dusk" to intArrayOf(0xFF17152B.toInt(), 0xFF3B3470.toInt(), 0xFFB9B2FF.toInt(), 0xFFFF9E80.toInt()), "berry" to intArrayOf(0xFF2A0F1C.toInt(), 0xFF7A1F4A.toInt(), 0xFFFFB1CC.toInt(), 0xFFFFD8A8.toInt()), "sand" to intArrayOf(0xFFF3E9DA.toInt(), 0xFFE2C9A1.toInt(), 0xFFC98B4B.toInt(), 0xFF17483F.toInt()))
/** Draws one moment. [t] moves shapes along; [push] is how far they are pushed out right now. */
class Scene(private val kind: String, private val c: IntArray, private var big: Float = 1f, private var many: Int = 5) {
    private var grown = many.toFloat()
    /** Only in the preview: takes over values that are still on their way. */
    fun glide(g: Glide, to: IntArray, size: Float, count: Int) { to.forEachIndexed { i, v -> c[i] = g.color("c$i", v) }; big = g.num("big", size).coerceAtLeast(.1f); grown = g.num("many", count.toFloat()).coerceIn(0f, 6f); many = kotlin.math.ceil(grown - .001f).toInt() }
    /** The last shape grows in, or shrinks away. */
    private fun room(i: Int) = (grown - i).coerceIn(0f, 1f)
    private val pen = Paint(1); private val m = Matrix(); private val path = Path()
    private val shapes = listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Sunny, MaterialShapes.Clover4Leaf, MaterialShapes.Cookie12Sided, MaterialShapes.Flower).map { it.normalized() }; private val morphs = shapes.indices.map { Morph(shapes[it], shapes[(it + 1) % shapes.size]) }
    private val spots = arrayOf(floatArrayOf(.18f, .2f, .75f), floatArrayOf(.9f, .36f, .6f), floatArrayOf(.3f, .62f, .55f), floatArrayOf(.82f, .82f, .9f), floatArrayOf(.1f, .95f, .5f))
    private fun bloom(g: Canvas, i: Int, x: Float, y: Float, size: Float, turn: Float, f: Float, color: Int) { path.rewind(); morphs[i % morphs.size].toPath(f.coerceIn(0f, 1f), path); m.setTranslate(-.5f, -.5f); m.postScale(size * big, size * big); m.postRotate(turn); m.postTranslate(x, y); path.transform(m); pen.color = color; g.drawPath(path, pen) }
    /** How far the phone is tilted, -1 to 1 each way. Nearer layers move more. */
    var tx = 0f; var ty = 0f; var depth = 0f
    private fun rnd(i: Int, k: Int): Float { val v = sin(i * 127.1f + k * 311.7f) * 43758.547f; return v - floor(v) }
    /** Three layers of falling or floating things, far to near. */
    private fun fall(g: Canvas, w: Float, h: Float, t: Float, push: Float) { val u = w / 100
        repeat(3) { l -> val near = (l + 1) / 3f; val dx = tx * depth * near * w * .16f; val dy = ty * depth * near * w * .16f; pen.color = c[1 + l]; pen.alpha = (90 + 160 * near).toInt().coerceAtMost(255)
            repeat((grown * 12).toInt()) { i -> val id = i + l * 100; val a = rnd(id, 1); val sp = (.6f + .4f * rnd(id, 2)) * near
                val x0 = a * w * 1.3f - w * .15f + dx; val r = u * big * (.5f + near)
                when (kind) { "rain" -> { val y = ((rnd(id, 3) + t * sp * .55f) % 1.1f) * h * 1.1f - h * .05f + dy; val x = x0 - ty * 0 + push * u * 3; pen.strokeWidth = r * .45f; pen.strokeCap = Paint.Cap.ROUND; g.drawLine(x, y, x - r * .5f, y - r * 7 * near, pen) }
                    "snow" -> { val y = ((rnd(id, 3) + t * sp * .07f) % 1.1f) * h * 1.1f - h * .05f + dy; g.drawCircle(x0 + sin(t * .7f + id) * u * 3 + push * u * 5 * (a - .5f), y, r * 1.1f, pen) }
                    else -> { val y = h * 1.05f - ((rnd(id, 3) + t * sp * .05f) % 1.1f) * h * 1.1f + dy; val s = r * 2.4f * (1 + push * .4f); val x = x0 + push * u * 9 * (a - .5f); g.drawRect(x, y, x + s, y + s, pen) } } } }
        pen.alpha = 255 }
    fun draw(g: Canvas, w: Float, h: Float, t: Float, push: Float) { g.drawColor(c[0]); val wave = { i: Int -> (sin(t * .5f + i * 1.3f) + 1) / 2 }
        when (kind) {
            "rain", "snow", "pixels" -> fall(g, w, h, t, push)
            "rings" -> for (i in many + 1 downTo 0) bloom(g, 0, w / 2, h * .55f, w * (.28f + i * .3f) * room(i - 2) * (1 + push * .08f * (i + 1) / 3), t * (if (i % 2 == 0) 5 else -5) + i * 9, wave(i), c[if (i == 0) 3 else 1 + i % 2].let { if (i == 0) it else (it and 0xFFFFFF) or ((200 - i * 24) shl 24) })
            "drift" -> spots.take(many).forEachIndexed { i, s -> val y = (((s[1] + t * .008f * (i + 1)) % 1.4f) - .2f) * h; bloom(g, i, (s[0] + sin(t * .2f + i) * .08f) * w + tx * depth * w * .05f * (i % 3 + 1), y + ty * depth * w * .05f * (i % 3 + 1), w * s[2] * room(i) * .7f * (1 + push * .2f), t * 6 + i * 40, wave(i), c[1 + i % 3]) }
            else -> spots.take(many).forEachIndexed { i, s -> bloom(g, i, s[0] * w + tx * depth * w * .05f * (i % 3 + 1), s[1] * h + ty * depth * w * .05f * (i % 3 + 1), w * s[2] * room(i) * (1 + push * .18f), t * (if (i % 2 == 0) 4 else -4) + push * 30, wave(i), c[1 + i % 3]) }
        } }
}
/** Moves for a few seconds when the home screen appears or is touched, then rests so it barely uses the battery. */
class GlintWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = object : Engine(), android.view.Choreographer.FrameCallback, android.hardware.SensorEventListener {
        private val sensors = getSystemService(android.hardware.SensorManager::class.java); private var hears = false; private var goalX = 0f; private var goalY = 0f; private var restX = 0f; private var restY = 0f
        /** Only while the wallpaper can be seen. */
        private fun tilt(on: Boolean) { val want = on && look.depth > 0 && !low; if (want == hears) return; hears = want; if (want) sensors.registerListener(this, sensors.getDefaultSensor(android.hardware.Sensor.TYPE_GRAVITY), android.hardware.SensorManager.SENSOR_DELAY_UI) else sensors.unregisterListener(this) }
        override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
        override fun onSensorChanged(e: android.hardware.SensorEvent) { val x = e.values[0] / 9.8f; val y = e.values[1] / 9.8f; if (last == 0L && restX == 0f) { restX = x; restY = y }
            // The way you usually hold it slowly becomes the middle.
            restX += (x - restX) * .01f; restY += (y - restY) * .01f; val gx = ((x - restX) * 2).coerceIn(-1f, 1f); val gy = ((restY - y) * 2).coerceIn(-1f, 1f)
            if (abs(gx - goalX) + abs(gy - goalY) > .03f) { goalX = gx; goalY = gy; until = maxOf(until, System.nanoTime() + 700_000_000L); if (!ticking) wake(0f) } }
        private val look = HomeLook.get(this@GlintWallpaper); private var scene = build(); private var made = ""; private var t = 0f; private var push = 0f; private var speed = 0f; private var last = 0L; private var until = 0L; private var ticking = false
        private fun build() = HomeLook.get(this@GlintWallpaper).run { Scene(scene, tints(), size / 100f, count) }
        private val key get() = look.scene + look.tint + look.paper.write()
        private val low get() = look.saver && getSystemService(android.os.PowerManager::class.java).isPowerSaveMode
        private fun wake(hit: Float) { if (low) { paint(); return }
            val still = runCatching { android.animation.ValueAnimator.getDurationScale() == 0f }.getOrDefault(false); if (!still) { speed += hit; until = System.nanoTime() + 4_000_000_000L }; if (!ticking) { ticking = true; last = 0; android.view.Choreographer.getInstance().postFrameCallback(this) } }
        override fun onCreate(h: SurfaceHolder) { super.onCreate(h); setTouchEventsEnabled(true) }
        override fun onVisibilityChanged(v: Boolean) { if (v) { if (made != key) { made = key; scene = build(); notifyColorsChanged() }; tilt(true); wake(6f) } else { tilt(false); stop() } }
        override fun onSurfaceChanged(h: SurfaceHolder, f: Int, w: Int, ht: Int) { super.onSurfaceChanged(h, f, w, ht); paint() }
        override fun onSurfaceDestroyed(h: SurfaceHolder) { tilt(false); stop(); super.onSurfaceDestroyed(h) }
        override fun onTouchEvent(e: MotionEvent) { if (look.taps && e.action == MotionEvent.ACTION_DOWN) wake(5f) }
        override fun onComputeColors(): WallpaperColors { val c = look.tints(); return WallpaperColors(Color.valueOf(c[1]), Color.valueOf(c[2]), Color.valueOf(c[3])) }
        private fun stop() { ticking = false; android.view.Choreographer.getInstance().removeFrameCallback(this) }
        private fun paint() { val h = surfaceHolder; val g = runCatching { h.lockHardwareCanvas() }.getOrNull() ?: return; try { scene.draw(g, g.width.toFloat(), g.height.toFloat(), t, push) } finally { runCatching { h.unlockCanvasAndPost(g) } } }
        override fun doFrame(now: Long) { if (!ticking) return; val dt = if (last == 0L) 0f else min((now - last) / 1e9f, .05f); last = now
            if (look.always && !low) until = now + 1_500_000_000L; val left = ((until - now) / 1e9f).coerceIn(0f, 1f); val k = 1 - exp(-dt * 7); scene.tx += (goalX - scene.tx) * k; scene.ty += (goalY - scene.ty) * k; scene.depth = look.depth / 100f; t += dt * left * look.pace / 100f; speed += (-90 * push - 9 * speed) * dt; push += speed * dt; paint()
            if (now < until || abs(push) > .002f || abs(speed) > .02f) android.view.Choreographer.getInstance().postFrameCallback(this) else ticking = false }
    }
}
@Composable fun ScenesScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current; val look = HomeLook.get(c); val glide = remember { Glide() }; val more = rememberMore(); var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { if (android.animation.ValueAnimator.getDurationScale() > 0f) { while (true) withFrameNanos { t += glide.tick(it) * look.pace / 100f } } }
    Page("Cosmos", back, Modifier.growsFrom(route), sub = "Live wallpapers", group = look.paper, pin = { Blend(look.scene, Modifier.rise(0).fillMaxWidth().height(sized(210.dp, 280.dp)).clip(RoundedCornerShape(30.dp)).semantics { contentDescription = "Preview of the wallpaper" }) { kind -> val scene = remember { Scene(kind, look.tints(), look.size / 100f, look.count) }; androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { drawContext.canvas.let { cv -> scene.glide(glide, look.tints(), look.size / 100f, look.count); scene.draw(cv.nativeCanvas, size.width, size.height, t, 0f) } } } }) {
        item { Heading("Scene") }; item { Choice(Scenes, look.scene) { look.scene = it } }
        item { Heading("Colors") }; item { Choice(listOf("pine" to "Pine", "dusk" to "Dusk", "berry" to "Berry", "sand" to "Sand"), look.tint) { look.tint = it; look.one = 0; look.two = 0; look.three = 0; look.four = 0 } }
        item { Column(Modifier.padding(top = 16.dp).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) { Amount("Speed", look.pace, 20..300, "${look.pace}%") { look.pace = it / 10 * 10 }; Amount("Shape size", look.size, 40..160, "${look.size}%") { look.size = it / 5 * 5 }; Amount("How many", look.count, 1..5, "${look.count}") { look.count = it }; Amount("Depth when you tilt", look.depth, 0..100, if (look.depth == 0) "Off" else "${look.depth}%") { look.depth = it } } }
        more(more) {
            item { ColorPick("Background", look.tints()[0], null) { look.one = it } }
            item { ColorPick("First color", look.tints()[1], null) { look.two = it } }
            item { ColorPick("Second color", look.tints()[2], null) { look.three = it } }
            item { ColorPick("Third color", look.tints()[3], null) { look.four = it } }
            item { Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(3.dp)) { Toggle(0, 3, "Keep moving", "Looks livelier and uses more battery", Icons.loop, look.always) { look.always = it }; Toggle(1, 3, "Move when touched", "", Icons.swipe, look.taps) { look.taps = it }; Toggle(2, 3, "Stay still in Battery Saver", "", Icons.bolt, look.saver) { look.saver = it } } }
        }
        looks(look.paper)
        item { Button({ runCatching { c.startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(c, GlintWallpaper::class.java))) } }, modifier = Modifier.padding(top = 20.dp).fillMaxWidth().heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text("Use this wallpaper", style = MaterialTheme.typography.titleMedium) } }
        item { Note("It moves for a few seconds when you go home or touch the screen, then rests to save battery. Changes here show up on your home screen by themselves.") }
        about("Only touches on the wallpaper itself, to move the shapes.", "Essentials", ESS, open)
    }
}
