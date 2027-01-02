/*
 * Parts of this file come from Expressive Cutout (https://github.com/EvanKoe/expressive-cutout)
 * Copyright (C) Evan Koehler and contributors, GPLv3. See BORROWED.md.
 * Taken from events/TimerNotificationParser.kt (also by Pau "Katsu" Castella Reig), events/MediaPlaybackMonitor.kt and core/CutoutMetrics.kt.
 * Changed 2026-12-29: shortened, one shared state, timers sorted by which ends first.
 */
package com.glintwork.app

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale

/** What is playing. [control] is null only for the built-in example. */
class Song(val id: String, val title: String, val artist: String, val art: ImageBitmap?, val playing: Boolean,
           private val position: Long, val length: Long, private val speed: Float, private val since: Long, val control: MediaController?, /** Whether the app lets others move through the song. Live radio and ads don't. */ val seeks: Boolean = false) {
    /** The cover's strongest color, for the moving edge. */
    val vivid: Int? by lazy { art?.let { a -> runCatching { val b = a.asAndroidBitmap().scale(16, 16); val v = FloatArray(3); var x = 0.0; var y = 0.0; var all = 0.0; var s = 0.0
        for (i in 0 until 256) { android.graphics.Color.colorToHSV(b.getPixel(i % 16, i / 16), v); val w = (v[1] * v[1] * v[2]).toDouble(); val h = Math.toRadians(v[0].toDouble()); x += w * kotlin.math.cos(h); y += w * kotlin.math.sin(h); all += w; s += v[1] * w }
        if (all < 1.0) android.graphics.Color.LTGRAY else android.graphics.Color.HSVToColor(floatArrayOf(((Math.toDegrees(kotlin.math.atan2(y, x)) + 360) % 360).toFloat(), (s / all).toFloat().coerceIn(.3f, .6f), .94f)) }.getOrNull() } }
    /** A dark tone from the cover, for the capsule's background. */
    val tone: Int? by lazy { art?.let { a -> runCatching { val b = a.asAndroidBitmap(); val one = b.scale(1, 1).getPixel(0, 0); val v = FloatArray(3); android.graphics.Color.colorToHSV(one, v); v[1] = (v[1] * 1.3f).coerceAtMost(.8f); v[2] = v[2].coerceIn(.12f, .28f); android.graphics.Color.HSVToColor(v) }.getOrNull() } }
    /** 0 to 1, or null when the app doesn't say. */
    fun progress(): Float? = if (length <= 0) null else ((position + if (playing) (SystemClock.elapsedRealtime() - since) * speed else 0f).toFloat() / length).coerceIn(0f, 1f)
}

/** A running or paused timer or stopwatch. [zero] is when it reads 0:00, counted from the phone's start. */
class Timing(val id: String, val label: String, val zero: Long?, private val paused: Long, val up: Boolean, val actions: List<Pair<String, PendingIntent>>, val open: PendingIntent?) {
    fun left(): Long = zero?.let { val n = SystemClock.elapsedRealtime(); if (up) n - it else it - n }?.coerceAtLeast(0) ?: paused
    fun text(): String {
        val s = left() / 1000 // Rounded down, like the Clock app.
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }
}

class Power(val percent: Int, val minutes: Int?)

/** The user's choices, and what the capsule could show right now. */
class Capsule private constructor(private val app: Context) {
    private val prefs = app.getSharedPreferences("capsule", Context.MODE_PRIVATE)
    private fun flag(key: String, first: Boolean) = object : MutableState<Boolean> by mutableStateOf(prefs.getBoolean(key, first)) {}
    private val onState = flag("on", true); private val musicState = flag("music", true); private val timersState = flag("timers", true); private val chargingState = flag("charging", true)
    private fun put(key: String, s: MutableState<Boolean>, v: Boolean) { s.value = v; prefs.edit().putBoolean(key, v).apply() }
    var on: Boolean get() = onState.value; set(v) = put("on", onState, v)
    var music: Boolean get() = musicState.value; set(v) = put("music", musicState, v)
    var timers: Boolean get() = timersState.value; set(v) = put("timers", timersState, v)
    var charging: Boolean get() = chargingState.value; set(v) = put("charging", chargingState, v)

