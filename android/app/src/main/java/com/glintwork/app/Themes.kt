package com.glintwork.app

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.*
import org.json.JSONArray
import org.json.JSONObject

/** A look someone can share. It holds looks only: no gestures, apps, people, sounds or texts of yours. */
class Theme(val name: String, val about: String, val by: String, val made: String, val looks: JSONObject, val from: String, /** Its number in Community, or nothing. */ val id: String = "") {
    /** Names can be the same in Community. */ val key get() = id.ifEmpty { name }; val maker get() = if (by.isEmpty()) "Anonymous" else "By $by"
    fun write() = JSONObject().put("kind", Themes.KIND).put("version", 1).put("name", name).put("about", about).put("by", by).put("made", made).put("looks", looks)
    /** The modules it changes, by name. */
    val changes get() = Themes.Modules.filter { looks.has(it.first) }.map { it.second }
}

class Themes private constructor(private val c: Context) {
    private val p = c.getSharedPreferences("themes", Context.MODE_PRIVATE); private var saved by Kept(p, "mine", "[]"); private var shelf by Kept(p, "gallery", "[]")
    /** Who you were the last time you shared. */ var maker by Kept(p, "maker", "")
    /** What you shared: its number, the code that takes it down again, and its name under Yours. */ private var sent by Kept(p, "sent", "[]")
    private fun receipts() = runCatching { JSONArray(sent).let { a -> List(a.length()) { a.getJSONObject(it) } } }.getOrDefault(emptyList())
    fun receipt(t: Theme) = if (t.from != "mine") null else receipts().firstOrNull { it.optString("name") == t.name }
    /** Keeps a copy under Yours without touching another theme of the same name. */
    fun shared(t: Theme, from: Theme?, id: String, key: String) { var name = t.name; if (from?.from != "mine" || from.name != name) { var n = 2; while (mine.any { it.name == name }) name = "${t.name.take(26)} ${n++}" }
        add(Theme(name, t.about, t.by, t.made, t.looks, "mine")); sent = JSONArray(receipts().filter { it.optString("name") != name } + JSONObject().put("id", id).put("key", key).put("name", name)).toString() }
    fun forget(id: String, own: Boolean = true) { if (own) sent = JSONArray(receipts().filter { it.optString("id") != id }).toString(); shelf = JSONArray(gallery.filter { it.id != id }.map(::keepId)).toString() }
    private fun keepId(t: Theme) = t.write().put("id", t.id)
    /** What you had before "Try it", and the name of what you try. Kept on disk, so you can go and look around first. */
    private var before by Kept(p, "before", ""); var trying by Kept(p, "trying", "")
    /** A theme that came in from another app and was not added yet. */ var opened by mutableStateOf<Theme?>(null); var said by mutableStateOf("");  /** True after a file that is no theme. */ var refused by mutableStateOf(false); var looking by mutableStateOf(false)
    val mine get() = list(saved, "mine"); val gallery get() = list(shelf, "gallery")
    private fun list(text: String, from: String) = runCatching { JSONArray(text).let { a -> List(a.length()) { a.optJSONObject(it) }.mapNotNull { j -> j?.let { read(it, from) } } } }.getOrDefault(emptyList())
    fun find(id: String): Theme? { val (from, name) = id.split(':', limit = 2).let { it[0] to it.getOrElse(1) { "" } }; return when (from) { "ours" -> Ours; "mine" -> mine; "gallery" -> gallery; else -> listOfNotNull(opened) }.firstOrNull { from == "open" || it.key == name } }
    fun add(t: Theme) { saved = JSONArray(mine.filter { it.name != t.name }.plus(t).map { it.write() }).toString() }
    fun drop(t: Theme) { saved = JSONArray(mine.filter { it.name != t.name }.map { it.write() }).toString() }

