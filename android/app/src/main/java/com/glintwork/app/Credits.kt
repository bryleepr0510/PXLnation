@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

class Person(val name: String, val url: String, val role: String)
class Project(val name: String, val url: String, val license: String, val copyright: String, val use: String, val note: String, val people: MutableList<Person> = mutableListOf())
class Notice(val name: String, val where: String, val license: String)

/** Built from CREDITS.md. The build fails if a name is missing there. */
class Credits(val total: String, val projects: List<Project>, val notices: List<Notice>) {
    companion object {
        @Volatile private var one: Credits? = null
        fun get(c: Context) = one ?: synchronized(this) { one ?: read(c).also { one = it } }
        private fun read(c: Context): Credits {
            var total = ""; val p = mutableListOf<Project>(); val f = mutableListOf<Notice>()
            c.assets.open("credits.tsv").bufferedReader().forEachLine { l ->
                val t = l.split("\t")
                when (t[0]) {
                    "T" -> total = t[1]
                    "P" -> p += Project(t[1], t[2], t[3], t[4], t[5], t[6])
                    "N" -> p.last().people += Person(t[1], t[2], t[3])
                    "F" -> f += Notice(t[1], t[2], t[3])
                }
            }
            return Credits(total, p, f)
        }
    }
}

private val shapes = listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Sunny, MaterialShapes.Clover4Leaf, MaterialShapes.Cookie6Sided, MaterialShapes.Cookie7Sided)
private const val USED = "In the app now: "
private fun hasLicense(c: Context, name: String) = c.assets.list("licenses").orEmpty().contains("$name.txt")

@Composable private fun LicenseText(name: String, close: () -> Unit) {
    val c = LocalContext.current
    val lines = remember(name) { c.assets.open("licenses/$name.txt").bufferedReader().readText().split(Regex("\\n\\s*\\n")) }
    AlertDialog(close, confirmButton = { TextButton(close) { Text("Close") } }, title = { Text(name) }, text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) { items(lines) { Text(it.trim(), style = MaterialTheme.typography.bodyMedium) } }
    })
}

private fun people(n: Int) = if (n == 1) "1 person" else "$n people"

@Composable private fun Letter(name: String, i: Int, pressed: Boolean) {
    val c = MaterialTheme.colorScheme
    val (bg, fg) = when (i % 3) { 0 -> c.primary to c.onPrimary; 1 -> c.primaryContainer to c.onPrimaryContainer; else -> c.secondaryContainer to c.onSecondaryContainer }
    Blob(shapes[i % shapes.size], 48.dp, bg, fg, pressed) { Text(name.first().uppercase(), style = MaterialTheme.typography.titleLarge) }
}

@Composable private fun opener(): (String) -> Unit {
    val u = LocalUriHandler.current
    return { url -> runCatching { u.openUri(url) } }
}

