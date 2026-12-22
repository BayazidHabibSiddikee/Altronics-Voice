# Altronics local voice relay test (0.4.6)
Stand-alone Android test app with the same wire protocol as the disabled Worker pilot. It connects **only** to a loopback fixture forwarded over USB. The app doesn't replace Altronics Voice, contact a cloud model, require an account, or operate an ESP32. The fixture detects sound energy and plays alternating test tones, not speech recognition or AI replies. It processes frames in memory without saving voice files. Do not deploy the fixture.

## Phone check (computer + USB)
1. Download and install [the signed Android APK](preview/Altronics-Local-Voice-Relay-0.4.6.apk). It installs separately on Android 8 or newer.
2. In a checkout of this branch, run `cd live-voice && npm ci && test/start-phone-fixture.sh`. Wait for “USB-only fixture ready.”
3. With the Android phone connected by USB and USB debugging enabled, use the Android SDK platform-tools command `adb reverse tcp:8787 tcp:8787`.
4. Use headphones first to keep the tone out of the microphone. Open **Altronics Local Voice Relay**, tap **Start local call**, and grant microphone access. Speak for half a second and pause. A tone should begin. Speak over it; it should cut off before the next tone. Repeat once, then press **End call**. Confirm the Android microphone indicator disappears. Repeat while leaving the app to confirm the mic shuts off and does not restart.
5. Disconnect the reverse port with `adb reverse --remove tcp:8787`, stop the fixture, and disable USB debugging if it was enabled only for this test.

The fixture uses an energy threshold, not production speech detection. Echo, device audio routing, latency, microphone permission transitions, and physical speaker playback still need hands-on verification. Live staging remains disabled; no cloud plan or provider was changed.

## Developer checks
Use JDK 17+, Android SDK 35, and build-tools 35. Set `RELAY_JARS` to a folder containing these exact Maven artifacts:
- `org.java-websocket:Java-WebSocket:1.6.0`
- `org.slf4j:slf4j-api:2.0.16` and `org.slf4j:slf4j-nop:2.0.16`
- For the JVM test only: `org.json:json:20240303` (Android uses the SDK JSON implementation).

Run `android-live/test/run-jvm.sh` from the branch checkout while the fixture is running. It uses the same protocol state and socket as Android, with synthetic 16 kHz PCM instead of a physical microphone. To build the APK, set `ANDROID_JAR`, `ANDROID_BUILD_TOOLS`, and your local test-key variables as in `android-live/build-local-apk.sh`. No test private signing keys are kept in this repository.

The backend's speech-onset wrapper sends a playback cutoff even after the server finishes sending PCM, since Android can still have buffered audio. The client holds a generation barrier against both queued bytes and writes from the previous reply, accepts new audio only after a new speaking status, and keeps the microphone active during playback. The client stops the session when the activity leaves the screen, on End, or on disconnect; it never auto-reconnects.
