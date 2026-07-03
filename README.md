# MicRelay

Android app that relays your phone's microphone live to a connected Bluetooth speaker
(or whatever audio output is currently active).

## Requirements
- Android Studio (Koala or newer recommended)
- A phone running Android 8.0 (API 26) or higher, with USB debugging enabled
- A Bluetooth speaker already **paired** in the phone's system Bluetooth settings

## Build the APK
```bash
./gradlew assembleDebug
```
The output APK will be at:
```
app/build/outputs/apk/debug/app-debug.apk
```

## Install on your phone

**Option A — USB + adb (recommended):**
1. Enable Developer Options and USB Debugging on the phone.
2. Connect the phone to your laptop via USB and accept the debugging prompt.
3. Run:
   ```bash
   adb install app/build/outputs/apk/debug/app-debug.apk
   ```

**Option B — Sideload the APK file directly:**
1. Copy `app-debug.apk` to the phone (USB transfer, email to yourself, cloud drive, etc.).
2. On the phone, enable "Install unknown apps" for the app you used to open the file
   (Settings → Apps → Special access → Install unknown apps).
3. Open the APK file on the phone and confirm the install.

**Option C — Run directly from Android Studio:**
Connect the phone via USB, select it as the run target, and click Run ▶.

## Pairing the Bluetooth speaker
Pair and connect the speaker in the phone's **system** Bluetooth settings first —
this app does not do Bluetooth discovery/pairing itself, it only picks up and routes
audio to whatever output device Android already reports as connected. Once paired,
open MicRelay, grant the microphone permission, select the speaker from the on-screen
device list, and tap the mic button to start.

## Managing versions between builds
Every build is stamped with a version, set in `app/build.gradle.kts`:
```kotlin
versionCode = 2       // must strictly increase for adb/Play Store to accept it as an update
versionName = "1.1.0" // human-readable label shown in Android Settings > Apps
```
Before each new build you plan to install over the previous one:
1. Bump `versionCode` by at least 1 (e.g. 2 → 3).
2. Update `versionName` to whatever scheme you like — `major.minor.patch` is a sane default
   (bump patch for small fixes, minor for new features, major for breaking changes).
3. Rebuild: `./gradlew assembleDebug`.

The output APK is automatically named with the version baked in, e.g.:
```
app/build/outputs/apk/debug/MicRelay-v1.1.0(2)-debug.apk
```
so you can keep old APKs around without overwriting or confusing them.

Installing with `adb install -r <path-to-apk>` updates the app in place (keeps its data).
If you forget to bump `versionCode`, adb will refuse with `INSTALL_FAILED_VERSION_DOWNGRADE`.

It's also worth tagging each release in git so the APK version and the source code line up:
```bash
git add -A
git commit -m "v1.1.0: fix Bluetooth A2DP audio routing"
git tag v1.1.0
git push origin main --tags
```

## Reducing noise, hiss, and feedback
Because the mic and speaker are both live at the same time, some echo/howl is
**acoustic feedback** — the same effect a PA system has if the mic points at
the speaker — and no app setting fully eliminates it. What helps, roughly in
order of impact:
1. **Physical distance and volume** matter most: move the phone's mic further
   from the speaker, turn the speaker volume down, and avoid pointing the
   phone's mic directly at the speaker.
2. **Noise gate** (Audio settings, on by default): mutes the outgoing audio
   when the input level is below a quiet-room threshold, so background hiss
   and low-level feedback aren't continuously re-amplified while nobody's
   talking.
3. **Echo cancellation / Noise suppression / Auto gain control** toggles use
   Android's built-in `AcousticEchoCanceler`, `NoiseSuppressor`, and
   `AutomaticGainControl` audio effects where the phone's hardware supports
   them — availability and effectiveness vary a lot by device.
4. If it's still howling, try switching the output route between the SCO and
   A2DP entries for your speaker (Audio settings), or lower the buffer profile.

## Latency notes: SCO vs A2DP
- **A2DP** (the same path YouTube/Spotify use) is the app's **default** route, since most
  Bluetooth speakers only support A2DP, not phone-call audio. Quality is good but latency
  is typically 150–300ms or more, since A2DP is designed for media playback, not live loopback.
- **Bluetooth SCO** (the classic phone-call audio path) gives lower latency, typically
  ~100–150ms, but only works with devices that support HFP/hands-free calling — most plain
  speakers don't, so this option will produce no sound on them. It's really only useful if
  your "speaker" is actually a Bluetooth headset or car kit that supports calls.
- The app lets you pick either route from the device list. If speech sounds delayed
  or you notice an echo, try switching routes or lowering the buffer profile in
  Audio settings (Low latency vs Balanced vs Stable) — Stable trades latency for
  fewer dropouts.
- No amount of app-side tuning can beat the physical Bluetooth codec/transport
  latency floor — this is a hardware/protocol limitation, not a bug in the app.

## Project structure
```
app/src/main/java/com/micrelay/app/
  audio/       AudioRecord/AudioTrack capture-playback engine, buffer size math
  bluetooth/   Output device detection + SCO/A2DP state monitoring
  service/     Foreground service hosting the live relay pipeline
  ui/          Jetpack Compose screen + ViewModel
```