    /** Apps whose live update both we and Android show right now. */
    var chips by mutableStateOf(setOf<String>())
    /** Where the closed capsule is, left to right in pixels, so other drawings can stay clear of it. */
    var span by mutableStateOf(0..0)
    /** How many notification icons Android may show beside the clock, and whether they can step aside for the capsule. */
    var icons by mutableIntStateOf(0); var makesRoom by mutableStateOf(false)
    /** Where those icons end, in pixels from the left. The corner's own room, the clock and then one icon after the other, measured on Android 17. */
    fun iconsEnd(c: Context): Int { if (icons == 0) return 0; val r = c.resources; val m = r.displayMetrics.density; val id = r.getIdentifier("rounded_corner_content_padding", "dimen", "android")
        return ((if (id != 0) r.getDimensionPixelSize(id) else 0) + (4 + (34.5f + 21.7f * icons.coerceAtMost(4)) * r.configuration.fontScale.coerceIn(1f, 1.5f) + 2) * m).toInt() }
    /** Android has started our Accessibility service, so the capsule can draw. */
    var live by mutableStateOf(false)
    /** Music and timers can be seen. */
    var hears by mutableStateOf(false)
    /** Some app is using these right now. */
    var cam by mutableStateOf(false); var mic by mutableStateOf(false)
    var song by mutableStateOf<Song?>(null)
    var timer by mutableStateOf<Timing?>(null)
    var power by mutableStateOf<Power?>(null)
    var example by mutableStateOf(false)
    /** Android's own banner is up, for a message or for as long as a call rings. The capsule makes room for it. */
    var banner by mutableStateOf(false); var ringBanner by mutableStateOf(false)
    /** Android's pop-ups are off, and the capsule shows them. */ var ours by mutableStateOf(false)
    /** An alarm that rings while you use the phone. It stays until it stops. */ var alarm by mutableStateOf<NoteItem?>(null)
    /** The newest notification, a call, downloads, a short pop-up, the volume and the network speed. */
    /** You are writing in the capsule, so nothing may take its place. */ var typing by mutableStateOf(false)
    var note by mutableStateOf<NoteItem?>(null); var call by mutableStateOf<NoteItem?>(null); var record by mutableStateOf<NoteItem?>(null); var rings by mutableStateOf<String?>(null); var loads by mutableStateOf(emptyList<NoteItem>())
    var moment by mutableStateOf<MomentItem?>(null); var level by mutableStateOf<VolumeItem?>(null); var net by mutableStateOf<NetItem?>(null)
    val showing get() = on && live

    /** Set while the guide has sent someone to Settings, so PXLnation can come back by itself. */
    private var waiting = 0L
    private var expected = 0
    fun expect(step: Int) { waiting = SystemClock.elapsedRealtime(); expected = step }
    fun comeBack(from: Context, step: Int) {
        if (step != expected || waiting == 0L || SystemClock.elapsedRealtime() - waiting > 5 * 60_000) return
        waiting = 0
        runCatching { from.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
    }

    fun drawAllowed() = Settings.Secure.getString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        .split(':').any { ComponentName.unflattenFromString(it) == draws(app) }
    /** What still has to be allowed for what is switched on. A restored backup switches things on without any permission. */
    fun missing(): String? { val glow = Extras.get(app).glow
        return if (!on && !glow) null else if (!live && !drawAllowed()) "Accessibility" else if (!hears && !hearAllowed()) "Notification access" else null }
    fun hearAllowed() = app.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(hearer(app))

    companion object {
        fun draws(c: Context) = ComponentName(c, CapsuleService::class.java)
        fun hearer(c: Context) = ComponentName(c, CapsuleListener::class.java)
        @Volatile private var one: Capsule? = null
        fun get(c: Context) = one ?: synchronized(this) { one ?: Capsule(c.applicationContext).also { one = it } }
    }
}

/** Sees which app is playing, which timers run, and for edge lighting that a notification arrived. Nothing is saved or sent. */
class CapsuleListener : NotificationListenerService() {
    private val capsule get() = Capsule.get(this)
    private val sessions get() = getSystemService(MediaSessionManager::class.java)
    private val watched = mutableMapOf<MediaController, MediaController.Callback>()
    private val timings = linkedMapOf<String, Timing>()
    private val changed = MediaSessionManager.OnActiveSessionsChangedListener { rebind(it.orEmpty()) }
    private var art: Pair<Bitmap, ImageBitmap>? = null

