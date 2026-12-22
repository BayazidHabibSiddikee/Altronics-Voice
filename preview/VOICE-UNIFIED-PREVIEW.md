# Altronics Voice Unified Preview 0.4.7
This preview puts the Kaia face and continuous-audio test in the same app. It installs beside Altronics Voice 0.4.2, the face preview, and the USB-only test. No account, API key, subscription, or billing change is needed.

## Phone-only test (no USB)
1. Install the signed [APK](Altronics-Voice-Unified-0.4.7.apk) on Android 8+ and open **Altronics Voice Preview**. You can leave airplane mode on.
2. Tap **Try continuous voice (local)**, then **Start phone-only test** and grant microphone access. If Android dismisses the start while asking for permission, tap Start again.
3. Wear headphones first. Speak briefly, pause, and listen for a three-second tone. Speak again while it’s playing. The first tone should cut off, **Playback cutoffs** should increase, and a different tone should play after you pause.
4. Tap **End call** and check that Android’s microphone indicator goes away. Repeat once by leaving the app while a tone plays. The mic should not restart when you reopen the app.
5. Use **Try face (offline)** on the first screen for the existing reaction test.

Phone-only mode uses an on-device sound threshold and generated tones. It never sends mic audio anywhere. The threshold is a fixture, not production speech detection or AI conversation. Speaker echo can make an open-mic test unreliable; start with headphones.

## Optional actual relay test
Run the loopback Worker on a computer using the [0.4.6 relay setup](https://github.com/BayazidHabibSiddikee/Altronics-Voice/blob/android-live-relay-local/android-live/README.md), forward TCP 8787 with ADB reverse, then choose **Start USB relay test** within this app. That mode connects only to loopback and uses the same client protocol and audio path as the earlier APK. It does not use a real provider.

## Build and verification
Use `tools/build-voice-unified-preview.sh` with SDK 35 and the pinned Java-WebSocket/SLF4J dependencies documented in the relay setup above. It compiles the preview with account/model networking disabled. The installed package remains separate. The existing source build and backend are not deployed or changed by installation.

The current signed build passed the on-device fixture logic tests, the JVM test against the actual local Worker, face-motion tests, and turn-based state regression tests. Physical Android microphone, echo, and speaker playback remain to be verified. The Bluetooth/ESP32 and live-model paths are not enabled in this preview.
