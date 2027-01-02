@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class)
package com.glintwork.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        // Otherwise Android draws our motion at 60 Hz on a 120 Hz screen. Nothing is drawn while the page is still.
        window.isFrameRatePowerSavingsBalanced = false
        thread { Credits.get(applicationContext) }
        // Reconnects to a helper that is already running, and catches up on what was chosen.
        HiLight.get(this)
        val look = LookChoice.get(this)
        // Test builds can open a page directly.
        val first = if (intent.action == Updates.PAGE) "updates/row" else intent.getStringExtra("go").takeIf { BuildConfig.DEBUG } ?: taken() ?: "welcome/first".takeIf { Welcome.get(this).state == "new" }
        Updates.get(this).plan()
        setContent { PXLnationTheme(look) { App(look, first) } }
    }
}

/** A theme file that another app opened or shared with us. It is only shown, and read no further than a theme can be long. */
private fun MainActivity.taken(): String? { val u = when (intent.action) { android.content.Intent.ACTION_VIEW -> intent.data; android.content.Intent.ACTION_SEND -> intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java); else -> null } ?: return null
    return if (u.scheme == "content" && u.authority?.startsWith(packageName) != true && Themes.get(this).take(u)) "theme/open:" else { Themes.get(this).refused = true; "themes/root" } }

