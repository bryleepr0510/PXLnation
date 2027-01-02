/*
 * Light access, drawing loop and start method adapted from Pixel Halo (core/LightsBackend.kt, core/Engine.kt, core/HelperMain.kt).
 * Copyright (c) 2026 shashankanil. MIT License, see assets/licenses/Pixel Halo.txt.
 * Changed for PXLnation on 2026-12-29: file messages replaced by a private connection that checks who is calling.
 * Handing the connection over through a provider follows the approach of Shizuku and Key Mapper. No code was copied from them.
 */
package com.glintwork.app

import android.app.ActivityManager
import android.content.AttributionSource
import android.content.pm.ApplicationInfo
import android.hardware.lights.Light
import android.hardware.lights.LightState
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.os.Process
import android.os.SystemClock
import java.io.File
import java.io.RandomAccessFile
import kotlin.concurrent.thread

/** Runs as the shell user, started from the installed app with app_process. */
object HelperMain {
    private const val PKG = BuildConfig.APPLICATION_ID
    private const val DIR = "/data/local/tmp"
    const val LOG = "$DIR/pixelation-helper.log"
    /** Starts the helper from [apk], detached from whoever starts it. */
    fun command(apk: String) = "CLASSPATH='$apk' setsid nohup app_process /system/bin com.glintwork.app.HelperMain > $LOG 2>&1 < /dev/null &"

    private fun log(s: String) = println("${System.currentTimeMillis()} $s")
    private fun root(t: Throwable): String { var x = t; while (x.cause != null) x = x.cause!!; return "$x" }

    private fun service(name: String, iface: String): Any {
        val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, name) as IBinder
        return Class.forName("$iface\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, b)!!
    }
    private val am by lazy { service("activity", "android.app.IActivityManager") }
    private val pm by lazy { service("package", "android.content.pm.IPackageManager") }
    private fun app(): ApplicationInfo? = Class.forName("android.content.pm.IPackageManager")
        .getMethod("getApplicationInfo", String::class.java, Long::class.javaPrimitiveType, Int::class.javaPrimitiveType).invoke(pm, PKG, 0L, 0) as ApplicationInfo?
    @Suppress("UNCHECKED_CAST")
    private fun appPid(): Int = (Class.forName("android.app.IActivityManager").getMethod("getRunningAppProcesses").invoke(am) as List<ActivityManager.RunningAppProcessInfo>?)
        ?.firstOrNull { it.processName == PKG }?.pid ?: 0

    @JvmStatic fun main(args: Array<String>) {
        // Only the shell user can write here, so no app can block or fake this lock.
        val lock = RandomAccessFile(File(DIR, "pixelation-helper.lock"), "rw").channel
        var mine = lock.tryLock()
        for (i in 1..25) { if (mine != null) break; Thread.sleep(200); mine = lock.tryLock() }
        if (mine == null) { log("already running"); System.exit(0); return }

        val me = app()
        if (me == null || me.uid < Process.FIRST_APPLICATION_UID) { log("PXLnation is not installed"); System.exit(1); return }
        // Only test builds may pretend, on phones without these lights. Nothing lights up, it is only written down.
        val lights = Lights(if (BuildConfig.DEBUG && File(DIR, "pretend-lights").exists()) 8 else 0)
        Runtime.getRuntime().addShutdownHook(Thread { lights.close(); tidy(false) })
        val helper = Helper(me.uid, lights)
        // We are not PXLnation ourselves, so our own call must be refused. If it isn't, don't run at all.
        val refused = runCatching { helper.transact(IBinder.FIRST_CALL_TRANSACTION, Parcel.obtain(), Parcel.obtain(), 0) }.exceptionOrNull() is SecurityException
        if (!refused) { log("caller check is broken, stopping"); System.exit(1); return }
        log("helper up uid=${Process.myUid()} allowed=${me.uid} lights=${lights.count}")

        var seen = 0
        var missing = 0
        while (true) {
            val now = runCatching { app() }.getOrNull()
            when {
                now == null -> if (++missing > 3) { popUps(false); log("PXLnation removed, stopping"); System.exit(0) }
                // Same name but a different install: never trust it.
                now.uid != me.uid -> { popUps(false); log("different install, stopping"); System.exit(0) }
                // Android only allows an update signed by the same developer. Carry on with the new code.
                now.sourceDir != System.getenv("CLASSPATH") -> { popUps(false); log("updated, restarting"); ProcessBuilder("sh", "-c", command(now.sourceDir)).start(); System.exit(0) }
                else -> {
                    missing = 0
                    val pid = runCatching { appPid() }.getOrElse { log("pid failed: ${root(it)}"); 0 }
                    if (pid != seen) { lights.clear(); tidy(false); icons(false); popUps(false); noGlass() }
                    if (pid != 0 && pid != seen) runCatching { deliver(helper) }
                        .onSuccess { seen = pid; log("connected to app pid $pid") }.onFailure { log("deliver failed: ${root(it)}") }
                }
            }
            Thread.sleep(2000)
        }
    }

