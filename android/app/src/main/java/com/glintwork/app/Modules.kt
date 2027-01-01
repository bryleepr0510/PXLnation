@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.graphics.shapes.RoundedPolygon

enum class Access(val label: String) { A("Standard permissions"), B("One-time setup"), C("Needs the helper"), Mixed("Depends on what you choose") }
/** [from] names the project whose code we plan to use, exactly as in CREDITS.md. */
class Module(val name: String, val access: Access, val from: String?, val route: String? = null) {
    val what get() = Whats[route]?.first ?: access.label
    val icon get() = Whats[route]?.second
}
/** What each module does, in a few words, and its own icon. */
private val Whats: Map<String, Pair<String, ImageVector>> by lazy { mapOf(
    "widgets" to ("Battery, calendar, countdown and note" to Icons.grid), "colors" to ("One color for all of Android" to Icons.drop), "iconpack" to ("Matching icons from Lawnicons" to Icons.home),
    "scenes" to ("Shapes that move as you go home" to Icons.play), "shots" to ("Crop, hide and frame screenshots" to Icons.camera),
    "clock" to ("Nine styles, any color" to Icons.timer), "aod" to ("Time and wallpaper while the screen is off" to Icons.moon), "shorts" to ("Your own two buttons" to Icons.swipe), "off" to ("Lock the phone with one tap" to Icons.lock),
    "hilight" to ("Color the lights around the camera" to Icons.light), "glow" to ("The edge glows for notifications" to Icons.bell), "wave" to ("Bars that follow your music" to Icons.sound), "fx" to ("A short show when you plug in or unlock" to Icons.bolt),
    "pulse" to ("The flashlight glows for notifications" to Icons.light), "calls" to ("Feel when a call connects or ends" to Icons.call), "snooze" to ("Hide Android's own nagging ones" to Icons.mute),
    "capsule" to ("Music, timers and more around the camera" to Icons.pill), "popups" to ("Notifications grow out of the capsule" to Icons.down), "pal" to ("A small pet at the top of the screen" to Icons.heart),
    "icons" to ("Choose which icons show" to Icons.wifi), "barextras" to ("Battery line, your text, network speed" to Icons.text), "tidy" to ("Icons step aside for the capsule" to Icons.back), "dots" to ("See when the camera or mic is in use" to Icons.mic),
    "edges" to ("Slide or swipe along the sides" to Icons.swipe), "navpill" to ("Your own look for the bottom pill" to Icons.pill), "edgeglass" to ("The sides bend what you scroll" to Icons.drop), "backs" to ("How wide the back swipe is" to Icons.back), "keys" to ("Hold or double press the volume buttons" to Icons.up), "moves" to ("Shake, twist or tap the back" to Icons.loop), "panel" to ("Apps, tools and notes at the side" to Icons.grid),
    "steps" to ("Finer or bigger steps per press" to Icons.up), "volumes" to ("Turn single apps down" to Icons.sound), "volpanel" to ("Your own look for the volume" to Icons.sound), "sounds" to ("Small sounds for charging and more" to Icons.note),
    "rate" to ("Smoother, or longer battery" to Icons.loop), "texts" to ("Size, weight and animation length" to Icons.text), "night" to ("Pauses in the apps you pick" to Icons.moon), "awake" to ("For a while, or in some apps" to Icons.light),
    "lock" to ("Ask before an app opens" to Icons.lock), "freeze" to ("Put apps to sleep until you need them" to Icons.pause), "pause" to ("A short wait before you scroll" to Icons.timer), "pocket" to ("No touches by accident" to Icons.shield), "profiles" to ("Volume, brightness and more per app" to Icons.gear),
    "routines" to ("When this happens, do that" to Icons.loop), "tiles" to ("Quick switches for the modules" to Icons.grid), "tilesets" to ("Switch your whole layout at once" to Icons.following)) }
class Section(val id: String, val name: String, val about: String, val icon: ImageVector, val shape: RoundedPolygon, val modules: List<Module>)

