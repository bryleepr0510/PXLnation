@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.glintwork.app.Updates.Stage
import kotlin.concurrent.thread

@Composable fun UpdatesScreen(route: String, back: () -> Unit) {
    val c = LocalContext.current; val u = Updates.get(c); val m = MaterialTheme.motionScheme; val look = MaterialTheme.colorScheme; var allowed by remember { mutableStateOf(u.allowed) }
    LifecycleResumeEffect(Unit) { allowed = u.allowed; u.onScreen = true; onPauseOrDispose { u.onScreen = false } }
    val s = u.stage; val r = u.found; val busy = s == Stage.Checking || s == Stage.Loading || s == Stage.Installing
    fun allow() = runCatching { c.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", c.packageName, null))) }
    Page("Updates", back, Modifier.growsFrom(route)) {
        item { Surface(Modifier.rise(0).fillMaxWidth(), MaterialTheme.shapes.extraLarge, if (r != null) look.primaryContainer else look.surfaceContainer) {
            Column(Modifier.padding(24.dp).animateContentSize(m.defaultSpatialSpec()), Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Blob(if (r != null) MaterialShapes.SoftBurst else MaterialShapes.Cookie9Sided, 56.dp, look.primary, look.onPrimary, false) { LineIcon(if (r != null) Icons.down else if (s == Stage.Problem) Icons.shield else Icons.check, 26.dp) }
                    AnimatedContent(s, Modifier.weight(1f), { fadeIn(m.defaultEffectsSpec()) togetherWith fadeOut(m.fastEffectsSpec()) }) { now -> Column {
                        Text(when (now) { Stage.Checking -> "Looking for updates"; Stage.Found -> "New version ${r?.name}"; Stage.Loading -> "Downloading"; Stage.Installing -> "Installing"; Stage.Problem -> "Not updated"; Stage.NoRelease -> "No releases yet"; Stage.Current -> "You're up to date"; Stage.Idle -> "Version ${u.name}" }, style = MaterialTheme.typography.titleLarge)
                        Text(when (now) { Stage.Found -> "You have ${u.name}. ${Formatter.formatShortFileSize(c, r?.size ?: 0)} to download"; Stage.Problem -> u.problem; Stage.Installing -> "PXLnation closes for a moment and starts again"; Stage.Loading -> "Every file is checked before it's installed"
                            else -> if (u.last == 0L) "Not checked yet" else "You have ${u.name}. Checked ${if (System.currentTimeMillis() - u.last < 60_000) "just now" else DateUtils.getRelativeTimeSpanString(u.last, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString().replaceFirstChar(Char::lowercase)}" }, style = MaterialTheme.typography.bodyMedium) } }
                }
                if (s == Stage.Loading) { val at by animateFloatAsState(u.progress, m.defaultSpatialSpec()); LinearWavyProgressIndicator({ at.coerceIn(0f, 1f) }, Modifier.fillMaxWidth()) } else if (busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                if (r != null && !allowed) Text("First let PXLnation install its own updates. Turn on the switch on the next page, then come back.", style = MaterialTheme.typography.bodyMedium)
                Button({ if (r == null) thread { u.look() } else if (!allowed) allow() else thread { if (s != Stage.Problem || u.look()) u.get() } }, modifier = Modifier.fillMaxWidth().heightIn(min = tall(56.dp)), enabled = !busy, shapes = ButtonDefaults.shapes()) {
                    Text(if (r == null) "Check now" else if (!allowed) "Allow updates" else if (s == Stage.Problem) "Try again" else "Update now", style = MaterialTheme.typography.titleMedium) }
            } } }
        if (!r?.notes.isNullOrBlank()) { item { Heading("What's new") }; item { Text(r!!.notes.replace(Regex("(?m)^#+ *|\\*\\*"), "").replace(Regex("(?m)^[-*] "), "• ").trim(), Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyLarge) } }
        item { Column(Modifier.rise(1)) { Heading("When there's a new version"); Choices(listOf("auto" to "Install it", "tell" to "Tell me", "off" to "Do nothing"), u.mode) { u.mode = it; u.plan(); if (it == "auto" && !u.allowed) allow() } } }
        if (u.mode != "off") item { SpeakRow(0, 1, Modifier.padding(top = 12.dp)) }
        item { Note(when (u.mode) { "auto" -> if (allowed) "Installs on Wi-Fi while you aren't using the phone. Android may still ask you now and then." else "PXLnation isn't allowed to install updates yet, so it will tell you instead."; "tell" -> "Looks once a day on Wi-Fi and sends one quiet notification."; else -> "You can still check here yourself." }) }
        item { Note("Updates come from PXLnation's page on GitHub. Nothing about you or your phone is sent, but GitHub can see your internet address, as any website can. An update with the wrong key or a damaged file is never installed.") }
    }
}
