# PawTrack

PawTrack is an Android app for a custom **ESP32-S3 + A7670E** GPS pet tracker. It shows the pet on an OpenStreetMap, records routes, manages safe zones, and delivers geofence, low-battery, offline and charging alerts.

The app is written in **Java** with **MVVM + Repository**, uses **Firebase Auth / Realtime Database / Storage / Cloud Messaging**, and includes Firebase security rules, Cloud Functions and a tracker simulator.

## What is included

- Email/password and Google sign-in, plus a fully offline **Demo mode**.
- Live map with pet marker, trail, GPS accuracy/radius, online state and map types (standard, satellite, terrain).
- Multiple pets per account, photos, QR/device-ID pairing and a selected-pet switcher.
- Geofence editor with map center picker, radius slider, enter/exit toggles and a zone list.
- Daily route history with map polyline, day picker, stats and replay.
- Alert history with type filters, clear-all and "View location".
- Per-type notification settings, quiet hours and a test notification.
- Cloud Functions for server-side geofence/battery/charging alerts, a 5-minute offline check and optional HTTPS tracker ingestion.
- MQTT tracker ingest in the app: the Android client subscribes to HiveMQ Cloud `pet/+/data`, mirrors each fix into `/devices/{deviceId}/live` + `/history`, and publishes find/pet commands to `pet/{deviceId}/cmd`.
- ESP32 tracker firmware for LilyGO T-A7670E R2 in `firmware/pawtrack_tracker/` (MQTT, local geofence, buzzer, Telegram/SMS alerts).
- Firebase Realtime Database and Storage rules.
- Node.js simulator that posts realistic tracker payloads.

## Requirements

- Android Studio (the project uses AGP 9.x and Gradle 9.x).
- A JDK supported by Gradle; Android Studio's bundled JBR is the easiest choice.
- Firebase CLI and Node.js 20 for deploying Cloud Functions.
- Node.js 18+ only if you want to run the tracker simulator.

## Quick start: zero-setup testers

1. Install `Taily.apk` from this repository (or run the app from Android Studio).
2. Sign in with Google or an email/password account (create one in the app if needed).

That's it: any account with no paired tracker automatically gets a simulated pet (Bella) with a moving map, Home and Park safe zones, history and alerts, with no device setup needed. The normal first-run tutorial and notification permission prompt still appear. The sample is local to the device and is cleared on logout. Tapping the sample-mode card in Settings lets you leave sample mode and pair a real tracker, and **Try demo mode** on the login screen still gives the same sample without an account or network.

The checked-in `app/google-services.json` already contains the Firebase project used by the shared APK. Testers do not need to create or configure any Firebase project; only the developer needs the Firebase rules, Auth providers and Cloud Functions deployed for that project.

## Build and test

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

If `java -version` reports Java 8, set `JAVA_HOME` to Android Studio's JBR or configure **Settings > Build, Execution, Deployment > Build Tools > Gradle > Gradle JDK**.

## Firebase setup

### 1. Create the project and Android app

1. Create a Firebase project.
2. Add an Android app with package name `com.example.pawtrack`.
3. Download `google-services.json` and replace `app/google-services.json`.
4. Enable **Authentication > Sign-in method > Email/Password**.
5. Enable **Realtime Database** and **Storage**.

### 2. Google OAuth 2.0 sign-in (OpenID Connect)

The app uses the Android **Credential Manager** with a Google ID token (OAuth 2.0 / OpenID Connect) instead of the deprecated Google Sign-In SDK. Google shows its own account chooser and allow/deny consent screen the first time an account authorizes the app.

1. In Firebase Authentication's Google provider, open the web SDK configuration and copy the **Web client ID**.
2. Replace the value of `web_client_id` in `app/src/main/res/values/strings.xml`.
3. Add your debug and release SHA-1 fingerprints to the Firebase Android app.
4. Complete the OAuth consent screen. While the app is in **Testing**, add every account that needs to sign in as a test user, or publish the app.
5. Optional: set the project's minimum password length to at least 8 in **Firebase Authentication > Settings > Password policy** to match the app's registration rule.

Debug SHA-1 on Windows:

```powershell
keytool -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android
```

Notes:

- Google only re-prompts with the allow/deny screen when an account has not authorized the app or after access is revoked at <https://myaccount.google.com/permissions>. This is standard OAuth behavior and cannot be forced per sign-in with basic `openid email profile` scopes.
- The "0 users" or "0 scopes" counters in the Google Auth Platform console describe the OAuth consent screen configuration, not the app's data. Only test users matter while the app is in Testing.
- Each Google account maps to a different Firebase uid, so a different account shows a different set of pets and alerts. That is expected.

### 3. Account verification

Email/password accounts must open Firebase's built-in email verification link before they can use the app:

- Registration creates the account and sends Firebase's verification email.
- The app shows a verification-pending screen with a resend option.
- The account is usable only after `FirebaseUser.reload()` reports `isEmailVerified()` as true.
- Every unverified sign-in returns to the verification screen.
- The forgot-password flow sends Firebase's password reset link; Firebase's hosted page securely handles the new password.
- Google accounts are accepted only when Google reports the email as verified.
- Any unverified session that survived an app update is signed out on the next launch by `SplashActivity`.

No third-party email domain or transactional email provider is required for the basic verification or password-reset flow.

### 4. Deploy database and storage rules

From the project root:

```powershell
firebase login
firebase use --add
firebase deploy --only database,storage
```

The rules keep every user's pets, zones, alerts and FCM token private, allow owners to read their device's live/history data, and prevent clients from writing live/history/status data. Only the Admin SDK used by Cloud Functions can write telemetry and server alert state.

### 5. Deploy Cloud Functions

Cloud Functions require the Blaze plan.

```powershell
cd functions
npm install
copy .env.example .env
```

Edit `functions/.env` and set a long random value:

```text
DEVICE_API_KEY=replace-with-a-long-random-value
```

Then return to the project root and deploy:

```powershell
cd ..
firebase deploy --only functions
```

Functions:

- `onLiveUpdate` evaluates geofence, low-battery and charging transitions whenever `/devices/{deviceId}/live` changes.
- `checkOfflineDevices` runs every 5 minutes and creates one offline alert per outage.
- `ingestLocation` accepts tracker updates over HTTPS with the `x-api-key` header.

Get the deployed ingest URL from `firebase functions:list` or the deployment output. Firebase Cloud Messaging needs no server key in the app; the Admin SDK sends data-only high-priority messages to the token saved at `/users/{uid}/fcmToken`.

`functions/.env` is ignored by Git. For a production deployment, store the key in Google Secret Manager instead of a plain environment file.

## Data model

```text
/users/{uid}
  profile/{name,email,createdAt}
  fcmToken
  devices/{deviceId}/{deviceId,name,photoUrl,addedAt}
  geofences/{fenceId}/{name,lat,lng,radius,active,notifyOnEnter,notifyOnExit,createdAt}
  alerts/{alertId}/{type,message,timestamp,lat,lng,deviceId,geofenceId}

/devices/{deviceId}
  live/{deviceId,lat,lng,speed,battery,signal,satellites,charging,timestamp}
  history/{timestamp}/{same payload}
  commands/{findMode,updateInterval,requestedAt}
  info/firmware
  owners/{uid}: true
  status/offlineNotified
  status/inside/{uid}/{fenceId}: true|false
```

- Tracker timestamps use **seconds** since the Unix epoch.
- Alert timestamps use **milliseconds**.
- `speed` is km/h. `signal` is the modem CSQ value from 0 to 31.
- A low-battery alert is created when battery crosses below 20%.
- Geofence alerts are evaluated separately for every owner's zones.
- The first location seen for a fence establishes the initial inside/outside state; it does not create an enter alert.
- Adding a pet in the app writes `/devices/{deviceId}/owners/{uid}` so the function can find the owner.

## Tracker integration

Send updates to the deployed `ingestLocation` URL:

```http
POST /ingestLocation
content-type: application/json
x-api-key: your-device-api-key
```

```json
{
  "deviceId": "PET001",
  "lat": 14.5995,
  "lng": 120.9842,
  "speed": 1.2,
  "battery": 87,
  "signal": 18,
  "satellites": 9,
  "charging": false,
  "timestamp": 1760000000,
  "firmware": "1.0.0"
}
```

