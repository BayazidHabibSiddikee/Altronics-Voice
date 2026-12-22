# Altronics Voice Face Preview 0.4.5
This is the Kaia eye renderer in the Voice UI, not a replacement for the installed 0.4.2 Voice pilot or 0.4.4 simulator. It has its own package, `com.altronics.voicefacepreview`.

## Phone test
- Install the signed preview on Android 8+. Enable airplane mode and open **Altronics Voice Face Preview**.
- Tap **Try face (offline)** repeatedly to cycle through Happy, Sad, Thinking, and Idle. Try fast taps, then wait for the latest reaction to reset. Leave the app mid-animation and reopen it: the face should be idle.
- **Sample voice** uses Android's installed offline speech voices if available. This APK has neither Internet nor microphone permission and cannot contact the model, log in, or control an ESP32.

## Voice integration
In the normal source build, waiting on a reply shows Thinking and an optional top-level `reaction` hint, `{"v":1,"gesture":"happy","preview_only":true}`, selects one local face. Unknown, malformed, or missing hints are neutral. Stale callbacks after leaving or ending the call cannot restore a previous expression. The existing request, authentication and speech recognition flow are unchanged. This branch does not deploy a backend or replace the existing pilot. No live provider request or physical phone test was performed.

The native Canvas renderer uses eye artwork from [Kaia Face 0.1.0](https://github.com/kaiaai/kaia-face.js) under Apache 2.0. The original license is packaged at `app/src/main/assets/face/LICENSE-kaia.txt`.

`tools/build-offline-voice-face.sh` packages the offline variant with SDK 35 and a local test signing key. The JVM suites cover hands-free transitions, validated reaction selection, stale callbacks, timers, and reduced motion.
