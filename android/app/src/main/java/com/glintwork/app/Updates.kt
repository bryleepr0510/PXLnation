package com.glintwork.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.concurrent.thread

/** A newer version on the release page. */
class Release(val code: Long, val name: String, val url: String, val size: Long, val sha: String, val notes: String)

/**
 * Finds, checks and installs new versions from our own release page.
 *
 * Nothing about the phone or its owner is sent. A download is only handed to Android when its size, SHA-256, app ID,
 * version and signing key are all right, and Android then checks the key once more itself.
 */
class Updates private constructor(private val c: Context) {
    enum class Stage { Idle, Checking, NoRelease, Current, Found, Loading, Installing, Problem }
    private val p = c.getSharedPreferences("updates", Context.MODE_PRIVATE)
    /** "auto" installs by itself, "tell" sends a notification, "off" never looks by itself. */
    var mode by Kept(p, "mode", "tell")
    var last by Kept(p, "last", 0L)
    /** The version we last told about, so one release means one notification. */
    private var told by Kept(p, "told", 0L)
    var stage by mutableStateOf(Stage.Idle); private set
    var found by mutableStateOf<Release?>(null); private set
    var progress by mutableStateOf(0f); private set
    var problem by mutableStateOf(""); private set
    val mine: Long = c.packageManager.getPackageInfo(c.packageName, 0).longVersionCode
    val name: String = c.packageManager.getPackageInfo(c.packageName, 0).versionName.orEmpty()
    val allowed get() = c.packageManager.canRequestPackageInstalls()
    private val dir = File(c.cacheDir, "update")
    private val lock = Any()

    private fun fail(why: String, log: String = why) { Link.log("update: $log"); problem = why; stage = Stage.Problem }

    /** Asks the release page for the newest version. Runs on a background thread. */
    /** The list of themes people shared. Null when there is none yet. */
    fun themes(): String? = open("$FILES/$REPO/main/themes/index.json") { s, _ -> s.readNBytes(1_000_000).decodeToString() }

    fun look(): Boolean = synchronized(lock) {
        stage = Stage.Checking
        try {
            val text = open("$API/repos/$REPO/releases/latest") { s, _ -> s.readNBytes(1_000_000).decodeToString() }
            last = System.currentTimeMillis()
            if (text == null) { found = null; stage = Stage.NoRelease; return false }
            val r = read(JSONObject(text)); found = r?.takeIf { it.code > mine }
            stage = if (found != null) Stage.Found else Stage.Current; Link.log("update: newest ${r?.name}, have $name")
            return found != null
        } catch (e: Exception) { fail("Couldn't reach the release page. Check your internet and try again.", "look failed: $e"); return false }
    }
    private fun read(j: JSONObject): Release? {
        val tag = j.getString("tag_name"); val code = codeOf(tag) ?: return null; val all = j.getJSONArray("assets")
        val a = (0 until all.length()).map(all::getJSONObject).singleOrNull { it.getString("name").endsWith(".apk") } ?: return null
        val sha = a.optString("digest").removePrefix("sha256:").lowercase().takeIf { Regex("[0-9a-f]{64}").matches(it) } ?: return null
        val url = a.getString("browser_download_url").takeIf { u -> HOMES.any { u.startsWith("$SITE/$it/releases/download/") } } ?: return null
        return Release(code, tag.removePrefix("v"), url, a.getLong("size"), sha, j.optString("body").take(4000))
    }

    /** Looks again first. What was found this morning may not be the newest anymore, and then one update would lead to the next. */
    fun newest() { if (look()) get() }
    /** When the page opens, unless it was told never to look by itself. */
    fun opened() { if (mode != "off" && stage !in listOf(Stage.Checking, Stage.Loading, Stage.Installing) && System.currentTimeMillis() - last > 60_000) thread { look() } }

