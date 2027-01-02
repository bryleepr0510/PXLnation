package com.glintwork.app

import android.content.*
import android.graphics.*
import android.media.MediaMetadata
import android.media.session.*
import android.os.SystemClock

class TestMusic : BroadcastReceiver() {
    companion object { private var tone: android.media.AudioTrack? = null; private var s: MediaSession? = null; /** What a real player does between two songs. */ private var gap = ""; private val later = android.os.Handler(android.os.Looper.getMainLooper()); private var n = 0; private var on = true; private var at = 40_000L; private var since = 0L }
    private val names = listOf("Paper Lanterns" to "The Harbor Lights", "A very long song title that will never fit on one line" to "Someone With A Long Name", "Tidewater" to "Mira Sol")
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == "tone") { tone?.release(); val n = 48000; tone = android.media.AudioTrack.Builder().setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(1).build()).setAudioFormat(android.media.AudioFormat.Builder().setSampleRate(n).setEncoding(2).setChannelMask(4).build()).setBufferSizeInBytes(n * 2).setTransferMode(0).build().apply { write(ShortArray(n) { (3000 * kotlin.math.sin(it * 2 * Math.PI * 220 / n)).toInt().toShort() }, 0, n); setLoopPoints(0, n, -1); play() }; return }
        if (i.action == "note") { val m = c.getSystemService(android.app.NotificationManager::class.java); m.createNotificationChannel(android.app.NotificationChannel("t", "Test", 3)); m.notify(77, android.app.Notification.Builder(c, "t").setSmallIcon(R.drawable.icon_note).setContentTitle("PXLnation").setContentText("A new version is ready").build()); return }
        if (i.action == "film") { Tempo.slow = i.getFloatExtra("slow", 1f); Tempo.staged = Tempo.slow != 1f; return }
        if (i.action == "edge") { CapLook.get(c).run { i.getStringExtra("s")?.let { edges = it }; i.getStringExtra("t")?.let { shimmer = it }; i.getStringExtra("p")?.let { edgePaint = it }; i.getIntExtra("f", -1).let { if (it >= 0) edgeForce = it }; i.getIntExtra("sf", -1).let { if (it >= 0) shimmerForce = it }; i.getIntExtra("sr", -1).let { if (it >= 0) shimmerReach = it } }; return }
        if (i.action == "gap") { gap = i.getStringExtra("k").orEmpty(); return }
        if (i.action == "glow") { Extras.get(c).run { flashColor = 0; flashes++ }; return }
        if (i.action == "stop") { tone?.release(); tone = null; s?.release(); s = null; return }
        if (s == null) s = MediaSession(c.applicationContext, "test").apply { setCallback(object : MediaSession.Callback() {
            override fun onPlay() { on = true; since = SystemClock.elapsedRealtime(); push() }
            override fun onPause() { at += SystemClock.elapsedRealtime() - since; on = false; push() }
            override fun onSeekTo(pos: Long) { at = pos; since = SystemClock.elapsedRealtime(); android.util.Log.i("Pixelation", "test seek $pos"); push() }
            override fun onSkipToNext() { n++; at = 0; since = SystemClock.elapsedRealtime(); skip(PlaybackState.STATE_SKIPPING_TO_NEXT) }
            override fun onSkipToPrevious() { n += 2; at = 0; since = SystemClock.elapsedRealtime(); skip(PlaybackState.STATE_SKIPPING_TO_PREVIOUS) }
        }); isActive = true }
        on = true; since = SystemClock.elapsedRealtime(); push()
    }
    private fun skip(way: Int) { later.removeCallbacksAndMessages(null); android.util.Log.i("Pixelation", "test skip $gap")
        fun state(v: Int) = s?.setPlaybackState(PlaybackState.Builder().setState(v, 0, 1f).build())
        when (gap) { "skip" -> state(way); "buffer" -> state(PlaybackState.STATE_BUFFERING); "none" -> state(PlaybackState.STATE_NONE); "title" -> s?.setMetadata(MediaMetadata.Builder().build()); "end" -> { state(PlaybackState.STATE_STOPPED); return }; "gone" -> { s?.release(); s = null; return }; else -> { push(); return } }
        later.postDelayed({ push() }, 900) }
    private fun push() {
        val (t, a) = names[n % 3]
        val b = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888).also { val k = Canvas(it); val p = Paint(); p.shader = LinearGradient(0f, 0f, 600f, 600f, longArrayOf(0xFFFF7A66, 0xFF6FA8FF, 0xFF3FD6B4)[n % 3].toInt(), 0xFF1B1240.toInt(), Shader.TileMode.CLAMP); k.drawPaint(p); p.shader = null; p.color = -1; k.drawCircle(300f, 300f, 130f, p) }
        s?.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, t).putString(MediaMetadata.METADATA_KEY_ARTIST, a).putLong(MediaMetadata.METADATA_KEY_DURATION, 200_000).putBitmap(MediaMetadata.METADATA_KEY_ART, b).build())
        s?.setPlaybackState(PlaybackState.Builder().setActions((if (n == 2) 0L else PlaybackState.ACTION_SEEK_TO) or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS).setState(if (on) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, at, 1f, SystemClock.elapsedRealtime()).build())
    }
}
