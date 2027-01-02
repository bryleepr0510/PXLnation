/*
 * The list of actions and how they run come from Edge Action (https://github.com/sudoflash01/EdgeVolume),
 * Copyright (C) sudoflash01, GPLv3. See BORROWED.md. Taken from Actions.kt and EdgeService.kt.
 * Changed 2026-12-29: one shared list for swipes and buttons, no web links or custom intents.
 */
package com.glintwork.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** A choice that is saved, and that every screen and service sees at once. */
@Suppress("UNCHECKED_CAST")
class Kept<T : Any>(private val prefs: SharedPreferences, private val key: String, val first: T) : ReadWriteProperty<Any?, T> {
    private val state = mutableStateOf(runCatching { prefs.all[key] as? T }.getOrNull()?.takeIf { it::class == first::class } ?: first)
    override fun getValue(thisRef: Any?, property: KProperty<*>) = state.value
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) { this.value = value }
    val changed get() = state.value != first
    fun reset() { state.value = first; prefs.edit().remove(key).apply() }
    /** Takes a value from a saved look, if it is the right kind. */
    fun offer(v: Any) { if (v::class == first::class) value = v as T }
    companion object { /** Whether the last change brought something back to the value it came with. */ var home = false }
    var value: T get() = state.value; set(value) {
        home = value == first && state.value != value
        state.value = value
        prefs.edit().apply { when (value) { is Boolean -> putBoolean(key, value); is Int -> putInt(key, value); else -> putString(key, value.toString()) } }.apply()
    }
}

/** Edge swipes, edge lighting and buttons. */
class Extras internal constructor(private val c: Context) {
    private val p = c.getSharedPreferences("extras", Context.MODE_PRIVATE)
    /** Sliding changed the volume until 0.3.16. Whoever used the strips before then keeps that. */
    init { if (!p.contains("edges.v17")) p.edit().apply { if (p.contains("edges") && !p.contains("right.to") && p.getBoolean("right.slide", true)) putString("right.to", "volume"); if (p.contains("edges") && !p.contains("strip.match")) putBoolean("strip.match", false); putBoolean("edges.v17", true) }.apply() }
    inner class Side(val id: String, first: Boolean, act: String) {
        var on by Kept(p, "$id.on", first); var place by Kept(p, "$id.place", 450); var tall by Kept(p, "$id.tall", 150)
        var act by Kept(p, "$id.act", act)
        /** What sliding along the strip does: volume, bright, acts or none. */
        var to by Kept(p, "$id.to", if (!p.getBoolean("$id.slide", true)) "none" else if (id == "right") "bright" else "volume")
        fun extra(what: String) = act("g.$id.$what")
    }
    var edges by Kept(p, "edges", false); var seen by Kept(p, "edges.seen", true)
    val edgeLook = Group(p, "strip"); var thick by edgeLook.keep("thick", 4); var stripColor by edgeLook.keep("color", 0xFF8AD6C2.toInt()); var stripAlpha by edgeLook.keep("alpha", 60); var touchWide by edgeLook.keep("touch", 24)
    /** How far the strips stand from the edge of the screen, in dp. For a case whose lip keeps the finger away from it. */ var inset by edgeLook.keep("inset", 0)
    /** The strips as quiet relatives of the navigation pill: its colors and a little glow that stands still. */ var stripMatch by edgeLook.keep("match", true)
    /** The strips' own background, or Skyline's. */ var stripBack by edgeLook.keep("back", "same"); fun stripBody(nav: NavLook) = when (stripBack) { "black" -> 0xFF000000.toInt(); "white" -> -1; else -> nav.body }
    /** Whether the glitter of the strips and the navigation pill stands still when nothing happens. */ var rests by Kept(p, "glitter.rests", true)
    private var sparkles by edgeLook.keep("sparkles", "match")
    private var lens by edgeLook.keep("lens", "match")
    /** The capsule's lens: the strip and its light bow around your finger. Comes along with the pill's look, like the glitter. */ var stripLens get() = if (lens == "match") stripMatch else lens == "on"; set(v) { lens = if (v) "on" else "off" }
    /** How much the strip bulges, 0 to 100. */ var lensForce by edgeLook.keep("lens.force", 75)
    /** Sparkles that drift off the strips. They come along with the pill's look until you decide yourself. */ var stripSparkle get() = if (sparkles == "match") stripMatch else sparkles == "on"; set(v) { sparkles = if (v) "on" else "off" }
    /** How a strip is used: hold leaves the quick swipe to Android's own back, swipe takes it over. */ var stripBy by edgeLook.keep("by", "hold"); var reach by edgeLook.keep("reach", 28); var stripBuzz by edgeLook.keep("buzz", 2); var stripSide by edgeLook.keep("sideways", false); val stripApps = AppRule(p, "strip", "Apps with edge swipes")
    var holdFor by Kept(p, "keys.hold", 500); var keyBuzz by Kept(p, "keys.buzz", 3); var stepPhones by Kept(p, "steps.phones", 0)
    /** Actions added later, by name. */
    private val more = mutableMapOf<String, Kept<String>>()
    fun tileName(n: Int) = more("tile$n.name").value.takeIf { it != "none" }.orEmpty(); fun tileName(n: Int, v: String) { more("tile$n.name").value = v.ifEmpty { "none" } }
    private fun more(key: String) = synchronized(more) { more.getOrPut(key) { Kept(p, key, "none") } }
    val left = Side("left", false, "flash"); val right = Side("right", true, "volume")
    /** Flare matches Event Horizon since 0.3.18. Whoever had set it up before keeps their own look. */
    init { if (!p.contains("glow.v18")) p.edit().apply { if (!p.contains("glow.match") && p.all.keys.any { it == "glow" || it.startsWith("glow.") }) putBoolean("glow.match", false); putBoolean("glow.v18", true) }.apply() }
    var glow by Kept(p, "glow", false); val glowLook = GlowLook(Group(p, "glow"), p.getBoolean("glow.runs", true)); val glowApps = AppRule(p, "glow", "Apps that light the edge")
    var keys by Kept(p, "keys", false); var up by Kept(p, "keys.up", "flash"); var down by Kept(p, "keys.down", "play")
    var steps by Kept(p, "steps", false); var stepSize by Kept(p, "steps.size", 3)
    /** Goes up by one each time the edge should light. The color is what to use. */
    var flashes by mutableIntStateOf(0); var flashColor = 0
    /** Like act, for automations that start by themselves. */
    var auto: ((String) -> Unit)? = null
    var glowDark by Kept(p, "glow.dark", false)
    /** The app behind the latest flash. Empty for "Try it". */
    var flashFrom = ""
    /** The edge light on a dark screen. Zero seconds means one show of the usual length. */
    val darkLook = Group(p, "dark"); var glowLocked by Kept(p, "glow.locked", true)
    var darkFor by darkLook.keep("secs", 0); var darkLevel by darkLook.keep("level", 100); var darkGap by darkLook.keep("gap", 10); var darkSense by darkLook.keep("sense", true); var darkPlugged by darkLook.keep("plugged", false)
    var darkQuiet by darkLook.keep("quiet", false); var darkFrom by darkLook.keep("from", 22 * 60); var darkUntil by darkLook.keep("until", 7 * 60); val darkApps = AppRule(p, "dark", "Apps that light a dark screen")
    /** The flashlight's level and its highest level. Null while it is off. */
    var torch by mutableStateOf<Pair<Int, Int>?>(null)

