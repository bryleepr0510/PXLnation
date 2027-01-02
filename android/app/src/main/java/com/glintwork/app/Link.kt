package com.glintwork.app

import android.content.BroadcastReceiver
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The app's side of the helper connection. */
object Link {
    var helper by mutableStateOf<IHelper?>(null)
        private set
    /** Number of HiLight lights on this phone, or -1 until the helper has told us. */
    var lights by mutableIntStateOf(-1)
        private set
    /** You stopped the helper yourself, so it stays away until you start it. */
    @Volatile var stopped = false
    fun log(s: String) { Log.i("Pixelation", s) }

    fun connect(c: Context, b: IBinder) {
        val h = IHelper.Stub.asInterface(b)
        b.linkToDeath({ if (helper?.asBinder() === b) { helper = null; log("helper stopped") } }, 0)
        lights = h.lightCount()
        helper = h; stopped = false
        log("helper connected, lights=$lights")
        AppVolumes.get(c).send()
        kotlin.concurrent.thread { if (c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") != 0) log("settings allowed=${runCatching { h.allowSettings() }.getOrDefault(false)}") }
    }
}

/** The live loudness of what is playing, from the helper. Without the helper the capsule's bars are only a decoration. */
object Sound {
    @Volatile var four = 0; private set
    var live by mutableStateOf(false); private set
    /** The helper's page. Reading it costs nothing, while a message would wake a thread 30 times a second. */
    @Volatile private var page: java.nio.ByteBuffer? = null
    private val ear = object : ISound.Stub() { override fun levels(f: Int) { if (Binder.getCallingUid() == Process.SHELL_UID) four = f }
        override fun shared(p: android.os.SharedMemory): Boolean = Binder.getCallingUid() == Process.SHELL_UID && p.size >= 4 && runCatching { page = p.mapReadOnly().order(java.nio.ByteOrder.nativeOrder()); p.close() }.onFailure { Link.log("levels by message: $it") }.isSuccess }
    fun listen(h: IHelper?, app: String?) { four = 0; page = null; live = h != null && runCatching { h.listen(if (app == null) null else ear, app) }.isSuccess && app != null }
    fun level(i: Int) = ((page?.getInt(0) ?: four) shr (8 * i) and 255) / 255f
}

/** Modules that only work while the helper runs. Everything else stays as it is without it. */
fun needsHelper(c: Context) = GlassReady && GlassLook.get(c).on || NavLook.get(c).run { on && !match && style == "music" } || HiLight.get(c).let { it.on && it.has != HiLight.Has.No } || AppVolumes.get(c).needed || Displays.get(c).tidy || Displays.get(c).rateApps.isNotEmpty() || More.get(c).wave || CapLook.get(c).let { it.oneChip || Capsule.get(c).on && it.replaces }

/** What the user chose for HiLight. Remembered after a restart. */
class HiLight private constructor(private val c: Context) {
    private val prefs = c.getSharedPreferences("hilight", Context.MODE_PRIVATE)
    /** Pulsar reacts to notifications while the helper runs, and is dark otherwise. Notifications once had a switch of their own. */
    var on by mutableStateOf(prefs.getBoolean("on", false) || !prefs.contains("always") && prefs.getBoolean("alerts", false)); private set
    init { if (prefs.contains("always") || prefs.contains("alerts")) prefs.edit().putBoolean("on", on).remove("always").remove("alerts").apply() }
    /** Everything about how it looks. The first values are what older versions saved. */
    val look = Group(prefs, "look")
    var effect by look.keep("effect", prefs.getInt("effect", 0).coerceIn(0, Effect.entries.lastIndex)); var level by look.keep("level", (prefs.getFloat("brightness", .6f) * 100).toInt().coerceIn(10, 100))
    var color by look.keep("color", hue(prefs.getInt("color", 0))); var second by look.keep("second", 0); var each by look.keep("each", "")
    var speed by look.keep("speed", 100); var size by look.keep("size", 3); var back by look.keep("back", false)
    /** For how many seconds it glows. */
    var alertFor by look.keep("alert.for", 8)
    val brightness get() = level / 100f
    /** One color per light. Light 0 is at the top, and a second color fades in towards the bottom. */
    fun colors(): IntArray { val own = each.split(',').mapNotNull { it.toIntOrNull() }; if (own.size == 8) return own.toIntArray()
        return IntArray(8) { i -> if (second == 0) color else androidx.core.graphics.ColorUtils.blendARGB(color, second, (1 - kotlin.math.cos(Math.PI * i / 4).toFloat()) / 2) } }
    /** "app" glows in the color of the app, "pulsar" in the colors chosen here. */ var tone by look.keep("alert.tone", "app")
    var apps by mutableStateOf(prefs.getString("apps", "")!!); private set
    var people by mutableStateOf(prefs.getString("people", "")!!); private set
    var quiet by mutableStateOf(prefs.getBoolean("quiet", false)); private set
    /** Minutes after midnight. */
    var from by mutableIntStateOf(prefs.getInt("from", 22 * 60)); private set
    var until by mutableIntStateOf(prefs.getInt("until", 7 * 60)); private set
    private val main = android.os.Handler(android.os.Looper.getMainLooper()); private val rest = Runnable { flashing = null }; private var flashing: String? = null
    private val awake by lazy { c.getSystemService(android.os.PowerManager::class.java).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "pixelation:pulsar").apply { setReferenceCounted(false) } }
    fun more(apps: String = this.apps, people: String = this.people, quiet: Boolean = this.quiet, from: Int = this.from, until: Int = this.until) {
        this.apps = apps; this.people = people; this.quiet = quiet; this.from = from; this.until = until
        prefs.edit().putString("apps", apps).putString("people", people).putBoolean("quiet", quiet).putInt("from", from).putInt("until", until).apply(); if (hushed) dark()
    }
    private fun minute() = java.util.Calendar.getInstance().run { get(java.util.Calendar.HOUR_OF_DAY) * 60 + get(java.util.Calendar.MINUTE) }
    val hushed get() = quiet && within(from, until)
    /** Glows for the notification [key]. 0 means Pulsar's own colors. */
    fun flash(key: String, color: Int) { if (!on || hushed) return; brief(key, alertFor.coerceIn(2, 60) * 1000, if (color == 0) colors() else intArrayOf(hue(color))); Link.log("pulsar alert for ${alertFor}s") }
    /** Shows a change on the real lights for a moment. */
    fun preview() { if (on) brief("preview", 4000, colors()) }
    /** The notification [key] was opened or dismissed, so its glow has done its job. */
    fun gone(key: String) { if (flashing == key) dark() }
    private fun dark() { main.removeCallbacks(rest); flashing = null; runCatching { Link.helper?.glow(0, 0, colors(), brightness, 100, 1, false) }; if (awake.isHeld) awake.release() }
    // The helper ends the glow itself. The phone only has to stay awake until then, or its clock would stop with the lights on.
    private fun brief(key: String, ms: Int, colors: IntArray) { val h = Link.helper ?: return; main.removeCallbacks(rest); flashing = key; awake.acquire(ms + 1000L)
        runCatching { h.glow(ms, effect, colors, brightness, speed, size, back) }.onFailure { Link.log("glow failed: $it") }; main.postDelayed(rest, ms.toLong()) }
    val glowing get() = on && Link.helper != null && Link.lights > 0

    fun set(on: Boolean) { this.on = on; prefs.edit().putBoolean("on", on).apply(); if (!on) dark() }
    enum class Has { Yes, No, Unsure }
    /**
     * Whether this phone has HiLight. The helper knows for certain. Before it runs, only the model name can tell,
     * because Android has no way for normal apps to ask. New Pixels are unknown until the helper has looked.
     */
    val has: Has get() = when {
        Link.lights >= 0 -> if (Link.lights > 0) Has.Yes else Has.No
        Build.MODEL in withHiLight -> Has.Yes
        Build.MANUFACTURER != "Google" -> Has.No
        (Regex("Pixel (\\d+)").find(Build.MODEL)?.groupValues?.get(1)?.toIntOrNull() ?: 0) <= 11 -> Has.No
        else -> Has.Unsure
    }
    companion object {
        val colors = listOf("Amber" to 0xFFC23D, "Coral" to 0xFF7A66, "Pink" to 0xF58AC8, "Blue" to 0x6FA8FF, "Teal" to 0x3FD6B4)
        /** Older versions saved the number of a color instead of the color itself. */
        fun hue(v: Int) = if (v in 0..4) 0xFF000000.toInt() or colors[v].second else v
        private val withHiLight = setOf("Pixel 11 Pro", "Pixel 11 Pro XL", "Pixel 11 Pro Fold")
        const val ONLY_ON = "HiLight is only on Pixel 11 Pro, Pixel 11 Pro XL and Pixel 11 Pro Fold."
        @Volatile private var one: HiLight? = null
        fun get(c: Context) = one ?: synchronized(this) { one ?: HiLight(c.applicationContext).also { one = it } }
    }
}

/** Receives the helper's connection. The manifest already limits this to the shell user; this checks again. */
class HelperProvider : ContentProvider() {
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        if (Binder.getCallingUid() != Process.SHELL_UID) throw SecurityException("Only the helper may connect")
        Link.connect(context!!, extras?.getBinder("b") ?: return Bundle())
        return Bundle().apply { putBoolean("ok", true) }
    }
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(u: Uri) = null
    override fun insert(u: Uri, v: ContentValues?) = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}

/** After a phone restart, brings the helper back if a module needs it. After an app update, just being started lets it reconnect. */
class StartReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Updates.get(c).plan(); if (i.action == Intent.ACTION_MY_PACKAGE_REPLACED) Updates.get(c).arrived()
        if (i.action == Intent.ACTION_BOOT_COMPLETED && needsHelper(c) && Wireless.paired(c)) c.startForegroundService(Intent(c, RecoverService::class.java))
    }
}

/** Whether it is between two times now, in minutes after midnight. The second may be on the next day. */
fun within(from: Int, until: Int, now: Int = java.util.Calendar.getInstance().run { get(java.util.Calendar.HOUR_OF_DAY) * 60 + get(java.util.Calendar.MINUTE) }) = if (from <= until) now in from until until else now >= from || now < until
