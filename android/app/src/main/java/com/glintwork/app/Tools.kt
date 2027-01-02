@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
package com.glintwork.app

import android.content.Context
import android.content.SharedPreferences
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import org.json.JSONObject

/** The options of one module. They can be reset together, and saved as a named look. */
class Group(private val prefs: SharedPreferences, val id: String) {
    private val all = linkedMapOf<String, Kept<*>>()
    fun <T : Any> keep(key: String, first: T) = Kept(prefs, "$id.$key", first).also { all[key] = it }
    private var saved by Kept(prefs, "$id.looks", "{}")
    private var before by mutableStateOf<String?>(null)

    operator fun get(key: String) = all[key]
    /** What a look means that was saved before a setting existed. */ internal val older = mutableMapOf<String, Any>()
    /** One look for several groups at once. */
    fun adopt(vararg parts: Group) = apply { parts.forEach { g -> g.all.forEach { (k, v) -> all["${g.id}.$k"] = v } } }

    val changed get() = all.values.any { it.changed }
    fun reset() { before = write().toString(); all.values.forEach { it.reset() } }
    val canUndo get() = before != null && !changed
    fun undo() { before?.let { read(JSONObject(it)) }; before = null }

    fun write() = JSONObject().apply { all.forEach { (k, v) -> put(k, v.value) } }
    /** Anything missing or of the wrong kind is left out, so a damaged file can't break a module. */
    fun read(j: JSONObject) = all.forEach { (k, v) -> if (j.has(k)) v.offer(j.get(k)) else { v.reset(); older[k]?.let(v::offer) } }

    private fun looks() = runCatching { JSONObject(saved) }.getOrElse { JSONObject() }
    val names: List<String> get() = looks().keys().asSequence().toList()
    fun save(name: String) { saved = looks().put(name, write()).toString() }
    fun use(name: String) { looks().optJSONObject(name)?.let(::read) }
    fun drop(name: String) { saved = looks().apply { remove(name) }.toString() }
    fun isNow(name: String) = looks().optJSONObject(name)?.toString() == write().toString()
}

/** Which apps a module reacts to, with an optional color for each. */
class AppRule(private val prefs: SharedPreferences, val id: String, val title: String) {
    /** 0 all apps, 1 only the chosen ones, 2 all except the chosen ones. */
    var mode by Kept(prefs, "$id.apps.mode", 0)
    var list by Kept(prefs, "$id.apps.list", "")
    var colors: Picks by Kept(prefs, "$id.apps.colors", "")
    val chosen get() = list.lines().filter { it.isNotEmpty() }
    fun allows(pkg: String) = when (mode) { 1 -> pkg in chosen; 2 -> pkg !in chosen; else -> true }
    val say get() = when (mode) { 1 -> "Only ${chosen.size} chosen"; 2 -> "All except ${chosen.size}"; else -> "All apps" }
    companion object {
        fun of(c: Context, id: String): AppRule = when (id) { "glow" -> Extras.get(c).glowApps; "dark" -> Extras.get(c).darkApps; "cap" -> CapLook.get(c).apps; "notes" -> CapLook.get(c).notesApps; "strip" -> Extras.get(c).stripApps; "cards" -> DeckLook.get(c).apps; "edgeglass" -> GlassLook.get(c).apps; "pulse" -> Alerts.get(c).pulseApps; else -> error("no app rule called $id") }
    }
}

object Buzz {
    val names = listOf("Off", "Soft", "Crisp", "Strong")
    fun play(c: Context, level: Int) {
        val e = when (level) { 1 -> VibrationEffect.EFFECT_TICK; 2 -> VibrationEffect.EFFECT_CLICK; 3 -> VibrationEffect.EFFECT_HEAVY_CLICK; else -> return }
        runCatching { c.getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(VibrationEffect.createPredefined(e)) }
    }
}

