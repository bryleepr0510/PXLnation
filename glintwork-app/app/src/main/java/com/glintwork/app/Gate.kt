/*
 * App lock, pausing before an app opens, and app freezing follow Essentials (https://github.com/sameerasw/essentials),
 * Copyright (c) 2026 sameerasw.com, MIT. See BORROWED.md. Taken from AppFlowHandler.kt, AppLockActivity.kt, ConsciousGatePauseScreen.kt and FreezeManager.kt.
 * Changed 2026-12-29: one page for both, a cover hides the app until that page is ready, and freezing goes through our own helper.
 */
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

class Gates private constructor(c: Context) {
    private val p = c.getSharedPreferences("gates", Context.MODE_PRIVATE)
    var lock by Kept(p, "lock", false); var lockApps by Kept(p, "lock.apps", "")
    /** Ask again as soon as you leave, or only after the screen was off. */
    var strict by Kept(p, "lock.strict", true)
    var pause by Kept(p, "pause", false); var pauseApps by Kept(p, "pause.apps", ""); var pauseFor by Kept(p, "pause.for", 5)
    var again by Kept(p, "lock.again", 0); var tint by Kept(p, "lock.color", 0); var ask by Kept(p, "pause.ask", ""); var tally by Kept(p, "pause.tally", false); private var counts by Kept(p, "pause.counts", "{}")
    /** Apps with their own wait, in seconds. */
    var waits: Picks by Kept(p, "pause.waits", "")
    /** Opens today. Only kept while the count is switched on, and only for today. */
    fun count(pkg: String, add: Boolean): Int { if (!tally) { if (counts != "{}") counts = "{}"; return 0 }; val day = "${java.time.LocalDate.now()}"; val j = runCatching { org.json.JSONObject(counts) }.getOrDefault(org.json.JSONObject()).takeIf { it.optString("day") == day } ?: org.json.JSONObject().put("day", day)
        val n = j.optInt(pkg) + if (add) 1 else 0; if (add) counts = "${j.put(pkg, n)}"; return n }
    var freezeApps by Kept(p, "freeze.apps", ""); var freezeOff by Kept(p, "freeze.off", false)
    /** When each unlocked app was last left. */
    val left = mutableMapOf<String, Long>()
    /** Apps already let through. Never saved. */
    val open = mutableSetOf<String>(); val waited = mutableSetOf<String>()
    var cover: View? = null
    companion object { @Volatile private var one: Gates? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: Gates(c.applicationContext).also { one = it } } }
}

/** Decides, each time an app comes to the front, whether it has to wait. */
class Gate(private val s: AccessibilityService) {
    private val g = Gates.get(s); private val wm = s.getSystemService(WindowManager::class.java)
    fun front(pkg: String) {
        if (pkg == s.packageName) return
        val t = android.os.SystemClock.elapsedRealtime(); if (g.strict) { g.open.forEach { if (it != pkg && it !in g.left) g.left[it] = t }; g.left[pkg]?.let { if (t - it > g.again * 60_000L) g.open -= pkg }; g.left -= pkg; if (g.again == 0) g.open.retainAll(setOf(pkg)) }
        g.waited.retainAll(setOf(pkg))
        val lock = g.lock && g.lockApps.has(pkg) && pkg !in g.open; val wait = g.pause && g.pauseApps.has(pkg) && pkg !in g.waited
        if (!lock && !wait) return uncover()
        if (lock) hide()
        s.startActivity(Intent(s, GateActivity::class.java).putExtra("app", pkg).putExtra("lock", lock).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)); Link.log("gate for $pkg lock=$lock")
    }
    fun screenOff() { g.open.clear(); g.waited.clear(); g.left.clear() }
    /** Covers the locked app at once, because starting a page takes a moment. */
    private fun hide() { if (g.cover != null) return; val v = View(s).apply { setBackgroundColor(if (g.tint != 0) g.tint else 0xFF10211D.toInt()); contentDescription = "Locked" }
        runCatching { wm.addView(v, LP(LP.MATCH_PARENT, LP.MATCH_PARENT, LP.TYPE_ACCESSIBILITY_OVERLAY, LP.FLAG_NOT_FOCUSABLE or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS, PixelFormat.OPAQUE).apply { fitInsetsTypes = 0; layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; title = "PXLnation cover" }); g.cover = v; v.postDelayed({ if (g.cover === v) uncover() }, 3000) } }
    fun uncover() { g.cover?.let { runCatching { wm.removeViewImmediate(it) } }; g.cover = null }
}

/** Freezes the chosen group once the screen is off. Music keeps the app that plays it awake. */
fun freezeGroup(c: Context) { val g = Gates.get(c); if (!g.freezeOff) return; val h = Link.helper ?: return; val busy = Capsule.get(c).song?.control?.packageName
    kotlin.concurrent.thread { g.freezeApps.lines().filter { it.isNotEmpty() && it != busy }.forEach { runCatching { h.pauseApp(it, true) } } } }

