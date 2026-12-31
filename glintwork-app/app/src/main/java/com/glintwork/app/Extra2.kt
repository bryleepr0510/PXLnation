@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
package com.glintwork.app

import android.accessibilityservice.AccessibilityService
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.concurrent.thread
import kotlin.math.*

/** Choices for the second set of our own modules. */
class Extras2 private constructor(private val c: Context) {
    private fun file(n: String) = c.getSharedPreferences(n, Context.MODE_PRIVATE)
    // Volume panel
    private val v = file("volpanel"); var vol by Kept(v, "on", false); val volLook = Group(v, "look"); var volRight by volLook.keep("right", true); var volAt by volLook.keep("at", 40); var volTall by volLook.keep("tall", 220); var volRound by volLook.keep("round", 32); var volColor by volLook.keep("color", 0); var volFor by volLook.keep("for", 3); var volShows by volLook.keep("shows", "3,2,4,5"); private var sets by Kept(v, "sets", "{}")
    @Volatile var showVol: (() -> Unit)? = null
    val setNames get() = runCatching { JSONObject(sets).keys().asSequence().toList() }.getOrDefault(emptyList())
    fun saveSet(name: String) { val a = c.getSystemService(AudioManager::class.java); sets = JSONObject(sets).put(name, JSONObject().apply { Streams.forEach { (id, _, _) -> put("$id", a.getStreamVolume(id)) } }).toString() }
    fun useSet(name: String) { val a = c.getSystemService(AudioManager::class.java); JSONObject(sets).optJSONObject(name)?.let { j -> j.keys().forEach { k -> runCatching { a.setStreamVolume(k.toInt(), j.getInt(k), 0) } } } }
    fun dropSet(name: String) { sets = JSONObject(sets).apply { remove(name) }.toString() }
    // App profiles, one JSON object per app
    private val pr = file("profiles"); var profiles by Kept(pr, "on", false); private var all by Kept(pr, "all", "{}"); var before by Kept(pr, "now.before", "")
    val profileApps get() = runCatching { JSONObject(all).keys().asSequence().toList() }.getOrDefault(emptyList())
    fun profile(p: String): JSONObject? = runCatching { JSONObject(all).optJSONObject(p) }.getOrNull()
    fun profile(p: String, j: JSONObject?) { all = JSONObject(all).apply { if (j == null) remove(p) else put(p, j) }.toString() }
    // Status bar extras
    private val b = file("barextras"); var line by Kept(b, "line", false); var text by Kept(b, "text.on", false); var speed by Kept(b, "speed", false); val barLook = Group(b, "look"); var lineTall by barLook.keep("tall", 3); var lineColor by barLook.keep("color", 0xFF3FD6B4.toInt()); var lowColor by barLook.keep("low", 0xFFFF7A66.toInt()); var middle by barLook.keep("middle", false); var words by barLook.keep("words", "✦"); var wordsAt by barLook.keep("at", 22); var wordsSize by barLook.keep("size", 13); var wordsColor by barLook.keep("ink", 0xFFFFC23D.toInt())
    // Sound packs: event to "tone:name" or a file's address
    private val s = file("sounds"); var sounds by Kept(s, "on", false); var pack by Kept(s, "pack", "pixel"); private var own by Kept(s, "own", "{}"); var loud by Kept(s, "loud", 60)
    fun sound(e: String) = runCatching { JSONObject(own).optString(e) }.getOrDefault(""); fun sound(e: String, v: String) { own = JSONObject(own).apply { if (v.isEmpty()) remove(e) else put(e, v) }.toString() }
    // Quick Settings layouts. "first" is the one from before Pixelation changed anything, and it is never overwritten.
    private val q = file("tiles"); private var layouts by Kept(q, "sets", "{}"); var firstTiles by Kept(q, "first", "")
    val tileSets get() = runCatching { JSONObject(layouts).keys().asSequence().toList() }.getOrDefault(emptyList())
    fun tileSet(n: String) = runCatching { JSONObject(layouts).optString(n) }.getOrDefault("")
    fun tileSet(n: String, v: String?) { layouts = JSONObject(layouts).apply { if (v == null) remove(n) else put(n, v) }.toString() }
    /** Returns what went wrong, or null. Reads the layout back, because Android may refuse it. */
    fun useTiles(list: String): String? { val h = Link.helper ?: return "The helper isn't running."; return runCatching { val now = h.tiles(); if (now.isEmpty()) return "Android didn't say which tiles you have, so nothing was changed."
        if (firstTiles.isEmpty()) firstTiles = now; if (now == list) return null; if (!h.setTiles(list)) return "Android refused this layout."; Thread.sleep(1200)
        // An app that was removed since takes its tile along, which is fine. Anything else goes back.
        val got = h.tiles().split(','); val gone = list.split(',').filter { it !in got }; if (gone.any { !it.startsWith("custom(") } || got.size < 4) { h.setTiles(now); "Android changed the layout, so the old one was put back." } else null }.getOrElse { "Something went wrong: ${it.message}" } }
    companion object { @Volatile private var one: Extras2? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: Extras2(c.applicationContext).also { one = it } } }
}
val Streams = listOf(Triple(3, "Media", Icons.note), Triple(2, "Ring", Icons.bell), Triple(5, "Notifications", Icons.text), Triple(4, "Alarm", Icons.timer))