/** Colors picked lately, shared by every module. */
private object Recent {
    @Volatile private var one: Kept<String>? = null
    fun of(c: Context) = one ?: synchronized(this) { one ?: Kept(c.applicationContext.getSharedPreferences("tools", Context.MODE_PRIVATE), "recent", "").also { one = it } }
    fun list(k: Kept<String>) = k.value.split(',').mapNotNull { it.toIntOrNull() }
    fun add(k: Kept<String>, v: Int) { k.value = (listOf(v) + list(k).filter { it != v }).take(6).joinToString(",") }
}

/** Choices side by side. As many in a row as fit without cutting a word, shared out evenly, so none is left alone on a line. */
@Composable fun <T> Choices(options: List<Pair<T, String>>, now: T, modifier: Modifier = Modifier, enabled: Boolean = true, pick: (T) -> Unit) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val style = MaterialTheme.typography.labelLarge; val measure = rememberTextMeasurer(); val dens = LocalDensity.current; val names = options.map { it.second }
    val widest = remember(names, style, dens) { with(dens) { names.maxOf { measure.measure(it, style, maxLines = 1).size.width }.toDp() } + 26.dp }; val gap = sized(4.dp, 8.dp)
    val across = ((maxWidth + gap) / (widest + gap)).toInt().coerceIn(1, if (LocalRoomy.current) 3 else 4); val rows = (options.size + across - 1) / across; val short = options.size / rows; val extra = options.size % rows
    var at = 0; val lines = List(rows) { r -> val n = short + if (r < extra) 1 else 0; options.subList(at, at + n).also { at += n } }
    // A small button still takes 48 dp to the touch, which also leaves the gap between two rows.
    Column(verticalArrangement = Arrangement.spacedBy(sized(0.dp, 8.dp))) { lines.forEach { line -> Row(horizontalArrangement = Arrangement.spacedBy(gap)) { line.forEach { (v, name) ->
        ToggleButton(now == v, { pick(v) }, Modifier.weight(1f).heightIn(min = sized(40.dp, 56.dp)).semantics { role = Role.RadioButton }, enabled = enabled, contentPadding = PaddingValues(12.dp, sized(4.dp, 8.dp))) { Text(name, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2, style = style) } } } } }
}

@Composable fun VibePick(title: String, now: Int, set: (Int) -> Unit) { val c = LocalContext.current
    Column { Heading(title); Choices(Buzz.names.mapIndexed { i, n -> i to n }, now) { set(it); Buzz.play(c, it) } } }