    /** Runs an action right now. Null while the Accessibility service is off. */
    @Volatile var act: ((String) -> Unit)? = null
    private val d = Displays.get(c); private val nav = NavLook.get(c); private val k = CapLook.get(c); private val cards = CapCards.get(c)
    /** Reads or saves an action by its place, such as "left" or "up". */
    fun act(key: String) = if (key.startsWith("nav.")) nav.act(key.drop(4)) else if (key.startsWith("cap.")) k.act(key.drop(4)) else if (key.startsWith("card.")) "" else if (key.startsWith("g.")) more(key).value else when (key) { "left" -> left.act; "right" -> right.act; "up" -> up; "shortleft" -> d.shortLeft; "shortright" -> d.shortRight; else -> down }
    fun act(key: String, v: String) { if (v == "cards") DeckLook.get(c).on = true; if (key.startsWith("nav.")) nav.act(key.drop(4), v) else if (key.startsWith("cap.")) k.act(key.drop(4), v) else if (key.startsWith("g.")) more(key).value = v else if (key.startsWith("card.")) cards.all.firstOrNull { it.id == key.drop(5) }?.let { if (v != "none") cards.save(it.copy(data = (it.data.lines().filter { l -> l.isNotEmpty() } + v).distinct().take(8).joinToString("\n"))) } else when (key) { "left" -> left.act = v; "right" -> right.act = v; "up" -> up = v; "shortleft" -> d.shortLeft = v; "shortright" -> d.shortRight = v; else -> down = v } }
    companion object { @Volatile private var one: Extras? = null; fun get(c: Context) = one ?: synchronized(this) { one ?: Extras(c.applicationContext).also { one = it } } }
}

class Act(val id: String, val name: String, val icon: ImageVector)
val Acts = listOf(Act("none", "Nothing", Icons.pill), Act("volume", "Show the volume panel", Icons.sound), Act("flash", "Flashlight on or off", Icons.light), Act("play", "Play or pause", Icons.play), Act("next", "Next song", Icons.following), Act("prev", "Previous song", Icons.previous),
    Act("back", "Back", Icons.back), Act("home", "Home screen", Icons.home), Act("recents", "Recent apps", Icons.grid), Act("shade", "Notifications", Icons.down), Act("quick", "Quick Settings", Icons.down), Act("power", "Power menu", Icons.bolt), Act("lock", "Lock the phone", Icons.lock), Act("panel", "Side panel", Icons.grid), Act("studio", "Screenshot studio", Icons.drop), Act("volpanel", "PXLnation's volume panel", Icons.sound), Act("cards", "Notification cards", Icons.cards), Act("shot", "Take a screenshot", Icons.grid))