/** Sets an app's own brightness, volume, rotation and time-out when it opens, and puts them back when you leave. */
class Profiles(private val s: Context) {
    private val x = Extras2.get(s); private val a = s.getSystemService(AudioManager::class.java)
    private val keys = mapOf("bright" to "screen_brightness", "auto" to "screen_brightness_mode", "turn" to "user_rotation", "free" to "accelerometer_rotation", "out" to "screen_off_timeout")
    private fun now(k: String) = if (k == "vol") "${a.getStreamVolume(3)}" else android.provider.Settings.System.getString(s.contentResolver, keys.getValue(k)).orEmpty()
    private fun set(k: String, v: String) { if (v.isEmpty()) return; if (k == "vol") runCatching { a.setStreamVolume(3, v.toInt(), 0) } else Link.helper?.let { h -> runCatching { h.setDisplay(keys.getValue(k), v) } } }
    fun front(pkg: String) { val want = if (x.profiles) x.profile(pkg) else null
        // Always back to normal first, so going straight from one such app to another can't mix them up.
        if (x.before.isNotEmpty()) { val old = runCatching { JSONObject(x.before) }.getOrDefault(JSONObject()); x.before = ""; old.keys().forEach { set(it, old.getString(it)) } }
        if (want == null || want.length() == 0) return
        val old = JSONObject(); want.keys().forEach { old.put(it, now(it)) }; x.before = "$old"; want.keys().forEach { set(it, want.getString(it)) }; Link.log("profile for $pkg") }
}

/** The battery line, your text and the network speed. Touches always go through it. */
private class BarView(c: Context, private val x: Extras2, private val level: () -> Int, private val say: () -> String) : View(c) { private val d = resources.displayMetrics.density; private val p = Paint(1).apply { typeface = resources.getFont(R.font.google_sans_flex); fontVariationSettings = "'wght' 700" }
    override fun onDraw(g: Canvas) { if (x.line) { val w = width * level() / 100f; p.color = if (level() <= 20) x.lowColor else x.lineColor; val h = x.lineTall * d; if (x.middle) g.drawRect((width - w) / 2, 0f, (width + w) / 2, h, p) else g.drawRect(0f, 0f, w, h, p) }
        val t = say(); if (t.isNotEmpty()) { p.color = x.wordsColor; p.textSize = x.wordsSize * d; val w = p.measureText(t); val bar = height - 24 * d; val left = (width - w) * x.wordsAt / 100f; val cap = Capsule.get(context).span; val hit = cap.last > cap.first && left < cap.last + 6 * d && left + w > cap.first - 6 * d
        // Under the capsule nobody could read it, so it moves just below.
        if (hit) p.setShadowLayer(3 * d, 0f, 0f, 0x99000000.toInt()) else p.clearShadowLayer(); g.drawText(t, left, (if (hit) bar + 11 * d else bar / 2) - (p.ascent() + p.descent()) / 2, p) } } }