/** Ready colors, the last few you used, and a mixer for any other. [auto] is what 0 means, such as "App's own color". */
@Composable fun ColorPick(title: String, now: Int, auto: String?, set: (Int) -> Unit) {
    val recent = Recent.of(LocalContext.current); val c = MaterialTheme.colorScheme; val m = MaterialTheme.motionScheme
    val ready = GlowColors.filter { it.first != 0 }; val more = Recent.list(recent).filter { r -> ready.none { it.first == r } }
    var mixing by remember { mutableStateOf(false) }
    val shown = listOfNotNull(auto?.let { 0 to it }) + ready + more.map { it to "Recent color" } + if (now != 0 && ready.none { it.first == now } && now !in more) listOf(now to "Your color") else emptyList()
    Column {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Heading(title); Text(shown.firstOrNull { it.first == now }?.second.orEmpty(), Modifier.padding(8.dp, sized(7.dp, 12.dp)), c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
        // Even rows, and the mixer always comes last.
        val most = if (LocalRoomy.current) 7 else 8; val count = shown.size + 1; val rows = (count + most - 1) / most; val across = (count + rows - 1) / rows
        Column(verticalArrangement = Arrangement.spacedBy(sized(4.dp, 8.dp))) { (0 until count).chunked(across).forEach { line -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(sized(4.dp, 6.dp))) { line.forEach { i -> val at = Modifier.weight(1f).height(sized(48.dp, 52.dp)).padding(vertical = sized(2.dp, 0.dp))
            if (i == count - 1) Box(at.clip(if (mixing) RoundedCornerShape(16.dp) else CircleShape).background(Brush.sweepGradient(hues)).clickable { mixing = !mixing }.semantics { role = Role.Button; contentDescription = "Mix any color" }, Alignment.Center) {
                CompositionLocalProvider(LocalContentColor provides Color(0xFF10211D)) { LineIcon(Icons.drop) } }
            else { val (v, name) = shown[i]; val on = v == now && !mixing; val round by androidx.compose.animation.core.animateDpAsState(if (on) 14.dp else 26.dp, m.fastSpatialSpec(), label = "pick"); val shape = RoundedCornerShape(round.coerceAtLeast(0.dp))
                Box(at.clip(shape).background(if (v == 0) c.secondaryContainer else Color(v)).border(1.dp, c.outlineVariant, shape)
                    .clickable { mixing = false; set(v) }.semantics { role = Role.RadioButton; selected = on; contentDescription = name }, Alignment.Center) {
                    CompositionLocalProvider(LocalContentColor provides if (v == 0) c.onSecondaryContainer else if (bright(v)) Color(0xFF10211D) else Color.White) { if (on) LineIcon(Icons.check) else if (v == 0) LineIcon(Icons.grid) } } } }
            repeat(across - line.size) { Spacer(Modifier.weight(1f)) } } } }
        AnimatedVisibility(mixing, enter = expandVertically(m.defaultSpatialSpec()) + fadeIn(m.defaultEffectsSpec()), exit = shrinkVertically(m.defaultSpatialSpec()) + fadeOut(m.fastEffectsSpec())) { Mixer(if (now == 0) Amber.toArgb() else now, set) { Recent.add(recent, it) } }
    }
}
private val hues = (0..6).map { Color.hsv(it * 60f % 360, .75f, 1f) }
fun bright(v: Int) = Color(v).let { .299f * it.red + .587f * it.green + .114f * it.blue } > .55f

@Composable private fun Mixer(start: Int, set: (Int) -> Unit, done: (Int) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start, it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }; var s by remember { mutableFloatStateOf(hsv[1]) }; var v by remember { mutableFloatStateOf(hsv[2]) }
    fun now() = Color.hsv(h.coerceIn(0f, 360f), s, v).toArgb()
    Surface(Modifier.padding(top = 12.dp).fillMaxWidth(), RoundedCornerShape(28.dp), MaterialTheme.colorScheme.surfaceContainer) { Column(Modifier.padding(sized(16.dp, 20.dp), sized(10.dp, 16.dp)), Arrangement.spacedBy(sized(0.dp, 4.dp))) {
        Bar("Color", h, 0f..359f, hues, { h = it; if (s < .05f) s = .8f; if (v < .2f) v = 1f; set(now()) }) { done(now()) }
        Bar("Strength", s, 0f..1f, listOf(Color.hsv(h, 0f, v), Color.hsv(h, 1f, v)), { s = it; set(now()) }) { done(now()) }
        Bar("Brightness", v, .1f..1f, listOf(Color.hsv(h, s, .1f), Color.hsv(h, s, 1f)), { v = it; set(now()) }) { done(now()) }
    } }
}
@Composable private fun Bar(name: String, at: Float, range: ClosedFloatingPointRange<Float>, colors: List<Color>, move: (Float) -> Unit, done: () -> Unit) = Column {
    Text(name, style = MaterialTheme.typography.labelLarge)
    Box(contentAlignment = Alignment.Center) { val none = Color.Transparent
        Box(Modifier.fillMaxWidth().height(16.dp).clip(CircleShape).background(Brush.horizontalGradient(colors)))
        Slider(at, move, Modifier.semantics { contentDescription = name }, valueRange = range, onValueChangeFinished = done, colors = SliderDefaults.colors(activeTrackColor = none, inactiveTrackColor = none, activeTickColor = none, inactiveTickColor = none)) }
}