The function validates the key, coordinates and device ID, then writes `live`, today's `history`, `info/firmware` and clears the offline flag.

The app writes commands to `/devices/{deviceId}/commands` when the user taps **Find tracker** or changes the update interval. The tracker firmware must read that path with trusted Firebase Admin credentials and apply `findMode` / `updateInterval`. The ingest endpoint intentionally does not expose commands.

### MQTT tracker (HiveMQ Cloud)

The app can receive the MQTT firmware directly (while the app is running). Add the broker credentials to `local.properties` (never commit this file):

```properties
mqtt.host=xxxxx.s2.eu.hivemq.cloud
mqtt.port=8883
mqtt.user=your-mqtt-user
mqtt.pass=your-mqtt-password
```

They become `BuildConfig.MQTT_HOST` / `MQTT_PORT` / `MQTT_USER` / `MQTT_PASS`. Leave `mqtt.host` empty to disable MQTT (the app then behaves exactly as before). The same host/user/pass belong in the firmware's `MQTT_HOST`, `MQTT_USER`, `MQTT_PASS`.

Self-hosted / Docker HiveMQ 4 (plain MQTT on 1883) works too: use e.g. `mqtt.host=192.168.1.50`, `mqtt.port=1883` (or `tcp://192.168.1.50:1883`) and leave `mqtt.user` / `mqtt.pass` empty for anonymous access. The app uses TLS when the scheme is `ssl://`/`wss://` or when no scheme is given and the port is 8883; any other port uses plain `tcp://`. In the firmware set `MQTT_HOST` to the same address, `MQTT_PORT = 1883`, `MQTT_TLS = false` and empty `MQTT_USER`/`MQTT_PASS`. Because the tracker uses cellular data, a LAN-only broker is not reachable from it — expose the broker (port forward / tunnel) or keep HiveMQ Cloud for field use.

- On sign-in the app subscribes to `pet/+/data`, accepts messages for pets owned by the signed-in account, converts the firmware payload (`lat`, `lon`, `batt` volts -> percent) into the normal live/history payload and writes it to `/devices/{deviceId}/live` and `/devices/{deviceId}/history/{epochSec}`. Map, history, geofence/low-battery alerts and offline checks keep working through the existing Cloud Functions.
- **Find my pet** publishes `buzz` (off -> `stop`) to `pet/{deviceId}/cmd`; the firmware also understands `sethome`.
- Database rules allow device owners to write `live` and `history/{timestamp}` with a validated payload, since the app now ingests telemetry client-side.
- MQTT ingestion stops on logout and is disabled in Demo mode. Because it runs in the Android client, telemetry is only received while the app process is alive; FCM/Cloud functions still handle alerts for data already in Firebase.

### Tracker firmware

`firmware/pawtrack_tracker/pawtrack_tracker.ino` + `ca_cert.h` target the **LilyGO T-A7670E R2** with board **ESP32 Dev Module** (PSRAM enabled). The sketch uses LilyGO's TinyGSM fork; a copy lives at `firmware/lib/TinyGSM` (copy it into your Arduino libraries folder, or use PlatformIO with `firmware/lib`). Fill in `APN`, `MQTT_HOST/USER/PASS`, `TG_TOKEN`, `TG_CHAT_ID` and `SMS_NUMBER` at the top of the sketch. `DEVICE_ID` (`pet01` by default) must match the device ID added in the app.

## Simulator

The simulator patrols between 40 m and 160 m from the starting point, rotates around it, drains the battery and automatically starts/stops charging. That movement is enough to cross a small safe zone.

PowerShell:

```powershell
$env:PAWTRACK_INGEST_URL = "https://your-ingest-url"
$env:DEVICE_API_KEY = "your-device-api-key"
node tools/simulate-tracker.js --device PET001 --interval 4
```

CMD:

```bat
set PAWTRACK_INGEST_URL=https://your-ingest-url
set DEVICE_API_KEY=your-device-api-key
node tools\simulate-tracker.js --device PET001 --interval 4
```

Useful options:

```powershell
node tools/simulate-tracker.js --battery 23
node tools/simulate-tracker.js --once
node tools/simulate-tracker.js --lat 14.5995 --lng 120.9842
node tools/simulate-tracker.js --help
```

