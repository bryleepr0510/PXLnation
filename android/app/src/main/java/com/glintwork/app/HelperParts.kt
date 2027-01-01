/*
 * Per-app volume comes from Essentials (https://github.com/sameerasw/essentials), Copyright (c) 2026 sameerasw.com, MIT
 * (utils/media/AppVolumeController.kt). See BORROWED.md. Changed 2026-12-29: runs inside our own helper instead of through Shizuku.
 */
package com.glintwork.app

import android.media.AudioPlaybackConfiguration
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel

/** Turns single apps down. Runs in the helper, on its own thread, and only listens while a level is set. */
class Volumes(private val service: Any, private val packagesOf: (Int) -> List<String>, private val log: (String) -> Unit) {
    private val iface = "android.media.IPlaybackConfigDispatcher"
    private val h by lazy { Handler(android.os.HandlerThread("volumes").apply { start() }.looper) }
    private var levels = emptyMap<String, Float>(); private var heard: Any? = null; private var playing = emptyList<AudioPlaybackConfiguration>()
    fun set(l: Map<String, Float>) { h.post {
        levels = l
        runCatching {
            if (l.isNotEmpty() && heard == null) {
                heard = Class.forName("$iface\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, Ear())
                service.javaClass.getMethod("registerPlaybackCallback", Class.forName(iface)).invoke(service, heard)
            }
            @Suppress("UNCHECKED_CAST")
            if (heard != null) playing = service.javaClass.getMethod("getActivePlaybackConfigurations").invoke(service) as List<AudioPlaybackConfiguration>
            apply()
            if (l.isEmpty() && heard != null) { service.javaClass.getMethod("unregisterPlaybackCallback", Class.forName(iface)).invoke(service, heard); heard = null; playing = emptyList() }
        }.onFailure { log("volumes failed: ${it.cause ?: it}") }
    } }
    private fun ask(c: AudioPlaybackConfiguration, m: String): Any? = runCatching { AudioPlaybackConfiguration::class.java.getMethod(m).invoke(c) }.getOrNull()
    private fun apply() = playing.forEach { c ->
        val uid = ask(c, "getClientUid") as? Int ?: return@forEach; if (uid < 10_000) return@forEach
        val v = packagesOf(uid).firstNotNullOfOrNull { levels[it] } ?: 1f
        runCatching { val player = ask(c, "getPlayerProxy") ?: return@runCatching; player.javaClass.getMethod("setVolume", Float::class.javaPrimitiveType).invoke(player, v * v) }
    }
    private inner class Ear : Binder() {
        private val code = Class.forName("$iface\$Stub").getDeclaredField("TRANSACTION_dispatchPlaybackConfigChange").apply { isAccessible = true }.getInt(null)
        override fun getInterfaceDescriptor() = iface
        override fun onTransact(c: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (c != code) return super.onTransact(c, data, reply, flags)
            data.enforceInterface(iface); val now = data.createTypedArrayList(AudioPlaybackConfiguration.CREATOR).orEmpty()
            h.post { playing = now; apply() }; return true
        }
    }
}
