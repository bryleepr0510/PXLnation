/*
 * SelfAdb is adapted from Pixel Halo, adb/AdbClient.kt, and the start and pairing steps from adb/HelperLauncher.kt and adb/PairingService.kt.
 * Copyright (c) 2026 shashankanil. MIT License, see assets/licenses/Pixel Halo.txt.
 * Changed for Pixelation on 2026-12-29: key kept out of backups, new restart recovery, and a guide that follows each step.
 */
package com.glintwork.app

import android.app.*
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.service.quicksettings.TileService
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbPairingRequiredException
import io.github.muntashirakon.adb.android.AdbMdns
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** The phone connects to its own Wireless debugging. */
private class SelfAdb(c: Context) : AbsAdbConnectionManager() {
    private val key: PrivateKey
    private val cert: Certificate
    init {
        api = Build.VERSION.SDK_INT
        // This key can control the phone, so it never leaves it: not even in a backup.
        val kf = File(c.noBackupFilesDir, "adb.key"); val cf = File(c.noBackupFilesDir, "adb.crt")
        if (kf.exists() && cf.exists()) {
            key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(kf.readBytes()))
            cert = cf.inputStream().use { CertificateFactory.getInstance("X.509").generateCertificate(it) }
        } else {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val name = X500Name("CN=Pixelation"); val now = System.currentTimeMillis(); val day = 86_400_000L
            cert = JcaX509CertificateConverter().getCertificate(JcaX509v3CertificateBuilder(name, BigInteger.valueOf(now),
                Date(now - day), Date(now + 10_000 * day), name, pair.public).build(JcaContentSignerBuilder("SHA256withRSA").build(pair.private)))
            key = pair.private; kf.writeBytes(key.encoded); cf.writeBytes(cert.encoded)
        }
    }
    override fun getPrivateKey() = key
    override fun getCertificate() = cert
    override fun getDeviceName() = "Pixelation"
}

const val LOCAL = "android.permission.ACCESS_LOCAL_NETWORK"

object Wireless {
    enum class Step { Idle, Waiting, Working, Failed }
    /** What the setup screen shows. */
    var step by mutableStateOf(Step.Idle)
    var problem by mutableStateOf("")

    /** What is known about the phone right now. Seen by listening for what Android announces, not by asking for settings it hides. */
    var on by mutableStateOf(false); private set
    var codeShown by mutableStateOf(false); private set
    /** The user says Developer options is on, or has been to About phone. */
    var saidDeveloper by mutableStateOf(false)
    private var watchers = 0
    private var listening = emptyList<AdbMdns>()

    /** Call from the main thread, and call [unwatch] once for each call. */
    fun watch(c: Context) {
        if (watchers++ > 0) return
        val app = c.applicationContext
        listening = listOf(AdbMdns(app, AdbMdns.SERVICE_TYPE_TLS_CONNECT) { h, p -> on = h != null && p > 0 },
            AdbMdns(app, AdbMdns.SERVICE_TYPE_TLS_PAIRING) { h, p -> codeShown = h != null && p > 0 }).onEach { runCatching { it.start() } }
    }
    fun unwatch() { if (--watchers == 0) { listening.forEach { runCatching { it.stop() } }; listening = emptyList(); on = false; codeShown = false } }

    /** Wireless debugging needs Wi-Fi. A VPN on top of it is fine. */
    @Suppress("DEPRECATION")
    fun wifi(c: Context): Boolean {
        val cm = c.getSystemService(ConnectivityManager::class.java)
        return cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
    }
    /** The code is typed into a notification, so blocked notifications would leave the user stuck. */
    fun canNotify(c: Context): Boolean {
        val m = c.getSystemService(NotificationManager::class.java)
        return m.areNotificationsEnabled() && m.getNotificationChannel("setup")?.importance != NotificationManager.IMPORTANCE_NONE
    }

    const val FORGOTTEN = "Your phone no longer knows Pixelation, so it needs pairing again."
    const val OFF = "Wireless debugging is off."

    @Volatile private var adb: SelfAdb? = null
    @Synchronized private fun adb(c: Context) = adb ?: SelfAdb(c.applicationContext).also { adb = it }
    private fun mark(c: Context) = File(c.noBackupFilesDir, "paired")
    fun paired(c: Context) = mark(c).exists()

    private fun port(c: Context, type: String, ms: Long): Int? {
        val port = AtomicInteger(-1); val found = CountDownLatch(1)
        val mdns = AdbMdns(c, type) { host, p -> if (host != null && p > 0) { port.set(p); found.countDown() } }
        mdns.start()
        try { found.await(ms, TimeUnit.MILLISECONDS) } finally { mdns.stop() }
        return port.get().takeIf { it > 0 }
    }

