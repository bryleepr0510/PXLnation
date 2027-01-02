/*
 * The way the camera is measured, and showing the capsule in an accessibility window, come from Expressive Cutout
 * (https://github.com/EvanKoe/expressive-cutout), Copyright (C) Evan Koehler and contributors, GPLv3. See BORROWED.md.
 * Changed 2026-12-29: the window is only as big as what it shows, and is removed when there is nothing to show.
 */
package com.glintwork.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.app.KeyguardManager
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import android.view.WindowManager.LayoutParams as LP
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlin.math.roundToInt

/** What Compose needs to run inside a plain window. */
internal class Owner : SavedStateRegistryOwner {
    val registry = LifecycleRegistry(this); private val saved = SavedStateRegistryController.create(this)
    init { saved.performRestore(null) }
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = saved.savedStateRegistry
}

/** Draws the capsule, the edge strips and the edge light, and handles the volume buttons. It asks Android for no screen content. Only while a module needs it, Android also tells it which app is in front. */
class CapsuleService : AccessibilityService() {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val capsule by lazy { Capsule.get(this) }
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private var owner: Owner? = null
    private val x by lazy { Extras.get(this) }; private val doer by lazy { Doer(this) }; private val strips by lazy { Strips(this, doer) }; private val glow by lazy { Glow(this) }; private val buttons by lazy { Buttons(this, doer) }
    override fun onKeyEvent(e: android.view.KeyEvent) = buttons.on(e)
    private var view: ComposeView? = null
    private var closing: Job? = null; private var fading: Job? = null; private var unplug: Job? = null
    private var receiver: BroadcastReceiver? = null

    private var locked by mutableStateOf(false); private var lit by mutableStateOf(true)
    private val alerts by lazy { Alerts.get(this) }; private val awake by lazy { Awake(this) }; private val pocket by lazy { Pocket(this, scope) }
    private val disp by lazy { Displays.get(this) }; private val shorts by lazy { Shorts(this, doer) }
    private val mics = object : android.media.AudioManager.AudioRecordingCallback() { override fun onRecordingConfigChanged(l: List<android.media.AudioRecordingConfiguration>) { capsule.mic = l.isNotEmpty() } }
    private val extra by lazy { Extra(this, scope, doer, { lit }, { locked }, { sideways }, { navPill.lift() }, { navPill.covered() }) }
    private val extra2 by lazy { Extra2(this, scope, { lit }, { locked }) }
    private val nav by lazy { NavLook.get(this) }; private val navPill by lazy { NavPill(this) { doer.run(it) } }
    private val homeApp by lazy { packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName }; private var screen = ""
    private var navAway by mutableStateOf(false)
    private val glass by lazy { GlassLook.get(this) }; private var glassAway by mutableStateOf(false); /** Counts turns and folds, because the sides are somewhere else afterwards. */ private var turns by mutableStateOf(0); private val glassOn get() = GlassReady && glass.on && Link.helper != null && lit && !locked && !sideways && !saver && (glass.apps.mode == 0 || glass.apps.allows(front))
    private val navShown get() = !navAway && nav.on && nav.gestures && lit && (!locked || nav.lock); private val navHears get() = navShown && !nav.quiet && nav.hears && !saver && capsule.song?.playing == true
    private val deck by lazy { Deck(this, scope, { locked }, { navPill.lift() }) { navPill.spread(it) } }; private val deckLook by lazy { DeckLook.get(this) }
    private var sideways by mutableStateOf(false)
    private var open by mutableStateOf(false)
    private var shown by mutableStateOf(false)
    /** While the phone rings, nothing may cover Answer and Decline. */
    private var loud by mutableStateOf(false); private val ringing get() = loud || capsule.rings != null
    private val modes = android.media.AudioManager.OnModeChangedListener { loud = it == android.media.AudioManager.MODE_RINGTONE }
    /** Swiped away. It stays away until something new starts. */
    private var hidden by mutableStateOf<String?>(null)
    /** A paused song leaves after a while. */
    private var stale by mutableStateOf(false)
    /** The call that just ended. It stays for a moment, so the light can fade out. */ private var parted by mutableStateOf<NoteItem?>(null)
    private var touched by mutableIntStateOf(0)
    /** A timer that ran out a minute ago. The Clock app may keep its notification for hours. */
    private var over by mutableStateOf(false)