/** Short sounds made here from plain waves, so there is no recording to license. */
object Tones {
    val events = listOf(Triple("plug", "Charger connected", Icons.bolt), Triple("unplug", "Charger removed", Icons.bolt), Triple("unlock", "Phone unlocked", Icons.lock), Triple("low", "Battery is low", Icons.moon), Triple("full", "Fully charged", Icons.check))
    val packs = listOf("pixel" to "Pixel", "glass" to "Glass", "wood" to "Wood", "soft" to "Soft")
    private val tunes = mapOf("plug" to listOf(523.25, 659.26, 783.99), "unplug" to listOf(783.99, 523.25), "unlock" to listOf(659.26, 987.77), "low" to listOf(392.0, 329.63, 261.63), "full" to listOf(523.25, 659.26, 783.99, 1046.5))
    private const val RATE = 44100
    private fun make(pack: String, e: String): ShortArray { val notes = tunes.getValue(e); val gap = if (pack == "soft") .13 else .085; val ring = when (pack) { "glass" -> .7; "wood" -> .16; "soft" -> .6; else -> .14 }; val n = ((gap * (notes.size - 1) + ring) * RATE).toInt(); val o = DoubleArray(n)
        notes.forEachIndexed { i, f -> val at = (i * gap * RATE).toInt(); for (j in 0 until min((ring * RATE).toInt(), n - at)) { val t = j / RATE.toDouble(); val w = 2 * PI * f * t; val v = when (pack) { "pixel" -> (if (sin(w) > 0) .35 else -.35) * (1 - t / ring); "glass" -> (sin(w * 2) + .5 * sin(w * 5.4) + .25 * sin(w * 8.9)) * .45 * exp(-t * 7); "wood" -> (sin(w) + .6 * sin(w * 3.9) * exp(-t * 60)) * .8 * exp(-t * 32); else -> sin(w) * .7 * sin(PI * (t / ring).coerceAtMost(1.0)).pow(2) }
            o[at + j] += v * min(1.0, j / 60.0) * min(1.0, ((ring * RATE) - j) / 200.0) } }
        return ShortArray(n) { (o[it].coerceIn(-1.0, 1.0) * 30000).toInt().toShort() } }
    private val how = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    fun play(c: Context, e: String, try1: Boolean = false) { val x = Extras2.get(c); val a = c.getSystemService(AudioManager::class.java); if (!try1 && (!x.sounds || x.sound(e) == "none" || a.ringerMode != AudioManager.RINGER_MODE_NORMAL || a.mode != AudioManager.MODE_NORMAL)) return
        val v = x.loud / 100f; val file = x.sound(e)
        thread { runCatching { if (file.startsWith("content:")) MediaPlayer().apply { setAudioAttributes(how); setDataSource(c, Uri.parse(file)); setVolume(v, v); setOnCompletionListener { it.release() }; setOnErrorListener { m, _, _ -> m.release(); true }; prepare(); start() }
            else { val s = make(x.pack, e); val t = AudioTrack.Builder().setAudioAttributes(how).setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(s.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build(); t.write(s, 0, s.size); t.setVolume(v); t.play(); Thread.sleep(s.size * 1000L / RATE + 150); t.release() } }.onFailure { Link.log("no sound for $e: $it") } } }
}

/** Runs the second set inside the Accessibility service. */
class Extra2(private val s: AccessibilityService, private val scope: CoroutineScope, private val awake: () -> Boolean, private val locked: () -> Boolean) {
    val x = Extras2.get(s); private val wm = s.getSystemService(WindowManager::class.java); private val d = s.resources.displayMetrics.density; val profiles = Profiles(s)
    private var bar: View? = null; private var level by mutableIntStateOf(50); private var net by mutableStateOf(""); private var full = false; private var host: FrameLayout? = null; private var owner: Owner? = null; private var out by mutableStateOf(false); private var touched by mutableIntStateOf(0)
    private fun drop(v: View?) { v?.let { runCatching { wm.removeViewImmediate(it) } } }
    fun start() { level = s.getSystemService(android.os.BatteryManager::class.java).getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
        scope.launch { snapshotFlow { listOf((x.line || x.text || x.speed) && awake() && !locked(), x.lineTall) }.collect { l -> drop(bar); bar = null; if (l[0] as Boolean) { val tall = maxOf(wm.currentWindowMetrics.windowInsets.getInsets(android.view.WindowInsets.Type.statusBars()).top, (24 * d).toInt()) + (24 * d).toInt(); bar = BarView(s, x, { level }, { listOfNotNull(x.words.takeIf { x.text }, net.takeIf { x.speed && it.isNotEmpty() }).joinToString("  ") }).also { runCatching { float(s, it, LP.MATCH_PARENT, tall, Gravity.TOP, 0, 0, false, "status extras") } } } } }
        scope.launch { snapshotFlow { listOf(Capsule.get(s).span, level, net, x.line, x.text, x.speed, x.barLook.write().toString()) }.collect { bar?.invalidate() } }
        scope.launch { snapshotFlow { x.speed && awake() && !locked() }.collectLatest { on -> net = ""; if (on) { var was = android.net.TrafficStats.getTotalRxBytes(); while (true) { delay(2000); val n = android.net.TrafficStats.getTotalRxBytes(); net = NetItem.speed((n - was) / 2); was = n } } } }
        x.showVol = { scope.launch { showVol() } } }
    fun battery(now: Int, plugged: Boolean) { level = now; if (now >= 100 && plugged) { if (!full) { full = true; if (seen) Tones.play(s, "full") } } else if (now < 98) full = false; if (seen && was > 15 && now <= 15 && !plugged) Tones.play(s, "low"); was = now; seen = true }
    private var was = 100; private var seen = false
    fun stop() { drop(bar); bar = null; hideVol(); x.showVol = null }
    private fun hideVol() { drop(host); host = null; owner?.registry?.currentState = Lifecycle.State.DESTROYED; owner = null }
    fun showVol() { touched++; if (host != null && !out) return; hideVol(); out = false; val o = Owner(); owner = o
        val v = FrameLayout(s).apply { setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o); addView(ComposeView(s).apply { setContent { PixelationTheme(remember { LookChoice.get(s) }) { Vol() } } }); setOnTouchListener { _, e -> if (e.action == android.view.MotionEvent.ACTION_OUTSIDE) out = true; false } }
        val h = s.resources.displayMetrics.heightPixels
        runCatching { val lp = float(s, v, LP.WRAP_CONTENT, LP.WRAP_CONTENT, Gravity.TOP or if (x.volRight) Gravity.RIGHT else Gravity.LEFT, 0, ((h - (x.volTall + 140) * d) * x.volAt / 100).toInt().coerceAtLeast(0), true, "volume"); lp.flags = lp.flags or LP.FLAG_NOT_TOUCH_MODAL or LP.FLAG_WATCH_OUTSIDE_TOUCH; wm.updateViewLayout(v, lp); host = v; o.registry.currentState = Lifecycle.State.RESUMED }.onFailure { Link.log("no volume panel: $it") } }
    @Composable private fun Vol() { val m = MaterialTheme.motionScheme; val c = MaterialTheme.colorScheme; val a = remember { s.getSystemService(AudioManager::class.java) }; val show = remember { MutableTransitionState(false) }; show.targetState = !out; var wide by remember { mutableStateOf(false) }
        LaunchedEffect(touched, wide) { delay(x.volFor * 1000L + if (wide) 2500 else 0); out = true }; LaunchedEffect(show.isIdle, show.currentState) { if (out && show.isIdle && !show.currentState) hideVol() }
        val tint = if (x.volColor == 0) c.primary else Color(x.volColor); val way = if (x.volRight) 1 else -1
        AnimatedVisibility(show, enter = slideInHorizontally(m.defaultSpatialSpec()) { it * way } + fadeIn(m.fastEffectsSpec()), exit = slideOutHorizontally(m.fastSpatialSpec()) { it * way } + fadeOut(m.fastEffectsSpec())) {
            Surface(Modifier.padding(12.dp).animateContentSize(m.defaultSpatialSpec()), RoundedCornerShape(x.volRound.dp), c.surfaceContainer) { Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { val on = x.volShows.split(',').mapNotNull { it.toIntOrNull() }; Streams.filter { it.first in on || it.first == 3 }.take(if (wide) 4 else 1).forEach { (id, name, icon) -> Tube(a, id, name, icon, tint) } }
                IconButton({ val next = when (a.ringerMode) { AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE; else -> AudioManager.RINGER_MODE_NORMAL }; runCatching { a.ringerMode = next }; touched++ }, modifier = Modifier.semantics { contentDescription = "Sound or vibrate" }, shapes = IconButtonDefaults.shapes()) { key(touched) { LineIcon(if (a.ringerMode == AudioManager.RINGER_MODE_NORMAL) Icons.bell else Icons.mute, 22.dp) } }
                IconButton({ wide = !wide; touched++ }, modifier = Modifier.semantics { contentDescription = "All volumes" }, shapes = IconButtonDefaults.shapes()) { LineIcon(Icons.grid, 22.dp) }
                if (wide) x.setNames.take(4).forEach { n -> FilledTonalButton({ x.useSet(n); touched++ }, shapes = ButtonDefaults.shapes()) { Text(n) } } } } } }
    @Composable private fun Tube(a: AudioManager, id: Int, name: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color) { val top = a.getStreamMaxVolume(id).toFloat(); var v by remember { mutableFloatStateOf(0f) }; LaunchedEffect(touched) { v = a.getStreamVolume(id) / top }
        val shown by androidx.compose.animation.core.animateFloatAsState(v, MaterialTheme.motionScheme.fastSpatialSpec(), label = "level")
        Box(Modifier.width(52.dp).height(x.volTall.dp).clip(RoundedCornerShape((x.volRound - 6).coerceAtLeast(8).dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).semantics { contentDescription = "$name ${(v * 100).roundToInt()} percent" }
            .pointerInput(id) { fun at(y: Float) { v = (1 - y / size.height).coerceIn(0f, 1f); touched++; runCatching { a.setStreamVolume(id, (v * top).roundToInt().coerceAtLeast(a.getStreamMinVolume(id)), 0) } }; awaitPointerEventScope { while (true) { awaitPointerEvent().changes.firstOrNull()?.let { if (it.pressed) { at(it.position.y); it.consume() } } } } }, Alignment.BottomCenter) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(shown.coerceIn(0f, 1f)).background(tint)); Box(Modifier.padding(bottom = 14.dp)) { CompositionLocalProvider(LocalContentColor provides if (v > .12f) (if (tint.red * .3f + tint.green * .59f + tint.blue * .11f > .55f) Color(0xFF10211D) else Color.White) else MaterialTheme.colorScheme.onSurface) { LineIcon(icon, 22.dp) } } } }
}

