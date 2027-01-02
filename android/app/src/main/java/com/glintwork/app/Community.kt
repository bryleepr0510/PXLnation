package com.glintwork.app

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Where looks are shared. Only themes go there and come back: no account, nothing about you or your phone. */
object Community {
    /** Everything about sharing is hidden when this is empty. */
    private val HOME = if (BuildConfig.DEBUG) "http://10.0.2.2:8787" else "https://pxlnation-community.pxlnation.workers.dev"
    val live get() = HOME.isNotEmpty()
    /** The service's reason for a no, or "net" when it couldn't be reached. */
    class No(val why: String) : Exception(why)
    private fun ask(method: String, path: String, data: JSONObject? = null, head: Pair<String, String>? = null): String {
        check(BuildConfig.DEBUG || HOME.startsWith("https://")); val h = URL(HOME + path).openConnection() as HttpURLConnection
        try { h.requestMethod = method; h.instanceFollowRedirects = false; h.connectTimeout = 15_000; h.readTimeout = 20_000; h.setRequestProperty("User-Agent", "PXLnation"); head?.let { h.setRequestProperty(it.first, it.second) }
            if (data != null) { h.doOutput = true; h.setRequestProperty("Content-Type", "application/json"); h.outputStream.use { it.write(data.toString().toByteArray()) } }
            val code = h.responseCode; val text = (if (code < 400) h.inputStream else h.errorStream)?.use { it.readNBytes(4_000_000).decodeToString() }.orEmpty()
            if (code !in 200..299) throw No(runCatching { JSONObject(text).optString("why") }.getOrDefault("").ifEmpty { "broken" }); return text
        } catch (e: java.io.IOException) { throw No("net") } finally { h.disconnect() } }
    /** Asks in the background and answers on the screen's thread. */
    fun <T> go(c: Context, work: () -> T, then: (Result<T>) -> Unit) { val app = c.applicationContext; kotlin.concurrent.thread { val r = runCatching(work).onFailure { Link.log("community: ${(it as? No)?.why ?: it.javaClass.simpleName}") }; app.mainExecutor.execute { then(r) } } }

    fun list() = ask("GET", "/themes")
    fun send(t: Theme): Pair<String, String> = JSONObject(ask("POST", "/themes", t.write())).let { it.getString("id") to it.getString("key") }
    fun takeDown(id: String, key: String) { try { ask("DELETE", "/themes/$id", head = "X-Key" to key) } catch (e: No) { if (e.why != "nothing") throw e } }
    fun report(id: String) { ask("POST", "/themes/$id/report", JSONObject()) }

    // For whoever looks at what comes in. The code is kept out of every backup.
    private fun file(c: Context) = File(c.noBackupFilesDir, "owner")
    fun code(c: Context) = runCatching { file(c).readText() }.getOrDefault("")
    fun code(c: Context, v: String) { if (v.isEmpty()) file(c).delete() else file(c).writeText(v) }
    class Desk(val waiting: List<Theme>, val reported: List<Pair<Theme, Int>>)
    fun desk(code: String): Desk { val j = JSONObject(ask("GET", "/review", head = "Authorization" to "Bearer $code")); fun of(k: String) = j.getJSONArray(k).let { a -> List(a.length()) { a.getJSONObject(it) } }.mapNotNull { o -> Themes.read(o, "gallery")?.let { it to o.optInt("reports") } }
        return Desk(of("waiting").map { it.first }, of("reported")) }
    fun decide(code: String, id: String, what: String) { ask("POST", "/review/$id", JSONObject().put("do", what), "Authorization" to "Bearer $code") }

    fun words(e: Throwable?) = when ((e as? No)?.why) { "net" -> "Couldn't reach Community. Check your internet and try again."; "link" -> "Names and sentences can't hold links or addresses. Take it out and try again."; "often" -> "That's enough for today. Try again tomorrow."; "full" -> "Many looks are waiting right now. Try again in a few days."; "owner" -> "That code isn't right."; else -> "That didn't work. Try again later." }
}