    private fun px(v: Float) = (v * resources.displayMetrics.density).roundToInt()
    private val k by lazy { CapLook.get(this) }; private val cards by lazy { CapCards.get(this) }; private val moments by lazy { Moments(this, scope) }
    /** One of several things, picked by its circle. It goes first until the capsule closes. */
    /** The only one to show while a card is open, after a tap on its own pill. */
    private var only by mutableStateOf<String?>(null); private var wideWin by mutableStateOf(false); private var saver by mutableStateOf(false); private var low by mutableStateOf(false)
    /** Status icons may step aside, but never a battery that is running out. */
    private val roomy get() = k.clear && Link.helper != null && !saver && !low && !locked
    private var picked by mutableStateOf<String?>(null); private var timerMost = 0L
    /** Tapped at the camera while nothing showed. The capsule comes for as long as it is open. */ private var asked by mutableStateOf(false)
    /** Opened with a finger, not by a call, an alarm or a message. Only then your apps come along. */ private var byHand by mutableStateOf(false)
    private var typing: Boolean
        get() = capsule.typing
        set(v) { capsule.typing = v }
    /** With [all], also what the app in front already shows itself. */
    private fun view(all: Boolean = false): Show { if (capsule.example) return Example
        val cam = disp.dots && capsule.cam; val mic = disp.dots && capsule.mic; val first = mutableListOf<Item>(); val l = mutableListOf<Item>()
        if (!locked) capsule.moment?.let { first += it }
        // A timer that has run out already has its own card.
        if (!locked && capsule.ours) capsule.alarm?.takeIf { !(capsule.timers && !over && capsule.timer?.id == it.key) }?.let { first.add(0, it) }
        capsule.power?.takeIf { capsule.charging }?.let { first += PowerItem(it) }
        if (!locked) { (capsule.call ?: parted)?.takeIf { k.calls }?.let { l += it }; capsule.record?.takeIf { k.record }?.let { l += it }; capsule.note?.takeIf { k.notes }?.let { l += it }; l += capsule.loads.filter { if (it.live) k.live else k.progress }.take(4) } else capsule.note?.takeIf { k.notes }?.locked(k.lockSay)?.let { l += it }
        capsule.level?.takeIf { k.volume }?.let { l += it }
        capsule.timer?.takeIf { capsule.timers && !over && (!locked || it.id.contains("clock")) }?.let { l += TimerItem(it, timerMost) }
        capsule.song?.takeIf { capsule.music && !stale && (it.playing || capsule.call == null || !k.calls) }?.let { l += SongItem(it) }
        x.torch?.takeIf { k.torch }?.let { l += TorchItem(it.first, it.second) }
        if (cam || mic) l += DotsItem(cam, mic)
        capsule.net?.takeIf { k.net && !locked }?.let { l += it }
        Order.note(l); if (k.ownApp && !all && !open && !locked && front.isNotEmpty()) l.removeAll { of(it, front) && !(capsule.ours && it.kind == "note") }
        // The call's own screen already has every button, and our cards would cover it.
        if (!all && !locked && !ringing) l.removeAll { it.kind == "call" && of(it, front) }
        val all = (first + l.sortedBy { k.rank(it.kind) }.sortedBy { it.id != picked }).filter { !locked || it.kind == "dots" || it.kind !in k.lockHide.split(',') }
        // With nothing going on, your own cards may keep a small capsule around.
        if (ringing) return Show(listOfNotNull(capsule.call?.takeIf { k.calls && !locked && !(capsule.ringBanner && capsule.rings != null) }), false, false, !locked)
        if (open) only?.let { o -> val i = all.firstOrNull { alone(it, o) }; if (i != null) alone = i; (i ?: alone?.takeIf { alone(it, o) })?.let { return Show(listOf(it), cam, mic, false) } }
        if (all.isNotEmpty()) return arrange(all, k, cam, mic, !locked, roomy, picked).also { it.ending = parted != null && capsule.call == null; it.locked = locked; it.dock = byHand && !locked && k.dock }
        val mine = if (!locked && (asked || k.rest == "cards")) cards.all.firstOrNull()?.let(::CardItem) else null
        return Show(listOfNotNull(mine ?: if (asked) DayItem(today()) else null), cam, mic, !locked).also { it.locked = locked; it.dock = byHand && !locked && k.dock }
    }
    /** The card that is open by itself. It stays as it was while it closes, so ending it doesn't open all the others. */
    private var alone: Item? = null
    /** A card opened by itself, and has its own time. */
    private var nudged = false
    /** The next song keeps the music card. */
    private fun alone(i: Item, id: String) = i.id == id || i is SongItem && id.startsWith("song|")
    private fun ended(o: String) = when { o.startsWith("song|") -> capsule.song == null; o.startsWith("record|") -> capsule.record == null; o.startsWith("call|") -> capsule.call == null; o.startsWith("timer|") -> capsule.timer?.let { "timer|${it.id}" } != o; o.startsWith("progress|") -> capsule.loads.none { it.id == o }; else -> false }
    /** Whether this comes from the app [pkg]. */
    private fun of(i: Item, pkg: String) = when (i) { is SongItem -> i.s.id.substringBefore('|') == pkg; is NoteItem -> i.pkg == pkg; is TimerItem -> "|$pkg|" in i.t.id; else -> false }
    /** Swiped away, with nothing new since. One of several ending is nothing new. */
    private fun sent(v: Show) = hidden?.lines()?.containsAll(v.id.lines()) == true
    /** Something you swiped away that a swipe at the camera may bring back. */
    private val waits get() = k.returns && hidden != null && !capsule.example && view().let { !it.empty && sent(it) }
    private fun wanted(): Boolean { val v = view(); return capsule.on && (!capsule.banner || open || capsule.example) && (!ringing || v.items.any { it.kind == "call" }) && (!locked || k.lock && lit) && (!sideways || k.landscape) && !v.empty && (capsule.example || asked && open || (k.apps.mode == 0 || k.apps.allows(front)) && (v.items.any { it.kind in Show.passing } || !sent(v))) }