private const val E = "Essentials"
val Sections = listOf(
    Section("home", "Home & look", "Widgets, colors, icons and wallpapers.", Icons.home, MaterialShapes.Clover4Leaf, listOf(
        Module("Widgets", Access.A, "Tonal", "widgets"), Module("System colors", Access.B, "ColorBlendr", "colors"), Module("Themed icons", Access.A, "Lawnicons", "iconpack"), Module("Live wallpapers", Access.A, E, "scenes"), Module("Screenshot studio", Access.A, null, "shots"))),
    Section("lock", "Lock & always-on", "What you see before you unlock.", Icons.lock, MaterialShapes.Cookie7Sided, listOf(
        Module("Lock screen clock", Access.B, E, "clock"), Module("Always-on display", Access.B, E, "aod"), Module("Lock screen shortcuts", Access.A, E, "shorts"), Module("Screen-off widget", Access.A, E, "off"))),
    Section("lights", "Lights & alerts", "Light and vibration when something needs you.", Icons.light, MaterialShapes.Sunny, listOf(
        Module("HiLight", Access.C, "Pixel Halo", "hilight"), Module("Edge lighting", Access.A, E, "glow"), Module("Music edge", Access.C, null, "wave"), Module("Charging and unlock effects", Access.A, null, "fx"), Module("Flashlight pulse", Access.A, E, "pulse"), Module("Call vibrations", Access.A, E, "calls"), Module("Notification snoozing", Access.A, E, "snooze"))),
    Section("capsule", "Capsule & status bar", "Live info around the camera, and a tidier top edge.", Icons.pill, MaterialShapes.Cookie6Sided, listOf(
        Module("Capsule", Access.A, "Expressive Cutout", "capsule"), Module("Pop-ups", Access.A, "Expressive Cutout", "popups"), Module("Pixel pals", Access.A, null, "pal"), Module("Status bar icons", Access.B, E, "icons"), Module("Status bar extras", Access.A, null, "barextras"), Module("Hide icons", Access.C, "Expressive Cutout", "tidy"), Module("Camera and mic dots", Access.A, "Expressive Cutout", "dots"))),
    Section("gestures", "Gestures & buttons", "Swipes and buttons that do what you want.", Icons.swipe, MaterialShapes.Cookie9Sided, listOfNotNull(
        Module("Edge swipes", Access.A, "Edge Action (formerly EdgeVolume)", "edges"), Module("Navigation pill", Access.A, null, "navpill"), if (GlassReady) Module("Glass edge", Access.C, null, "edgeglass") else null, Module("Back gesture", Access.B, E, "backs"), Module("Button remap", Access.A, E, "keys"), Module("Gesture Studio", Access.A, null, "moves"), Module("Side panel", Access.A, null, "panel"))),
    Section("sound", "Sound & display", "Finer control of volume and the screen.", Icons.sound, MaterialShapes.Clover4Leaf, listOf(
        Module("Volume steps", Access.A, E, "steps"), Module("Per-app volume", Access.C, E, "volumes"), Module("Volume panel", Access.A, null, "volpanel"), Module("Sound packs", Access.A, null, "sounds"), Module("Refresh rate", Access.C, E, "rate"), Module("Text and animation", Access.B, E, "texts"), Module("Dynamic night light", Access.B, E, "night"), Module("Keep screen on", Access.A, E, "awake"))),
    Section("apps", "Apps & privacy", "Lock, freeze or slow down apps. App lock is for convenience, not strong security.", Icons.shield, MaterialShapes.Cookie7Sided, listOf(
        Module("App lock", Access.A, E, "lock"), Module("App freezing", Access.C, E, "freeze"), Module("Pause before opening", Access.A, E, "pause"), Module("Pocket mode", Access.A, E, "pocket"), Module("App profiles", Access.Mixed, null, "profiles"))),
    Section("routines", "Routines", "When this happens, do that.", Icons.loop, MaterialShapes.Cookie6Sided, listOf(
        Module("Automations", Access.Mixed, E, "routines"), Module("Quick Settings tiles", Access.Mixed, E, "tiles"), Module("Quick Settings sets", Access.C, null, "tilesets"))),
)
