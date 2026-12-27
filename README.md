# Taily

Taily is an Android app for a custom **ESP32-S3 + A7670E** GPS pet tracker. It shows a pet on OpenStreetMap, records routes, manages safe zones, and sends geofence, low-battery, offline and charging alerts.

The app is written in **Java** with **MVVM + Repository** and uses Firebase Auth, Realtime Database, Storage, Cloud Messaging and Cloud Functions. A fully offline Demo mode is included.

## Features

- Email/password and Google sign-in, email verification, password reset and offline **Demo mode**.
- Live map with pet marker, trail, GPS accuracy/radius, online state and map types.
- Multiple pets, photos, QR/device-ID pairing and selected-pet switcher.
- Geofence editor with map center picker, radius slider, enter/exit toggles and zone list.
- Daily route history with map polyline, day picker, stats and replay.
- Alert history, per-type notification settings, quiet hours and test notification.
- MQTT tracker ingest (HiveMQ Cloud or self-hosted Docker broker) and HTTPS ingest endpoint.
- ESP32 tracker firmware for LilyGO T-A7670E R2 (MQTT, local geofence, buzzer, Telegram/SMS alerts).
- Node.js tracker simulator in `tools/`.

## Quick start

1. Open the project root in Android Studio and let Gradle sync, or install `Taily.apk` from this repository.
2. Run the app on an emulator or phone (minSdk 24).
3. Tap **Try demo mode** to test everything offline (simulated pet Bella / PET001, zones, trail, alerts), or sign in with Google / email.

The shared APK's Firebase configuration is already included in `app/google-services.json` — no Firebase setup is needed for testers. While the Google OAuth consent screen is in **Testing**, testers must be added as test users; email accounts must verify their address through Firebase's email link.

## Build and test

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. If `java -version` reports Java 8, set `JAVA_HOME` to Android Studio's JBR or configure Gradle JDK in Android Studio settings.

## Configuration

- `local.properties` (optional, never commit): `mqtt.host`, `mqtt.port`, `mqtt.user`, `mqtt.pass` for tracker MQTT telemetry (empty host disables MQTT); `carto.api.key` for CARTO basemaps.
- Firmware: set `APN`, `MQTT_HOST`, `MQTT_PORT`, `MQTT_TLS`, `MQTT_USER`, `MQTT_PASS`, `TG_TOKEN`, `TG_CHAT_ID` and `SMS_NUMBER` in `firmware/pawtrack_tracker/pawtrack_tracker.ino`; `DEVICE_ID` must match the pet ID added in the app.
- Simulator: run `node tools/simulate-tracker.js --help` (Node.js 18+).

## Requirements

- Android Studio (AGP 9.x / Gradle 9.x) with a supported JDK (bundled JBR recommended).
- Node.js 18+ only for the simulator.
- Firebase CLI and Node.js 20 only for redeploying database/storage rules and Cloud Functions (Functions require the Blaze plan).

## Project structure

```text
app/src/main/java/com/example/pawtrack/
  model/          Firebase-mapped data classes
  repository/     Auth, devices, tracking, geofences, alerts, demo backend
  viewmodel/      MVVM state for every screen
  ui/             Activities, fragments, adapters and bottom sheet
  notifications/  FCM service and token sync worker
  utils/          Geo, map, notifications, session and photo helpers

app/src/main/res/    Layouts, themes, drawables, strings and menu
database.rules.json  Realtime Database security rules
storage.rules        Storage security rules
functions/           Node 20 Cloud Functions
firmware/            ESP32 tracker sketch (T-A7670E R2) + LilyGO TinyGSM fork
tools/               Tracker simulator
firebase.json        Firebase CLI configuration and emulator ports
```