    /** Returns null when it worked, or what went wrong in plain words. */
    fun pair(c: Context, code: String): String? = try {
        val p = port(c, AdbMdns.SERVICE_TYPE_TLS_PAIRING, 10_000)
        when {
            !Regex("\\d{6}").matches(code) -> "The code has 6 digits."
            p == null -> "The pairing window was closed. Open it again and keep it open."
            adb(c).pair("127.0.0.1", p, code) -> { mark(c).createNewFile(); null }
            else -> "That code didn't work. Check the 6 digits."
        }
    } catch (e: Throwable) { Link.log("pair failed: $e"); "That code didn't work. Check the 6 digits." }

    /** Returns null when the helper is running, or what went wrong in plain words. */
    @Synchronized fun startHelper(c: Context, searchMs: Long): String? {
        if (Link.helper != null) return null
        if (Build.VERSION.SDK_INT >= 37 && c.checkSelfPermission(LOCAL) != PackageManager.PERMISSION_GRANTED) return "Pixelation needs the Nearby devices permission."
        val adb = adb(c)
        return try {
            val p = port(c, AdbMdns.SERVICE_TYPE_TLS_CONNECT, searchMs) ?: return OFF
            if (adb.isConnected) adb.disconnect()
            if (!adb.connect("127.0.0.1", p)) return "Couldn't connect. Try again."
            val reader = thread(isDaemon = true) { runCatching { adb.openStream("shell:${HelperMain.command(c.applicationInfo.sourceDir)} sleep 2").use { it.openInputStream().readBytes() } } }
            val end = SystemClock.elapsedRealtime() + 12_000
            while (Link.helper == null && SystemClock.elapsedRealtime() < end) Thread.sleep(100)
            reader.join(3000)
            if (Link.helper != null) null else "The helper didn't start. Try again."
        } catch (e: AdbPairingRequiredException) { FORGOTTEN } catch (e: Throwable) { Link.log("start failed: $e"); "Couldn't connect. Try again." } finally { runCatching { adb.disconnect() } }
    }

    /** Only a yes can be trusted. Newer Android versions answer no to normal apps even when Developer options is on. */
    fun developer(c: Context) = Settings.Global.getInt(c.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1

    /**
     * Opens the Wireless debugging page itself, the way holding its Quick Settings tile does. Key Mapper uses the same way in.
     * If this phone has no such tile, opens Developer options at the Wireless debugging row.
     */
    fun settings(c: Context): Intent {
        val pkg = "com.android.settings"
        val tile = listOf("AdbWirelessDebuggingDevelopmentTile", "DevelopmentTiles\$WirelessDebugging").map { ComponentName(pkg, "$pkg.development.qstile.$it") }
            .firstOrNull { runCatching { c.packageManager.getServiceInfo(it, PackageManager.MATCH_DISABLED_COMPONENTS) }.isSuccess }
        val page = Intent(TileService.ACTION_QS_TILE_PREFERENCES).setPackage(pkg).putExtra(Intent.EXTRA_COMPONENT_NAME, tile)
        val i = if (tile != null && page.resolveActivity(c.packageManager) != null) page else Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            val key = "toggle_adb_wireless"
            putExtra(":settings:fragment_args_key", key)
            putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", key) })
        }
        return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Opens About phone with Build number highlighted, where the phone supports it. */
    fun aboutPhone(): Intent = Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).apply {
        putExtra(":settings:fragment_args_key", "build_number")
        putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", "build_number") })
    }

    fun note(c: Context, title: String, text: String): Notification.Builder {
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("setup", "Helper setup", NotificationManager.IMPORTANCE_HIGH))
        val app = PendingIntent.getActivity(c, 3, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(c, "setup").setSmallIcon(R.drawable.icon_note).setContentIntent(app).setAutoCancel(true)
            .setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
    }
}

/**
 * Stays with the user through Settings and always shows the next step in one notification.
 * The code goes into a notification because Android closes the pairing window if you leave Settings.
 */
