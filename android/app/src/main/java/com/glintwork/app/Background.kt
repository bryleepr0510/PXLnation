@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

fun free(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

/** Asks Android to leave the app out of battery optimization. The person decides in Android's own window, and can undo it here. */
@SuppressLint("BatteryLife") // It has to be there when a song starts or a gesture comes, at any moment.
@Composable fun BackgroundRow(i: Int, n: Int, modifier: Modifier = Modifier) {
    val x = LocalContext.current; val c = MaterialTheme.colorScheme; var on by remember { mutableStateOf(free(x)) }
    LifecycleResumeEffect(Unit) { on = free(x); onPauseOrDispose { } }
    fun open(i: Intent) = runCatching { x.startActivity(i) }.onFailure { Link.log("cannot open $i") }.isSuccess
    SegmentRow(i, n, "Keep running in the background", if (on) "Allowed. Tap to see Android's list" else "Optional. Stops Android from pausing it to save battery", modifier, {
        val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        if (on || !open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", x.packageName, null)))) open(list)
    }) { Blob(MaterialShapes.Cookie7Sided, 48.dp, if (on) c.primary else c.tertiaryContainer, if (on) c.onPrimary else c.onTertiaryContainer, it) { LineIcon(if (on) Icons.check else Icons.battery, 22.dp) } }
}

fun maySpeak(x: android.content.Context) = x.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()

/** Lets the app send its own few notifications, such as "a new version is ready". Reading other apps' notifications is a separate permission. */
@Composable fun SpeakRow(i: Int, n: Int, modifier: Modifier = Modifier) {
    val x = LocalContext.current; val c = MaterialTheme.colorScheme; var on by remember { mutableStateOf(maySpeak(x)) }
    LifecycleResumeEffect(Unit) { on = maySpeak(x); onPauseOrDispose { } }
    fun page() { runCatching { x.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, x.packageName)) }.onFailure { Link.log("cannot open notification settings") } }
    var asked by remember { mutableLongStateOf(0L) }
    // Once Android has been refused twice it answers at once without showing anything, so the settings page is the only way left.
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok -> on = maySpeak(x); if (!ok && android.os.SystemClock.elapsedRealtime() - asked < 400) page() }
    SegmentRow(i, n, "Tell you about updates", if (on) "Allowed. Tap to change it" else "Optional. Lets PXLnation send its own notifications", modifier, {
        if (on || x.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) page() else { asked = android.os.SystemClock.elapsedRealtime(); ask.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
    }) { Blob(MaterialShapes.Cookie7Sided, 48.dp, if (on) c.primary else c.tertiaryContainer, if (on) c.onPrimary else c.onTertiaryContainer, it) { LineIcon(if (on) Icons.check else Icons.bell, 22.dp) } }
}
