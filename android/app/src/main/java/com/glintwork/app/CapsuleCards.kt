@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
package com.glintwork.app

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

/** Something of your own inside the open capsule. */
data class CapCard(val id: String, val type: String, val name: String, val data: String) {
    val icon: ImageVector get() = CardTypes.first { it.id == type }.icon
}
class CardType(val id: String, val name: String, val about: String, val icon: ImageVector)
val CardTypes = listOf(CardType("keys", "Shortcuts", "Up to 8 apps and actions", Icons.grid), CardType("sliders", "Sliders", "Volume, brightness and flashlight", Icons.sound), CardType("note", "Note", "A text you want at hand", Icons.text),
    CardType("qr", "QR code", "Made on your phone from a link or text", Icons.code), CardType("search", "App search", "Find and open an app", Icons.search), CardType("widget", "Widget", "Any widget from your apps", Icons.pill))

class CapCards private constructor(private val app: Context) {
    private var raw by Kept(app.getSharedPreferences("capsule", Context.MODE_PRIVATE), "cards", "[]")
    val all: List<CapCard> get() = runCatching { JSONArray(raw).let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { CapCard(it.getString("id"), it.getString("type"), it.getString("name"), it.optString("data")) }.filter { c -> CardTypes.any { it.id == c.type } } } }.getOrDefault(emptyList())
    fun put(l: List<CapCard>) { raw = JSONArray(l.map { JSONObject().put("id", it.id).put("type", it.type).put("name", it.name).put("data", it.data) }).toString() }
    fun save(c: CapCard) = put(if (all.any { it.id == c.id }) all.map { if (it.id == c.id) c else it } else all + c)
    fun drop(c: CapCard) { if (c.type == "widget") c.data.toIntOrNull()?.let { host.deleteAppWidgetId(it) }; put(all - c) }
    fun move(c: CapCard, by: Int) { val l = all.toMutableList(); val i = l.indexOf(c); val to = i + by; if (i >= 0 && to in l.indices) { l.removeAt(i); l.add(to, c); put(l) } }
    val host by lazy { AppWidgetHost(app, 7) }
    companion object { @Volatile private var one: CapCards? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: CapCards(c.applicationContext).also { one = it } } }
}

/** What the open capsule holds: everything that is happening, then your own cards. */
@Composable fun Opened(show: Show, k: CapLook, hands: Hands) {
    val x = LocalContext.current; val m = MaterialTheme.motionScheme; val c = MaterialTheme.colorScheme
    val cards = if (show === Example || !show.own) emptyList() else CapCards.get(x).all; val live = show.items.filter { it !is CardItem }
    var at by remember { mutableStateOf<String?>((show.first as? CardItem)?.card?.id) }; val card = cards.firstOrNull { it.id == at } ?: if (live.isEmpty()) cards.firstOrNull() else null
    if (cards.size + (if (live.isEmpty()) 0 else 1) > 1) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        @Composable fun Tab(on: Boolean, icon: ImageVector, name: String, go: () -> Unit) = Box(Modifier.weight(1f).height(48.dp).padding(vertical = 4.dp).clip(if (on) RoundedCornerShape(12.dp) else CircleShape).background(if (on) c.primary else c.secondaryContainer).clickable { hands.touch(); hands.typing(false); go() }.semantics { contentDescription = name; selected = on; role = Role.Tab }, Alignment.Center) { CompositionLocalProvider(LocalContentColor provides if (on) c.onPrimary else c.onSecondaryContainer) { LineIcon(icon, 22.dp) } }
        if (live.isNotEmpty()) Tab(card == null, live.first().icon, "Now") { at = null }
        cards.take(6).forEach { d -> Tab(d == card, d.icon, d.name) { at = d.id } }
    }
    AnimatedContent(card, transitionSpec = { (fadeIn(m.defaultEffectsSpec()) + scaleIn(m.fastSpatialSpec(), .92f)) togetherWith fadeOut(m.fastEffectsSpec()) using SizeTransform(false) { _, _ -> m.fastSpatialSpec() } }, label = "card") { d ->
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (d != null) CardBody(d, hands) else live.forEach { i -> key(i.id) { Live(i, k, hands) } }
        }
    }
}
/** What one thing shows in its card. */
@Composable fun Live(i: Item, k: CapLook, hands: Hands) { val x = LocalContext.current; when (i) {
                is SongItem -> SongRow(i.s, hands.touch); is TimerItem -> TimerRow(i.t, hands.touch); is PowerItem -> PowerRow(i.p, k); is NoteItem -> NoteRow(i, k, hands)
                is TorchItem -> Level(i.icon, "Flashlight", i.level.toFloat() / i.top, hands) { v -> torch(x, v) }
                is VolumeItem -> Level(i.icon, "Volume", i.level.toFloat() / i.top, hands) { v -> volume(x, v) }
                is NetItem -> Line(i, "Down ${NetItem.speed(i.down)}  Up ${NetItem.speed(i.up)}"); is DotsItem -> Line(i, "An app is using it now"); is MomentItem -> Line(i, ""); is DayItem -> Line(i, "Nothing going on right now"); is AppsItem -> Dock(k, hands); is CardItem -> {} } }
