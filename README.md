<p align="center"><img src="icon/icon.svg" width="112" alt="PXLnation icon"></p>
<h1 align="center">PXLnation</h1>
<p align="center">Customize your Pixel without root.</p>
<p align="center"><a href="https://github.com/bryleepr0510/PXLnation/releases/latest"><b>Download the latest version</b></a></p>

> [!WARNING]
> **PXLnation is in beta.** Expect some bugs, including ones nobody has reported yet. It's tested mostly on one phone, a Pixel 11 Pro. If you find a bug, please [report it here](https://github.com/bryleepr0510/PXLnation/issues) with your Pixel model, Android version and what you did just before.

<p align="center"><img src="docs/capsule-open.gif" width="480" alt="The capsule around the camera opens into a music player and closes again"></p>

PXLnation puts a live capsule called Event Horizon around your Pixel's camera, lights up the edges of the screen when something arrives, and adds about 40 other small modules. Turn on the ones you like and ignore the rest. It's free, has no ads, and the source is all here.

## Nebula

Play something, and the edges of the capsule move with it. Bass pushes the top edge, voices and high notes move the bottom one.

Open the capsule and tilt your phone. The glitter around the camera changes color as it catches the light, and turns white again when you hold still.

<p align="center"><img src="docs/nebula.gif" width="600" alt="The open capsule with moving edges, and glitter around the camera that changes color"></p>

There are four edge styles. Colors come from your accent, the camera light or the album cover, and you can set how strong the shimmer is and how far it spreads from the camera. It's off until you turn it on, under **Event Horizon > Nebula**.

<p align="center"><img src="docs/nebula-edges.gif" width="480" alt="Three edge styles on the closed capsule: Tide, Aurora and Echo"></p>

## Event Horizon

The capsule around the camera. Music, calls and timers show up in it, and you can add charging, downloads and more. Tap it for controls. If a timer starts while you're listening to something, it splits off into its own pill.

<p align="center"><img src="docs/capsule-split.gif" width="480" alt="A timer splits off beside the music, then both open as cards"></p>

The light around the camera follows your music. Pick a soft glow or one of three black holes.

<p align="center"><img src="docs/black-holes.gif" width="440" alt="The three black hole styles: fine rings, vortex and bright band"></p>

## Skyline

Your own look for the navigation pill. Skyline covers Android's own pill with yours. There are six styles: Solid, Gradient, Glow, Glitter, Music and Battery. Swipes work the way they always have, and you can give a tap, a double tap and a long press something to do.

<p align="center"><img src="docs/pill-styles.png" width="640" alt="The six pill styles: Solid, Gradient, Glow, Glitter, Music and Battery"></p>

## Any color you like

Choose a ready color or mix your own. Skyline can take its color, light and glitter from Event Horizon, or have a look of its own.

<p align="center"><img src="docs/colors.png" width="640" alt="The capsule and the navigation pill in mint, amber, blue and violet"></p>

## A closer look

<table>
<tr><th width="25%">Flare, the edge light</th><th width="25%">Calls</th><th width="25%">Main screen</th><th width="25%">Options</th></tr>
<tr>
<td><img src="docs/edge-lighting.png" width="100%" alt="Amber light glowing along the edges of the home screen"></td>
<td><img src="docs/call.png" width="100%" alt="Call controls and a music player open under the camera"></td>
<td><img src="docs/home.png" width="100%" alt="The PXLnation home screen"></td>
<td><img src="docs/capsule-options.png" width="100%" alt="The Event Horizon page, with a preview above its light and color options"></td>
</tr>
</table>

<sub>Recorded on the Android emulator with a made-up song and caller.</sub>

The preview stays in view while you change something. Hold the button on it to see how things looked before.

Also in there:

| Name | What it does |
|---|---|
| Orbit | Slide or hold along the sides of the screen for volume, brightness or an action you pick |
| Pulsar | HiLight effects and alerts for the Pixel 11 Pro, Pro XL and Pro Fold |
| Resonance | Bars along the edge of the screen that follow your music |
| Cosmos | Live wallpapers with shapes that move as you go home |
| Afterglow | Options for the always-on display |
| Airlock | Asks for your screen lock before an app opens |
| Cryo | Freezes an app until you need it |

There are also widgets, volume button shortcuts, a side panel, automations, and a pixel cat that sits at the top of your screen.

## Install

You need a Pixel with Android 16 or newer.

1. On your phone, open the [latest release](https://github.com/bryleepr0510/PXLnation/releases/latest) and download the `.apk`.
2. Open it. Android may ask you to allow installs from your browser.
3. Turn on a module. PXLnation walks you through anything it needs.

If Android says "Restricted setting" along the way, open PXLnation's App info, tap the three dots and choose **Allow restricted settings**.

## Permissions

Each permission is only asked for when a module needs it.

| Permission | What it's for |
|---|---|
| Accessibility | Drawing the capsule and edge light over other apps, and noticing gestures, button presses and which app is in front |
| Notification access | Showing music, calls and timers, and knowing when to light the edges |
| Helper, optional | HiLight, per-app volume, letting the capsule replace Android's pop-ups, and a few others. You start it once through Wireless debugging |
| Phone, optional | Feeling when a call connects or ends |
| Internet | Looking for updates on this page, and downloading them |

Most module pages in the app also have a "What it can see" section.

## Updates

PXLnation checks this page for new versions. You decide whether it installs them, tells you, or leaves it alone. An update is only installed if its checksum matches and it's signed with the same key as the version you have.

## Build it yourself

You need JDK 21 and Android SDK platform 37.

```bash
cd android
./gradlew :app:assembleDebug
```

Your build will have its own signature, so it can't update the official app, or be updated by it. The code still uses two earlier names, Glintwork and Pixelation, in its package and app ID. They have to stay, because Android would treat a renamed app as a different one.

## Credits

PXLnation builds on a lot of open-source work. Every project and person is listed in [CREDITS.md](CREDITS.md), and [BORROWED.md](BORROWED.md) shows which files contain someone else's code.

Licensed under the [GNU GPL v3](LICENSE). Not made or endorsed by Google. Pixel and Android are trademarks of Google LLC.
