<p align="center"><img src="icon/pixelation-icon.svg" width="128" alt="PXLnation icon"></p>

# PXLnation

Make a Pixel phone look and act your way, without root. PXLnation is free and built on the work of many open-source developers.

> **Early version.** It is still being tested, so things may change or break.

## Get it
1. On the phone, open the [latest release](https://github.com/bryleepr0510/pixelation/releases/latest) and download the file ending in `.apk`.
2. Open the file. If Android asks, allow installs from your browser.
3. If Accessibility later says "Restricted setting", open PXLnation's App info, tap the three dots and choose **Allow restricted settings**.

## What it does
- **Capsule:** music, calls, timers, charging and more around the camera, with a soft glow or a black hole that starts at the lens
- **Edge lighting:** a soft light that fades in from the edge when a notification arrives, even on a dark screen
- **HiLight:** effects and alerts for the lights on the back of the Pixel 11 Pro, Pro XL and Pro Fold
- **Gestures and buttons:** edge swipes, button remapping, a side panel and more
- **Look:** widgets, live wallpapers, status bar options and pixel pals
- **Apps and routines:** app lock, a pause before opening, app freezing and automations

## What it needs
- Android 16 or newer. It is made for Pixel phones.
- Some modules use Accessibility or notification access. Others use a small helper that you start once through Wireless debugging. The app guides you through each step, and only when a module needs it.

## Updates
PXLnation looks for new versions on this repository's Releases page. You choose whether it installs them, tells you, or does nothing. Before installing, it checks the file's checksum, app ID, version and signing key, and Android checks the key again. Nothing about you or your phone is sent.

## Build it
You need JDK 21 and the Android SDK with platform 37.

```bash
cd glintwork-app
./gradlew :app:assembleDebug
```

A build you make yourself is signed with your own key, so it can't update an official one, or be updated by it.

The folder and package names still use the project's first name, Glintwork.

## Credits and license
Every project and person whose work PXLnation uses is listed in [CREDITS.md](CREDITS.md). [BORROWED.md](glintwork-app/BORROWED.md) shows which files contain someone else's code.

PXLnation is licensed under the [GNU General Public License v3](LICENSE).

PXLnation is not made or endorsed by Google. Pixel and Android are trademarks of Google LLC.