/** Everything beyond the first few options stays folded away. */
fun LazyListScope.more(open: MutableState<Boolean>, content: LazyListScope.() -> Unit) {
    item(key = "more") { val turn by animateFloatAsState(if (open.value) 180f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "more")
        FilledTonalButton({ open.value = !open.value }, modifier = Modifier.padding(top = 24.dp).fillMaxWidth().heightIn(min = tall(56.dp)), shapes = ButtonDefaults.shapes()) {
            Text(if (open.value) "Fewer options" else "More options", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); Box(Modifier.graphicsLayer { rotationZ = turn }) { LineIcon(Icons.down) } } }
    if (open.value) content()
}
@Composable fun rememberMore() = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

/** Saved looks, and the way back to how it was. */
fun LazyListScope.looks(g: Group) {
    item(key = "looks") {
        var naming by remember { mutableStateOf(false) }; var name by remember { mutableStateOf("") }; val c = MaterialTheme.colorScheme
        Column {
            Heading("Your looks")
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val n = g.names.size + 1
                g.names.forEachIndexed { i, k -> SegmentRow(i, n, k, if (g.isNow(k)) "In use" else "Tap to use", onClick = { g.use(k) }, trailing = { TextButton({ g.drop(k) }, shapes = ButtonDefaults.shapes()) { Text("Delete") } }) {
                    Blob(MaterialShapes.Cookie7Sided, 48.dp, if (g.isNow(k)) Amber else c.secondaryContainer, if (g.isNow(k)) OnAmber else c.onSecondaryContainer, it) { LineIcon(if (g.isNow(k)) Icons.check else Icons.heart, 22.dp) } } }
                SegmentRow(n - 1, n, "Save this look", "Keep it under a name", onClick = { name = "Look ${g.names.size + 1}"; naming = true }) { Blob(MaterialShapes.Cookie7Sided, 48.dp, c.secondaryContainer, c.onSecondaryContainer, it) { LineIcon(Icons.down, 22.dp) } }
            }
            if (g.changed || g.canUndo) OutlinedButton({ if (g.canUndo) g.undo() else g.reset() }, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = tall(56.dp)), shapes = ButtonDefaults.shapes()) { Text(if (g.canUndo) "Undo reset" else "Reset these options") }
        }
        if (naming) AlertDialog({ naming = false }, { TextButton({ g.save(name.trim()); naming = false }, enabled = name.isNotBlank(), shapes = ButtonDefaults.shapes()) { Text("Save") } }, dismissButton = { TextButton({ naming = false }, shapes = ButtonDefaults.shapes()) { Text("Cancel") } },
            title = { Text("Name this look") }, text = { OutlinedTextField(name, { name = it.take(30) }, singleLine = true, label = { Text("Name") }) })
    }
}

@Composable fun RulesScreen(route: String, back: () -> Unit) {
    val ctx = LocalContext.current; val r = remember { AppRule.of(ctx, route.substringAfter('/')) }; val list = rememberApps(remember { r.list })
    Page(r.title, back, Modifier.growsFrom(route)) {
        item { Choices(listOf(0 to "All apps", 1 to "Only chosen", 2 to "All except"), r.mode, Modifier.padding(top = 8.dp)) { r.mode = it } }
        val named = list.filter { it.first in r.chosen }
        if (r.mode == 1 && r.id != "cap" && r.id != "strip" && r.id != "pulse") named.forEach { (pkg, name) -> item(key = "c$pkg") { ColorPick(name, r.colors.color(pkg) ?: 0, "Same as the others") { v -> r.colors = r.colors.put(pkg, v.takeIf { it != 0 }) } } }
        if (r.mode != 0) { item { Heading("Apps") }; apps(list, r.list) { r.list = it } }
    }
}