    private fun group(id: String): Group = when (id) { "cap" -> CapLook.get(c).paint; "nav" -> NavLook.get(c).look; "strip" -> Extras.get(c).edgeLook; "glow" -> Extras.get(c).glowLook.g; "deck" -> DeckLook.get(c).look; "song" -> CapLook.get(c).sides; else -> More.get(c).waveLook }
    /** Your look now, only what a theme may hold and only what differs from how the app starts. */
    fun now() = JSONObject().apply { Modules.forEach { (id, _) -> val g = group(id); put(id, JSONObject().apply { Rules.getValue(id).keys.forEach { k -> g[k]?.takeIf { it.changed || k == "match" || "$id.$k" in Later }?.let { put(k, it.value) } } }) } }
    private fun put(looks: JSONObject) = Modules.forEach { (id, _) -> val j = looks.optJSONObject(id) ?: return@forEach; val g = group(id); Rules.getValue(id).keys.forEach { k -> g[k]?.let { if (j.has(k)) it.offer(j.get(k)) else if ("$id.$k" !in Later) it.reset() } } }
    fun tryOut(t: Theme) { if (before.isEmpty()) before = now().toString(); put(t.looks); trying = t.name; Link.log("trying a theme") }
    fun keep() { before = ""; trying = "" }
    fun undo() { runCatching { put(JSONObject(before)) }; before = ""; trying = "" }

    /** Looks for shared themes. Only asked when you open the page or tap the button. */
    fun look() { if (looking || !Community.live) return; looking = true; kotlin.concurrent.thread { val got = runCatching { Community.list() }
        c.mainExecutor.execute { looking = false; got.onSuccess { t -> shelf = JSONArray(list(t, "gallery").filter { it.id.isNotEmpty() }.distinctBy { it.id }.map(::keepId)).toString(); said = "" }.onFailure { said = if (gallery.isEmpty()) Community.words(it) else "Couldn't reach Community. Showing what was there last time." } } } }

    /** Takes a file from another app. Nothing changes until you tap Try it. */
    fun take(u: Uri): Boolean { opened = runCatching { c.contentResolver.openInputStream(u)!!.use { String(it.readNBytes(MOST + 1)) } }.onFailure { Link.log("theme file: ${it.javaClass.simpleName}") }.getOrNull()?.takeIf { it.length <= MOST }?.let { t -> runCatching { read(JSONObject(t), "open") }.getOrNull() }; refused = opened == null; return opened != null }

