# Altronics Simulator 0.4.4
A separate Android app for a no-cost phone check. It installs alongside the current Altronics Voice pilot. It uses scripted sample replies, an animated local robot face, and the Android device's already-installed offline text-to-speech voices. It contains no network, microphone or Bluetooth permissions, provider keys, OAuth, paid calls, model inference, or hardware controls.

## Phone check
1. Install the signed APK on Android 8 or newer. It updates Simulator 0.4.3 and leaves Voice 0.4.2 alone. Open **Altronics Simulator**; no tester code is needed.
2. Turn on airplane mode. Play a happy, a sympathetic, a thinking, and a neutral sample. Look for a happy bounce, lowered sad eyes, an upward thinking gaze, and an idle blink. The face returns to idle.
3. Play a second sample before the first animation ends. The earlier timer must not reset the later face. Press **Stop sound and reset face** or leave the app to stop the sample.
4. Try Bangla if an offline Bangla voice is already installed. If no offline voice is available, the app explains that while keeping the text and face working.
5. Report your Android model and which of text, face, sound, and Stop worked. This preview does not test real model replies, microphone capture, live interruption, or physical ESP32 behavior.

## Code boundary for Android integration
`PreviewState.decode(v, gesture, previewOnly)` consumes the backend simulator hint without accepting `stop`, `wave`, malformed versions, unknown names, or hardware overrides. `show` returns a generation token so a timer from a previous reply cannot reset the current face. Use the decoder in the existing app only for local animation. Add no GATT or network writes from this state.

## Build and verification
The packaged APK was signed with a separate test identity, compiled with Android SDK 35, and verified by apksigner. The app package is `com.altronics.simulator`. Pass a local test signing key to `build-preview.sh`; no signing key is published. The workstation checks covered face timing, reduced-motion behavior, stale timers, bundled sprites, no manifest permissions, and matching upgrade signatures. Physical phone playback and layout are not yet verified.

## Face artwork and renderer

Uses the original [Kaia Face](https://github.com/kaiaai/kaia-face.js) 0.1.0 eye sprites (Apache-2.0; see `app/src/main/assets/face/LICENSE-kaia.txt`). The eight PNGs were extracted unchanged from the published package's embedded data, retaining the original eyes as assets. Package tarball integrity: `sha512-d6pW4H/dWVE+NO0EjYkB0roz//UXIEZA+oOXT27+JgT+nbKX2OlrdjZQq8CJqr+a1z67rd2IAA90YDCptrgyrA==`. All animation and color treatment run in Android's native Canvas. No browser, scripts, remotely loaded art, or new permissions. When Android disables animations, expressions change instantly instead of animating.

For JVM tests, compile `PreviewState.java`, `FaceMotion.java`, and `test/*.java` with Java 17. Run `com.altronics.simulator.PreviewStateTest` and `com.altronics.simulator.FaceMotionTest`.