/** Names and icons of your apps, kept so the row is complete the next time it opens. An app that is gone has no name. */
private val dockSeen = androidx.compose.runtime.mutableStateMapOf<String, Pair<String, ImageBitmap>?>()
suspend fun dockLoad(x: android.content.Context, list: String) = withContext(Dispatchers.IO) { list.lines().filter { it.isNotEmpty() }.forEach { p -> val now = runCatching { x.packageManager.run { getLaunchIntentForPackage(p)!!; getApplicationLabel(getApplicationInfo(p, 0)).toString() to getApplicationIcon(p).toBitmap(144, 144).asImageBitmap() } }.getOrNull(); withContext(Dispatchers.Main) { dockSeen[p] = now } } }
/** The apps you chose. More than fit slide sideways. */
@Composable fun Dock(k: CapLook, hands: Hands) { val x = LocalContext.current; val c = MaterialTheme.colorScheme; val all = k.dockApps.lines().filter { it.isNotEmpty() }
    LaunchedEffect(k.dockApps) { dockLoad(x, k.dockApps) }
    val apps = all.filter { it !in dockSeen || dockSeen[it] != null }; val slide = androidx.compose.foundation.rememberScrollState()
    LaunchedEffect(slide.isScrollInProgress) { if (slide.isScrollInProgress) hands.touch() }
    fun go(p: String) { Buzz.play(x, k.buzz); hands.act("app:$p"); hands.close() }
    @Composable fun Face(p: String, size: androidx.compose.ui.unit.Dp) = Box(Modifier.size(size), Alignment.Center) { dockSeen[p]?.let { Image(it.second, null, Modifier.size(size)) } }
    if (!k.dockNames) Row(Modifier.horizontalScroll(slide).padding(8.dp)) { apps.forEach { p -> Box(Modifier.size(52.dp).clip(CircleShape).clickable { go(p) }.semantics { contentDescription = dockSeen[p]?.first.orEmpty(); role = Role.Button }, Alignment.Center) { Face(p, 42.dp) } } }
    else androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) { val each = (maxWidth - 24.dp) / if (apps.size > 5) 5.4f else apps.size.coerceAtLeast(1).toFloat()
        Row(Modifier.horizontalScroll(slide).padding(12.dp)) { apps.forEach { p -> Column(Modifier.width(each).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { go(p) }.padding(2.dp, 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { Face(p, 50.dp)
            Text(dockSeen[p]?.first.orEmpty(), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium) } } } } }
@Composable private fun Line(i: Item, sub: String) { val c = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { Blob(MaterialShapes.Cookie7Sided, HEAD, c.primary, c.onPrimary) { LineIcon(i.icon, 28.dp) }
        Column { Text(i.name, color = c.onSurface, style = MaterialTheme.typography.titleLarge); if (sub.isNotEmpty()) Text(sub, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) } } }

/** One slider with a big icon. It keeps up with your finger and doesn't jump when Android reports back late. */
@Composable private fun Level(icon: ImageVector, name: String, now: Float, hands: Hands, set: (Float) -> Unit) { val c = MaterialTheme.colorScheme
    var at by remember { mutableFloatStateOf(now) }; var held by remember { mutableStateOf(false) }; LaunchedEffect(now, held) { if (!held) at = now }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { Blob(MaterialShapes.Cookie7Sided, HEAD, c.primaryContainer, c.onPrimaryContainer) { LineIcon(icon, 28.dp) }
        Slider(at.coerceIn(0f, 1f), { held = true; at = it; hands.touch(); set(it) }, Modifier.weight(1f).semantics { contentDescription = name }, onValueChangeFinished = { held = false }) } }
/** The helper needs a moment for each change, so only the newest one waits in line. */
object Bright {
    /** The same curve as Android's own slider, so both show the same level and the dark end moves as evenly as the bright one. */
    private fun up(part: Float): Float { val v = part.coerceIn(0f, 1f) * 12f; return (if (v <= 1f) kotlin.math.sqrt(v) * .5f else .17883277f * kotlin.math.ln(v - .28466892f) + .55991073f).coerceIn(0f, 1f) }
    private fun down(at: Float): Float { val x = at.coerceIn(0f, 1f); return ((if (x <= .5f) x * x * 4f else kotlin.math.exp((x - .55991073f) / .17883277f) + .28466892f) / 12f).coerceIn(0f, 1f) }
    /** Android allows more light in the sun than in the dark, so the top of the slider moves. */ @Volatile private var range: FloatArray? = null
    fun now(c: Context): Float { val r = runCatching { Link.helper?.brightness() }.getOrNull(); range = r
        return if (r != null) up((r[0] - r[1]) / (r[2] - r[1])) else up((android.provider.Settings.System.getInt(c.contentResolver, "screen_brightness", 128) - 1) / 254f) }
    private val next = java.util.concurrent.atomic.AtomicReference<Float?>(null); private val line = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(); private var stay: java.util.concurrent.ScheduledFuture<*>? = null
    /** Changes the screen at once, and makes the level stay a moment after the last change. */
    fun set(v: Float) { if (next.getAndSet(v) == null) line.execute { next.getAndSet(null)?.let { send(it, false); stay?.cancel(false); stay = line.schedule({ send(it, true) }, 250, java.util.concurrent.TimeUnit.MILLISECONDS) } } }
    /** Without the helper, a window of ours carries the light while the finger moves, and Android gets the value to keep. This is the part of full light for that window. */
    fun part(v: Float) = down(v).coerceIn(.002f, 1f)
    fun keep(c: Context, v: Float) { line.execute { runCatching { android.provider.Settings.System.putInt(c.contentResolver, "screen_brightness", (down(v) * 254f + 1.5f).toInt().coerceIn(1, 255)) }.onFailure { Link.log("brightness not saved: ${it.javaClass.simpleName}") } } }
    private fun send(v: Float, keep: Boolean) { val h = Link.helper ?: return; val r = range
        val ok = r != null && runCatching { h.setBrightness(r[1] + (r[2] - r[1]) * down(v), keep) }.getOrDefault(false)
        if (!ok && keep) runCatching { h.setDisplay("screen_brightness", "${(down(v) * 254f + 1.5f).toInt().coerceIn(1, 255)}") } } }
fun volume(x: Context, v: Float) { val a = x.getSystemService(AudioManager::class.java); runCatching { a.setStreamVolume(AudioManager.STREAM_MUSIC, (v * a.getStreamMaxVolume(AudioManager.STREAM_MUSIC) + .5f).toInt(), 0) } }
fun torch(x: Context, v: Float) { val m = x.getSystemService(CameraManager::class.java); val (id, top) = lamp(m) ?: return; runCatching { if (v < .02f) m.setTorchMode(id, false) else if (top > 1) m.turnOnTorchWithStrengthLevel(id, (v * top + .5f).toInt().coerceIn(1, top)) else m.setTorchMode(id, true) } }
/** The back flashlight, and how many levels it has. */
fun lamp(m: CameraManager): Pair<String, Int>? = runCatching { m.cameraIdList.firstNotNullOfOrNull { id -> val k = m.getCameraCharacteristics(id); if (k[android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE] == true && k[android.hardware.camera2.CameraCharacteristics.LENS_FACING] == android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK) id to (k[android.hardware.camera2.CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL] ?: 1) else null } }.getOrNull()

/** Sends what you wrote, the same way Android's own reply box does. */
fun NoteItem.answer(x: Context, text: String) { val (go, input) = reply ?: return; val out = Intent(); RemoteInput.addResultsToIntent(arrayOf(input), out, Bundle().apply { putCharSequence(input.resultKey, text.trim()) }); RemoteInput.setResultsSource(out, RemoteInput.SOURCE_FREE_FORM_INPUT)
    runCatching { go.send(x, 0, out) }.onSuccess { Link.log("reply sent to $pkg") }.onFailure { Link.log("reply to $pkg failed: ${it.javaClass.simpleName}") } }

/** The picture at the start of every card. */ val HEAD = 56.dp
internal val EndCall = Color(0xFFD32F35); internal val TakeCall = Color(0xFF1A7F45)
/** How long a call has lasted, second by second. */
@Composable private fun lasting(i: NoteItem): String { var t by remember(i) { mutableStateOf(i.short) }; LaunchedEffect(i) { while (true) { t = i.short; delay(1000) } }; return t }
@Composable private fun NoteRow(i: NoteItem, k: CapLook, hands: Hands) { val c = MaterialTheme.colorScheme; val x = LocalContext.current
    var typing by remember { mutableStateOf(false) }; var text by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.pointerInput(i.key) { detectTapGestures { i.open?.go(x); hands.close() } }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            if (i.flat) Sign(i, HEAD) else if (i.picture != null) Image(i.picture, null, Modifier.size(HEAD).clip(CircleShape), contentScale = ContentScale.Crop) else Blob(MaterialShapes.Cookie7Sided, HEAD, c.primaryContainer, c.onPrimaryContainer) { LineIcon(i.icon, 28.dp) }
            Column(Modifier.weight(1f)) { Text(i.name, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge); val sub = if (i.kind == "call" && i.since != null) "${i.text.ifEmpty { "Call" }}  ${lasting(i)}" else i.text; if (sub.isNotEmpty()) Text(sub, color = c.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")) } }
        i.progress?.let { LinearWavyProgressIndicator({ it }, Modifier.fillMaxWidth().clearAndSetSemantics {}, color = c.primary, trackColor = c.surfaceContainerHigh) }
        if (typing) { LetGo { Link.log("reply: keyboard closed"); typing = false; hands.typing(false) }; DisposableEffect(Unit) { Link.log("reply to ${i.pkg} started"); onDispose { Link.log("reply box closed") } } }
        if (typing) { fun send() { if (i.reply == null || text.isBlank()) return; i.answer(x, text); hands.typing(false); hands.close() }
            Typing("Reply to ${i.name}", text, { text = it; hands.touch() }, ImeAction.Send, true) { send() } }
        val some = i.actions.take(if (i.reply != null) 2 else 3)
        if (!typing && (some.isNotEmpty() || i.reply != null)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            @Composable fun Do(name: String, go: () -> Unit) = FilledTonalButton({ hands.touch(); go() }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(8.dp),
                colors = if (name == i.ends) ButtonDefaults.filledTonalButtonColors(EndCall, Color.White) else if (name == i.takes) ButtonDefaults.filledTonalButtonColors(TakeCall, Color.White) else ButtonDefaults.filledTonalButtonColors()) {
                if (name == i.ends || name == i.takes) { Box(if (name == i.ends) Modifier.rotate(135f) else Modifier) { LineIcon(Icons.call, 20.dp) }; Spacer(Modifier.width(6.dp)) }; Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            some.forEach { (name, go) -> Do(name) { go.go(x); if (i.kind == "note") hands.close() } }
            // Last, so it sits under the thumb, where Android has it too.
            if (i.reply != null) Do("Reply") { typing = true; hands.typing(true) } }
    } }
@Composable internal fun Typing(hint: String, text: String, set: (String) -> Unit, end: ImeAction, /** Has a button to send, and room for more lines. */ sends: Boolean = false, done: () -> Unit) { val f = remember { FocusRequester() }
    OutlinedTextField(text, set, Modifier.fillMaxWidth().focusRequester(f), placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = !sends, maxLines = if (sends) 4 else 1, shape = RoundedCornerShape(28.dp),
        trailingIcon = if (!sends) null else { { androidx.compose.material3.FilledIconButton(done, Modifier.padding(end = 4.dp), enabled = text.isNotBlank()) { LineIcon(Icons.send, 22.dp) } } }, keyboardOptions = KeyboardOptions(imeAction = end, capitalization = if (sends) androidx.compose.ui.text.input.KeyboardCapitalization.Sentences else androidx.compose.ui.text.input.KeyboardCapitalization.None), keyboardActions = KeyboardActions { done() })
    LaunchedEffect(Unit) { delay(150); runCatching { f.requestFocus() } } }

fun qr(text: String): ImageBitmap? = runCatching { val g = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 2, EncodeHintType.CHARACTER_SET to "UTF-8"))
    val b = Bitmap.createBitmap(g.width, g.height, Bitmap.Config.ARGB_8888); for (x in 0 until g.width) for (y in 0 until g.height) b.setPixel(x, y, if (g[x, y]) 0xFF000000.toInt() else -1); b.asImageBitmap() }.getOrNull()

@Composable fun AppFace(pkg: String, size: androidx.compose.ui.unit.Dp) { val x = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, pkg) { value = withContext(Dispatchers.IO) { runCatching { x.packageManager.getApplicationIcon(pkg).toBitmap(120, 120).asImageBitmap() }.getOrNull() } }
    Box(Modifier.size(size), Alignment.Center) { icon?.let { Image(it, null, Modifier.size(size)) } } }

