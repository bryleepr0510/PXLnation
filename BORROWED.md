# Borrowed code

Every file that contains someone else's code. The files are in `android/app/src/main/java`, and the full license texts in `android/app/src/main/assets/licenses`. People are credited in [CREDITS.md](CREDITS.md).

| Our file | From | Version | Author | License | Changed |
|---|---|---|---|---|---|
| `Effects.kt` | [Pixel Halo](https://github.com/shashankanil/pixel-halo) `core/Effects.kt`, `core/Look.kt` | dd164d6843dd | shashankanil | MIT | 2026-12-29: kept four effects |
| `HelperMain.kt` | Pixel Halo `core/LightsBackend.kt`, `core/Engine.kt`, `core/HelperMain.kt` | dd164d6843dd | shashankanil | MIT | 2026-12-29: new private connection with caller checks |
| `Wireless.kt` | Pixel Halo `adb/AdbClient.kt`, `adb/HelperLauncher.kt`, `adb/PairingService.kt` | dd164d6843dd | shashankanil | MIT | 2026-12-29: key kept out of backups, new restart recovery |
| `Capsule.kt`, `CapsuleService.kt`, `Island.kt` | [Expressive Cutout](https://github.com/EvanKoe/expressive-cutout) `TimerNotificationParser.kt`, `MediaPlaybackMonitor.kt`, `CutoutMetrics.kt` | db6b837 | Evan Koehler, Pau "Katsu" Castella Reig and contributors | GPLv3 | 2026-12-29: shortened, one shared state |
| `Edges.kt`, `Extras.kt` | [Edge Action](https://github.com/sudoflash01/EdgeVolume) `EdgeService.kt`, `Actions.kt` | 0b19080 | sudoflash01 | GPLv3 | 2026-12-29: one strip per side, no custom intents |
| `Edges.kt`, `Extras.kt` | [Essentials](https://github.com/sameerasw/essentials) `ButtonRemapHandler.kt`, `VolumeStepsHandler.kt` | 9ff79b2 | Sameera Sandakelum and contributors | MIT | 2026-12-29: buttons left alone during calls, alarms and camera use |
| `Alerts.kt`, `HelperParts.kt` | Essentials `FlashlightHandler.kt`, `CallVibrationReceiver.kt`, `NotificationListener.kt`, `CaffeinateController.kt`, `PocketModeHandler.kt`, `AppVolumeController.kt` | 9ff79b2 | Sameera Sandakelum and contributors | MIT | 2026-12-29: shortened, safety alerts can't be snoozed |
| `Display.kt`, `DisplayScreens.kt` | Essentials `MainViewModel.kt`, `StatusBarIcon.kt`, `BackGestureController.kt`, `RefreshRateUtils.kt`, `AppFlowHandler.kt`, `LockscreenShortcutsHandler.kt` | 9ff79b2 | Sameera Sandakelum and contributors | MIT | 2026-12-29: original values can be put back |
| `Display.kt` | Expressive Cutout, icon hiding and camera and mic dots | db6b837 | Evan Koehler and contributors | GPLv3 | 2026-12-29: runs in our own helper |
| `Gate.kt` | Essentials `AppFlowHandler.kt`, `AppLockActivity.kt`, `ConsciousGatePauseScreen.kt`, `FreezeManager.kt` | 9ff79b2 | Sameera Sandakelum and contributors | MIT | 2026-12-29: one page for both, cover shown at once |
| `Routines.kt` | Essentials `domain/diy`, `services/tiles` | 9ff79b2 | Sameera Sandakelum and contributors | MIT | 2026-12-29: idea and action list, own rules engine |
| `HomeLook.kt` | [Tonal](https://github.com/reewaaz/tonal) `WidgetPainters.kt` | c9a67e6 | Riwaj | MIT | 2026-12-29: layouts redrawn with our shapes |
| `HomeLook.kt` | [ColorBlendr](https://github.com/Mahmud0808/ColorBlendr) `ThemeOverlayPackage.kt` | 7bdc7dc | DrDisagree | GPLv3 | 2026-12-29: format only, uses Android's own palette |
| `HomeLook.kt` | Essentials, idea of live wallpapers | 9ff79b2 | Sameera Sandakelum and contributors | MIT | 2026-12-29: own drawing |

## Libraries
| Library | Version | License |
|---|---|---|
| libadb-android, with AdbLib inside | 3.1.1 | Apache 2.0 (chosen from GPLv3 or Apache 2.0), BSD 3-Clause |
| spake2-android, with ed25519-java inside | 2.2.1 | LGPLv3, CC0 1.0 |
| Conscrypt | 2.9.0 | Apache 2.0 |
| ZXing core | 3.5.3 | Apache 2.0 |
| Bouncy Castle | 1.81 | Bouncy Castle License |
| Jetpack Compose and AndroidX | see `app/build.gradle.kts` | Apache 2.0 |