    companion object { @Volatile private var one: Themes? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: Themes(c.applicationContext).also { one = it } }
        const val KIND = "pxlnation-theme"; const val MOST = 64_000
        val Modules = listOf("cap" to "Event Horizon, Nebula and Stardust", "nav" to "Skyline", "strip" to "Orbit", "glow" to "Flare", "wave" to "Resonance", "deck" to "Constellation", "song" to "the song bar")
        /** Newer than the first themes. They are always written down, and a theme without them leaves yours as it is. */
        private val Later = setOf("nav.glow", "nav.alive", "deck.style", "song.song")
        private val Color = Any(); private val Switch = Any(); private fun of(l: List<Pair<String, String>>) = l.map { it.first }.toSet()
        /** Everything a theme may hold, and the values it may have. Anything else in a file is ignored. Left out on purpose: what fits only your phone, case or eyes, and what a touch does. */
        val Rules: Map<String, Map<String, Any>> = mapOf(
            "cap" to mapOf("back" to setOf("black", "white", "wall", "cover", "own"), "own" to Color, "alpha" to 30..100, "accent" to Color, "charge.color" to Color, "line" to 0..4, "line.color" to Color, "line.runs" to Switch, "effect" to of(CapEffects), "blur" to 0..100,
                "light" to of(TouchLights), "light.color" to Color, "light.size" to 40..200, "light.level" to 10..100, "light.grain" to 8..50, "light.edge" to 0..100, "halo" to 0..100, "halo.style" to setOf("glow", "hole"), "halo.hole" to of(HoleKinds), "halo.spin" to 0..250, "halo.level" to 20..100,
                "halo.glitter" to 0..100, "halo.glitter.rings" to 0..100, "halo.glitter.vortex" to 0..100, "halo.glitter.band" to 0..100, "halo.glitter.size" to 60..180, "halo.beats" to Switch, "halo.color" to Color,
                "edge" to of(EdgeStyles), "edge.force" to 20..150, "edge.paint" to of(EdgePaints), "edge.glitter" to Switch, "shimmer" to of(Shimmers), "shimmer.force" to 20..200, "shimmer.reach" to 0..200, "shimmer.paint" to of(EdgePaints) + "edges"),
            "nav" to mapOf("style" to of(NavStyles), "one" to Color, "two" to Color, "three" to Color, "thick" to 5..14, "power" to 10..100, "moves" to Switch, "rim" to Switch, "match" to Switch, "back" to setOf("same", "black", "white"), "glow" to setOf("ring", "horizon"), "alive" to Switch),
            "strip" to mapOf("thick" to 2..12, "color" to Color, "alpha" to 10..100, "match" to Switch, "back" to setOf("same", "black", "white"), "sparkles" to setOf("match", "on", "off"), "lens" to setOf("match", "on", "off"), "lens.force" to 0..100),
            "glow" to mapOf("match" to Switch, "edge" to setOf("soft", "liquid"), "glitter" to Switch, "move" to of(GlowMoves), "color" to Color, "second" to Color, "wide" to 1..16, "soft" to 0..100, "speed" to 50..200, "level" to 20..100, "long" to 0..100, "where" to setOf("all", "sides", "top", "bottom"), "kind" to of(Surfaces), "deep" to 12..120, "much" to 10..100, "grain" to 8..50),
            "wave" to mapOf("match" to Switch, "glitter" to Switch, "color" to Color, "second" to Color, "clear" to 10..100),
            "deck" to mapOf("style" to of(DeckStyles), "back" to setOf("same", "black", "white"), "light" to Switch, "glitter" to Switch, "dust" to Switch),
            "song" to mapOf("song" to of(SongBars)))
        private fun fits(rule: Any, v: Any) = when { rule === Color -> v is Int; rule === Switch -> v is Boolean; rule is IntRange -> v is Int && v in rule; rule is Set<*> -> v is String && v in rule; else -> false }
        private fun words(j: JSONObject, key: String, most: Int) = (j.opt(key) as? String).orEmpty().filter { !it.isISOControl() && Character.getType(it) != Character.FORMAT.toInt() }.trim().take(most)
        /** Null unless it is a theme with a name. Every value is checked on its own, so a wrong one can't get through. */
        fun read(j: JSONObject, from: String): Theme? { if (j.optString("kind") != KIND || j.optInt("version") != 1) return null; val name = words(j, "name", 30).ifEmpty { return null }; val all = j.optJSONObject("looks") ?: return null
            val looks = JSONObject(); Modules.forEach { (id, _) -> val m = all.optJSONObject(id) ?: return@forEach; looks.put(id, JSONObject().apply { Rules.getValue(id).forEach { (k, rule) -> m.opt(k)?.takeIf { fits(rule, it) }?.let { put(k, it) } }
                // Made before there was a choice, so these colors were meant to be seen.
                if ((id == "glow" || id == "wave") && length() > 0 && !has("match")) put("match", false) }) }
            return if (looks.length() == 0) null else Theme(name, words(j, "about", 140), words(j, "by", 30), words(j, "made", 60), looks, from, (j.opt("id") as? String).orEmpty().takeIf { from == "gallery" && Regex("[0-9a-f]{16}").matches(it) }.orEmpty()) }

