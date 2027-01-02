package com.glintwork.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

/** Every saved look, by the module it belongs to. Rules, tiles and gestures can switch to one. */
object Looks {
    fun all(c: Context): List<Triple<String, String, Group>> = listOf(Triple("cap", "Event Horizon", CapLook.get(c).whole), Triple("glow", "Flare", Extras.get(c).glowLook.g), Triple("strip", "Orbit", Extras.get(c).edgeLook),
        Triple("light", "Pulsar", HiLight.get(c).look), Triple("mix", "App volumes", AppVolumes.get(c).mix), Triple("paper", "Cosmos", HomeLook.get(c).paper),
        Triple("wave", "Resonance", More.get(c).waveLook), Triple("fx", "Effects", More.get(c).fxLook), Triple("pal", "Pixel pal", More.get(c).palLook), Triple("panel", "Side panel", More.get(c).panelLook), Triple("nav", "Skyline", NavLook.get(c).look), Triple("deck", "Constellation", DeckLook.get(c).look), Triple("bar", "Status bar extras", Extras2.get(c).barLook))
    /** Saved looks as actions, "look:module:name". */
    fun acts(c: Context) = all(c).flatMap { (id, title, g) -> g.names.map { Act("look:$id:$it", "$title: $it", Icons.heart) } } + Extras2.get(c).tileSets.map { Act("look:tiles:$it", "Quick Settings: $it", Icons.grid) }
    fun use(c: Context, act: String) { val (id, name) = act.removePrefix("look:").split(':', limit = 2); if (id == "tiles") { kotlin.concurrent.thread { Extras2.get(c).run { tileSet(name).takeIf { it.isNotEmpty() }?.let(::useTiles) }?.let { Link.log("tiles: $it") } }; return }; all(c).firstOrNull { it.first == id }?.third?.use(name) ?: return
        if (id == "mix") AppVolumes.get(c).send(); Link.log("look $id changed") }
}

/** PXLnation's own choices in one file. Android's settings, the pairing and today's counts never go in. */
object Backup {
    private val files = listOf("alerts", "capsule", "display", "extras", "gates", "hilight", "homelook", "look", "rules", "tools", "volumes", "gestures", "panel", "pals", "fx", "wave", "volpanel", "profiles", "barextras", "sounds", "tiles", "navpill", "edgeglass", "cards")
    private const val KIND = "pixelation-backup"
    /** Who and which apps you lock is nobody else's business, so it is left out unless asked for. */
    private fun private(file: String, key: String) = file == "gates" && key.startsWith("lock") || file == "hilight" && key.contains("people")
    /** Notes about this phone right now, not choices. */
    private fun passing(file: String, key: String) = key.endsWith(".owed") || key == "now.before" || file == "gates" && key == "pause.counts" || file == "rules" && key == "next" || file == "tiles" && key == "first"

    fun write(c: Context, all: Boolean): String { val out = JSONObject()
        files.forEach { f -> val j = JSONObject(); c.getSharedPreferences(f, Context.MODE_PRIVATE).all.forEach { (k, v) -> if ((all || !private(f, k)) && !passing(f, k)) kind(v)?.let { j.put(k, JSONArray().put(it).put(if (v is Set<*>) JSONArray(v) else v)) } }; if (j.length() > 0) out.put(f, j) }
        return JSONObject().put("kind", KIND).put("version", 1).put("files", out).toString(1) }
    private fun kind(v: Any?) = when (v) { is Boolean -> "b"; is Int -> "i"; is Long -> "l"; is Float -> "f"; is String -> "s"; is Set<*> -> "a"; else -> null }

    /** Checks the whole file before changing anything. Returns null when it isn't ours. */
    fun read(c: Context, text: String): Boolean {
        val all = runCatching { JSONObject(text).takeIf { it.optString("kind") == KIND && it.optInt("version") == 1 }?.getJSONObject("files") }.getOrNull() ?: return false
        val ready = runCatching { files.filter(all::has).map { f -> val j = all.getJSONObject(f); f to j.keys().asSequence().toList().filter { !passing(f, it) }.map { k -> val a = j.getJSONArray(k)
            k to when (a.getString(0)) { "b" -> a.getBoolean(1); "i" -> a.getInt(1); "l" -> a.getLong(1); "f" -> a.getDouble(1).toFloat(); "s" -> a.getString(1); "a" -> a.getJSONArray(1).let { s -> List(s.length(), s::getString).toSet() }; else -> error("kind") } } } }.getOrNull() ?: return false
        ready.forEach { (f, l) -> c.getSharedPreferences(f, Context.MODE_PRIVATE).edit().apply { l.forEach { (k, v) -> when (v) { is Boolean -> putBoolean(k, v); is Int -> putInt(k, v); is Long -> putLong(k, v); is Float -> putFloat(k, v); is String -> putString(k, v); is Set<*> -> putStringSet(k, v.filterIsInstance<String>().toSet()) } } }.commit() }
        return true
    }
    /** Every module reads its choices when it starts, so a fresh start picks them all up. */
    fun restart(c: Context) { c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)); Runtime.getRuntime().exit(0) }
}

@Composable fun BackupScreen(route: String, back: () -> Unit) {
    val c = LocalContext.current; var all by remember { mutableStateOf(false) }; var said by remember { mutableStateOf("") }; var from by remember { mutableStateOf<Uri?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u -> if (u != null) said = runCatching { c.contentResolver.openOutputStream(u, "wt")!!.use { it.write(Backup.write(c, all).toByteArray()) } }.fold({ "Saved." }, { "Could not save there. Try another place." }) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { from = it }
    Page("Backup", back, Modifier.growsFrom(route)) {
        item { Note("Saves how you set up PXLnation in one file, for a new phone or before you try something. It doesn't include Android's own settings or the helper's pairing.") }
        item { Column(Modifier.padding(top = 12.dp).rise(0)) { Toggle(0, 1, "Include private choices", "The apps you lock, and the people Pulsar glows for", Icons.lock, all) { all = it } } }
        item { Button({ save.launch("pxlnation-${java.time.LocalDate.now()}.json") }, modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text("Save a backup", style = MaterialTheme.typography.titleMedium) } }
        item { FilledTonalButton({ pick.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }, modifier = Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = tall(64.dp)), shapes = ButtonDefaults.shapes()) { Text("Restore a backup", style = MaterialTheme.typography.titleMedium) } }
        if (said.isNotEmpty()) item { Note(said) }
    }
    from?.let { u -> AlertDialog({ from = null }, { TextButton({ from = null
        // A real backup is a few kilobytes. Anything huge is some other file.
        val text = runCatching { c.contentResolver.openInputStream(u)!!.use { s -> String(s.readNBytes(4_000_000)) } }.getOrDefault("")
        if (Backup.read(c, text)) Backup.restart(c) else said = "That file isn't a PXLnation backup. Nothing was changed." }, shapes = ButtonDefaults.shapes()) { Text("Restore") } },
        dismissButton = { TextButton({ from = null }, shapes = ButtonDefaults.shapes()) { Text("Cancel") } }, title = { Text("Restore this backup?") }, text = { Text("It replaces the choices you have now, and PXLnation starts again.") }) }
}