    /** What the cards show: the same as Android's own list, in its order, without music, which has a place of its own. Read only while they open. */
    fun cards(locked: Boolean): List<DeckNote> = runCatching { val all = activeNotifications.orEmpty().toList(); val rank = currentRanking; val place = rank.orderedKeys.withIndex().associate { it.value to it.index }; val k = DeckLook.get(this); val r = Ranking()
        all.filter { n -> val o = n.notification; n.packageName != packageName && k.apps.allows(n.packageName) && !o.extras.containsKey(Notification.EXTRA_MEDIA_SESSION) && rank.getRanking(n.key, r) && r.importance >= NotificationManager.IMPORTANCE_LOW && !r.isSuspended
            && !(o.flags and Notification.FLAG_GROUP_SUMMARY != 0 && all.any { it.groupKey == n.groupKey && it.key != n.key }) }.sortedBy { place[it.key] ?: 999 }.sortedBy { !it.isClearable }.take(60).mapNotNull { n -> val o = n.notification; rank.getRanking(n.key, r)
            val item = noteItem(this, n, if (o.category == Notification.CATEGORY_CALL && n.isOngoing) "call" else "note", level = if (locked) lockLevel(this, o, r) else 0) ?: return@mapNotNull null; val say = if (locked) item.locked("android") ?: return@mapNotNull null else item
            DeckNote(say, n.postTime, n.isClearable, o.flags and Notification.FLAG_AUTO_CANCEL != 0, r.channel?.id ?: o.channelId.orEmpty(), say.actions) } }.onFailure { Link.log("cannot read the cards: $it") }.getOrDefault(emptyList())
    /** The heading of a group goes together with its last notification, as in Android's own list. */
    fun dismiss(keys: List<String>) = runCatching { val all = activeNotifications.orEmpty(); val gone = all.filter { it.key in keys }; val left = all.filter { it.key !in keys }
        val heads = left.filter { h -> h.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 && h.isClearable && gone.any { it.groupKey == h.groupKey } && left.none { it.groupKey == h.groupKey && it.key != h.key } }
        cancelNotifications((keys + heads.map { it.key }).toTypedArray()) }.onFailure { Link.log("cannot dismiss: $it") }
    companion object { /** The running one, while Android lets it listen. */ @Volatile var now: CapsuleListener? = null; /** Told about every change while the cards are open. */ @Volatile var cardsChanged: (() -> Unit)? = null }
    override fun onListenerConnected() {
        capsule.hears = true; now = this
        Alerts.get(this).run { sweep = { runCatching { activeNotifications.orEmpty().forEach { hush(it) } } }; sweep?.invoke() }
        runCatching {
            sessions.removeOnActiveSessionsChangedListener(changed)
            sessions.addOnActiveSessionsChangedListener(changed, Capsule.hearer(this))
            rebind(sessions.getActiveSessions(Capsule.hearer(this)))
            timings.clear(); activeNotifications.orEmpty().forEach { n -> if (n.isOngoing) extra(n); val t = read(n); t?.let { timings[it.id] = it }; chip(n, t != null) }; pickTimer()
        }.onFailure { Link.log("capsule cannot listen: $it") }
        count.run(); capsule.comeBack(this, 1)
    }
    override fun onListenerDisconnected() = forget()
    /** Only how many there are. Android shows one icon for each group, and none for the quietest kind. */
    private val count: Runnable = Runnable { capsule.icons = runCatching { val r = Ranking(); val all = currentRanking; activeNotifications.orEmpty().filter { all.getRanking(it.key, r) && r.importance >= NotificationManager.IMPORTANCE_LOW }.distinctBy { it.groupKey }.size }.getOrDefault(0) }
    private fun recount() { main.removeCallbacks(count); main.postDelayed(count, 300) }
    override fun onDestroy() { forget(); super.onDestroy() }
    private fun forget() { if (now === this) now = null
        runCatching { sessions.removeOnActiveSessionsChangedListener(changed) }
        watched.forEach { (c, cb) -> c.unregisterCallback(cb) }; watched.clear(); timings.clear(); art = null; main.removeCallbacks(gapOver); gapSince = 0
        capsule.hears = false; capsule.song = null; capsule.timer = null; capsule.note = null; capsule.call = null; capsule.record = null; loads.clear(); capsule.loads = emptyList()
    }

