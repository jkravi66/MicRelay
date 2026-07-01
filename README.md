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

## Latency notes: SCO vs A2DP
- **Bluetooth SCO** (the classic phone-call audio path) gives the lowest latency,
  typically ~100–150ms, but at lower audio quality (narrowband/wideband voice codec).
  This is the default the app uses.
- **A2DP** (the music streaming path) sounds much better but has higher latency —
  often 150–300ms or more, since it's designed for media playback, not live loopback.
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