        private fun ours(name: String, about: String, cap: String, strip: String = "", glow: String = "", deck: String = "", sky: String = "ring", alive: Boolean = true, song: String = "meteor") = Theme(name, about, "PXLnation", "Pixel 11 Pro, Android 17", JSONObject("""{"cap":{$cap},"nav":{"glow":"$sky","alive":$alive},"strip":{$strip},"glow":{"match":true$glow},"wave":{"match":true},"deck":{$deck},"song":{"song":"$song"}}"""), "ours")
        private const val AMBER = -19397; private const val BLUE = -6441729; private const val CORAL = -28794; private const val MINT = -12593482; private const val PALE = -2497313
        val Ours = listOf(
            ours("Event Horizon", "Black, mint glow and white glitter. How PXLnation starts.", ""),
            ours("Whiteout", "A white capsule around a black hole, with dark dust.", """"back":"white","halo.style":"hole","halo.hole":"rings","halo":55""", song = "beam"),
            ours("Solar Flare", "Black with a warm amber ring.", """"halo.color":$AMBER,"accent":$AMBER,"halo.style":"hole","halo.hole":"band","halo":55,"shimmer":"ours"""", sky = "horizon"),
            ours("Deep Field", "A cool blue vortex with fine dust.", """"halo.color":$BLUE,"accent":$BLUE,"halo.style":"hole","halo.hole":"vortex","halo":60,"halo.glitter.vortex":90,"halo.glitter.size":80,"shimmer":"ours"""", sky = "horizon", song = "wave"),
            ours("Supernova", "Coral light, lots of glitter and edges that dance.", """"halo.color":$CORAL,"accent":$CORAL,"halo":65,"halo.glitter":100,"edge":"tide","shimmer":"rainbow"""", glow = ""","edge":"liquid"""", sky = "horizon", song = "shower"),
            ours("Quiet", "Almost no light and no glitter.", """"accent":$PALE,"halo.color":$PALE,"halo":14,"halo.level":45,"halo.glitter":0""", strip = """"sparkles":"off"""", glow = ""","level":50""", deck = """"glitter":false,"dust":false""", alive = false, song = "quanta"))
    }
}

/** A theme's own copies of the looks, so it can be drawn without changing anything of yours. */
class ThemeLooks(c: Context, looks: JSONObject) {
    private val box = Box(c, looks); val cap = CapLook(box); val nav = NavLook(box, cap); val x = Extras(box); val deck = DeckLook(box); val has = looks.has("deck"); val sings = looks.has("song")
    private class Box(c: Context, looks: JSONObject) : ContextWrapper(c) { private val files = mutableMapOf<String, SharedPreferences>()
        init { fun fill(file: String, vararg from: Pair<String, String>) { files[file] = Loose(from.flatMap { (id, at) -> looks.optJSONObject(id)?.let { j -> j.keys().asSequence().map { "$at.$it" to j.get(it) }.toList() }.orEmpty() }.toMap().toMutableMap()) }
            fill("capsule", "cap" to "paint", "song" to "sides"); fill("cards", "deck" to "deck"); fill("navpill", "nav" to "nav"); fill("extras", "strip" to "strip", "glow" to "glow"); files.getValue("extras").edit().putBoolean("glow.v18", true) }
        override fun getSharedPreferences(name: String, mode: Int) = files.getOrPut(name) { Loose(mutableMapOf()) } }
    /** Settings that live only as long as the picture. */
    private class Loose(private val m: MutableMap<String, Any>) : SharedPreferences, SharedPreferences.Editor {
        override fun getAll(): MutableMap<String, *> = m; override fun contains(k: String) = k in m; override fun edit() = this
        override fun getString(k: String, d: String?) = m[k] as? String ?: d; override fun getInt(k: String, d: Int) = m[k] as? Int ?: d; override fun getLong(k: String, d: Long) = m[k] as? Long ?: d; override fun getFloat(k: String, d: Float) = m[k] as? Float ?: d; override fun getBoolean(k: String, d: Boolean) = m[k] as? Boolean ?: d
        @Suppress("UNCHECKED_CAST") override fun getStringSet(k: String, d: MutableSet<String>?) = m[k] as? MutableSet<String> ?: d
        private fun set(k: String, v: Any?) = apply { if (v == null) m -= k else m[k] = v }
        override fun putString(k: String, v: String?) = set(k, v); override fun putInt(k: String, v: Int) = set(k, v); override fun putLong(k: String, v: Long) = set(k, v); override fun putFloat(k: String, v: Float) = set(k, v); override fun putBoolean(k: String, v: Boolean) = set(k, v); override fun putStringSet(k: String, v: MutableSet<String>?) = set(k, v)
        override fun remove(k: String) = set(k, null); override fun clear() = apply { m.clear() }; override fun commit() = true; override fun apply() {}
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}; override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {} }
}