class PairService : Service() {
    private enum class Stage { Wifi, Developer, Wireless, Window, Code }
    private val notes by lazy { getSystemService(NotificationManager::class.java) }
    private var stage: Stage? = null
    /** The user asked how to turn on Developer options. */
    private var helpDeveloper = false
    private var following = false
    @Volatile private var checking = false
    @Volatile private var ended = false

    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (!following) { following = true; Wireless.watch(this); follow() }
        if (i?.action == "code") check(RemoteInput.getResultsFromIntent(i)?.getCharSequence("code")?.toString().orEmpty().filterNot { it.isWhitespace() })
        else {
            notes.cancel(2); Wireless.problem = ""; Wireless.step = Wireless.Step.Waiting
            helpDeveloper = i?.action == "developer"
            stage = null; next()
        }
        return START_NOT_STICKY
    }

    private fun follow() = thread(isDaemon = true) {
        val end = SystemClock.elapsedRealtime() + 15 * 60_000
        while (!ended && SystemClock.elapsedRealtime() < end) { Thread.sleep(400); if (!ended && !checking) mainExecutor.execute { if (!ended && !checking) next() } }
        if (!ended) mainExecutor.execute { Wireless.problem = "Pairing took too long. Try again."; Wireless.step = Wireless.Step.Failed; finish() }
    }

    /** Updates the notification only when the next step changes. */
    private fun next(bad: String? = null) {
        val now = when {
            !Wireless.wifi(this) -> Stage.Wifi
            Wireless.codeShown -> Stage.Code
            Wireless.on -> Stage.Window
            helpDeveloper && !Wireless.developer(this) -> Stage.Developer
            else -> Stage.Wireless
        }
        if (now == stage && bad == null) return
        Link.log("guide shows $now")
        val first = stage == null
        stage = now
        val why = bad?.plus(" ") ?: ""
        val n = when (now) {
            Stage.Wifi -> Wireless.note(this, "Connect to Wi-Fi", "Tap here to choose a network. Wireless debugging needs it.").setContentIntent(go(Intent(Settings.ACTION_WIFI_SETTINGS)))
            Stage.Developer -> Wireless.note(this, "Tap Build number 7 times, then tap here", "Build number is at the bottom of About phone. Tapping here opens Wireless debugging.").setContentIntent(go(Wireless.settings(this)))
            Stage.Wireless -> Wireless.note(this, "Next: turn on Wireless debugging", why + "Tap here to open the page, then use the switch at the top. If Android asks about your Wi-Fi network, tick Always allow, then tap Allow.").setContentIntent(go(Wireless.settings(this)))
            Stage.Window -> Wireless.note(this, if (bad == null) "Next: get a code" else "Get a new code", why + "Tap Pair device with pairing code on the Wireless debugging page. Page gone? Tap here.").setContentIntent(go(Wireless.settings(this)))
            Stage.Code -> {
                val reply = PendingIntent.getForegroundService(this, 1, Intent(this, PairService::class.java).setAction("code"), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                Wireless.note(this, if (bad == null) "Type the 6-digit code here" else "Try the code again", why + "Tap Enter code. Leave the code window open.").setContentIntent(null)
                    .addAction(Notification.Action.Builder(null, "Enter code", reply).addRemoteInput(RemoteInput.Builder("code").setLabel("6-digit code").build()).build())
            }
        }.setOnlyAlertOnce(false)
        // A pop-up would cover the switch at the top of the page, so the first notification arrives quietly.
        if (first && bad == null && now != Stage.Code) n.setGroup("guide").setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)
        show(n)
    }
    private fun go(i: Intent) = PendingIntent.getActivity(this, 4, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_CANCEL_CURRENT)
    private fun show(n: Notification.Builder) = startForeground(1, n.setAutoCancel(false).setOngoing(true).build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)

    private fun check(code: String) {
        checking = true; Wireless.step = Wireless.Step.Working
        show(Wireless.note(this, "Checking the code", "One moment"))
        thread {
            val bad = Wireless.pair(this, code)
            val trouble = bad ?: Wireless.startHelper(this, 8000)
            Link.log("pair=${bad ?: "ok"} start=${trouble ?: "ok"}")
            mainExecutor.execute {
                Wireless.problem = trouble.orEmpty()
                Wireless.step = if (trouble == null) Wireless.Step.Idle else Wireless.Step.Failed
                if (bad != null) { checking = false; next(bad) } else {
                    notes.notify(2, Wireless.note(this, if (trouble == null) "All set. Your phone is paired" else "Paired, but not running yet", (trouble?.plus(" ") ?: "") + "Tap here to go back to Pixelation.").build())
                    finish()
                }
            }
        }
    }
    private fun finish() { ended = true; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    override fun onDestroy() { ended = true; if (following) { following = false; Wireless.unwatch() } }
}

/** After a restart: tries by itself first, then asks for one action. */
class RecoverService : Service() {
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        startForeground(1, Wireless.note(this, "Starting HiLight again", "One moment").build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        thread {
            var trouble = Wireless.startHelper(this, 20_000)
            if (trouble == Wireless.OFF) {
                val open = PendingIntent.getActivity(this, 2, Wireless.settings(this), PendingIntent.FLAG_IMMUTABLE)
                getSystemService(NotificationManager::class.java).notify(1, Wireless.note(this, "Turn on Wireless debugging to resume HiLight", "Connect to Wi-Fi, tap here and switch it on. The rest happens by itself.").setContentIntent(open).setAutoCancel(false).build())
                val end = SystemClock.elapsedRealtime() + 10 * 60_000
                while (trouble == Wireless.OFF && SystemClock.elapsedRealtime() < end) { Thread.sleep(1000); trouble = Wireless.startHelper(this, 10_000) }
            }
            Link.log("recovery=${trouble ?: "ok"}")
            stopForeground(STOP_FOREGROUND_REMOVE)
            if (trouble != null) getSystemService(NotificationManager::class.java).notify(2, Wireless.note(this, "HiLight is still off", "Tap here to fix it in Pixelation. $trouble").build())
            stopSelf()
        }
        return START_NOT_STICKY
    }
}