/** Crop, hide and frame one picture. It works on a copy, and the original stays untouched. */
class ShotActivity : ComponentActivity() {
    private var pic by mutableStateOf<Bitmap?>(null); private var said by mutableStateOf("")
    override fun onCreate(b: Bundle?) { super.onCreate(b); enableEdgeToEdge(); setContent { PixelationTheme(LookChoice.get(this)) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Edit() } } }; load(intent) }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); load(i) }
    private fun load(i: Intent) { val u = if (i.action == Intent.ACTION_SEND) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.data
        if (u != null && u.scheme != "content") { said = "That picture can't be opened here."; return }
        thread { val p = runCatching { if (u != null) contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it) } else taken }.getOrNull(); taken = null; runOnUiThread { if (p != null) pic = p.copy(Bitmap.Config.ARGB_8888, true) else said = "Pick a picture to start." } } }
    private fun cover(p: Bitmap, r: Rect): Bitmap { val o = p.copy(Bitmap.Config.ARGB_8888, true); val g = Canvas(o); val s = max(p.width / 45, 8); val w = max(r.width() / s, 1); val h = max(r.height() / s, 1)
        // Averages big blocks and then blends neighbours in, so the letters underneath can't be worked out again.
        val tiny = Bitmap.createScaledBitmap(Bitmap.createBitmap(p, r.left, r.top, r.width(), r.height()), max(w / 2, 1), max(h / 2, 1), true); g.drawBitmap(tiny, null, r, Paint().apply { isFilterBitmap = false }); return o }
    private fun finish(p: Bitmap, pad: Int, round: Int, back: Int): Bitmap { if (pad == 0 && round == 0) return p; val m = p.width * pad / 100; val o = Bitmap.createBitmap(p.width + 2 * m, p.height + 2 * m, Bitmap.Config.ARGB_8888); val g = Canvas(o); if (pad > 0) g.drawColor(back)
        val q = Paint(3); q.shader = android.graphics.BitmapShader(p, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply { setLocalMatrix(android.graphics.Matrix().apply { setTranslate(m.toFloat(), m.toFloat()) }) }; val r = p.width * round / 200f; g.drawRoundRect(RectF(m.toFloat(), m.toFloat(), (m + p.width).toFloat(), (m + p.height).toFloat()), r, r, q); return o }
    private fun save(p: Bitmap): Uri? = runCatching { val u = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, "Pixelation_${System.currentTimeMillis()}.png"); put(MediaStore.Images.Media.MIME_TYPE, "image/png"); put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Pixelation"); put(MediaStore.Images.Media.IS_PENDING, 1) })!!
        contentResolver.openOutputStream(u)!!.use { p.compress(Bitmap.CompressFormat.PNG, 100, it) }; contentResolver.update(u, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null); u }.getOrNull()
    @Composable private fun Edit() { val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) load(Intent().setData(u)) }
        var tool by remember { mutableStateOf("hide") }; var pad by remember { mutableIntStateOf(0) }; var round by remember { mutableIntStateOf(0) }; var back by remember { mutableIntStateOf(0xFFFFC23D.toInt()) }; val old = remember { mutableStateListOf<Bitmap>() }; var from by remember { mutableStateOf<Offset?>(null) }; var to by remember { mutableStateOf(Offset.Zero) }; val scope = rememberCoroutineScope(); val p = pic; val tint = MaterialTheme.colorScheme.primary
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { FilledTonalIconButton({ finish() }, modifier = Modifier.size(56.dp).semantics { contentDescription = "Close" }, shapes = IconButtonDefaults.shapes()) { LineIcon(Icons.back) }; if (old.isNotEmpty()) FilledTonalButton({ pic = old.removeAt(old.lastIndex) }, modifier = Modifier.heightIn(min = 56.dp), shapes = ButtonDefaults.shapes()) { Text("Undo") } }
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { if (p == null) Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(said.ifEmpty { "Opening" }, style = MaterialTheme.typography.titleMedium) }
                else { val shape = RoundedCornerShape(0); Box(Modifier.background(if (pad > 0) Color(back) else Color.Transparent, shape).padding((pad * 1.6f).dp)) { Image(p.asImageBitmap(), "Your picture", Modifier.aspectRatio(p.width / p.height.toFloat(), p.height > p.width).clip(RoundedCornerShape(round / 2)).pointerInput(p, tool) { val area = size.toSize()
                    detectDragGestures({ from = it; to = it }, { val a = from; from = null; if (a != null) { val k = p.width / area.width; val r = Rect((min(a.x, to.x) * k).toInt().coerceIn(0, p.width - 1), (min(a.y, to.y) * k).toInt().coerceIn(0, p.height - 1), (max(a.x, to.x) * k).toInt().coerceIn(1, p.width), (max(a.y, to.y) * k).toInt().coerceIn(1, p.height)); if (r.width() > 12 && r.height() > 12) { if (old.size >= 6) old.removeAt(0); old += p; pic = if (tool == "crop") Bitmap.createBitmap(p, r.left, r.top, r.width(), r.height()).copy(Bitmap.Config.ARGB_8888, true) else cover(p, r) } } }, { from = null }) { ch, _ -> to = ch.position; ch.consume() } }
                    .drawWithContent { drawContent(); from?.let { a -> val q = Offset(min(a.x, to.x), min(a.y, to.y)); val z = Size(abs(a.x - to.x), abs(a.y - to.y)); drawRect(tint.copy(.25f), q, z); drawRect(tint, q, z, style = Stroke(3.dp.toPx())) } }) } } }
            if (p != null) { Choices(listOf("hide" to "Hide", "crop" to "Crop", "frame" to "Frame"), tool) { tool = it }
                Text(when (tool) { "crop" -> "Drag over the part to keep."; "frame" -> "Add a border and round the corners."; else -> "Drag over anything private to hide it." }, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                if (tool == "frame") Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) { Column(Modifier.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) { Amount("Border", pad, 0..20, "$pad%") { pad = it }; Amount("Round corners", round, 0..30, "$round%") { round = it } }; ColorPick("Border color", back, null) { back = it } } }
            if (said.isNotEmpty() && p != null) Text(said, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (p == null) Button({ pick.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f).heightIn(min = 64.dp), shapes = ButtonDefaults.shapes()) { Text("Pick a picture") }
                else { FilledTonalButton({ scope.launch { said = if (withContext(Dispatchers.IO) { save(finish(p, pad, round, back)) } != null) "Saved in Pictures, Pixelation." else "Could not save it." } }, modifier = Modifier.weight(1f).heightIn(min = 64.dp), shapes = ButtonDefaults.shapes()) { Text("Save") }
                    Button({ scope.launch { withContext(Dispatchers.IO) { save(finish(p, pad, round, back)) }?.let { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, it).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } } }, modifier = Modifier.weight(1f).heightIn(min = 64.dp), shapes = ButtonDefaults.shapes()) { Text("Share") } } } } }
    companion object { @Volatile private var taken: Bitmap? = null
        /** Only when you ask for one. The helper takes it, because the Accessibility service has no right to see the screen. */
        fun take(c: Context) { val h = Link.helper; thread { Thread.sleep(250); taken = if (h == null) null else runCatching { h.capture().use { f -> android.os.ParcelFileDescriptor.AutoCloseInputStream(f).use { BitmapFactory.decodeStream(it) } } }.onFailure { Link.log("no screenshot: $it") }.getOrNull(); c.startActivity(Intent(c, ShotActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) } } }
}

