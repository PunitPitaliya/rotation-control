# Rotation Control (Android)

A native Kotlin / Material 3 screen orientation manager modeled after **Screen Rotation Control**, built to force screen rotation in **any direction**—including **Reverse Portrait (180° upside-down)** and **4-Way Auto-Rotate**—across apps that normally lock their orientation.

## Direct Download (`v1.0.1`, `versionCode 2`, `targetSdk 35`, `minSdk 26`)

- **Android APK (`5,934,444` bytes):**
  https://raw.githubusercontent.com/PunitPitaliya/rotation-control/main/downloads/rotation-control.apk
  SHA-256: `ee22ee0a1082bd3c0e84ee8451185e556fa7fbb149f762980a2127d7493909d7`
- Also linked on the [v1.0.1 Release page](https://github.com/PunitPitaliya/rotation-control/releases/tag/v1.0.1).
- Or build locally to `app/build/outputs/apk/debug/app-debug.apk`.

## Features

- **8 Orientation Modes**
  - **Auto (4-Way)** (`SCREEN_ORIENTATION_FULL_SENSOR`) — rotates freely in all 4 directions including 180° reverse portrait.
  - **Lock Current** — captures and freezes the exact current rotation (`0°`, `90°`, `180°`, or `270°`).
  - **Portrait** (`0°`), **Reverse Portrait** (`180°`), **Sensor Portrait** (`0° / 180°`).
  - **Landscape** (`90°`), **Reverse Landscape** (`270°`), **Sensor Landscape** (`90° / 270°`).
- **Guard Mode (Force Over Apps)** — uses a transparent, non-touchable `0×0` `TYPE_APPLICATION_OVERLAY` window to override apps that lock their orientation. Pause Guard temporarily from the notification bar if Android blocks taps on an APK **Install** button.
- **Notification Bar Controls** — ongoing low-priority notification with one-tap Guard, Auto 4-Way, Portrait, Reverse Portrait, Landscape, Reverse Landscape, and Stop buttons (plus all 8 modes when expanded).
- **Quick Settings Tile** — toggle Rotation Control on/off directly from Android's pull-down Quick Settings shade (with one-tap add prompt on Android 13+).
- **Optional Floating Quick Bubble** — draggable mini-pill that snaps to screen edges and expands quick orientation buttons over any app.
- **Animated Live Preview & Sensor Diagnostics** — miniature phone preview showing current rotation angle and live physical accelerometer readout.
- **Start on Boot & Restore on Stop** — restores your preference after reboot and optionally reverts your previous system auto-rotate setting when stopped.

## Setup After Installing on Your Phone

1. Install `app-debug.apk` on your Android device (Android 8.0 or newer; tested target API 35).
2. Open **Rotation Control** and grant:
   - **Display over other apps** *(Required — enables Reverse Portrait & overriding locked apps)*
   - **Modify system settings** *(Recommended — syncs Android's auto-rotate setting)*
   - **Notifications** *(Android 13+ — shows the quick control bar in the shade)*
   - **Unrestricted battery** *(Optional — keeps the service alive on Xiaomi/Samsung/OnePlus/Vivo)*
3. Toggle the master switch ON (or tap any mode such as **Rev. Portrait** or **Auto (4-Way)**).

## Build From Source

```bash
gradle testDebugUnitTest assembleDebug --no-daemon
```

Requirements: JDK 17+, Gradle 8.8+, Android SDK Platform 35, Build Tools 35.0.0.