@Composable fun CreditsScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val all = Credits.get(LocalContext.current)
    val web = opener()
    var q by rememberSaveable { mutableStateOf("") }
    val key = q.trim()
    val projects = remember(key) { all.projects.filter { it.name.contains(key, true) } }
    val found = remember(key) { if (key.isEmpty()) emptyList() else all.projects.flatMap { p -> p.people.filter { it.name.contains(key, true) }.map { it to p.name } } }
    var reading by rememberSaveable { mutableStateOf<String?>(null) }
    reading?.let { LicenseText(it) { reading = null } }
    Page("Credits", back, Modifier.growsFrom(route)) {
        if (key.isEmpty()) item("hero") {
            val c = MaterialTheme.colorScheme
            Surface(Modifier.rise(0).fillMaxWidth(), RoundedCornerShape(48.dp, 48.dp, 48.dp, 16.dp), c.primaryContainer, c.onPrimaryContainer) {
                Row(Modifier.padding(20.dp, 24.dp).semantics(true) {}, Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                    Blob(MaterialShapes.Sunny, 120.dp, c.onPrimaryContainer, c.primaryContainer) { Text(all.total, style = MaterialTheme.typography.headlineMedium) }
                    Text("names behind the open-source work PXLnation builds on", style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        if (key.isEmpty()) item("source") {
            SegmentRow(0, 1, "Source code", "Copyright 2026-2027 bryleepr0510. Free software under the GNU GPL v3, without any warranty.", Modifier.rise(1).padding(top = 20.dp), { web("https://github.com/bryleepr0510/PXLnation") }) { Letter("PXLnation", 0, it) }
        }
        item("search") {
            TextField(q, { q = it }, Modifier.rise(1).fillMaxWidth().padding(top = if (key.isEmpty()) 20.dp else 0.dp), placeholder = { Text("Find a person or project") },
                leadingIcon = { LineIcon(Icons.search) }, singleLine = true, shape = RoundedCornerShape(28.dp), colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
        }
        if (projects.isNotEmpty()) item("projects") { Heading("Projects", Modifier.rise(2)) }
        itemsIndexed(projects, { _, p -> "p" + p.name }) { i, p ->
            SegmentRow(i, projects.size, p.name, "${people(p.people.size)}, ${p.license}", Modifier.padding(bottom = 3.dp).animateItem().rise(i + 3).growsFrom("project/${p.name}"), { open("project/${p.name}") }) { Letter(p.name, i, it) }
        }
        if (found.isNotEmpty()) item("people") { Heading("People") }
        itemsIndexed(found) { i, (who, where) ->
            SegmentRow(i, found.size, who.name, where, Modifier.padding(bottom = 3.dp), if (who.url.isEmpty()) null else ({ web(who.url) })) { Letter(who.name, i, it) }
        }
        if (key.isNotEmpty() && projects.isEmpty() && found.isEmpty()) item("none") { Text("No one by that name. If someone is missing, tell us so we can fix it.", Modifier.padding(8.dp, 24.dp)) }
        if (key.isEmpty()) {
            item("fh") { Heading("Fonts and single files") }
            itemsIndexed(all.notices) { i, n -> SegmentRow(i, all.notices.size, n.name, "${n.where}\n${n.license}", Modifier.padding(bottom = 3.dp)) { Letter(n.name, i, it) } }
            item("lh") { Heading("Libraries inside this app") }
            val libs = listOf(Triple("Jetpack Compose and AndroidX", "The Android Open Source Project\nApache 2.0", "Apache 2.0"), Triple("Kotlin", "JetBrains and contributors\nApache 2.0", "Apache 2.0"),
                Triple("Conscrypt", "Google and the Android Open Source Project\nApache 2.0", "Conscrypt"), Triple("ZXing", "The ZXing authors\nApache 2.0", "Apache 2.0"), Triple("Bouncy Castle", "The Legion of the Bouncy Castle Inc.\nBouncy Castle License", "Bouncy Castle"),
                Triple("Google Sans Flex", "Google LLC\nOFL 1.1", "Google Sans Flex"), Triple("PXLnation", "This app\nGPLv3", "PXLnation"))
            itemsIndexed(libs) { i, l -> SegmentRow(i, libs.size, l.first, l.second, Modifier.padding(bottom = 3.dp), { reading = l.third }) { Letter(l.first, i, it) } }
        }
    }
}

@Composable fun ProjectScreen(name: String, back: () -> Unit) {
    val p = Credits.get(LocalContext.current).projects.firstOrNull { it.name == name } ?: return
    val web = opener()
    var reading by rememberSaveable { mutableStateOf<String?>(null) }
    reading?.let { LicenseText(it) { reading = null } }
    Page(p.name, back, Modifier.growsFrom("project/$name")) {
        item {
            Column(Modifier.rise(0), Arrangement.spacedBy(3.dp)) {
                val used = p.use.startsWith(USED)
                SegmentRow(0, 3, if (used) "In the app now" else "Planned use", p.use.removePrefix(USED)) { Letter("U", 1, it) }
                SegmentRow(1, 3, p.license, p.copyright, onClick = if (hasLicense(LocalContext.current, p.name)) ({ reading = p.name }) else null) { Letter("L", 2, it) }
                SegmentRow(2, 3, "Open the project", p.url.removePrefix("https://"), onClick = { web(p.url) }) { Letter(p.name, 0, it) }
            }
        }
        if (p.note.isNotEmpty()) item { Text(p.note, Modifier.rise(1).padding(8.dp, 16.dp, 8.dp, 0.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge) }
        p.people.groupBy { it.role }.forEach { (role, who) ->
            item { Heading("$role (${who.size})", Modifier.rise(2)) }
            itemsIndexed(who) { i, x ->
                SegmentRow(i, who.size, x.name, "", Modifier.padding(bottom = 3.dp).rise(i + 3), if (x.url.isEmpty()) null else ({ web(x.url) })) { Letter(x.name, i, it) }
            }
        }
    }
}
