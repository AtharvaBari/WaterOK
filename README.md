# WaterOk

A pushy little hydration app. When the timer elapses, a full-screen overlay
locks your phone until you point the camera at a glass or bottle of water.
Detection runs **fully on-device** via Google ML Kit — no network, no API key.

## Build & run

1. Open the project root in **Android Studio Hedgehog** (AGP 8.2 / Gradle 8.4
   / JDK 17) and let it sync.
2. Plug in a physical Android device (the camera/overlay flow won't work well
   in the emulator) running **Android 8.0 (API 26) or newer**.
3. Hit **Run ▶**.

> The repo ships without the Gradle wrapper jar. Android Studio will
> regenerate it on first sync. From the command line you can run
> `gradle wrapper` once if you have a local Gradle installation.

## First-run permissions

The app surfaces three required permissions on the home screen — tap **Grant**
on each:

| Permission                  | Why                                                 |
|-----------------------------|-----------------------------------------------------|
| Display over other apps     | Draws the lock overlay on top of every app.         |
| Post notifications          | The foreground service requires an ongoing notif.   |
| Schedule exact alarms       | Fires the reminder at the precise interval.         |

Camera permission is requested the first time the lock screen opens.

## How it works

- `MainActivity` is a Compose home screen with a log-scaled interval slider
  (15 s – 4 h, default **1 minute**) and a Start/Stop toggle.
- `AlarmScheduler` uses `AlarmManager.setExactAndAllowWhileIdle` to fire a
  broadcast at the chosen interval. The broadcast wakes `LockService`.
- `LockService` is a foreground service that adds a
  `TYPE_APPLICATION_OVERLAY` window holding a Compose `LockScreen`. The
  overlay sits on top of every app — pressing Home doesn't dismiss it.
- Tapping **Take a photo** launches `CameraActivity` (CameraX). The captured
  frame is fed to `WaterDetector`, which runs ML Kit on-device image labeling
  and looks for `bottle`, `glass`, `drink`, `water`, `liquid`, etc.
- On a match, the service is told to dismiss the overlay, the "last drink"
  timestamp is updated, and the next alarm is scheduled.

## Known limits of the overlay approach

The overlay is the most realistic way to make a stock Android phone feel
"locked" from a regular app. A determined user can still:

- Force-stop the app from Settings → Apps.
- Disable the Display-over-other-apps permission.
- Reboot into safe mode.

True kiosk-grade lockout requires Device Admin / Device Owner provisioning,
which isn't appropriate for a personal hydration app.

## Defeating the obvious cheat

ML Kit's on-device labeler will happily accept a photo of a bottle on a
screen. If you want to harden this, swap `WaterDetector` for a cloud vision
call (Gemini / Claude with a "is the user actually drinking?" prompt) — the
detector is a single suspend function, easy to replace.