    // Music
    private fun rebind(now: List<MediaController>) {
        (watched.keys - now.toSet()).forEach { watched.remove(it)?.let(it::unregisterCallback) }
        now.filter { it !in watched }.forEach { c ->
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = sync()
                override fun onMetadataChanged(metadata: MediaMetadata?) = sync()
                override fun onSessionDestroyed() { watched.remove(c)?.let(c::unregisterCallback); sync() }
            }
            watched[c] = cb; c.registerCallback(cb)
        }
        sync()
    }
    private fun MediaMetadata.first(vararg keys: String) = keys.firstNotNullOfOrNull { getText(it)?.toString()?.takeIf(String::isNotBlank) }
    /** Between two songs a player is neither playing nor paused, or has no title yet. The last song stays that long, so an open card doesn't close under your finger. */
    private var gapSince = 0L; private val gapOver = Runnable { sync() }
    private val between = setOf(PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING, PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS, PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM, PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING)
    private fun sync() {
        main.removeCallbacks(gapOver); val last = capsule.song; val same = last?.control?.sessionToken?.let { t -> watched.keys.firstOrNull { it.sessionToken == t } }
        if (same != null && watched.keys.none { it !== same && it.playbackState?.state == PlaybackState.STATE_PLAYING }) {
            val now = same.playbackState?.state; val settled = (now == PlaybackState.STATE_PLAYING || now == PlaybackState.STATE_PAUSED) && same.metadata?.first(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE) != null
            val t = SystemClock.elapsedRealtime(); if (settled) gapSince = 0 else { if (gapSince == 0L) gapSince = t
                // A slow connection may take longer than a player that simply stopped.
                val left = gapSince + (if (now in between) 15_000 else 3_000) - t; if (left > 0) { main.postDelayed(gapOver, left); return } }
        } else gapSince = 0
        val c = watched.keys.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: watched.keys.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED }
        val m = c?.metadata
        val title = m?.first(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        if (c == null || title == null) { capsule.song = null; art = null; return }
        val artist = m.first(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
        val s = c.playbackState
        val raw = m.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        capsule.song = Song("${c.packageName}|$title|$artist", title, artist, raw?.let(::small), s?.state == PlaybackState.STATE_PLAYING,
            s?.position?.coerceAtLeast(0) ?: 0, m.getLong(MediaMetadata.METADATA_KEY_DURATION), s?.playbackSpeed ?: 1f, s?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(), c, (s?.actions ?: 0) and PlaybackState.ACTION_SEEK_TO != 0L)
    }
    /** Covers can be huge. Keep one small copy, because this service stays in memory. */
    private fun small(b: Bitmap): ImageBitmap? {
        art?.let { if (it.first === b || it.first.sameAs(b)) return it.second }
        return runCatching {
            val k = 192f / maxOf(b.width, b.height)
            val copy = (if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) else b).let { if (k < 1) it.scale((b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1)) else it }
            copy.asImageBitmap().also { art = b to it }
        }.getOrNull()
    }