    /** Downloads the found version, checks it and gives it to Android. */
    fun get(): Boolean = synchronized(lock) {
        val r = found ?: return false; progress = 0f; stage = Stage.Loading; dir.deleteRecursively(); dir.mkdirs(); val f = File(dir, "new.apk")
        try {
            if (r.size !in 1..MOST) { fail("The download has an unexpected size, so it was not used."); return false }
            // Room for the file, Android's own copy and the installed app.
            if (dir.usableSpace < r.size * 4) { fail("There isn't enough free space for the update."); return false }
            val hash = MessageDigest.getInstance("SHA-256"); var got = 0L
            open(r.url) { s, _ -> f.outputStream().use { o -> val b = ByteArray(1 shl 16)
                while (true) { val n = s.read(b); if (n < 0) break; got += n; check(got <= r.size) { "too long" }; hash.update(b, 0, n); o.write(b, 0, n)
                    (got.toFloat() / r.size).let { if (it - progress >= .01f || it == 1f) progress = it } } } } ?: error("gone")
            if (got != r.size || hash.digest().joinToString("") { "%02x".format(it) } != r.sha) { fail("The download was damaged, so it was not used. Try again.", "wrong checksum, $got of ${r.size}"); return false }
            val why = wrong(f, r); if (why != null) { fail("This file isn't a real PXLnation update, so it was not used.", "refused: $why"); return false }
            stage = Stage.Installing; install(f, r); return true
        } catch (e: Exception) { fail("The download didn't finish. Try again.", "get failed: $e"); return false }
        finally { dir.deleteRecursively() }
    }
    /** Why this file must not be installed, or null when it is a real update of this app. */
    private fun wrong(f: File, r: Release): String? { val m = c.packageManager; val sign = PackageManager.GET_SIGNING_CERTIFICATES
        val new = m.getPackageArchiveInfo(f.path, sign) ?: return "not an app"
        val ours = m.getPackageInfo(c.packageName, sign).signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
        val theirs = new.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
        return when { new.packageName != c.packageName -> "another app"; new.longVersionCode <= mine -> "not newer"; new.longVersionCode != r.code -> "not the version it says"
            ours.isEmpty() || theirs != ours -> "another signing key"; else -> null } }