@Composable private fun App(look: LookChoice, first: String?) {
    // The screens you came through, newest last. Home is always first.
    var stack by rememberSaveable { mutableStateOf(if (first == null) arrayListOf("home") else arrayListOf("home", first)) }
    val now = stack.last()
    val saved = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    val seek = remember { SeekableTransitionState(now) }
    val transition = rememberTransition(seek, "screen")
    LaunchedEffect(now) { seek.animateTo(now) }
    val open = { r: String -> if (stack.last() != r) { saved.removeState(r); stack = ArrayList(stack + r) } }
    val back = { if (stack.size > 1) stack = ArrayList(stack.dropLast(1)) }
    // The page follows the finger, then closes or returns.
    PredictiveBackHandler(stack.size > 1) { gesture ->
        val to = stack[stack.lastIndex - 1]
        try {
            gesture.collect { seek.seekTo(it.progress * .5f, to) }
            back()
        } catch (e: CancellationException) {
            scope.launch { seek.animateTo(stack.last()) }
            throw e
        }
    }

    val m = MaterialTheme.motionScheme
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) { SharedTransitionLayout {
            transition.AnimatedContent(transitionSpec = { fadeIn(m.defaultEffectsSpec()) togetherWith fadeOut(m.defaultEffectsSpec()) }, contentKey = { it }) { r ->
                CompositionLocalProvider(LocalShared provides this@SharedTransitionLayout, LocalPage provides this@AnimatedContent) {
                    saved.SaveableStateProvider(r) {
                        when {
                            r.startsWith("themes/") -> ThemesScreen(r, open)
                            r.startsWith("theme/") -> ThemeScreen(r, open, back)
                            r.startsWith("sharelook/") -> ShareLookScreen(r, back)
                            r.startsWith("review/") -> ReviewScreen(r, back)
                            r.startsWith("maketheme/") -> MakeThemeScreen(r, back)
                            r.startsWith("settings/") -> SettingsScreen(r, look, open, back)
                            r.startsWith("look/") -> LookScreen(r, look, back)
                            r.startsWith("credits/") -> CreditsScreen(r, open, back)
                            r.startsWith("hilight/") -> HiLightScreen(r, open, back)
                            r.startsWith("stardust/") || r == "cap/tilt" -> StardustScreen(r, open, back)
                            r.startsWith("capsule/") || r.startsWith("nebula/") || r.startsWith("popups/") || r.startsWith("cap/") && CapTabs.any { it.first == r.substringAfter('/') } -> CapsuleScreen(r, open, back)
                            r.startsWith("edges/") -> EdgesScreen(r, open, back)
                            r.startsWith("edgeglass/") -> GlassScreen(r, open, back)
                            r.startsWith("constellation/") -> ConstellationScreen(r, open, back)
                            r.startsWith("navpill/") -> NavPillScreen(r, open, back)
                            r.startsWith("dark/") -> DarkScreen(r, open, back)
                            r.startsWith("glow/") -> GlowScreen(r, open, back)
                            r.startsWith("rules/") -> RulesScreen(r, back)
                            r.startsWith("keys/") -> KeysScreen(r, open, back)
                            r.startsWith("steps/") -> StepsScreen(r, open, back)
                            r.startsWith("pulse/") -> PulseScreen(r, open, back)
                            r.startsWith("calls/") -> CallsScreen(r, open, back)
                            r.startsWith("snooze/") -> SnoozeScreen(r, open, back)
                            r.startsWith("awake/") -> AwakeScreen(r, open, back)
                            r.startsWith("pocket/") -> PocketScreen(r, open, back)
                            r.startsWith("volumes/") -> VolumesScreen(r, open, back)
                            r.startsWith("icons/") -> IconsScreen(r, open, back)
                            r.startsWith("tidy/") -> TidyScreen(r, open, back)
                            r.startsWith("dots/") -> DotsScreen(r, open, back)
                            r.startsWith("clock/") -> ClockScreen(r, open, back)
                            r.startsWith("aod/") -> AodScreen(r, open, back)
                            r.startsWith("shorts/") -> ShortsScreen(r, open, back)
                            r.startsWith("off/") -> OffScreen(r, open, back)
                            r.startsWith("backs/") -> BackScreen(r, open, back)
                            r.startsWith("rate/") -> RateScreen(r, open, back)
                            r.startsWith("texts/") -> TextsScreen(r, open, back)
                            r.startsWith("night/") -> NightScreen(r, open, back)
                            r.startsWith("lock/") -> LockScreen(r, open, back)
                            r.startsWith("freeze/") -> FreezeScreen(r, open, back)
                            r.startsWith("pause/") -> PauseScreen(r, open, back)
                            r.startsWith("routines/") -> RoutinesScreen(r, open, back)
                            r.startsWith("rule/") -> RuleScreen(r, open, back)
                            r.startsWith("tiles/") -> TilesScreen(r, open, back)
                            r.startsWith("widgets/") -> WidgetsScreen(r, open, back)
                            r.startsWith("updates/") -> UpdatesScreen(r, back)
                            r.startsWith("backup/") -> BackupScreen(r, back)
                            r.startsWith("moves/") -> MovesScreen(r, open, back)
                            r.startsWith("wave/") -> WaveScreen(r, open, back)
                            r.startsWith("fx/") -> FxScreen(r, open, back)
                            r.startsWith("pal/") -> PalScreen(r, open, back)
                            r.startsWith("panel/") -> PanelScreen(r, open, back)
                            r.startsWith("volpanel/") -> VolPanelScreen(r, open, back)
                            r.startsWith("profiles/") -> ProfilesScreen(r, open, back)
                            r.startsWith("barextras/") -> BarScreen(r, open, back)
                            r.startsWith("shots/") -> ShotsScreen(r, open, back)
                            r.startsWith("sounds/") -> SoundsScreen(r, open, back)
                            r.startsWith("profile/") -> ProfileScreen(r, back)
                            r.startsWith("tilesets/") -> TileSetsScreen(r, open, back)
                            r.startsWith("skin/") -> SkinScreen(r, back)
                            r.startsWith("colors/") -> ColorsScreen(r, open, back)
                            r.startsWith("iconpack/") -> IconPackScreen(r, open, back)
                            r.startsWith("scenes/") -> ScenesScreen(r, open, back)
                            r.startsWith("lightapps/") -> LightAppsScreen(r, open, back)
                            r.startsWith("lightpeople/") -> LightPeopleScreen(r, open, back)
                            r.startsWith("act/") -> ActScreen(r, back)
                            r.startsWith("cap/") -> CapPage(r, open, back)
                            r.startsWith("capcard/") -> CapCardPage(r, open, back)
                            r.startsWith("capsetup/") -> CapsuleSetup(r, back)
                            r.startsWith("welcome/") -> WelcomeScreen(r, open, back)
                            r.startsWith("setup/") -> SetupScreen(r, back)
                            r.startsWith("more/") -> MoreScreen(r, open, back)
                            r.startsWith("topset/") -> TopPickScreen(r, back)
                            r.startsWith("section/") -> SectionScreen(r, open, back)
                            r.startsWith("project/") -> ProjectScreen(r.removePrefix("project/"), back)
                            else -> HomeScreen(open)
                        }
                    }
                }
            }
        }
            // Slides away as soon as you go deeper, so a feature has the whole screen.
            androidx.compose.animation.AnimatedVisibility(now == "home" || now.endsWith("/root"), Modifier.align(androidx.compose.ui.Alignment.BottomCenter), enter = androidx.compose.animation.slideInVertically(m.defaultSpatialSpec()) { it } + fadeIn(m.defaultEffectsSpec()), exit = androidx.compose.animation.slideOutVertically(m.defaultSpatialSpec()) { it } + fadeOut(m.fastEffectsSpec())) {
                BottomBar(now) { r -> if (r != now) { saved.removeState(r); stack = if (r == "home") arrayListOf("home") else arrayListOf("home", r) } } }
        }
    }
}