    /** Gives the connection to PXLnation and nobody else: the system finds the provider by our own package's name. */
    private fun deliver(b: IBinder) {
        val token = Binder()
        val name = "$PKG.helper"
        val methods = am.javaClass.methods
        val holder = methods.first { it.name == "getContentProviderExternal" }.invoke(am, name, 0, token, "glintwork") ?: error("no provider")
        try {
            val provider = holder.javaClass.getField("provider").get(holder) ?: error("app is not ready")
            val call = Class.forName("android.content.IContentProvider").methods.first { it.name == "call" && it.parameterTypes.firstOrNull() == AttributionSource::class.java }
            val src = AttributionSource.Builder(Process.myUid()).setPackageName("com.android.shell").build()
            val reply = call.invoke(provider, src, name, "helper", null, Bundle().apply { putBinder("b", b) }) as Bundle?
            check(reply?.getBoolean("ok") == true) { "app did not accept" }
        } finally {
            // Let go, so the helper does not keep the app alive.
            runCatching { methods.first { it.name == "removeContentProviderExternalAsUser" }.invoke(am, name, token, 0) }.onFailure { log("release failed: ${root(it)}") }
        }
    }

    private val pane = lazy { GlassPane(service("window", "android.view.IWindowManager"), ::log) }
    private fun noGlass() { if (pane.isInitialized()) pane.value.show(0, 0, 0, 0, 0, 0) }
    @Volatile private var guards = false
    /** While on, Android's own pop-ups are off. Turning it off, for any reason, brings them back. */
    private fun popUps(ours: Boolean) { if (ours == guards) return; guards = ours; if (!ours) run("settings", "put", "global", "heads_up_notifications_enabled", "1") }
    private var tidied = false
    private val lockTidy = Any()
    /** Android ties the request to this token, which dies together with the helper. So the icons can never stay hidden. */
    private val barToken = Binder(); private var bare = false
    private fun tidy(on: Boolean) = synchronized(lockTidy) { if (on != tidied) hide(on, bare); Unit }
    private fun icons(on: Boolean) = synchronized(lockTidy) { if (on != bare) hide(tidied, on); Unit }
    private fun hide(notes: Boolean, system: Boolean) { val id = Binder.clearCallingIdentity()
        try { val m = Class.forName("android.app.StatusBarManager"); fun flag(n: String) = runCatching { m.getField(n).getInt(null) }.getOrDefault(0)
            val bar = service("statusbar", "com.android.internal.statusbar.IStatusBarService")
            // The chip Android shows for some calls would say the same thing twice.
            val what = (if (notes) flag("DISABLE_NOTIFICATION_ICONS") else 0) or if (system) flag("DISABLE_SYSTEM_INFO") or flag("DISABLE_ONGOING_CALL_CHIP") else 0
            bar.javaClass.methods.first { it.name == "disableForUser" }.invoke(bar, what, barToken, "com.android.shell", 0); tidied = notes; bare = system; log("icons hidden: notifications=$notes system=$system")
        } catch (t: Throwable) { log("icons failed: ${root(t)}") } finally { Binder.restoreCallingIdentity(id) } }
    /** Runs one of Android's own tools. Each word is passed on its own, so nothing in it can turn into a second command. */
    private fun run(vararg words: String): Boolean {
        val id = Binder.clearCallingIdentity()
        return try { val p = ProcessBuilder(*words).redirectErrorStream(true).start(); p.outputStream.close(); val said = p.inputStream.bufferedReader().readText().trim().take(200); val ok = p.waitFor() == 0; log("${words.joinToString(" ")} ok=$ok $said"); ok } catch (t: Throwable) { log("failed: ${root(t)}"); false } finally { Binder.restoreCallingIdentity(id) }
    }
    private fun names(uid: Int): List<String> = runCatching { (Class.forName("android.content.pm.IPackageManager").getMethod("getPackagesForUid", Int::class.javaPrimitiveType).invoke(pm, uid) as Array<*>?).orEmpty().filterIsInstance<String>() }.getOrDefault(emptyList())