// Their pages

@Composable fun VolPanelScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val x = Extras2.get(LocalContext.current); val live = Capsule.get(LocalContext.current).live; var naming by remember { mutableStateOf("") }
    Page("Volume panel", back, Modifier.growsFrom(route)) {
        item { Main(x.vol, "Opens when you press a volume button", "volpanel", open) { x.vol = it } }
        if (live) item { Button({ x.showVol?.invoke() }, modifier = Modifier.rise(2).padding(top = 12.dp).fillMaxWidth().heightIn(min = 64.dp), shapes = ButtonDefaults.shapes()) { Text("Try it now", style = MaterialTheme.typography.titleMedium) } }
        item { Column { Heading("Side"); Choices(listOf(false to "Left", true to "Right"), x.volRight) { x.volRight = it; x.showVol?.invoke() } } }
        item { ColorPick("Color", x.volColor, "Pixelation's colors") { x.volColor = it; x.showVol?.invoke() } }
        item { Column(Modifier.padding(top = 16.dp).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) { Amount("Position", x.volAt, 0..100, "${x.volAt}%") { x.volAt = it }; Amount("Height", x.volTall, 140..360, "${x.volTall}") { x.volTall = it }; Amount("Roundness", x.volRound, 8..40, "${x.volRound}") { x.volRound = it }; Amount("Time shown", x.volFor, 1..10, "${x.volFor} s") { x.volFor = it } } }
        item { Column { Heading("Volumes in it"); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { val on = x.volShows.split(',').filter { it.isNotEmpty() }; Streams.drop(1).forEachIndexed { i, (id, name, icon) -> Toggle(i, 3, name, "", icon, "$id" in on) { v -> x.volShows = (if (v) on + "$id" else on - "$id").joinToString(",") } } } } }
        item { Column { Heading("Sound sets"); Note("Saves how loud everything is now, under a name. Switch in the panel or here."); x.setNames.forEach { n -> Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { FilledTonalButton({ x.useSet(n) }, modifier = Modifier.weight(1f).heightIn(min = 56.dp), shapes = ButtonDefaults.shapes()) { Text(n) }; OutlinedButton({ x.dropSet(n) }, modifier = Modifier.heightIn(min = 56.dp), shapes = ButtonDefaults.shapes()) { Text("Delete") } } }
            OutlinedTextField(naming, { naming = it.take(16) }, Modifier.padding(top = 12.dp).fillMaxWidth(), label = { Text("Name for a new set") }, singleLine = true, shape = RoundedCornerShape(24.dp)); FilledTonalButton({ x.saveSet(naming.trim()); naming = "" }, modifier = Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 56.dp), enabled = naming.isNotBlank(), shapes = ButtonDefaults.shapes()) { Text("Save this set") } } }
        looks(x.volLook)
        ours("Presses of the volume buttons, while this is on. Calls, alarms and the camera keep the normal buttons.") } }

