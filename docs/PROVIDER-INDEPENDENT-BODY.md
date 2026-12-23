# Altronics Body — provider-independent direction

## Goal confirmed on 2026-12-23

Altronics is a physical body for the user's existing assistants (ChatGPT, Gemini, Claude and others), not an attempt to replace them with a new assistant. The user's priority is natural, continuous conversation, with the robot's physical display, expression, audio, sensors and actuators independent of the model provider. Keep the cost at zero during development: no paid API, card, new accessory purchase or GitHub Actions.

## Two independently testable paths

1. **Existing assistant**: run a native voice conversation in the official app. ChatGPT supports [Background conversations](https://help.openai.com/en/articles/20001274-chatgpt-voice) in Settings > Voice on supported versions, subject to account limits. Start voice there and, if desired, open the Altronics body screen in the foreground. This is an official app session, not an Altronics API integration. Gemini Live and Claude mobile voice should be tested separately; do not assume identical background behavior or voice-event interfaces.
2. **Physical body**: use the C3 firmware for OLED, IMU and future calibrated servos. The current [0.4.9 LAN preview](../preview/C3-LAN-PREVIEW.md) allows manual authenticated faces on a private LAN without an AI key. The phone-only face preview is available before the C3 is purchased. No microphone, audio, PWM or raw model motor command is sent over this display transport.

OpenRouter 0.5.0 is an optional experimental *custom* app brain. An account key is **not required** for the native-app body path. Official ChatGPT accounts and the developer API are [separately billed](https://help.openai.com/en/articles/9039756-managing-billing-for-chatgpt-and-the-api-platform). A custom in-app integration for GPT, Gemini or Claude requires each provider's official interfaces and verified no-cost access; do not promise that the consumer plan is an API or automate/log into another app to simulate access.

## No-purchase feasibility test

- If the user has an existing headset with a mic, verify the official ChatGPT app uses it for both input and output. If no accessory is available, place the phone where the robot's head would sit and use its built-in microphone/speaker. Test two follow-up turns without tapping Talk; try a natural spoken interruption. Record whether a conversation continues when the body screen is foregrounded after enabling the official background voice setting.
- A successful native-app voice test does **not** prove the C3 receives the conversation, nor does successful display pairing prove a model sends automatic expression events.
- Once the C3 and verified OLED/IMU are available, test the body independently, with actuators disconnected and no audio peripherals yet. Use neutral, happy, sad and thinking via manual authenticated LAN, then physically observe the screen. Confirm the sensor separately.
- Android supports compatible [USB Audio Class headsets](https://source.android.com/docs/core/interaction/accessories/headset/usb-headset-spec). For future robot-head audio, a compatible existing headset is a no-purchase prototype. The bare C3 cannot act as a conventional Bluetooth headset: [Espressif's feature table](https://docs.espressif.com/projects/esp-idf/en/stable/esp32c3/api-guides/ble/overview.html) lists neither Classic Bluetooth nor standard BLE Audio support for C3. Do not buy the board expecting that feature. C3 custom I²S audio requires a supported audio path into a custom app, not automatic access to an unrelated app's audio.
- Do not claim synchronized gestures/listening/speaking events until a documented provider integration supplies the event and a real test confirms it. Do not capture another app's audio or automate accessibility to infer its conversation.

## Next software stage

A unified Body mode with no API key, manual local expressions and authenticated C3 controls is the immediate user-facing path. A provider adapter should supply optional standardized body events, with provider-specific auth and cost policies isolated; body mode must still work with no adapter. Use the supported audio route separately. Keep motor hardware disabled until actual power, travel, mechanical and interruption checks are completed.

No official-app audio routing, physical board, or automatic assistant-to-body event synchronization has been tested yet.