fun actName(c: Context, id: String): String = if (id == "cap:open") "Open the capsule" else if (id.startsWith("look:")) Looks.acts(c).firstOrNull { it.id == id }?.name ?: "Deleted look" else if (id.startsWith("rule:")) Rules.get(c).all.firstOrNull { it.id == id.drop(5) }?.let { "Run " + it.name.ifEmpty { "a rule" } } ?: "Deleted rule" else if (id.startsWith("app:")) runCatching { c.packageManager.run { getApplicationLabel(getApplicationInfo(id.drop(4), 0)) } }.getOrNull()?.let { "Open $it" } ?: "App not installed" else Acts.firstOrNull { it.id == id }?.name ?: "Nothing"

class Doer(private val s: AccessibilityService) {
    /** Opens or closes the capsule. */ var capsule: (() -> Unit)? = null; /** The same for the notification cards. */ var cards: (() -> Unit)? = null
    private val audio = s.getSystemService(AudioManager::class.java)
    /** [own] is an automation that started by itself. Everything else is a touch, and a locked phone allows only a few of those. */
    fun run(id: String, own: Boolean = false) { if (!own && !Locked.allows(s, id)) { Locked.ask(s, id) { run(id) }; return }; runCatching {
        when (id) {
            "none" -> {}; "cap:open" -> capsule?.invoke(); "cards" -> cards?.invoke()
            "volume" -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
            "flash" -> torch(); "panel" -> More.get(s).flip?.invoke(); "studio" -> ShotActivity.take(s); "volpanel" -> Extras2.get(s).showVol?.invoke()
            "play" -> media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); "next" -> media(KeyEvent.KEYCODE_MEDIA_NEXT); "prev" -> media(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            else -> if (id.startsWith("look:")) Looks.use(s, id) else if (id.startsWith("rule:")) Rules.get(s).run { all.firstOrNull { it.id == id.drop(5) }?.let(::play) } else if (id.startsWith("app:")) s.packageManager.getLaunchIntentForPackage(id.drop(4))?.let { s.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                else s.performGlobalAction(when (id) {
                    "back" -> AccessibilityService.GLOBAL_ACTION_BACK; "home" -> AccessibilityService.GLOBAL_ACTION_HOME; "recents" -> AccessibilityService.GLOBAL_ACTION_RECENTS
                    "shade" -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS; "quick" -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS; "power" -> AccessibilityService.GLOBAL_ACTION_POWER_DIALOG
                    "lock" -> AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN; "shot" -> AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT; else -> return })
        }
        Link.log("did $id")
    }.onFailure { Link.log("could not do $id: $it") } }
    private fun media(code: Int) { val t = SystemClock.uptimeMillis(); listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach { audio.dispatchMediaKeyEvent(KeyEvent(t, t, it, code, 0)) } }

    private val cameras = s.getSystemService(CameraManager::class.java)
    private var lit = false; private val busy = mutableSetOf<String>()
    /** An app is using a camera, so the volume buttons may be its shutter. */
    val filming get() = busy.isNotEmpty()
    var onCamera: (Boolean) -> Unit = {}
    private val torchSeen = object : CameraManager.TorchCallback() { private val seen = Extras.get(s); private var top = 0
        override fun onTorchModeChanged(id: String, on: Boolean) { if (id == lamp) { lit = on; if (top == 0) top = lamp(cameras)?.second ?: 1; seen.torch = if (on) runCatching { if (top > 1) cameras.getTorchStrengthLevel(id) else 1 }.getOrDefault(1) to top else null } }
        override fun onTorchStrengthLevelChanged(id: String, l: Int) { if (id == lamp && lit) seen.torch = l to top } }
    private val camSeen = object : CameraManager.AvailabilityCallback() { override fun onCameraAvailable(id: String) { busy -= id; onCamera(filming) }; override fun onCameraUnavailable(id: String) { busy += id; onCamera(filming) } }
    private val lamp by lazy { cameras.cameraIdList.firstOrNull { val k = cameras.getCameraCharacteristics(it); k[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true && k[CameraCharacteristics.LENS_FACING] == CameraCharacteristics.LENS_FACING_BACK } }
    private fun torch() { lamp?.let { cameras.setTorchMode(it, !lit) } }
    fun start() { val h = Handler(Looper.getMainLooper()); runCatching { cameras.registerTorchCallback(torchSeen, h); cameras.registerAvailabilityCallback(camSeen, h) } }
    fun stop() { runCatching { cameras.unregisterTorchCallback(torchSeen); cameras.unregisterAvailabilityCallback(camSeen) } }
}