    // Timers
    private val lit = mutableMapOf<String, Long>()
    /** Lights the edge for a new notification that Android itself would alert you about. */
    private fun alert(n: StatusBarNotification) {
        val x = Extras.get(this); val light = Alerts.get(this).pulse; val h = HiLight.get(this); val tone = h.colorFor(n); if (!x.glow && !light && tone == null || n.packageName == packageName || n.isOngoing) return
        val f = n.notification.flags; val now = SystemClock.elapsedRealtime(); val before = lit[n.key]
        if (f and Notification.FLAG_GROUP_SUMMARY != 0 || before != null && (f and Notification.FLAG_ONLY_ALERT_ONCE != 0 || now - before < 5_000)) return
        val r = Ranking(); if (!currentRanking.getRanking(n.key, r) || r.importance < NotificationManager.IMPORTANCE_DEFAULT || !r.matchesInterruptionFilter()) return
        lit[n.key] = now; tone?.let { h.flash(n.key, it) }; if (light && Alerts.get(this).pulseApps.allows(n.packageName)) Alerts.get(this).flash(); if (!x.glow || !x.glowApps.allows(n.packageName)) return; x.flashColor = x.glowApps.colors.color(n.packageName) ?: n.notification.color.let { if (it == 0 || x.glowLook.match) 0 else it or 0xFF000000.toInt() }; x.flashFrom = n.packageName; x.flashes++
    }
    private fun hush(n: StatusBarNotification): Boolean {
        if (!runCatching { Alerts.get(this).sort(n) { runCatching { val r = Ranking(); currentRanking.getRanking(n.key, r); r.channel?.name?.toString() }.getOrNull() } }.getOrDefault(false)) return false
        snoozeNotification(n.key, Alerts.get(this).snoozeFor * 3_600_000L); Link.log("snoozed ${n.notification.channelId}"); return true
    }
    override fun onNotificationPosted(n: StatusBarNotification) {
        recount(); cardsChanged?.invoke(); if (hush(n)) return
        // Read even with calls turned off, only so that nothing covers Answer and Decline.
        if (n.notification.category == Notification.CATEGORY_CALL) { val type = n.notification.extras.getInt(Notification.EXTRA_CALL_TYPE, 0)
            if (type == 1 || type == 0 && n.notification.fullScreenIntent != null && !n.notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)) { if (capsule.rings != n.key) capsule.ringBanner = peeks(n); capsule.rings = n.key } else if (capsule.rings == n.key) capsule.rings = null }
        stepAside(n); alert(n); extra(n); val t = read(n); chip(n, t != null); if (t != null) { timings[n.key] = t; if (capsule.timers) { if (capsule.note?.key == n.key) capsule.note = null; if (loads.remove(n.key) != null) capsule.loads = loads.values.toList() } } else if (timings.remove(n.key) == null) return; pickTimer() }
    /** Remembers which apps get a chip from Android for something our capsule shows as well. */
    private fun chip(n: StatusBarNotification, timer: Boolean) { val o = n.notification
        if (o.flags and Notification.FLAG_PROMOTED_ONGOING != 0 && (if (timer) capsule.timers else look.live && o.category != Notification.CATEGORY_CALL) && n.packageName !in capsule.chips) capsule.chips += n.packageName }
    /** Messages, calls and downloads for the capsule. Read only while you turned them on. */
    private val look by lazy { CapLook.get(this) }; private val loads = linkedMapOf<String, NoteItem>()
    private fun extra(n: StatusBarNotification) {
        if (n.packageName == packageName) return; val o = n.notification; val x = o.extras
        // Android's own screen recorder. Its channel keeps this name in every language.
        if (n.packageName == "com.android.systemui" && o.channelId == "screen_record") { capsule.record = if (look.record && n.isOngoing && x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)) noteItem(this, n, "record", 0xFFE5484D.toInt()) else null; if (n.isOngoing) return }
        // Ringing and talking share one notification. The first word of it may come before it's marked as ongoing, so the kind of call counts too, and it never stays behind as a message.
        if (o.category == Notification.CATEGORY_CALL && (n.isOngoing || o.fullScreenIntent != null || x.getInt(Notification.EXTRA_CALL_TYPE, 0) != 0)) {
            if (capsule.note?.key == n.key) capsule.note = null; if (loads.remove(n.key) != null) capsule.loads = loads.values.toList()
            if (look.calls) capsule.call = noteItem(this, n, "call"); return }
        // An alarm needs its Stop button at once, whatever else is turned off.
        if (o.fullScreenIntent != null && (n.isOngoing || o.category == Notification.CATEGORY_ALARM)) { if (capsule.note?.key == n.key) capsule.note = null; capsule.alarm = noteItem(this, n, "note"); return }
        if (capsule.alarm?.key == n.key) capsule.alarm = null
        val moving = x.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0 || x.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)
        // Timers have their own place, so a clock's live update isn't shown twice.
        val live = look.live && (o.flags and Notification.FLAG_PROMOTED_ONGOING != 0 || o.isRequestPromotedOngoing && o.hasPromotableCharacteristics()) && o.category != Notification.CATEGORY_CALL && read(n) == null
        if ((moving && look.progress || live) && !x.containsKey(Notification.EXTRA_MEDIA_SESSION)) { noteItem(this, n, "progress", live = live)?.let { loads[n.key] = it }; capsule.loads = loads.values.toList(); return }
        if (loads.remove(n.key) != null) capsule.loads = loads.values.toList()
        if (!look.notes || n.isOngoing || moving || !look.notesApps.allows(n.packageName) || o.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        // A clock counts here, so its first notice, before it says how long, isn't a message.
        if (capsule.timers && (o.category == Notification.CATEGORY_STOPWATCH || read(n) != null)) return
        val now = SystemClock.elapsedRealtime(); val before = popped[n.key]; if (before != null && (o.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0 || now - before < 2_000)) return
        val r = Ranking(); if (!currentRanking.getRanking(n.key, r) || r.importance < NotificationManager.IMPORTANCE_DEFAULT || !r.matchesInterruptionFilter()) return
        // The app asked for this one to stay private.
        if (o.visibility == Notification.VISIBILITY_SECRET) return
        // Another chat waits in Android's own list while you write.
        if (capsule.typing && capsule.note?.key != n.key) return
        popped[n.key] = now; val note = noteItem(this, n, "note", look.notesApps.colors.color(n.packageName), lockLevel(this, o, r))
        waiting?.let { main.removeCallbacks(it.second); waiting = null }
        if (!capsule.banner || aside != n.key) { capsule.note = note; return }
        // The message has its turn once Android's banner has left.
        val go = Runnable { waiting = null; if (!capsule.typing || capsule.note?.key == n.key) capsule.note = note }
        waiting = n.key to go; main.postDelayed(go, bannerTime())
    }
    private val main = android.os.Handler(android.os.Looper.getMainLooper()); private var waiting: Pair<String, Runnable>? = null
    private var aside: String? = null; private val back = Runnable { capsule.banner = false; aside = null }; private val peeked = mutableSetOf<String>()
    /** Android keeps a banner for five seconds, or longer if you asked for more time in its settings. The rest is for sliding in and out, measured on Android 17: gone 6.6 s after the message came. */
    private fun bannerTime() = getSystemService(android.view.accessibility.AccessibilityManager::class.java).getRecommendedTimeoutMillis(5_000, android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS) + 1_700L
    /** Whether Android shows its banner for this, by the same rules it uses. We never look at the screen for it. */
    private fun peeks(n: StatusBarNotification): Boolean {
        val o = n.notification; if (o.flags and Notification.FLAG_GROUP_SUMMARY != 0 && o.groupAlertBehavior == Notification.GROUP_ALERT_CHILDREN) return false
        if (runCatching { Settings.Global.getInt(contentResolver, "heads_up_notifications_enabled", 1) }.getOrDefault(1) == 0) return false
        if (!getSystemService(android.os.PowerManager::class.java).isInteractive || getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) return false
        val r = Ranking(); return currentRanking.getRanking(n.key, r) && r.importance >= NotificationManager.IMPORTANCE_HIGH && r.matchesInterruptionFilter() && r.suppressedVisualEffects and NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK == 0
    }
    private fun stepAside(n: StatusBarNotification) {
        if (n.packageName == packageName) return; val o = n.notification; val again = !peeked.add(n.key)
        if (n.isOngoing || o.category == Notification.CATEGORY_CALL || again && o.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0 || o.flags and Notification.FLAG_GROUP_SUMMARY != 0 || !peeks(n)) return
        capsule.banner = true; aside = n.key; main.removeCallbacks(back); main.postDelayed(back, bannerTime())
    }
    private val popped = mutableMapOf<String, Long>()
    override fun onNotificationRemoved(n: StatusBarNotification) { recount(); cardsChanged?.invoke(); HiLight.get(this).gone(n.key); if (capsule.alarm?.key == n.key) capsule.alarm = null; peeked -= n.key; if (waiting?.first == n.key) { main.removeCallbacks(waiting!!.second); waiting = null }; if (aside == n.key) { main.removeCallbacks(back); main.postDelayed(back, 400) }; lit -= n.key; popped -= n.key; if (capsule.note?.key == n.key) capsule.note = null; if (capsule.call?.key == n.key) capsule.call = null; if (capsule.rings == n.key) capsule.rings = null; if (capsule.record?.key == n.key) capsule.record = null; if (loads.remove(n.key) != null) capsule.loads = loads.values.toList(); if (timings.remove(n.key) != null) pickTimer() }
    /** Running before paused, countdowns before stopwatches, and the one that ends first. */
    private fun pickTimer() { capsule.timer = timings.values.minWithOrNull(compareBy({ it.zero == null }, { it.up }, { it.left() })) }

    private fun read(n: StatusBarNotification): Timing? = runCatching {
        val x = n.notification.extras ?: return null
        val title = x.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val actions = n.notification.actions.orEmpty().mapNotNull { a -> val i = a.actionIntent; val t = a.title?.toString(); if (i == null || t.isNullOrBlank() || a.remoteInputs != null) null else t to i }
        metric(x)?.let { (zero, paused, up, label) -> return Timing(n.key, label ?: title, zero, paused, up, actions, n.notification.contentIntent) }
        custom(n)?.let { (zero, paused, up) -> return Timing(n.key, title, zero, paused, up, actions, n.notification.contentIntent) }
        // The older kind: a clock that counts down to the notification's own time.
        if (!x.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN) || !x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) || n.notification.`when` <= 0) return null
        Timing(n.key, title, SystemClock.elapsedRealtime() + n.notification.`when` - System.currentTimeMillis(), 0, false, actions, n.notification.contentIntent)
    }.getOrNull()

    /** Some Clock versions only put the time in their own layout. Rebuild it out of sight and read its clock. */
    private fun custom(n: StatusBarNotification): Metric? {
        if ("clock" !in n.packageName) return null
        @Suppress("DEPRECATION") val views = n.notification.contentView ?: n.notification.bigContentView ?: return null
        fun find(v: View): Chronometer? = v as? Chronometer ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
        val clock = find(views.apply(this, null)) ?: return null
        val left = if (clock.isCountDown) clock.base - SystemClock.elapsedRealtime() else SystemClock.elapsedRealtime() - clock.base
        return if (n.notification.sortKey.orEmpty().contains("PAUSED")) Metric(null, left.coerceAtLeast(0), !clock.isCountDown, null) else Metric(clock.base, 0, !clock.isCountDown, null)
    }

    private data class Metric(val zero: Long?, val paused: Long, val up: Boolean, val label: String?)
    /** Android 16's live timers keep their time in these extras, not in the text. */
    private fun metric(x: Bundle): Metric? {
        @Suppress("DEPRECATION") val all = x.get("android.metrics") as? List<*> ?: return null
        val m = (all.getOrNull(x.getInt("android.metrics.criticalIndex", 0)) ?: all.firstOrNull()) as? Bundle ?: return null
        val v = m.getBundle("value") ?: return null
        val up = !v.getBoolean("countDown", false); val label = m.getString("label")?.takeIf { it.isNotBlank() }
        val zero = v.getLong("zeroElapsedRealtime", -1)
        return if (zero > 0) Metric(zero, 0, up, label) else if (v.containsKey("pausedDuration")) Metric(null, v.getLong("pausedDuration").coerceAtLeast(0), up, label) else null
    }
}