@Composable fun ProfilesScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val c = LocalContext.current; val x = Extras2.get(c); val list = rememberApps(remember { x.profileApps.joinToString("\n") }); val now = x.profileApps
    Page("App profiles", back, Modifier.growsFrom(route)) {
        item { Main(x.profiles, "Applied when an app opens, put back when you leave", "profiles", open) { x.profiles = it } }
        gate(Link.helper != null, false, "profiles", open)
        if (now.isNotEmpty()) { item { Heading("Your apps") }; val l = list.filter { it.first in now }; items(l.size) { i -> Box(Modifier.padding(bottom = 3.dp)) { Pick(i, l.size, l[i].second, sayProfile(x.profile(l[i].first)), Icons.gear) { open("profile/${l[i].first}") } } } }
        item { Heading("Add an app") }
        apps(list, now.joinToString("\n")) { n -> val new = n.lines().filter { it.isNotEmpty() }; (new - now.toSet()).firstOrNull()?.let { x.profile(it, JSONObject()); open("profile/$it") }; (now - new.toSet()).forEach { x.profile(it, null) } }
        item { Note("Volume works by itself. Brightness, rotation and time-out need the helper running. The refresh rate for each app is under Refresh rate.") }
        ours("Which app is in front, while this is on. Not what the app shows.") } }