    private fun install(f: File, r: Release) { val i = c.packageManager.packageInstaller
        i.mySessions.forEach { runCatching { i.abandonSession(it.sessionId) } }
        val id = i.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(c.packageName); setSize(f.length()); setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED) })
        i.openSession(id).use { s -> s.openWrite("app", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o) }; s.fsync(o) }
            Link.log("update: installing ${r.name}"); p.edit().putString("installing", r.name).commit()
            // Android fills in the result, so this one can't be immutable. It only ever reaches our own receiver.
            s.commit(PendingIntent.getBroadcast(c, 61, Intent(c, UpdateResult::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT).intentSender) }
    }
    fun result(i: Intent) { val s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (s) {
            PackageInstaller.STATUS_SUCCESS -> stage = Stage.Current
            PackageInstaller.STATUS_PENDING_USER_ACTION -> { val ask = i.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return
                Link.log("update: Android asks first"); stage = Stage.Found
                // On screen Android's question can open right away. Otherwise a notification leads to it.
                if (onScreen) runCatching { c.startActivity(ask) } else tell("Finish the update", "Android wants your OK to install PXLnation ${found?.name.orEmpty()}.", PendingIntent.getActivity(c, 62, ask, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)) }
            PackageInstaller.STATUS_FAILURE_ABORTED -> { Link.log("update: said no"); stage = Stage.Found }
            else -> fail(if (s == PackageInstaller.STATUS_FAILURE_STORAGE) "There isn't enough free space for the update." else "Android didn't accept the update. Your version still works.", "refused by Android: $s ${i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
        } }
    /** Called by the new version right after it replaced the old one. */
    fun arrived() { val n = p.getString("installing", null) ?: return; p.edit().remove("installing").apply(); if (n != name) return; Link.log("update: now $name")
        tell("PXLnation is up to date", "Version $name is installed. Your settings are as you left them.", page()) }

    /** The daily look. Returns true when it should come back once the phone is resting. */
    fun daily(resting: Boolean): Boolean {
        if (mode == "off" || !look()) return false; val r = found ?: return false
        if (mode == "auto" && allowed) { if (!resting && c.getSystemService(PowerManager::class.java).isInteractive) return true; get(); return false }
        if (told != r.code) { told = r.code; tell("PXLnation ${r.name} is ready", "Tap to see what's new and update.", page()) }
        return false }
    fun plan() { val j = c.getSystemService(JobScheduler::class.java)
        if (mode == "off") { j.cancel(DAILY); j.cancel(RESTING); return }
        if (j.getPendingJob(DAILY) == null) j.schedule(JobInfo.Builder(DAILY, ComponentName(c, UpdateJob::class.java)).setPeriodic(24 * 3_600_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).setRequiresBatteryNotLow(true).setPersisted(true).build()) }
    fun planRest() { c.getSystemService(JobScheduler::class.java).schedule(JobInfo.Builder(RESTING, ComponentName(c, UpdateJob::class.java)).setRequiresDeviceIdle(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).build()) }

    private fun page() = PendingIntent.getActivity(c, 63, Intent(c, MainActivity::class.java).setAction(PAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
    private fun tell(title: String, text: String, go: PendingIntent) { val m = c.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel("updates", "Updates", NotificationManager.IMPORTANCE_LOW))
        m.notify(60, Notification.Builder(c, "updates").setSmallIcon(R.drawable.icon_note).setContentTitle(title).setContentText(text).setContentIntent(go).setAutoCancel(true).build()) }

    /** Reads one address over HTTPS, following redirects only to GitHub's own servers. Returns null when there is nothing there. */
    private fun <T> open(start: String, use: (InputStream, Long) -> T): T? { var at = URL(start)
        repeat(5) {
            check(BuildConfig.DEBUG && at.toString().startsWith("$SITE/") || at.protocol == "https" && (at.host == "api.github.com" || at.host == "github.com" || at.host.endsWith(".githubusercontent.com"))) { "unknown server ${at.host}" }
            val h = at.openConnection() as HttpURLConnection
            try {
                h.instanceFollowRedirects = false; h.connectTimeout = 15_000; h.readTimeout = 30_000; h.setRequestProperty("User-Agent", "PXLnation"); if (at.host == "api.github.com") h.setRequestProperty("Accept", "application/vnd.github+json")
                when (val code = h.responseCode) { 200 -> return h.inputStream.use { use(it, h.contentLengthLong) }; 404 -> return null
                    301, 302, 303, 307, 308 -> at = URL(at, h.getHeaderField("Location")); else -> error("answer $code") }
            } finally { h.disconnect() }
        }
        error("too many redirects") }

    /** Whether our own page is in front. */
    @Volatile var onScreen = false
    companion object {
        /** The project's address, and the one it had before it was renamed. A download from anywhere else is refused. */
        private val FILES get() = if (BuildConfig.DEBUG && SITE.isNotEmpty()) "$SITE/raw" else "https://raw.githubusercontent.com"
        const val REPO = "bryleepr0510/PXLnation"; private val HOMES = listOf(REPO, "bryleepr0510/pixelation"); const val PAGE = "pixelation.updates"
        // Test builds ask a pretend release page on the computer that runs the virtual phone.
        private val API = if (BuildConfig.DEBUG) "http://10.0.2.2:8787" else "https://api.github.com"
        private val SITE = if (BuildConfig.DEBUG) "http://10.0.2.2:8787" else "https://github.com"
        private const val MOST = 200_000_000L; private const val DAILY = 51; const val RESTING = 52
        /** v1.2.3 is version 10203, the same sum as in build.gradle.kts. */
        fun codeOf(tag: String): Long? = Regex("""v?(\d{1,3})\.(\d{1,2})\.(\d{1,2})""").matchEntire(tag)?.destructured?.let { (a, b, d) -> a.toLong() * 10_000 + b.toLong() * 100 + d.toLong() }
        @Volatile private var one: Updates? = null
        fun get(c: Context): Updates = one ?: synchronized(this) { one ?: Updates(c.applicationContext).also { one = it } }
    }
}

class UpdateResult : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = Updates.get(c).result(i) }

class UpdateJob : JobService() {
    override fun onStartJob(j: JobParameters): Boolean { val u = Updates.get(this); val rest = j.jobId == Updates.RESTING
        thread { if (runCatching { u.daily(rest) }.getOrDefault(false)) u.planRest(); jobFinished(j, false) }; return true }
    override fun onStopJob(j: JobParameters) = false
}