class GateActivity : ComponentActivity() {
    private var stop: CancellationSignal? = null
    private val pkg by lazy { intent.getStringExtra("app").orEmpty() }; private val lock by lazy { intent.getBooleanExtra("lock", true) }
    private val name by lazy { runCatching { packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault("This app") }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); enableEdgeToEdge()
        setContent { PixelationTheme(LookChoice.get(this)) { val tint = Gates.get(this).tint.takeIf { lock && it != 0 }; Surface(Modifier.fillMaxSize(), color = tint?.let { androidx.compose.ui.graphics.Color(it) } ?: MaterialTheme.colorScheme.background, contentColor = tint?.let { if (bright(it)) androidx.compose.ui.graphics.Color(0xFF10211D) else androidx.compose.ui.graphics.Color.White } ?: MaterialTheme.colorScheme.onBackground) { BackHandler { leave() }; if (lock) Locked() else Waiting() } } }
        if (lock) ask()
    }
    override fun onWindowFocusChanged(on: Boolean) { super.onWindowFocusChanged(on); if (on) window.decorView.postDelayed({ Gates.get(this).run { cover?.let { v -> runCatching { v.context.getSystemService(WindowManager::class.java).removeViewImmediate(v) } }; cover = null } }, 80) }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) { stop?.cancel(); finish() } }
    private fun leave() { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish() }
    private fun through() { val g = Gates.get(this); if (lock) { g.open += pkg; Link.log("unlocked $pkg") }
        if (lock && g.pause && g.pauseApps.has(pkg) && pkg !in g.waited) { startActivity(Intent(this, GateActivity::class.java).putExtra("app", pkg).putExtra("lock", false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)); return }
        g.waited += pkg; finish() }
    private fun ask() {
        // Without a screen lock there is nothing to ask for, and nobody should be shut out of their own app.
        if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) return through()
        stop?.cancel(); stop = CancellationSignal()
        BiometricPrompt.Builder(this).setTitle("Unlock $name").setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL).build()
            .authenticate(stop!!, mainExecutor, object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) = through() })
    }
    @Composable private fun Locked() = Body(Icons.lock, "$name is locked", "Use your fingerprint, face or screen lock.", "Go home", "Unlock", true) { ask() }
    @Composable private fun Waiting() {
        val g = Gates.get(this); val all = g.waits.color(pkg) ?: g.pauseFor; val times = remember { g.count(pkg, true) }; var left by remember { mutableIntStateOf(all) }
        LaunchedEffect(Unit) { while (left > 0) { delay(1000); left-- } }
        Body(Icons.timer, g.ask.ifBlank { "Do you need $name now?" }, (if (left > 0) "Take a breath. $left" else "It's up to you.") + if (times > 1) "\nOpened $times times today" else "", "Not now", "Open it", left == 0) { through() }
    }
    @Composable private fun Body(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String, no: String, yes: String, can: Boolean, go: () -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f)); Hero(false, icon, Modifier.rise(0))
        Text(title, Modifier.rise(1).padding(top = 24.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
        Text(text, Modifier.rise(2).padding(top = 8.dp), LocalContentColor.current.copy(.8f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.weight(1f))
        Row(Modifier.rise(3), Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ leave() }, modifier = Modifier.weight(1f).heightIn(min = 64.dp), shapes = ButtonDefaults.shapes()) { Text(no, style = MaterialTheme.typography.titleMedium) }
            Button(go, modifier = Modifier.weight(1f).heightIn(min = 64.dp), enabled = can, shapes = ButtonDefaults.shapes()) { Text(yes, style = MaterialTheme.typography.titleMedium) } }
    }
}