private fun sayProfile(j: JSONObject?) = if (j == null || j.length() == 0) "Nothing set yet" else listOfNotNull(if (j.has("vol")) "volume" else null, if (j.has("bright")) "brightness" else null, if (j.has("turn")) "rotation" else null, if (j.has("out")) "time-out" else null).joinToString(", ").replaceFirstChar { it.uppercase() }
@Composable fun ProfileScreen(route: String, back: () -> Unit) { val c = LocalContext.current; val x = Extras2.get(c); val pkg = route.substringAfter('/'); val j = x.profile(pkg) ?: JSONObject(); val top = remember { c.getSystemService(AudioManager::class.java).getStreamMaxVolume(3) }
    fun put(vararg v: Pair<String, String?>) = x.profile(pkg, JSONObject(j.toString()).apply { v.forEach { (k, s) -> if (s == null) remove(k) else put(k, s) } })
    Page(actName(c, "app:$pkg").removePrefix("Open "), back, Modifier.growsFrom(route)) {
        item { Toggle(0, 1, "Own media volume", "", Icons.sound, j.has("vol")) { put("vol" to if (it) "${top / 2}" else null) } }
        if (j.has("vol")) item { val v = j.getString("vol").toInt(); Amount("Volume", v, 0..top, "${v * 100 / top}%") { put("vol" to "$it") } }
        item { Column(Modifier.padding(top = 12.dp)) { Toggle(0, 1, "Own brightness", "Turns off automatic brightness in this app", Icons.light, j.has("bright")) { put("bright" to if (it) "128" else null, "auto" to if (it) "0" else null) } } }
        if (j.has("bright")) item { val v = (sqrt(j.getString("bright").toInt() / 255f) * 100).roundToInt(); Amount("Brightness", v, 5..100, "$v%") { put("bright" to "${(it * it * 255 / 10000).coerceAtLeast(1)}") } }
        item { Column { Heading("Rotation"); Choices(listOf("" to "As usual", "0" to "Upright", "1" to "Sideways"), j.optString("turn")) { put("turn" to it.ifEmpty { null }, "free" to if (it.isEmpty()) null else "0") } } }
        item { Column { Heading("Screen turns off after"); Choices(listOf("" to "As usual", "30000" to "30 s", "120000" to "2 min", "600000" to "10 min", "1800000" to "30 min"), j.optString("out")) { put("out" to it.ifEmpty { null }) } } } } }

@Composable fun BarScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val x = Extras2.get(LocalContext.current)
    Page("Status bar extras", back, Modifier.growsFrom(route)) {
        item { Main(x.line || x.text || x.speed, "Drawn above the status bar. Touches go through", "barextras", open) { x.line = it; if (!it) { x.text = false; x.speed = false } } }
        item { Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(3.dp)) { Toggle(0, 3, "Battery line", "Across the top edge", Icons.bolt, x.line) { x.line = it }; Toggle(1, 3, "Your own text", "A word, a name or an emoji", Icons.text, x.text) { x.text = it }; Toggle(2, 3, "Network speed", "How fast data comes in", Icons.wifi, x.speed) { x.speed = it } } }
        if (x.line) { item { Column { Heading("Line starts"); Choices(listOf(false to "On the left", true to "In the middle"), x.middle) { x.middle = it } } }; item { ColorPick("Line color", x.lineColor, null) { x.lineColor = it } }; item { ColorPick("At 20% or less", x.lowColor, null) { x.lowColor = it } }; item { Column(Modifier.padding(top = 16.dp).clip(RoundedCornerShape(24.dp))) { Amount("Line height", x.lineTall, 1..12, "${x.lineTall}") { x.lineTall = it } } } }
        if (x.text) item { OutlinedTextField(x.words, { x.words = it.take(24) }, Modifier.padding(top = 16.dp).fillMaxWidth(), label = { Text("Your text") }, singleLine = true, shape = RoundedCornerShape(24.dp)) }
        if (x.text || x.speed) { item { ColorPick("Text color", x.wordsColor, null) { x.wordsColor = it } }; item { Column(Modifier.padding(top = 16.dp).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) { Amount("Text size", x.wordsSize, 8..20, "${x.wordsSize}") { x.wordsSize = it }; Amount("Left or right", x.wordsAt, 0..100, "${x.wordsAt}%") { x.wordsAt = it } } } }
        looks(x.barLook)
        ours("The battery level, and how much data the phone receives in total. Never which sites or apps.") } }

