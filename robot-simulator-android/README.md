# Altronics Simulator 0.4.3
A separate Android app for a no-cost phone check. It installs alongside the current Altronics Voice pilot. It uses scripted sample replies, a local robot-face preview, and the Android device's already-installed offline text-to-speech voices. It contains no network, microphone or Bluetooth permissions, provider keys, OAuth, paid calls, model inference, or hardware controls.

## Phone check
1. Install the signed APK on Android 8 or newer. Open **Altronics Simulator**; no tester code is needed.
2. Turn on airplane mode. Play a happy, a sympathetic, a thinking, and a neutral sample. The text and robot face should change; the face should return to idle.
3. Play a second sample before the first animation ends. The earlier timer must not reset the later face. Press **Stop sound and reset face** or leave the app to stop the sample.
4. Try Bangla if an offline Bangla voice is already installed. If no offline voice is available, the app explains that while keeping the text and face working.
5. Report your Android model and which of text, face, sound, and Stop worked. This preview does not test real model replies, microphone capture, live interruption, or physical ESP32 behavior.

## Code boundary for Android integration
`PreviewState.decode(v, gesture, previewOnly)` consumes the backend simulator hint without accepting `stop`, `wave`, malformed versions, unknown names, or hardware overrides. `show` returns a generation token so a timer from a previous reply cannot reset the current face. Use the decoder in the existing app only for local animation. Add no GATT or network writes from this state.

## Build and verification
The packaged APK was signed with a separate test identity, compiled with Android SDK 35, and verified by apksigner. The app package is `com.altronics.simulator`. Pass a local test signing key to `build-preview.sh`; no signing key is published. The workstation checks cover state transitions and manifest permissions. Physical phone playback and layout are not yet verified.