@Composable fun CardBody(d: CapCard, hands: Hands) { val c = MaterialTheme.colorScheme; val x = LocalContext.current
    when (d.type) {
        "keys" -> FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), maxItemsInEachRow = 4) { val l = d.data.lines().filter { it.isNotBlank() }.take(8)
            l.forEach { a -> val name = actName(x, a); Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable { hands.act(a); hands.close() }.padding(vertical = 6.dp).semantics(true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                if (a.startsWith("app:")) AppFace(a.drop(4), 48.dp) else Blob(MaterialShapes.Cookie7Sided, 48.dp, c.secondaryContainer, c.onSecondaryContainer) { LineIcon(Acts.firstOrNull { it.id == a }?.icon ?: Icons.pill, 24.dp) }
                Text(name.removePrefix("Open "), Modifier.padding(top = 4.dp), c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelMedium) } }
            if (l.isEmpty()) Text("No shortcuts yet. Add some in PXLnation.", color = c.onSurfaceVariant) else repeat((4 - l.size % 4) % 4) { Spacer(Modifier.weight(1f)) } }
        "sliders" -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { val a = x.getSystemService(AudioManager::class.java)
            Level(Icons.sound, "Volume", a.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / a.getStreamMaxVolume(AudioManager.STREAM_MUSIC), hands) { volume(x, it) }
            if (Link.helper != null) { var b by remember { mutableFloatStateOf(Bright.now(x)) }; Level(Icons.light, "Brightness", b, hands) { v -> b = v; Bright.set(v) } }
            val seen = Extras.get(x).torch; Level(Icons.bolt, "Flashlight", seen?.let { it.first.toFloat() / it.second } ?: 0f, hands) { torch(x, it) } }
        "note" -> Column { Text(d.name, color = c.onSurface, style = MaterialTheme.typography.titleMedium); Text(d.data, color = c.onSurfaceVariant, maxLines = 10, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge) }
        "qr" -> { val b = remember(d.data) { qr(d.data) }; Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) { if (b != null) Image(b, "QR code for ${d.name}", Modifier.size(200.dp).clip(RoundedCornerShape(20.dp)), filterQuality = androidx.compose.ui.graphics.FilterQuality.None); Text(if (b == null) "This text is too long for a QR code" else d.name, color = c.onSurface, style = MaterialTheme.typography.titleMedium) } }
        "search" -> { var q by remember { mutableStateOf("") }; val apps = rememberApps(""); val hits = if (q.isBlank()) emptyList() else apps.filter { it.second.contains(q.trim(), true) }.sortedBy { !it.second.startsWith(q.trim(), true) }.take(4)
            LetGo { hands.typing(false) }
            LaunchedEffect(Unit) { hands.typing(true) }; DisposableEffect(Unit) { onDispose { hands.typing(false) } }
            fun go(p: String) { hands.typing(false); hands.act("app:$p"); hands.close() }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Typing("Search your apps", q, { q = it; hands.touch() }, ImeAction.Go) { hits.firstOrNull()?.let { go(it.first) } }
                hits.forEach { (p, n) -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { go(p) }.padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { AppFace(p, 36.dp); Text(n, color = c.onSurface, style = MaterialTheme.typography.titleMedium) } } } }
        "widget" -> { val id = d.data.toIntOrNull() ?: 0; val info = remember(id) { AppWidgetManager.getInstance(x).getAppWidgetInfo(id) }; val host = CapCards.get(x).host
            if (info == null) Text("This widget isn't available any more", color = c.onSurfaceVariant) else { DisposableEffect(id) { runCatching { host.startListening() }; onDispose { runCatching { host.stopListening() } } }
                AndroidView({ host.createView(x.applicationContext, id, info).apply { setAppWidget(id, info) } }, Modifier.fillMaxWidth().height((info.minHeight / x.resources.displayMetrics.density).coerceIn(100f, 280f).dp).clip(RoundedCornerShape(24.dp))) } }
    } }

/** When the keyboard goes away, the capsule lets go of it. Otherwise it would swallow the next Back. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable internal fun LetGo(gone: () -> Unit) {
    val up = WindowInsets.isImeVisible; var was by remember { mutableStateOf(false) }; val focus = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(up) { if (up) was = true else if (was) { was = false; focus.clearFocus(); gone() } }
}