@Composable fun ShotsScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val c = LocalContext.current
    Page("Screenshot studio", back, Modifier.growsFrom(route)) {
        item { Button({ c.startActivity(Intent(c, ShotActivity::class.java)) }, modifier = Modifier.rise(0).fillMaxWidth().heightIn(min = 64.dp), shapes = ButtonDefaults.shapes()) { Text("Pick a picture", style = MaterialTheme.typography.titleMedium) } }
        item { Note("Hide private parts, crop, add a frame, then save or share. You can also share any picture from another app to Pixelation.") }
        gate(Link.helper != null, false, "shots", open)
        item { Column { Heading("Take one with a gesture"); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Pick(0, 2, "Gesture Studio", "Choose the action Screenshot studio", Icons.loop) { open("moves/row") }; Pick(1, 2, "Edge swipes", "Choose the action Screenshot studio", Icons.swipe) { open("edges/row") } } } }
        item { Note("With the helper running, the gesture takes the picture itself. Apps that block screenshots, such as banks, come out black.") }
        ours("The screen, only at the moment you ask for a screenshot, and the pictures you pick. Your original stays as it is.") } }

@Composable fun SoundsScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val c = LocalContext.current; val x = Extras2.get(c); var which by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) { runCatching { c.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }; x.sound(which, "$u"); Tones.play(c, which, true) } }
    Page("Sound packs", back, Modifier.growsFrom(route)) {
        item { Main(x.sounds, "Quiet while the phone is on vibrate or silent", "sounds", open) { x.sounds = it } }
        item { Column { Heading("Pack"); Choices(Tones.packs, x.pack) { x.pack = it; Tones.play(c, "plug", true) } } }
        item { Column(Modifier.padding(top = 16.dp).clip(RoundedCornerShape(24.dp))) { Amount("Loudness", x.loud, 10..100, "${x.loud}%") { x.loud = it; Tones.play(c, "unlock", true) } } }
        Tones.events.forEach { (id, name, icon) -> item { Column { Heading(name); val now = x.sound(id); Pick(0, 1, "Hear it", if (now == "none") "Off" else if (now.isEmpty()) "From the pack" else "Your own file", icon) { if (now != "none") Tones.play(c, id, true) }; Spacer(Modifier.height(8.dp)); Choices(listOf("" to "Pack", "own" to "My file", "none" to "Off"), if (now.startsWith("content:")) "own" else now) { v -> if (v == "own") { which = id; pick.launch(arrayOf("audio/*")) } else x.sound(id, v) } } } }
        ours("When you charge or unlock, and the battery level.") } }

@Composable fun TileSetsScreen(route: String, open: (String) -> Unit, back: () -> Unit) { val c = LocalContext.current; val x = Extras2.get(c); val ok = Link.helper != null; val scope = rememberCoroutineScope(); var said by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }; var now by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    suspend fun read() { now = withContext(Dispatchers.IO) { runCatching { Link.helper?.tiles() }.getOrNull().orEmpty() } }; LaunchedEffect(ok) { read() }
    fun use(l: String, done: String) { busy = true; scope.launch { said = withContext(Dispatchers.IO) { x.useTiles(l) } ?: done; read(); busy = false } }
    Page("Quick Settings sets", back, Modifier.growsFrom(route)) {
        gate(ok, false, "tilesets", open)
        item { Note("Arrange your tiles in Android as usual, then save them here under a name, such as Work or Travel. Switch any time, also from a gesture or an automation.") }
        if (x.tileSets.isNotEmpty()) item { Heading("Your sets") }
        x.tileSets.forEach { n -> item(key = "t$n") { val l = x.tileSet(n); Row(Modifier.padding(bottom = 8.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) { FilledTonalButton({ use(l, "$n is in place.") }, modifier = Modifier.weight(1f).heightIn(min = 56.dp), enabled = ok && !busy, shapes = ButtonDefaults.shapes()) { if (l == now) { LineIcon(Icons.check, 20.dp); Spacer(Modifier.width(8.dp)) }; Text("$n, ${l.split(',').size} tiles") }; OutlinedButton({ x.tileSet(n, null) }, modifier = Modifier.heightIn(min = 56.dp), shapes = ButtonDefaults.shapes()) { Text("Delete") } } } }
        item { Column { Heading("Save the tiles you have now"); OutlinedTextField(name, { name = it.take(20) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, shape = RoundedCornerShape(24.dp)); Button({ x.tileSet(name.trim(), now); if (x.firstTiles.isEmpty()) x.firstTiles = now; said = "Saved."; name = "" }, modifier = Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 64.dp), enabled = ok && name.isNotBlank() && now.isNotEmpty(), shapes = ButtonDefaults.shapes()) { Text("Save this set") } } }
        if (said.isNotEmpty()) item { Note(said) }
        if (x.firstTiles.isNotEmpty() && x.firstTiles != now) item { OutlinedButton({ use(x.firstTiles, "Back to how it was.") }, modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 56.dp), enabled = ok && !busy, shapes = ButtonDefaults.shapes()) { Text("Put it back how it was") } }
        ours("Which tiles you have in Quick Settings.") } }
