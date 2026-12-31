@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package com.glintwork.app

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.graphics.shapes.RoundedPolygon

enum class Access(val label: String) { A("Standard permissions"), B("One-time setup"), C("Needs the helper"), Mixed("Depends on what you choose") }
/** [from] names the project whose code we plan to use, exactly as in CREDITS.md. */
class Module(val name: String, val access: Access, val from: String?, val route: String? = null)
class Section(val id: String, val name: String, val about: String, val icon: ImageVector, val shape: RoundedPolygon, val modules: List<Module>)

private const val E = "Essentials"
val Sections = listOf(
    Section("home", "Home & look", "Widgets, colors, icons and wallpapers.", Icons.home, MaterialShapes.Clover4Leaf, listOf(
        Module("Widgets", Access.A, "Tonal", "widgets"), Module("System colors", Access.B, "ColorBlendr", "colors"), Module("Themed icons", Access.A, "Lawnicons", "iconpack"), Module("Depth wallpapers", Access.A, E, "scenes"), Module("Live wallpapers", Access.A, E, "scenes"), Module("Screenshot studio", Access.A, null, "shots"))),
    Section("lock", "Lock & always-on", "What you see before you unlock.", Icons.lock, MaterialShapes.Cookie7Sided, listOf(
        Module("Lock screen clock", Access.B, E, "clock"), Module("Always-on display", Access.B, E, "aod"), Module("Always-on wallpaper", Access.B, E, "aod"), Module("Lock screen shortcuts", Access.A, E, "shorts"), Module("Screen-off widget", Access.A, E, "off"))),
    Section("lights", "Lights & alerts", "Light and vibration when something needs you.", Icons.light, MaterialShapes.Sunny, listOf(
        Module("HiLight", Access.C, "Pixel Halo", "hilight"), Module("Edge lighting", Access.A, E, "glow"), Module("Music edge", Access.C, null, "wave"), Module("Charging and unlock effects", Access.A, null, "fx"), Module("Flashlight pulse", Access.A, E, "pulse"), Module("Call vibrations", Access.A, E, "calls"), Module("Notification snoozing", Access.A, E, "snooze"))),
    Section("capsule", "Capsule & status bar", "Live info around the camera, and a tidier top edge.", Icons.pill, MaterialShapes.Cookie6Sided, listOf(
        Module("Capsule", Access.A, "Expressive Cutout", "capsule"), Module("Pop-ups", Access.A, "Expressive Cutout", "popups"), Module("Pixel pals", Access.A, null, "pal"), Module("Status bar icons", Access.B, E, "icons"), Module("Status bar extras", Access.A, null, "barextras"), Module("Hide icons near the capsule", Access.C, "Expressive Cutout", "tidy"), Module("Camera and mic dots", Access.A, "Expressive Cutout", "dots"))),
    Section("gestures", "Gestures & buttons", "Swipes and buttons that do what you want.", Icons.swipe, MaterialShapes.Cookie9Sided, listOf(
        Module("Edge swipes", Access.A, "Edge Action (formerly EdgeVolume)", "edges"), Module("Back gesture settings", Access.B, E, "backs"), Module("Button remap", Access.A, E, "keys"), Module("Gesture Studio", Access.A, null, "moves"), Module("Side panel", Access.A, null, "panel"))),
    Section("sound", "Sound & display", "Finer control of volume and the screen.", Icons.sound, MaterialShapes.Clover4Leaf, listOf(
        Module("Volume steps", Access.A, E, "steps"), Module("Per-app volume", Access.C, E, "volumes"), Module("Volume panel", Access.A, null, "volpanel"), Module("Sound packs", Access.A, null, "sounds"), Module("Refresh rate", Access.C, E, "rate"), Module("Text and animation settings", Access.B, E, "texts"), Module("Dynamic night light", Access.B, E, "night"), Module("Keep screen on", Access.A, E, "awake"))),
    Section("apps", "Apps & privacy", "Lock, freeze or slow down apps. App lock is for convenience, not strong security.", Icons.shield, MaterialShapes.Cookie7Sided, listOf(
        Module("App lock", Access.A, E, "lock"), Module("App freezing", Access.C, E, "freeze"), Module("Pause before opening an app", Access.A, E, "pause"), Module("Pocket mode", Access.A, E, "pocket"), Module("App profiles", Access.Mixed, null, "profiles"))),
    Section("routines", "Routines", "When this happens, do that.", Icons.loop, MaterialShapes.Cookie6Sided, listOf(
        Module("Automations", Access.Mixed, E, "routines"), Module("Quick Settings tiles", Access.Mixed, E, "tiles"), Module("Quick Settings sets", Access.C, null, "tilesets"))),
)
