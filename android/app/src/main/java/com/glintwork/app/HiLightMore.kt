@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.app.Notification
import android.app.TimePickerDialog
import android.service.notification.StatusBarNotification
import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** "name<tab>color number", one per line. */
typealias Picks = String
fun Picks.color(name: String) = lines().firstOrNull { it.substringBefore('\t') == name }?.substringAfter('\t')?.toIntOrNull()
fun Picks.names() = lines().map { it.substringBefore('\t') }.filter { it.isNotEmpty() }
fun Picks.put(name: String, color: Int?) = (lines().filter { it.isNotEmpty() && it.substringBefore('\t') != name } + listOfNotNull(color?.let { "$name\t$it" })).joinToString("\n")

/** The color a notification should glow in, 0 for Pulsar's own, or null for no glow. A person wins over their app. With nothing chosen, everything that alerts you glows. */
fun HiLight.colorFor(n: StatusBarNotification): Int? {
    if (!on) return null
    val x = n.notification.extras; val who = listOfNotNull(x.getCharSequence(Notification.EXTRA_TITLE), x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)).map { it.toString().trim().lowercase() }
    people.names().firstOrNull { it.trim().lowercase() in who }?.let { return people.color(it)?.let { HiLight.hue(it) } }
    if (apps.names().isNotEmpty() || people.names().isNotEmpty()) return apps.color(n.packageName)?.let { HiLight.hue(it) }
    return if (tone == "pulsar") 0 else vivid(n.notification.color)
}
/** App colors are made for screens and are often dark. On a light only the hue counts, and a gray has none. */
fun vivid(c: Int): Int { val v = FloatArray(3); android.graphics.Color.colorToHSV(c, v); if (c == 0 || v[1] < .2f || v[2] < .08f) return 0; v[1] = v[1].coerceAtLeast(.55f); v[2] = 1f; return android.graphics.Color.HSVToColor(v) }

fun LazyListScope.hiLightMore(light: HiLight, hears: Boolean, open: (String) -> Unit) {
    item { Note("Dark until something arrives. Opening or dismissing it ends the glow early.") }
    if (!hears) item { Column(Modifier.padding(top = 12.dp)) { Pick(0, 1, "Allow notification access", "Pulsar can't see what arrives without it", Icons.bell) { open("capsetup/pulse") } } }
    val some = light.apps.names().isNotEmpty() || light.people.names().isNotEmpty()
    item { Column { Heading("Glows for"); Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Pick(0, 2, "Apps", light.apps.names().size.let { if (it > 0) "$it chosen" else if (some) "None" else "Everything that alerts you" }, Icons.grid) { open("lightapps/row") }
        Pick(1, 2, "People", light.people.names().let { if (it.isEmpty()) "None chosen" else it.joinToString(", ") }, Icons.user) { open("lightpeople/row") } } } }
    if (!some) item { Column { Heading("Color"); Choices(listOf("app" to "The app's color", "pulsar" to "Pulsar's color"), light.tone) { light.tone = it } } }
    item { Column(Modifier.padding(top = 12.dp).clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(3.dp)) { Amount("For how long", light.alertFor, 2..60, "${light.alertFor} s") { light.alertFor = it } } }
    item { Button({ light.flash("try", 0) }, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = tall(56.dp)), enabled = Link.helper != null && light.on, shapes = ButtonDefaults.shapes()) { Text("Try an alert", style = MaterialTheme.typography.titleMedium) } }
    item { Heading("Quiet hours") }
    item { Hours("No lights while you sleep", if (light.quiet) "Pulsar stays dark between these times" else "", light.quiet, light.from, light.until, { light.more(quiet = it) }, { light.more(from = it) }, { light.more(until = it) }) }
}
/** A switch for quiet hours, with its two times below. */
@Composable fun Hours(title: String, sub: String, on: Boolean, from: Int, until: Int, set: (Boolean) -> Unit, setFrom: (Int) -> Unit, setUntil: (Int) -> Unit) {
    val c = LocalContext.current; fun at(m: Int) = DateFormat.getTimeFormat(c).format(java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, m / 60); set(java.util.Calendar.MINUTE, m % 60) }.time)
    fun ask(m: Int, set: (Int) -> Unit) = TimePickerDialog(c, { _, h, n -> set(h * 60 + n) }, m / 60, m % 60, DateFormat.is24HourFormat(c)).show()
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { Toggle(0, if (on) 3 else 1, title, sub, Icons.moon, on, change = set)
        if (on) { Pick(1, 3, "From", at(from), Icons.down) { ask(from, setFrom) }; Pick(2, 3, "Until", at(until), Icons.up) { ask(until, setUntil) } } }
}
@Composable private fun Colors(now: Int, pick: (Int) -> Unit) = ColorPick("Color", HiLight.hue(now), null, pick)

@Composable fun LightAppsScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val light = HiLight.get(LocalContext.current); val list = rememberApps(remember { light.apps.names().joinToString("\n") }); val on = light.apps.names()
    Page("App alerts", back, Modifier.growsFrom(route)) {
        item { Note("Pick an app, then its color.") }
        list.filter { it.first in on }.forEach { (pkg, name) -> item(key = "c$pkg") { Heading(name); Colors(light.apps.color(pkg) ?: 0) { light.more(apps = light.apps.put(pkg, it)) } } }
        item { Heading("Apps") }
        apps(list, on.joinToString("\n")) { n -> val new = n.lines().filter { it.isNotEmpty() }; light.more(apps = (on - new.toSet()).fold(light.apps) { a, p -> a.put(p, null) }.let { a -> (new - on.toSet()).fold(a) { b, p -> b.put(p, 0) } }) }
    }
}
@Composable fun LightPeopleScreen(route: String, open: (String) -> Unit, back: () -> Unit) {
    val light = HiLight.get(LocalContext.current); var name by remember { mutableStateOf("") }; val ok = name.isNotBlank()
    Page("People", back, Modifier.growsFrom(route)) {
        item { Note("Type a name exactly as it appears in that person's messages. PXLnation doesn't read your contacts.") }
        item { OutlinedTextField(name, { name = it.replace(Regex("[\\t\\n]"), " ").take(60) }, Modifier.padding(top = 16.dp).fillMaxWidth(), label = { Text("Name") }, singleLine = true, shape = RoundedCornerShape(24.dp)) }
        item { Button({ light.more(people = light.people.put(name.trim(), 0)); name = "" }, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = tall(64.dp)), enabled = ok, shapes = ButtonDefaults.shapes()) { Text("Add", style = MaterialTheme.typography.titleMedium) } }
        itemsIndexed(light.people.names(), key = { _, n -> n }) { _, n -> Column { Heading(n); Colors(light.people.color(n) ?: 0) { light.more(people = light.people.put(n, it)) }
            OutlinedButton({ light.more(people = light.people.put(n, null)) }, modifier = Modifier.heightIn(min = 48.dp), shapes = ButtonDefaults.shapes()) { Text("Remove") } } }
    }
}