    override fun onServiceConnected() {
        // Created here first. A state that is born while another one is being read makes Compose crash.
        Link.helper; Sound.live
        capsule.live = true
        locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        getSystemService(android.media.AudioManager::class.java).run { addOnModeChangedListener(mainExecutor, modes); loud = mode == android.media.AudioManager.MODE_RINGTONE }
        sideways = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { when (i.action) {
                Intent.ACTION_SCREEN_OFF -> { gate.screenOff(); freezeGroup(this@CapsuleService); rules.fire("off"); lit = false; alerts.keep(false); locked = true; open = false }
                Intent.ACTION_SCREEN_ON -> { lit = true; locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked }
                Intent.ACTION_USER_PRESENT -> { locked = false; rules.fire("unlock"); moments.say("unlock"); extra.unlocked(); Tones.play(this@CapsuleService, "unlock"); if (front.isNotEmpty() && watching) gate.front(front) }
                Intent.ACTION_BATTERY_CHANGED -> { val now = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1); val was = battery; battery = now; nav.battery = now to (i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0); low = now in 0..15 && i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == 0; extra2.battery(now, i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0); if (was != now) redrawWidgets(this@CapsuleService, "battery"); if (was >= 0 && i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == 0) rules.fire("low") { r -> r.with.toIntOrNull()?.let { was > it && now <= it } == true } }
                "android.media.VOLUME_CHANGED_ACTION" -> if (k.volume && i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) == 3) { val a = getSystemService(android.media.AudioManager::class.java); val v = a.getStreamVolume(3); if (v != i.getIntExtra("android.media.EXTRA_PREV_VOLUME_STREAM_VALUE", -1)) capsule.level = VolumeItem(v, a.getStreamMaxVolume(3)) }
                android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> saver = getSystemService(android.os.PowerManager::class.java).isPowerSaveMode
                Intent.ACTION_POWER_CONNECTED -> { plugged(); extra.plugged(); Tones.play(this@CapsuleService, "plug"); rules.fire("plug") }
                Intent.ACTION_POWER_DISCONNECTED -> { Tones.play(this@CapsuleService, "unplug"); rules.fire("unplug"); unplug?.cancel(); capsule.power = null }
            } }
        }.also { registerReceiver(it, IntentFilter().apply { saver = getSystemService(android.os.PowerManager::class.java).isPowerSaveMode; listOf(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED, Intent.ACTION_SCREEN_OFF, Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT, Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED, Intent.ACTION_BATTERY_CHANGED, "android.media.VOLUME_CHANGED_ACTION").forEach(::addAction) }) }
        announce()
        scope.launch { snapshotFlow { wanted() }.collect { if (it) show() else hide() } }
        scope.launch { snapshotFlow { spareSpot() }.collect { spare.place(it) } }
        // Ready before you open it, so the icons don't turn up one by one.
        scope.launch { snapshotFlow { if (k.dock) k.dockApps else "" }.collectLatest { dockLoad(this@CapsuleService, it) } }
        // Once nothing is left to show, a song you swiped away may come back the next time it starts.
        scope.launch { snapshotFlow { view(true).id.isEmpty() }.collect { if (it) hidden = null } }
        scope.launch { snapshotFlow { open }.collect { if (!it) { typing = false; picked = null; asked = false; if (only != null) scope.launch { delay(260); if (!open) only = null } }; resize(it) } }
        scope.launch { snapshotFlow { listOf(typing, locked, k.lockTouch, k.lockDown, k.dx, k.dy, k.tall, k.wide, k.circles, k.blur, k.alpha, k.openWide, k.notes, k.moments.isNotBlank(), sideways, wideWin) }.drop(1).collect { view?.let { runCatching { wm.updateViewLayout(it, params(open)) } } } }
        scope.launch { snapshotFlow { k.moments.isNotBlank() && capsule.on }.collect { moments.listen(it) } }
        // A notification leaves by itself, unless you are reading it.
        scope.launch { var last: Pair<NoteItem, Boolean>? = null
            // Only if the capsule was showing the call, not when the Phone app itself was on the screen.
            snapshotFlow { capsule.call?.let { it to !of(it, front) } }.collectLatest { c -> val (was, seen) = last ?: (null to false); last = c; parted = null; if (c == null && was?.since != null && seen && !open && k.haloCalls && k.halo > 0 && android.animation.ValueAnimator.areAnimatorsEnabled()) { parted = was; try { delay(900) } finally { parted = null } } } }
        scope.launch { snapshotFlow { ringing }.collect { if (it) open = false } }
        // In place of Android's pop-up, a call or an alarm shows its buttons right away.
        scope.launch { snapshotFlow { if (!capsule.ours) null else if (ringing) capsule.call?.key else capsule.alarm?.key }.collect { if (it != null) { typing = false; only = null; byHand = false; open = true } else if (urgent) open = false; urgent = it != null } }
        scope.launch { snapshotFlow { takesOver() }.collect(::popUps) }
        scope.launch { snapshotFlow { capsule.note }.collectLatest { n -> if (n != null) { if (k.notesOpen && !locked && !open) { byHand = false; open = true }; delay(k.notesFor * 1000L); while (open) delay(500); capsule.note = null } } }
        scope.launch { snapshotFlow { capsule.level }.collectLatest { if (it != null) { delay(2_000); while (open) delay(500); capsule.level = null } } }
        scope.launch { snapshotFlow { k.net && capsule.on && lit && !locked }.collectLatest { on -> if (!on) capsule.net = null else { var d = android.net.TrafficStats.getTotalRxBytes(); var u = android.net.TrafficStats.getTotalTxBytes(); var quiet = 9
            while (true) { delay(2_000); val a = android.net.TrafficStats.getTotalRxBytes(); val b = android.net.TrafficStats.getTotalTxBytes(); val n = NetItem((a - d) / 2, (b - u) / 2); d = a; u = b; if (maxOf(n.down, n.up) >= k.netOver * 100_000L) quiet = 0 else quiet++; capsule.net = if (quiet < 3) n else null } } } }
        scope.launch { snapshotFlow { capsule.song?.let { it.id to it.playing } }.collect { s -> fading?.cancel(); stale = false; if (s?.second == false) fading = scope.launch { if (k.paused > 0) { delay(k.paused * 1000L)
            // Never while it is open, so Play doesn't vanish under a finger. Once gone, a tap doesn't bring it back.
            snapshotFlow { open }.first { !it }; stale = true } } } }
        scope.launch { snapshotFlow { capsule.timer }.collectLatest { t -> if (t == null) timerMost = 0 else timerMost = maxOf(timerMost, t.left())
            val wait = t?.zero?.takeIf { !t.up }?.let { it + 60_000 - android.os.SystemClock.elapsedRealtime() }
            over = wait != null && wait <= 0; if (wait != null && wait > 0) { delay(wait); over = true }
        } }
        // An open card closes by itself, so it never stays in the way.
        scope.launch { snapshotFlow { open to touched }.collect { closing?.cancel(); if (it.first && k.closes > 0) closing = scope.launch { delay(maxOf(k.closes, if (nudged) k.nudgeFor else 0) * 1000L); while (typing || urgent) delay(1000); open = false } } }
        scope.launch { snapshotFlow { open && only?.let(::ended) == true }.collect { if (it) open = false } }
        ears.start(); rules.alarm()
        doer.cards = { deck.flip() }; CapsuleListener.cardsChanged = { scope.launch { deck.changed() } }
        // A call or a dark screen needs the room, and a phone that was just locked shows no cards meant for an open one.
        scope.launch { snapshotFlow { listOf(lit, ringing, locked, deckLook.on, capsule.hears) }.drop(1).collect { if (deck.up) deck.hide(!(it[0] as Boolean) || it[2] as Boolean) } }
        doer.capsule = { act("cap:open") }; doer.onCamera = { capsule.cam = it }; doer.start(); x.act = { scope.launch { doer.run(it) } }; x.auto = { scope.launch { doer.run(it, true) } }
        getSystemService(android.media.AudioManager::class.java).let { a -> a.registerAudioRecordingCallback(mics, null); capsule.mic = a.activeRecordingConfigurations.isNotEmpty() }
        scope.launch { snapshotFlow { listOf(disp.shorts && locked && lit, disp.shortLeft, disp.shortRight) }.collect { shorts.show(it[0] as Boolean) } }
        // Icons the capsule would cut through step aside, and come back a moment after it's narrow again.
        scope.launch { snapshotFlow { roomy }.collect { capsule.makesRoom = it } }
        scope.launch { snapshotFlow { (disp.tidy && shown && (!disp.tidyOpen || open) || roomy && shown && lit && capsule.span.first in 1 until capsule.iconsEnd(this@CapsuleService)) to Link.helper }.collectLatest { (on, h) -> if (!on) delay(if (lit) 400 else 0); runCatching { h?.tidyStatusBar(on) } } }
        // The window makes room before the second pill comes out, and shrinks after it is gone.
        scope.launch { snapshotFlow { view().second != null }.collectLatest { if (!it) delay(rest); wideWin = it } }
        scope.launch { snapshotFlow { (shown && lit && (view().let { it.second != null && it.roomy } || roomy && capsule.span.let { it.last - it.first } > 158 * resources.displayMetrics.density)) to Link.helper }.collectLatest { (on, h) -> if (!on) delay(if (lit) 260 else 0); runCatching { h?.hideIcons(on) } } }
        // Android's own chip goes away for the apps we show, and comes back when this is turned off.
        scope.launch { snapshotFlow { Triple(k.oneChip && capsule.on, capsule.chips, Link.helper) }.collect { (on, now, h) -> if (h != null) chips(h, on, now) } }
        // If the helper dies, for example because Android needed the memory, bring it back. Not when you stopped it yourself, and only a few tries.
        scope.launch { snapshotFlow { Link.helper == null }.collectLatest { gone -> if (gone) for (wait in listOf(8_000L, 60_000L, 600_000L)) { delay(wait)
            if (Link.stopped || !(needsHelper(this@CapsuleService) || k.split != "never" && k.clear) || !Wireless.paired(this@CapsuleService)) continue
            val bad = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Wireless.startHelper(applicationContext, 4000) }; Link.log(if (bad == null) "helper is back" else "helper not back yet: $bad") } } }
        // Something live that is nearly there opens its card by itself, once.
        scope.launch { val was = mutableMapOf<String, Float>(); snapshotFlow { capsule.loads.filter { it.live } }.collect { l -> was.keys.retainAll(l.map { it.id }.toSet())
            l.forEach { i -> val p = i.progress ?: return@forEach; val before = was.put(i.id, p); if (before != null && before < .9f && p >= .9f && p < 1f && k.nudge && k.live && getSystemService(android.app.NotificationManager::class.java).currentInterruptionFilter == android.app.NotificationManager.INTERRUPTION_FILTER_ALL && !open && !locked && lit && !sideways && shown) { nudged = true; val t = ++touched; only = i.id; open = true; scope.launch { delay(k.nudgeFor * 1000L); if (only == i.id && touched == t) open = false; nudged = false } } } } }
        // The bars follow the real sound, but only while someone can see them.
        scope.launch { snapshotFlow { capsule.song?.takeIf { it.playing && !capsule.example && (shown && lit && capsule.music || extra.music || navHears) }?.id?.substringBefore('|') to Link.helper }.collect { (app, h) -> Sound.listen(h, app) } }
        // Android only says which app is in front while a module needs to know.
        scope.launch { snapshotFlow { watching }.collect { w -> serviceInfo = serviceInfo?.apply { eventTypes = if (w) AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED else 0 } ?: return@collect; if (!w) { front = ""; nightFor(this@CapsuleService, "") } } }
        // Moving the slider makes the real strip bulge for a moment, so you see what you choose.
        // Glitter at the edges moves when something happens: the screen comes on, something arrives, or an app opens. Something that leaves is no news, or every pop-up would count twice.
        scope.launch { var was: Triple<Boolean, Boolean, Set<String>>? = null; snapshotFlow { Triple(lit, locked, view().items.map { it.id }.toSet()) }.collect { now -> val old = was; was = now; if (old == null || old.first != now.first || old.second != now.second) stir("screen") else if (!old.third.containsAll(now.third)) stir("news") } }
        scope.launch { snapshotFlow { x.rests }.drop(1).collect { stir("setting") } }
        scope.launch { snapshotFlow { x.lensForce }.drop(1).collectLatest { strips.demo(true); delay(900); strips.demo(false) } }
        scope.launch { snapshotFlow { listOf(x.edges && !locked && (!sideways || x.stripSide) && (x.stripApps.mode == 0 || x.stripApps.allows(front)), x.seen, x.left.on, x.left.place, x.left.tall, x.right.on, x.right.place, x.right.tall, x.thick, x.stripColor, x.stripAlpha, x.stripMatch, if (x.stripMatch) listOf(nav.hue, nav.body) else 0, x.stripSparkle, x.stripLens, if (x.stripSparkle) listOf(nav.follows, nav.hue, CapLook.get(this@CapsuleService).run { listOf(halo, haloLevel, glitter, glitterSize, haloStyle, holeSpin) }) else 0, saver, x.touchWide, x.stripBy) }.collect { strips.calm = saver; strips.draw(it[0] as Boolean) } }
        scope.launch { snapshotFlow { x.flashes }.drop(1).collect { if (!getSystemService(android.os.PowerManager::class.java).isInteractive) { if (x.glowDark) DarkLight.show(this@CapsuleService, x.flashFrom) else Link.log("stays dark: switched off") } else if (x.glowLocked || !Locked.now(this@CapsuleService)) glow.light(x.glowLook, x.flashColor) else Link.log("no edge light: locked") } }
        nav.measure(this); navPill.atHome = { screen.isEmpty() || screen == homeApp }
        // Leaves with Android's own pill in full screen, and takes its touches along.
        scope.launch { snapshotFlow { nav.on && nav.full && nav.gestures && lit && !locked }.collectLatest { on -> navAway = false; while (on) { navAway = withContext(Dispatchers.Default) { navPill.covered() }; delay(500) } } }
        // Android's own bars stay straight, so the clock and the battery are easy to read.
        scope.launch { snapshotFlow { glassOn }.collectLatest { on -> glassAway = false; while (on) { glassAway = withContext(Dispatchers.Default) { navPill.covered() }; delay(500) } } }
        scope.launch { snapshotFlow { listOf(glassOn && !glassAway, glass.wide, glass.force, glass.side, turns, Link.helper) }.collectLatest { l -> if (l[0] as Boolean) delay(40); glaze(l[0] as Boolean) } }
        scope.launch { snapshotFlow { listOf(navShown, nav.quiet, nav.style, nav.one, nav.two, nav.three, nav.wide, nav.thick, nav.power, nav.moves, nav.rim, nav.match, nav.follows, nav.below, nav.nudge, nav.full, nav.battery, nav.act("tap"), nav.act("hold"), nav.act("twice"), sideways) }.collect { navPill.draw(it[0] as Boolean) } }
        scope.launch { snapshotFlow { Triple(navHears && Sound.live, saver, if (navShown && nav.match) view().pulse else Pulse.None) }.collect { (m, s, c) -> navPill.now(m, s, c) } }
        scope.launch { snapshotFlow { alerts.pocket && lit }.collect { pocket.listen(it) } }
        scope.launch { snapshotFlow { alerts.awake to (alerts.awakeApps.has(front) && !locked && (!alerts.awakePlugged || capsule.charging)) }.collectLatest { (t, app) -> awake.set(t != 0L || app); if (t > 0) { delay(t - android.os.SystemClock.elapsedRealtime()); alerts.awake = 0 } } }
        // Android sends button presses only while a module needs them.
        scope.launch { snapshotFlow { x.keys || x.steps || extra2.x.vol }.collect { want -> buttons.clear(); serviceInfo = serviceInfo?.apply { flags = if (want) flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS else flags and AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS.inv() } ?: return@collect } }
        extra.start(); extra2.start()
        capsule.comeBack(this, 0)
    }
    /**
     * Compose only tells anyone about changed values once a screen has started it. After a phone restart or an update
     * no screen is open, so without this the capsule would never hear that a song started.
     */
    private var writes: ObserverHandle? = null
    private fun announce() {
        val due = java.util.concurrent.atomic.AtomicBoolean()
        writes?.dispose()
        writes = Snapshot.registerGlobalWriteObserver { if (due.compareAndSet(false, true)) scope.launch { due.set(false); Snapshot.sendApplyNotifications() } }
    }
    private fun plugged() {
        unplug?.cancel()
        unplug = scope.launch {
            delay(1200) // The charger needs a moment before Android can say how long it takes.
            val b = getSystemService(BatteryManager::class.java)
            capsule.power = Power(level(b), b.computeChargeTimeRemaining().takeIf { it > 0 }?.let { (it / 60_000).toInt() })
            delay(5_000); while (open) delay(500); capsule.power = null
        }
    }

    /** The same number the status bar shows. */
    private fun level(b: BatteryManager): Int {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)); val now = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        return if (now >= 0) now * 100 / (i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1) else b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    /** The camera hole, in pixels from the top left of the screen. */
    private fun camera(): RectF? {
        val cut = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.cutout ?: return null
        cut.cutoutPath?.let { p -> val r = RectF(); p.computeBounds(r, true); if (!r.isEmpty) return r }
        return cut.boundingRectTop.takeIf { !it.isEmpty }?.let(::RectF)
    }
    /** The camera, measured from the middle of the screen because the capsule's window is centered there, or null when it isn't a round hole near the middle. */
    private fun eye(): RectF? { val r = camera() ?: return null; val screen = wm.maximumWindowMetrics.bounds.width(); if (kotlin.math.abs(r.centerX() - screen / 2f) > px(40f) || r.width() > px(60f) || r.width() < px(8f)) return null
        return RectF(r).apply { val half = width() / 2; val x = centerX() - screen / 2f; val y = centerY(); set(x - half, y - half, x + half, y + half) } }
    private val dy get() = k.dy + if (locked) k.lockDown else 0
    private class Spot(val top: Int, val height: Int)
    private fun spot(): Spot {
        val cam = camera(); val screen = wm.maximumWindowMetrics.bounds.width()
        // Only a camera near the middle can sit inside the capsule.
        if (cam == null || kotlin.math.abs(cam.centerX() - screen / 2f) > px(40f)) return Spot(px(4f + dy), (px(40f) * k.tall / 100f).toInt())
        val h = ((cam.height() + px(16f)).toInt().coerceIn(px(36f), px(54f)) * k.tall / 100f).toInt()
        return Spot((cam.centerY() - h / 2f + px(dy.toFloat())).toInt().coerceAtLeast(0), h)
    }
    private fun params(big: Boolean): LP {
        val s = spot(); val screen = wm.maximumWindowMetrics.bounds.width()
        val w = if (big) minOf(screen, px(440f)) else if (wideWin) screen else minOf(screen, px(widest(k) + 2 * AIR + 2 * kotlin.math.abs(k.dx)) + 2 * k.circles * (s.height + px(6f)))
        val h = if (big) (if (k.cards == "apart" && only == null && view().items.size > 1) maxOf(s.top + px(560f), wm.maximumWindowMetrics.bounds.height() - px(24f)) else s.top + px(560f)) else s.top + s.height + px(AIR + 160f) // Room for the text area below the camera. Touches there go through.
        return LP(w, h, LP.TYPE_ACCESSIBILITY_OVERLAY, (if (typing && big) 0 else LP.FLAG_NOT_FOCUSABLE) or (if (big && k.blur > 0) LP.FLAG_BLUR_BEHIND else 0) or (if (locked && !k.lockTouch) LP.FLAG_NOT_TOUCHABLE else 0) or LP.FLAG_NOT_TOUCH_MODAL or LP.FLAG_WATCH_OUTSIDE_TOUCH or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS or LP.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; layoutInDisplayCutoutMode = LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0; windowAnimations = 0; setCanPlayMoveAnimation(false); title = "PXLnation capsule"; if (big && k.blur > 0) blurBehindRadius = px(k.blur / 3f); softInputMode = LP.SOFT_INPUT_ADJUST_NOTHING
        }
    }

    private val spare by lazy { CameraTouch(this, ::act) { waits.also { if (it) hidden = null } } }
    /** Tap, Hold and Double tap at the camera keep working while the capsule is away, unless a call rings or the lock screen shouldn't react. */
    private fun spareSpot(): android.graphics.Rect? {
        if (!capsule.on || !k.always && !waits || wanted() || ringing || capsule.banner || !lit || sideways || locked && !(k.lock && k.lockTouch) || k.apps.mode != 0 && !k.apps.allows(front)) return null
        if (!waits && listOf(k.tap, k.hold, k.twice).all { it == "none" }) return null
        val s = spot(); val mid = eye()?.centerX() ?: 0f; val x = (wm.maximumWindowMetrics.bounds.width() / 2f + mid).toInt(); val half = px(36f)
        return android.graphics.Rect(x - half, 0, x + half, s.top + s.height)
    }
    private var soft: SoftBlur? = null
    private var ending: Job? = null; private var shrinking: Job? = null
    private fun show() {
        ending?.cancel(); hidden = null
        if (view != null) { shown = true; return }
        val o = Owner(); val d = resources.displayMetrics.density
        val soft = runCatching { SoftBlur(this).also { it.open() } }.onFailure { Link.log("no soft blur, using the tint: $it") }.getOrNull(); this.soft?.close(); this.soft = soft
        val v = ComposeView(this).apply {
            setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
            setOnTouchListener { _, e -> if (e.action == android.view.MotionEvent.ACTION_OUTSIDE && !typing) open = false; false } // Every key on the keyboard is a touch outside, too.
            setContent {
                // While it leaves, keep drawing the last thing it showed.
                var last by remember(locked) { mutableStateOf(view()) }
                val now = view(); if (wanted()) last = now; val show = if (wanted()) now else last
                val at = remember(dy, k.tall, sideways) { spot() }; val cam = remember(sideways) { eye() }
                CapTheme(k, show.song) {
                    Island(show, k, shown, open, (at.top / d).dp, (at.height / d).dp, Hands(::act, { open = false }, { if (open) open = false else if (capsule.note != null) capsule.note = null else hidden = view().id }, { touched++ }, { picked = it.id; byHand = true; open = true; touched++ }, { typing = it }, { only = it.id; open = true; touched++ }), cam, true, soft)
                }
            }
        }
        runCatching { wm.addView(v, params(open)) }.onFailure { Link.log("capsule cannot draw: $it"); return }
        owner = o; view = v; o.registry.currentState = Lifecycle.State.RESUMED
        shown = true
    }
    private fun act(id: String) { if (id == "cap:open") { if (!open) { if (!wanted()) { hidden = null; asked = true }; byHand = true }; open = !open; touched++
        // Off, sideways or ringing: there is no capsule to open.
        if (open && !wanted()) { open = false; asked = false } } else doer.run(id) }
    private fun today() = android.text.format.DateFormat.format(android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "EEEEMMMMd"), System.currentTimeMillis()).toString()
    /** How long the capsule needs to leave. Slower animations, here or in Android, must not cut it off. */
    private val rest get() = ((55_000L / k.speed.coerceAtLeast(50)).coerceAtLeast(600L) * android.animation.ValueAnimator.getDurationScale().coerceAtLeast(1f)).toLong()
    private fun hide() {
        open = false; shown = false
        ending?.cancel(); ending = scope.launch { delay(rest); drop() }
    }
    private fun drop() { soft?.close(); soft = null; view?.let { runCatching { wm.removeViewImmediate(it) } }; owner?.registry?.currentState = Lifecycle.State.DESTROYED; view = null; owner = null }
    /** The window grows before the card opens and shrinks after it has closed, so it never blocks more of the screen than it needs. */
    private fun resize(big: Boolean) {
        shrinking?.cancel()
        val v = view ?: return
        if (big) runCatching { wm.updateViewLayout(v, params(true)) } else shrinking = scope.launch { delay(rest); view?.let { runCatching { wm.updateViewLayout(it, params(false)) } } }
    }

    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); turns++; moments.theme(c); nav.measure(this); scope.launch { delay(600); nav.measure(this@CapsuleService) }; sideways = c.orientation == Configuration.ORIENTATION_LANDSCAPE }
    /** The helper whose glass already hangs on the screen. */ private var hung: IHelper? = null; private var pane: android.view.SurfaceControl? = null
    /** Android holds whatever is hung there until this service ends. So that is one empty frame of our own, and every helper's glass goes inside it and can leave again. */
    private var wall: android.view.SurfaceControl? = null
    private fun unhang() { pane?.let { p -> runCatching { android.view.SurfaceControl.Transaction().use { it.reparent(p, null).apply() }; p.release() } }; pane = null; hung = null }
    private fun glaze(on: Boolean) { val h = Link.helper; if (h !== hung) unhang(); if (h == null) return; runCatching { if (!on) return@runCatching h.glass(0, 0, 0, 0, 0, 0)
        if (hung !== h) { val w = wall ?: android.view.SurfaceControl.Builder().setName("PXLnation wall").build().also { attachAccessibilityOverlayToDisplay(android.view.Display.DEFAULT_DISPLAY, it); wall = it }
            val p = h.glassFrame(); android.view.SurfaceControl.Transaction().use { it.setVisibility(w, true).reparent(p, w).apply() }; pane = p; hung = h }
        val m = getSystemService(WindowManager::class.java).maximumWindowMetrics; val bars = m.windowInsets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars())
        h.glass((glass.wide * resources.displayMetrics.density).toInt(), glass.force, when (glass.side) { "left" -> 1; "right" -> 2; else -> 3 }, m.bounds.width(), bars.top, m.bounds.height() - bars.bottom) }.onFailure { Link.log("glass: $it") } }
    private val watching get() = navShown || deck.up || k.ownApp && capsule.on || capsule.call != null && k.calls && capsule.on || k.apps.mode != 0 || disp.night || extra2.x.profiles || disp.rateApps.isNotEmpty() || GlassReady && glass.on && glass.apps.mode != 0 || alerts.awakeApps.isNotEmpty() || x.edges && x.stripApps.mode != 0 || gates.lock || gates.pause || rules.seesApps
    private val gates by lazy { Gates.get(this) }; private val gate by lazy { Gate(this) }; private val rules by lazy { Rules.get(this) }; private val ears by lazy { Ears(this) }
    private var front by mutableStateOf(""); private var battery = -1
    private val keyboards by lazy { getSystemService(android.view.inputmethod.InputMethodManager::class.java).inputMethodList.map { it.packageName }.toSet() }
    private fun stir(why: String) { if (lit) { Link.log("light: $why"); navPill.stir(); strips.stir() } }
    /** The screen that was in front last, so the light only wakes for another one. */ private var stage = ""
    /** The only thing read from an event is the name of the app that came to the front. */
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        val pkg = e?.packageName?.toString() ?: return
        // Toasts, pop-ups, the keyboard and the notification panel send this too. Only another screen wakes the light.
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg != "com.android.systemui" && pkg != "android" && pkg !in keyboards) { val kind = e.className?.toString().orEmpty(); val now = "$pkg/$kind"
            if (now != stage && !kind.startsWith("android.") && (pkg != packageName || kind == MainActivity::class.java.name)) { stage = now; if (pkg != packageName) stir("app") } }
        // The notification panel lies under Skyline's touch area. While it is down, swipes have to reach it. Any app that comes to the front means it is gone.
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) { if (pkg != "com.android.systemui") { if (pkg != packageName) navPill.aside(false) } else if (e.contentChangeTypes and AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED != 0) navPill.aside(true) else if (e.contentChangeTypes and AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED != 0) navPill.aside(false) }
        // A new screen in front: the home app at the start of a swipe, and again, or the next app, at its end.
        // The notification cards are ours and lie over an app. They are no app themselves, or closing them would look like a swipe home and Skyline would leave.
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && navShown && pkg != "com.android.systemui" && pkg != "android" && pkg !in keyboards && e.className?.startsWith("android.") == false && !(pkg == packageName && deck.up && e.className != MainActivity::class.java.name)) { val starts = pkg == homeApp && screen.isNotEmpty() && screen != homeApp; screen = pkg; if (starts) navPill.swiped() else navPill.settled() }
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || pkg == front || pkg == "com.android.systemui" || pkg == "android" || pkg in keyboards) return
        // Pop-ups, toasts and our own drawings also send this. Only a real screen means that the app is open.
        val kind = e.className?.toString().orEmpty(); if (kind.startsWith("android.widget.") || kind.startsWith("android.view.") || kind.startsWith("android.app.") && kind.endsWith("Dialog") || pkg == packageName && !kind.endsWith("Activity")) return
        val before = front; front = pkg; if (before.isNotEmpty() && pkg != before) deck.passed(); if (open && capsule.call?.pkg == pkg) open = false // The call screen needs the room.
        nightFor(this, pkg); rateFor(this, pkg); extra2.profiles.front(pkg); gate.front(pkg)
        if (pkg != packageName) { rules.fire("close") { it.with.has(before) && !it.with.has(pkg) }; rules.fire("open") { it.with.has(pkg) } }
    }
    override fun onInterrupt() {}
    override fun onUnbind(i: Intent?): Boolean { stop(); return super.onUnbind(i) }
    override fun onDestroy() { runCatching { getSystemService(android.media.AudioManager::class.java).removeOnModeChangedListener(modes) }; stop(); super.onDestroy() }
    private fun chips(h: IHelper, on: Boolean, now: Set<String>) { val off = k.chipsOff.split(',').filter { it.isNotEmpty() }.toSet()
        runCatching { k.chipsOff = (if (on) off + (now - off).filter { h.liveUpdates(it, false) } else off.filterNot { h.liveUpdates(it, true) }).joinToString(",") }.onFailure { Link.log("chips: $it") } }
    private var urgent = false
    /** Only while the capsule can really show them, and the helper is there to undo it if we go away. */
    private fun takesOver() = capsule.on && k.replaces && Link.helper != null && lit && !locked && (!sideways || k.landscape) && (k.apps.mode == 0 || k.apps.allows(front)) && !capsule.example
    private val owed by lazy { getSharedPreferences("popups", MODE_PRIVATE) }
    private fun popUps(ours: Boolean) { val key = "heads_up_notifications_enabled"
        runCatching { val r = contentResolver; val set = android.provider.Settings.Global.getInt(r, key, 1)
            if (ours && set != 0) { Link.helper?.guardPopUps(true); owed.edit().putBoolean("off", true).commit(); android.provider.Settings.Global.putInt(r, key, 0) }
            else if (!ours && owed.getBoolean("off", false)) { android.provider.Settings.Global.putInt(r, key, 1); owed.edit().putBoolean("off", false).commit(); Link.helper?.guardPopUps(false) }
            capsule.ours = ours && android.provider.Settings.Global.getInt(r, key, 1) == 0
        }.onFailure { capsule.ours = false; Link.log("pop-ups: $it") } }
    private fun stop() {
        popUps(false); glaze(false); unhang(); wall?.release(); wall = null; navPill.stop(true); deck.hide(true); CapsuleListener.cardsChanged = null; doer.cards = null
        Link.helper?.let { chips(it, false, emptySet()) }
        capsule.live = false; capsule.power = null
        receiver?.let { runCatching { unregisterReceiver(it) } }; receiver = null
        spare.place(null); ears.stop(); gate.uncover(); x.act = null; shorts.show(false); capsule.cam = false; capsule.mic = false; runCatching { getSystemService(android.media.AudioManager::class.java).unregisterAudioRecordingCallback(mics) }; runCatching { Link.helper?.tidyStatusBar(false); Link.helper?.hideIcons(false) }
        moments.listen(false); capsule.moment = null; capsule.net = null; capsule.level = null
        extra.stop(); extra2.stop(); awake.set(false); pocket.listen(false); doer.stop(); buttons.clear(); strips.draw(false); glow.stop()
        writes?.dispose(); writes = null
        scope.coroutineContext.cancelChildren(); drop()
    }
}
