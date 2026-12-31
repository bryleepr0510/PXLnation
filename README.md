<p align="center"><img src="icon/pixelation-icon.svg" width="128" alt="Pixelation icon"></p>

# Pixelation

Make a Pixel phone look and act your way, without root. Pixelation is free and built on the work of many open-source developers.

> **Early version.** It is still being tested. There is no download yet, and things may change or break.

## What it does
- **Capsule:** music, timers, charging and more around the camera, with a glow that starts at the lens
- **Edge lighting:** a soft light that fades in from the edge when a notification arrives, even on a dark screen
- **HiLight:** effects and alerts for the lights on the back of the Pixel 11 Pro, Pro XL and Pro Fold
- **Gestures and buttons:** edge swipes, button remapping, a side panel and more
- **Look:** widgets, live wallpapers, status bar options and pixel pals
- **Apps and routines:** app lock, a pause before opening, app freezing and automations

## What it needs
- Android 16 or newer. It is made for Pixel phones.
- Some modules use Accessibility or notification access. Others use a small helper that you start once through Wireless debugging. The app guides you through each step, and only when a module needs it.

## Build it
You need JDK 21 and the Android SDK with platform 37.

```bash
cd glintwork-app
./gradlew :app:assembleDebug
```

The folder and app ID still use the project's first name, Glintwork.

## Credits and license
Every project and person whose work Pixelation uses is listed in [CREDITS.md](CREDITS.md). [BORROWED.md](glintwork-app/BORROWED.md) shows which files contain someone else's code.

Pixelation is licensed under the [GNU General Public License v3](LICENSE).

Pixelation is not made or endorsed by Google. Pixel and Android are trademarks of Google LLC.