/** One page between your look and everyone else. */
@Composable fun ShareLookScreen(route: String, back: () -> Unit) { val c = LocalContext.current; val all = Themes.get(c); val from = remember(route) { all.find(route.removePrefix("sharelook/")) }; val looks = remember { from?.looks ?: all.now() }
    var name by rememberSaveable { mutableStateOf(from?.name.orEmpty()) }; var by by rememberSaveable { mutableStateOf(from?.by?.ifEmpty { null } ?: all.maker) }; var busy by remember { mutableStateOf(false) }; var said by rememberSaveable { mutableStateOf("") }; var done by rememberSaveable { mutableStateOf(false) }
    Page(if (done) "On its way" else "Share your look", back, Modifier.growsFrom(route), pin = { ThemeArt(looks, Modifier.fillMaxWidth().height(sized(220.dp, 220.dp)).clip(RoundedCornerShape(30.dp)).semantics { contentDescription = "Preview of your look" }, lit = true) }) {
        if (done) { item { Text("$name shows up in Community once it has been looked at. It's also under Yours, where you can take it down again.", Modifier.padding(8.dp, 12.dp, 8.dp, 12.dp), style = MaterialTheme.typography.bodyLarge) }
            item { Button(back, ButtonDefaults.shapes(), Modifier.fillMaxWidth().heightIn(min = tall(56.dp))) { Text("Done", style = MaterialTheme.typography.titleMedium) } }; return@Page }
        item { ThemeField(name, "Name", "Up to 30 letters", 30) { name = it; said = "" } }
        item { ThemeField(by, "Made by", "Optional. Leave it empty to stay anonymous", 30) { by = it; said = "" } }
        item { Button({ val t = Themes.read(Theme(name, from?.about.orEmpty(), by, "", looks, "mine").write(), "mine") ?: return@Button; busy = true; said = ""
            Community.go(c, { Community.send(t) }) { r -> busy = false; r.onSuccess { (id, key) -> all.maker = t.by; all.shared(t, from, id, key); name = t.name; done = true }.onFailure { said = Community.words(it) } } }, ButtonDefaults.shapes(), Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = tall(56.dp)), enabled = name.isNotBlank() && !busy) { Text(if (busy) "Sending" else "Share to Community", style = MaterialTheme.typography.titleMedium) } }
        item { Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { Note(said.ifEmpty { "Everyone can see the look, its name and who made it. Your apps, gestures and permissions never go along. Your internet address only counts how much is sent in a day. It is stored scrambled, for a short time." }, whole = true) } }
    } }

/** What came in, drawn like the real thing. Only with the owner's code. */
@Composable fun ReviewScreen(route: String, back: () -> Unit) { val c = LocalContext.current; var code by remember { mutableStateOf(Community.code(c)) }; var typed by remember { mutableStateOf("") }; var desk by remember { mutableStateOf<Community.Desk?>(null) }; var said by remember { mutableStateOf("") }; var busy by remember { mutableStateOf("") }
    fun load(with: String) { Community.go(c, { Community.desk(with) }) { r -> r.onSuccess { desk = it; said = ""; if (code != with) { Community.code(c, with); code = with } }.onFailure { said = Community.words(it); if ((it as? Community.No)?.why == "owner") { Community.code(c, ""); code = ""; typed = ""; desk = null } } } }
    fun decide(t: Theme, what: String) { busy = t.id; Community.go(c, { Community.decide(code, t.id, what) }) { r -> busy = ""; r.exceptionOrNull()?.let { said = Community.words(it) }; load(code) } }
    LaunchedEffect(Unit) { if (code.isNotEmpty()) load(code) }
    Page("Waiting for you", back, Modifier.growsFrom(route), sub = "Only you see this page") {
        if (said.isNotEmpty()) item("said") { Note(said) }
        if (code.isEmpty()) { item { OutlinedTextField(typed, { typed = it.trim().take(200) }, Modifier.padding(top = 8.dp).fillMaxWidth(), label = { Text("Your code") }, singleLine = true, shape = RoundedCornerShape(18.dp), visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password)) }
            item { Button({ load(typed) }, ButtonDefaults.shapes(), Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = tall(56.dp)), enabled = typed.length > 8) { Text("Open", style = MaterialTheme.typography.titleMedium) } }; return@Page }
        val d = desk ?: return@Page
        if (d.waiting.isEmpty() && d.reported.isEmpty()) item("none") { Note("Nothing waiting.", whole = true) }
        d.waiting.forEach { t -> item(t.id) { ReviewCard(t, "", "No", "Add", busy != t.id, { decide(t, "remove") }, { decide(t, "add") }, Modifier.animateItem()) } }
        if (d.reported.isNotEmpty()) item("reported") { Heading("Reported") }
        d.reported.forEach { (t, n) -> item("r" + t.id) { ReviewCard(t, if (n == 1) "Reported once" else "Reported $n times", "Remove", "Keep", busy != t.id, { decide(t, "remove") }, { decide(t, "keep") }, Modifier.animateItem()) } }
        item("forget") { TextButton({ Community.code(c, ""); code = ""; typed = ""; desk = null }, ButtonDefaults.shapes(), Modifier.padding(top = 8.dp)) { Text("Forget the code on this phone") } }
    } }

@Composable private fun ReviewCard(t: Theme, more: String, no: String, yes: String, free: Boolean, onNo: () -> Unit, onYes: () -> Unit, modifier: Modifier) = Surface(modifier.padding(top = 8.dp).fillMaxWidth(), RoundedCornerShape(28.dp), MaterialTheme.colorScheme.surfaceContainer) { Column {
    ThemeArt(t.looks, Modifier.fillMaxWidth().height(190.dp)); Column(Modifier.padding(16.dp, 10.dp, 16.dp, 14.dp)) { Text(t.name, style = MaterialTheme.typography.titleMedium); Text(t.maker, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        if (t.about.isNotEmpty()) Text(t.about, style = MaterialTheme.typography.bodyMedium); if (more.isNotEmpty()) Text(more, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { FilledTonalButton(onNo, ButtonDefaults.shapes(), Modifier.weight(1f).heightIn(min = 48.dp), enabled = free) { Text(no) }; Button(onYes, ButtonDefaults.shapes(), Modifier.weight(1f).heightIn(min = 48.dp), enabled = free) { Text(yes) } } } } }