@Composable fun LockScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContextOf(); val g = Gates.get(ctx); val list = rememberApps(remember { g.lockApps }); val safe = remember { ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure }
    Page("App lock", back, Modifier.growsFrom(route)) {
        item { Main(g.lock, if (safe) "Asks before opening the apps you pick" else "Set a screen lock in Android first. Until then nothing is locked.", "lock", open) { g.lock = it } }
        item { Note("This is for convenience, not strong security. Someone who knows your screen lock can open everything, and a locked app can still show notifications and appear in Recents.", whole = true) }
        item { Heading("Ask again") }
        item { Choice(listOf("now" to "When I leave the app", "off" to "After the screen was off"), if (g.strict) "now" else "off") { g.strict = it == "now" } }
        if (g.strict) item { Column(Modifier.padding(top = 12.dp).clip(RoundedCornerShape(24.dp))) { Amount("Stay unlocked after leaving", g.again, 0..30, if (g.again == 0) "Not at all" else "${g.again} min") { g.again = it } } }
        item { ColorPick("Lock page color", g.tint, "PXLnation's colors") { g.tint = it } }
        item { Heading("Locked apps") }
        apps(list, g.lockApps) { g.lockApps = it }
        about("Which app is in front, while this is on. Android checks your fingerprint, and PXLnation only hears yes or no.", "Essentials", ESS, open)
    }
}
@Composable fun PauseScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val g = Gates.get(LocalContextOf()); val list = rememberApps(remember { g.pauseApps })
    Page("Pause before opening", back, Modifier.growsFrom(route)) {
        item { Main(g.pause, "A short wait before the apps you pick", "pause", open) { g.pause = it } }
        item { Heading("How long") }
        item { Choice(listOf(3, 5, 10, 20, 30).map { "$it" to "$it s" }, "${g.pauseFor}") { g.pauseFor = it.toInt() } }
        item { Column { Heading("Your message"); OutlinedTextField(g.ask, { g.ask = it.take(80) }, Modifier.fillMaxWidth(), placeholder = { Text("Do you need this now?") }, singleLine = true, shape = RoundedCornerShape(24.dp)) } }
        item { Column(Modifier.padding(top = 16.dp)) { Toggle(0, 1, "Show how often I opened it today", "Counted on this phone, and forgotten tomorrow", Icons.timer, g.tally) { g.tally = it; g.count("", false) } } }
        list.filter { g.pauseApps.has(it.first) }.let { l -> if (l.isNotEmpty()) { item { Heading("Wait for each app") }; item { Column(Modifier.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) { l.forEach { (pkg, name) -> val v = g.waits.color(pkg) ?: g.pauseFor; Amount(name, v, 1..60, "$v s") { g.waits = g.waits.put(pkg, it) } } } } } }
        item { Heading("Apps") }
        apps(list, g.pauseApps) { g.pauseApps = it }
        about("Which app is in front, while this is on. If you turn on the count, today's number stays on this phone.", "Essentials", ESS, open)
    }
}
@Composable fun FreezeScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContextOf(); val ok = Link.helper != null; val list = rememberApps("").filter { !it.first.startsWith("com.android.") && it.first != "com.google.android.gms" }
    fun frozen() = list.filter { runCatching { ctx.packageManager.isPackageSuspended(it.first) }.getOrDefault(false) }.joinToString("\n") { it.first }
    var now by remember(list) { mutableStateOf(frozen()) }; var no by remember { mutableStateOf("") }
    val g = Gates.get(ctx)
    fun set(pkg: String, on: Boolean) { no = ""; kotlin.concurrent.thread { val done = runCatching { Link.helper?.pauseApp(pkg, on) == true }.getOrDefault(false); now = frozen(); if (!done || now.has(pkg) != on) no = list.firstOrNull { it.first == pkg }?.second.orEmpty() } }
    Page("App freezing", back, Modifier.growsFrom(route)) {
        gate(ok, false, "freeze", open)
        item { Note("A frozen app can't open, run or send notifications. Its icon turns gray and its data stays. Don't freeze apps you count on for messages, alarms or your health.", whole = true) }
        if (no.isNotEmpty()) item { Note("Android wouldn't change $no.") }
        if (now.isNotEmpty()) item { FilledTonalButton({ now.lines().forEach { set(it, false) } }, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 64.dp), enabled = ok, shapes = ButtonDefaults.shapes()) { Text("Unfreeze all", style = MaterialTheme.typography.titleMedium) } }
        item { Heading("Freeze by itself") }
        item { Toggle(0, 1, "When the screen turns off", "Freezes the group below. Open an app from here to use it again.", Icons.moon, g.freezeOff) { g.freezeOff = it } }
        if (g.freezeOff || g.freezeApps.isNotEmpty()) { val group = list.filter { g.freezeApps.has(it.first) }
            item { Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ group.forEach { set(it.first, true) } }, modifier = Modifier.weight(1f).heightIn(min = 56.dp), enabled = ok && group.isNotEmpty(), shapes = ButtonDefaults.shapes()) { Text("Freeze group") }
                FilledTonalButton({ group.forEach { set(it.first, false) } }, modifier = Modifier.weight(1f).heightIn(min = 56.dp), enabled = ok && group.isNotEmpty(), shapes = ButtonDefaults.shapes()) { Text("Unfreeze group") } } } }
            item { Note(if (group.isEmpty()) "Your group is empty. Frozen apps can be added with the button below." else "In your group: " + group.joinToString(", ") { it.second }) }
            if (now.isNotEmpty() && now != g.freezeApps) item { OutlinedButton({ g.freezeApps = now }, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 56.dp), shapes = ButtonDefaults.shapes()) { Text("Make the frozen apps my group") } } }
        item { Heading("Frozen apps") }
        apps(list, now, "Frozen") { n -> if (ok) { val a = now.lines().toSet(); val b = n.lines().toSet(); (b - a).firstOrNull { it.isNotEmpty() }?.let { set(it, true) }; (a - b).firstOrNull { it.isNotEmpty() }?.let { set(it, false) } } }
        item { Note("Unfreeze apps before you uninstall PXLnation. They would otherwise stay frozen.", whole = true) }
        about("Which apps are installed.", "Essentials", ESS, open)
    }
}
@Composable private fun LocalContextOf() = androidx.compose.ui.platform.LocalContext.current