To test a geofence, add `PET001` in the app, create a zone with a radius of about 50 m at the simulator's starting point, then let it run. To test low battery, start with `--battery 23`. To test offline alerts, stop the simulator and wait 5-10 minutes for the scheduled function.

The simulator needs the deployed function URL. For the emulator, the URL is usually:

```text
http://127.0.0.1:5001/<project-id>/us-central1/ingestLocation
```

## End-to-end test checklist

1. Run Demo mode and verify map movement, trail, zones, history, alerts and settings.
2. Create a real Firebase project, register an email account, add a pet and confirm the owner index is created.
3. Send simulator updates and verify the live marker and history.
4. Create a small zone and wait for exit/enter notifications.
5. Start the simulator with low battery and verify the low-battery alert.
6. Change the update interval in Device status and inspect `/devices/PET001/commands`.
7. Stop the simulator and verify the offline alert after the scheduled check.
8. Toggle an alert type off and confirm new alerts are stored but not shown.
9. Enable quiet hours and confirm notifications are muted while alerts still appear in history.
10. Rotate the screen, change map types and log out/in to verify state handling.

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

## Security notes

- Email/password accounts are gated behind Firebase email verification, and Google accounts must arrive with a verified email. Unverified sessions are signed out at launch.
- Google sign-in uses Credential Manager with a Google ID token (OpenID Connect), and logout clears the stored Google credential state so the account picker is always shown again.
- This is a hobby/prototype backend. Any signed-in user who knows a device ID can claim it by writing the owner index. Production systems should require a pairing code or factory-provisioned secret before granting ownership.
- Keep `DEVICE_API_KEY` private, rotate it if exposed, and use a long random value. The public ingest function is rate-limited only by `maxInstances`; add authentication, App Check or an API gateway for production.
- MQTT broker credentials are compiled into the APK via BuildConfig, so anyone who extracts the APK can read them. For production, move the MQTT bridge to a server (Cloud Function / Cloud Run) and restrict the broker ACLs per device.
- The tracker firmware still needs its own local geofence/Telegram/SMS placeholders filled in before flashing; those paths do not use the app's Firebase credentials.
- Users can create alerts in their own account and clear their own alert history. The app itself no longer evaluates cloud alerts while open; Cloud Functions are authoritative and FCM pushes are filtered by the user's notification preferences.
- OSMDroid tiles are downloaded from public OpenStreetMap/Esri services. Follow their tile usage policies and use your own tile provider for a large deployment.
- History and alert data are never pruned automatically. Add retention or archival before long-term production use.

## Troubleshooting

- **Firebase configuration error:** replace the placeholder `google-services.json` and confirm the package name is `com.example.pawtrack`.
- **Google sign-in fails:** check the web client ID, SHA-1 fingerprint, OAuth consent screen and that the Google provider is enabled. If the project is in Testing, add the account as a test user or publish the app.
- **No Google allow/deny screen:** Google only asks once per Google account. Revoke PawTrack at <https://myaccount.google.com/permissions> or test with an account that has never authorized the app.
- **"Verify your email" on every sign-in:** open the latest verification email (including spam), then sign in again. Each rejected sign-in sends a new link, which can also be throttled by Firebase after repeated attempts.
- **No live updates in cloud mode:** add the pet first so the owner index exists, then verify the simulator receives HTTP 200 and the function logs.
- **No alerts:** deploy the functions, check `firebase functions:log`, confirm the pet is linked to the account and the zone is active with the desired enter/exit toggle.
- **Offline alert never arrives:** the scheduler needs the device to have a `live/timestamp` older than 5 minutes, and functions must be deployed on Blaze.
- **No push notification:** grant the notification permission, check the app notification settings, per-type switches and quiet hours, and remember that Android does not deliver pushes to a force-stopped app until it is opened again.
- **Map tiles look blank:** check network access and the app's osmdroid user agent configuration in `PawTrackApp`. Street tiles use CARTO basemaps since OSM blocks background access; request a free key at carto.com/basemaps/apikey and set `carto.api.key=YOUR_KEY` in `local.properties`, then rebuild. Without a key it falls back to OpenStreetMap tiles.