    private class Helper(private val allowed: Int, private val lights: Lights) : IHelper.Stub() {
        // Android fills in the caller's uid, so another app cannot fake it. Checked before any action runs.
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code in IBinder.FIRST_CALL_TRANSACTION..IBinder.LAST_CALL_TRANSACTION && Binder.getCallingUid() != allowed) {
                log("REJECTED call $code from uid ${Binder.getCallingUid()}")
                throw SecurityException("Only PXLnation may use this helper")
            }
            return super.onTransact(code, data, reply, flags)
        }
        override fun lightCount() = lights.count
        override fun glow(ms: Int, effect: Int, colors: IntArray?, brightness: Float, speed: Int, size: Int, back: Boolean) {
            if (ms <= 0) return lights.glow(null, 0)
            val e = Effect.entries.getOrNull(effect) ?: return
            if (!brightness.isFinite() || colors == null || colors.size !in 1..16) return
            lights.glow(Show(e, IntArray(colors.size) { (0xFF shl 24) or (colors[it] and 0xFFFFFF) }, brightness.coerceIn(.1f, 1f), speed.coerceIn(25, 200), size.coerceIn(1, 8), back), ms.coerceAtMost(60_000))
        }
        private val volumes by lazy { Volumes(service("audio", "android.media.IAudioService"), ::names, ::log) }
        override fun setAppVolumes(apps: Array<String>, levels: IntArray) { if (apps.size == levels.size && apps.size < 500) volumes.set(apps.zip(levels.toList()).associate { (a, l) -> a to l.coerceIn(0, 100) / 100f }) }
        override fun allowSettings() = run("pm", "grant", PKG, "android.permission.WRITE_SECURE_SETTINGS")
        override fun setDisplay(key: String, value: String?): Boolean {
            val ok = when (key) { "peak_refresh_rate", "min_refresh_rate" -> value == null || value.toFloatOrNull()?.let { it in 1f..240f } == true || value == "Infinity"; "screen_brightness" -> value?.toIntOrNull()?.let { it in 1..255 } == true; "screen_brightness_mode", "accelerometer_rotation" -> value == "0" || value == "1"; "user_rotation" -> value?.toIntOrNull()?.let { it in 0..3 } == true; "screen_off_timeout" -> value?.toLongOrNull()?.let { it in 5_000..Int.MAX_VALUE } == true; "font_scale" -> value == null || value.toFloatOrNull()?.let { it in .5f..2.5f } == true; else -> false }
            if (!ok) { log("refused setting $key"); return false }
            return if (value == null) run("settings", "delete", "system", key) else run("settings", "put", "system", key, value)
        }
        /** The calls behind Android's own brightness slider. Changing only the saved setting lets automatic brightness take up to half a minute. */
        private val screen by lazy { service("display", "android.hardware.display.IDisplayManager") }
        private fun screenCall(name: String, vararg v: Any): Any? { val id = Binder.clearCallingIdentity(); try { return Class.forName("android.hardware.display.IDisplayManager").methods.first { it.name == name && it.parameterCount == v.size }.invoke(screen, *v) } finally { Binder.restoreCallingIdentity(id) } }
        override fun brightness(): FloatArray? = runCatching {
            val i = screenCall("getBrightnessInfo", 0)!!
            val all = listOf("brightness", "brightnessMinimum", "brightnessMaximum").map { n -> i.javaClass.getField(n).getFloat(i) }.toFloatArray()
            if (all.all { it.isFinite() } && all[2] > all[1]) all else null
        }.onFailure { log("no brightness range: $it") }.getOrNull()
        override fun setBrightness(level: Float, keep: Boolean): Boolean { if (level !in 0f..1f) return false; return runCatching { screenCall(if (keep) "setBrightness" else "setTemporaryBrightness", 0, level); true }.onFailure { log("no direct brightness: $it") }.getOrDefault(false) }
        override fun capture(): android.os.ParcelFileDescriptor { val (r, w) = android.os.ParcelFileDescriptor.createPipe().let { it[0] to it[1] }; log("screenshot")
            thread { runCatching { val p = ProcessBuilder("screencap", "-p").redirectError(java.io.File("/dev/null")).start(); android.os.ParcelFileDescriptor.AutoCloseOutputStream(w).use { p.inputStream.copyTo(it) }; p.waitFor() }.onFailure { runCatching { w.close() } } }; return r }
        override fun tiles(): String { val id = Binder.clearCallingIdentity(); return try { val p = ProcessBuilder("settings", "get", "secure", "sysui_qs_tiles").start(); p.inputStream.bufferedReader().readText().trim().takeIf { it != "null" }.orEmpty() } finally { Binder.restoreCallingIdentity(id) } }
        /** Android swaps a very short list for its own default, so those are refused here. */
        override fun setTiles(list: String): Boolean { if (list.length > 8000 || !list.matches(Regex("[A-Za-z0-9_.,()/$-]+")) || list.split(',').size < 4) { log("refused tiles"); return false }; return run("cmd", "statusbar", "set-tiles", list) }
        override fun tidyStatusBar(on: Boolean) = tidy(on)
        override fun guardPopUps(on: Boolean) = popUps(on)
        override fun hideIcons(on: Boolean) = icons(on)
        override fun glassFrame() = pane.value.handOver()
        override fun glass(band: Int, percent: Int, sides: Int, width: Int, top: Int, bottom: Int) {
            if (band == 0) return noGlass()
            if (band !in 20..400 || percent !in 0..70 || sides !in 1..3 || width !in 300..6000 || top < 0 || bottom - top < 100 || band * 2 > width) { log("refused glass"); return }
            pane.value.show(band, percent, sides, width, top, bottom)
        }
        override fun liveUpdates(app: String, on: Boolean): Boolean {
            if (!app.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")) || app == "android") { log("refused live updates for $app"); return false }
            val id = Binder.clearCallingIdentity()
            return try { val uid = Class.forName("android.content.pm.IPackageManager").getMethod("getPackageUid", String::class.java, Long::class.javaPrimitiveType, Int::class.javaPrimitiveType).invoke(pm, app, 0L, 0) as Int; if (uid < 0) return false
                val n = service("notification", "android.app.INotificationManager"); n.javaClass.methods.first { it.name == "setCanBePromoted" }.invoke(n, app, uid, on, true); val now = n.javaClass.methods.first { it.name == "appCanBePromoted" }.invoke(n, app, uid) as Boolean; log("live updates $app=$now"); now == on
            } catch (t: Throwable) { log("live updates failed: ${root(t)}"); false } finally { Binder.restoreCallingIdentity(id) }
        }
        override fun pauseApp(app: String, paused: Boolean): Boolean {
            if (!app.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")) || app == PKG || app == "android" || app.startsWith("com.android.") || app == "com.google.android.gms") { log("refused to pause $app"); return false }
            return run("pm", if (paused) "suspend" else "unsuspend", "--user", "0", app)
        }
        private val meter by lazy { Meter(service("audio", "android.media.IAudioService"), ::names, ::log) }
        override fun listen(to: ISound?, app: String?) = meter.send(if (app == null) null else to, app.orEmpty())
        override fun stop() { popUps(false); log("asked to stop"); thread { Thread.sleep(200); System.exit(0) } }
    }

    /**
     * Turns one app's sound into four numbers, 30 times a second, only while the capsule shows its playing song. Nothing is kept.
     * It listens to that app alone. The Pixel's Adaptive Sound uses the point where all sound is mixed, and only one of us can have that.
     */
    private class Meter(private val audio: Any, private val packagesOf: (Int) -> List<String>, private val log: (String) -> Unit) {
        private var to: ISound? = null; private var run = 0
        @Synchronized fun send(t: ISound?, app: String) {
            to = t; val me = ++run; if (t == null) return
            runCatching { t.asBinder().linkToDeath({ drop(t) }, 0) }.onFailure { to = null; return }
            thread(isDaemon = true, name = "sound") { runCatching { listen(t, me, app) }.onFailure { log("no sound levels: ${root(it)}") } }
        }
        @Synchronized private fun drop(t: ISound) { if (to?.asBinder() === t.asBinder()) { to = null; run++ } }
        @Synchronized private fun mine(me: Int) = run == me
        /** The number Android gave the sound this app is playing now, or 0. It changes when the app starts a new player. */
        @Suppress("UNCHECKED_CAST")
        private fun session(app: String): Int = (audio.javaClass.getMethod("getActivePlaybackConfigurations").invoke(audio) as List<Any>).firstNotNullOfOrNull { c ->
            fun ask(m: String) = c.javaClass.getMethod(m).invoke(c) as Int
            if (ask("getPlayerState") == 2 && app in packagesOf(ask("getClientUid"))) ask("getSessionId").takeIf { it > 0 } else null
        } ?: 0
        /** Where the levels go: a small shared page when the app could open it, or a message each time. */
        private class Out(val t: ISound) { private val page = runCatching { android.os.SharedMemory.create("levels", 4) }.getOrNull()
            private val map = page?.let { p -> runCatching { val m = p.mapReadWrite(); if (t.shared(p)) m else null }.getOrNull() }?.order(java.nio.ByteOrder.nativeOrder())
            fun levels(four: Int) { if (map != null) map.putInt(0, four) else t.levels(four) }
            fun close() { runCatching { map?.putInt(0, 0); map?.let(android.os.SharedMemory::unmap); page?.close() } } }
        private fun listen(to: ISound, me: Int, app: String) { val t = Out(to); try { listen(t, me, app) } finally { t.close() } }
        private fun listen(t: Out, me: Int, app: String) {
            android.os.Looper.prepare()
            val low = FloatArray(4) { 40f }; val high = FloatArray(4) { 60f }
            while (mine(me)) {
                val id = session(app)
                if (id == 0) { t.levels(0); Thread.sleep(400); continue }
                runCatching { hear(id, t, me, app, low, high) }.onFailure { log("no sound levels: ${root(it)}"); t.levels(0); Thread.sleep(1500) }
            }
        }
        /** Returns when the app moves to another player, or when nothing has come in for a while. */
        private fun hear(id: Int, t: Out, me: Int, app: String, low: FloatArray, high: FloatArray) {
            val v = android.media.audiofx.Visualizer(id)
            try {
                v.enabled = false; v.captureSize = 1024.coerceAtMost(android.media.audiofx.Visualizer.getCaptureSizeRange()[1])
                v.scalingMode = android.media.audiofx.Visualizer.SCALING_MODE_NORMALIZED; v.enabled = true
                val f = ByteArray(v.captureSize); var n = 0; var silent = 0
                while (mine(me)) {
                    if (++n % 30 == 0 && session(app) != id) return
                    val ok = v.getFft(f) == 0; var four = 0; var any = false
                    for (b in 0..3) {
                        var m = 0f; if (ok) for (i in CUT[b] until CUT[b + 1]) m = maxOf(m, kotlin.math.hypot(f[2 * i].toFloat(), f[2 * i + 1].toFloat()))
                        if (m < 2f) continue
                        any = true
                        // Each bar learns its own quiet and loud, so soft songs and treble move as much as heavy bass.
                        high[b] = maxOf(m, high[b] - (high[b] - low[b]) * .008f, 10f); low[b] = minOf(m, low[b] + (high[b] - low[b]) * .008f)
                        four = four or ((((m - low[b]) / (high[b] - low[b]).coerceAtLeast(8f)).coerceIn(0f, 1f) * 255).toInt() shl (8 * b))
                    }
                    t.levels(four); silent = if (any) 0 else silent + 1; if (silent > 90) return
                    Thread.sleep(33)
                }
            } finally { v.release() }
        }
        /** Steps of about 47 Hz: bass, low mids, voices, treble. */
        private companion object { val CUT = intArrayOf(1, 4, 12, 40, 160) }
    }

    private class Show(val effect: Effect, val colors: IntArray, val brightness: Float, val speed: Int, val size: Int, val back: Boolean)

    /**
     * Holds the lights only while there is something to show. Android's own HiLight effects are paused meanwhile,
     * so the lights go back to Android as soon as ours stop.
     */
    private class Lights(private val pretend: Int) {
        private val iface = Class.forName("android.hardware.lights.ILightsManager")
        private val token = Binder()
        private val lock = Object()
        /** What glows now. Its end is kept here, so it ends even if PXLnation is gone by then. Nothing can glow without an end. */
        private var show: Show? = null
        private var until = 0L
        private var open = false
        private var since = 0L
        private val svc = runCatching { service("lights", "android.hardware.lights.ILightsManager") }.getOrNull()
        /** Type 10 is an app-controlled light, new in Android 17. */
        @Suppress("UNCHECKED_CAST")
        private val ids = runCatching { (iface.getMethod("getLights").invoke(svc) as List<Light>).filter { it.type == 10 && it.hasRgbControl() }.sortedBy { it.ordinal }.map { it.id }.toIntArray() }
            .getOrElse { log("no lights: ${root(it)}"); IntArray(0) }
        val count = if (pretend > 0) pretend else ids.size

        init { if (count > 0) thread(isDaemon = true, name = "lights") { loop() } }

        fun glow(s: Show?, ms: Int) = synchronized(lock) { show = s; until = SystemClock.elapsedRealtime() + ms; lock.notifyAll() }
        fun clear() = synchronized(lock) { show = null; lock.notifyAll() }

        private fun loop() = synchronized(lock) {
            while (true) {
                val wait = runCatching { frame() }.getOrElse { log("frame failed: ${root(it)}"); runCatching { release() }; 1000L }
                if (wait == 0L) lock.wait() else lock.wait(wait)
            }
        }

        /** Draws one frame and returns how long to wait. 0 means until something changes. */
        private fun frame(): Long {
            val left = until - SystemClock.elapsedRealtime(); if (left <= 0) show = null
            val s = show ?: run { release(); return 0 }
            val now = System.currentTimeMillis()
            if (!open) { if (pretend == 0) iface.getMethod("openSession", IBinder::class.java, Int::class.javaPrimitiveType).invoke(svc, token, 0); open = true; since = now; log("lights on for ${left / 100 / 10f} s") }
            // From Pixel Halo: after 20 seconds of light, ease down to 55% over the next 10.
            val rest = 1.0 - 0.45 * ((now - since - 20_000) / 10_000.0).coerceIn(0.0, 1.0)
            push(Effects.render(s.effect, s.colors, s.brightness, now, s.speed, s.size, s.back, count).map { Effects.scale(it, rest) })
            return (if (s.effect == Effect.SOLID && now - since > 30_000) 2000L else 33L).coerceAtMost(left).coerceAtLeast(1)
        }

        private fun push(colors: List<Int>) {
            if (pretend > 0) return
            iface.getMethod("setLightStates", IBinder::class.java, IntArray::class.java, Array<LightState>::class.java)
                .invoke(svc, token, ids, Array(count) { LightState.Builder().setColor(colors[it]).build() })
        }

        private fun release() {
            if (!open) return
            open = false; log("lights off")
            if (pretend == 0) iface.getMethod("closeSession", IBinder::class.java).invoke(svc, token)
        }
        fun close() = synchronized(lock) { show = null; runCatching { release() } }
    }
}
