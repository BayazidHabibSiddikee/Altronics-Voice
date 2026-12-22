# Altronics Mini v1 — agreed product architecture

Status: design draft, not a released APK or validated PCB. This supersedes the S3 desktop wiring concept for the proposed budget C3 model; do not fabricate that previous schematic for this model.

## Hardware
- ESP32-C3 SuperMini; no camera; four positional micro servos: two MG90S hips and two SG90 shoulders (all MG90S optional).
- Fixed head; 0.96-inch 128x64 I2C SSD1306; GY-521 MPU6050 on same I2C bus; optional proximity/gesture expansion, not required for v1.
- INMP441 digital mic and MAX98357A I2S amplifier; 4-ohm 3W speaker. Audio shares BCLK/WS only when configured compatibly.
- Four direct hardware PWM channels; no PCA9685 unless tested pin/power constraints require it. Confirm board pinout and strap-pin states. Separate regulated servo power with common ground; size power from measured worst-case load, not idle current. Start with current-limited bench supply; choose protected battery and power/charging design after measurements.
- Short penguin-like legs, broad feet, low battery, fixed head, removable access cover. Walking is experimental. Do not claim balanced gait until tested.
- Budget sample listings in BDT: C3 539, MG90S x2 480, SG90 x2 300, OLED 230, MPU6050 200, INMP441 297, MAX98357A 270, speaker 100 (indicative) = 2416 before power, shell, connectors, shipping. User's C3 local quote 450–500. No assumption that a finished unit fits 2500.

## Android experience
Keep app lightweight; no bundled LLM. Home: paired robot status, provider selector, start/stop conversation, face and connection state. Chat: live transcript, push-to-talk fallback, optional English/Bangla voice. Robot: pairing, Wi-Fi setup, safe pose/motion test, battery/tilt when available, emergency stop. Settings: connected provider, model, microphone/voice mode, explicit usage/cost disclosure, unlink.

## Providers
- Existing eligible Sign in with ChatGPT Responses integration: preserve current registration and account isolation; verify permission and actual inference, do not promise access to consumer ChatGPT voice or conversations. Existing repo is private; verify eligibility and distribution terms before production.
- Gemini: official supported API credential and model, check free-tier/live eligibility.
- Claude: supported API credential/model; voice via Android STT/TTS unless official supported voice integration is verified.
- Cloudflare Workers AI: scoped token/account or authenticated dedicated gateway; no paid services activated by default.
- Each provider exposes text, stream, audio-in, audio-out capability flags. Explicit provider selection; no silent fallback to a paid provider; no provider tokens sent to ESP32.

## Continuous conversation, not necessarily native full duplex
Current MainActivity invokes RecognizerIntent on each Talk press, calls ChatSession.ask, then Android TTS. It stops TTS on pause. That is one-shot and explains the reported limitation.
Implement microphone permission and user-started session with visible states IDLE, LISTENING, THINKING, SPEAKING, STOPPED, ERROR. For turn-based providers use a bounded recognizer session, keep history, stop recognition before TTS, restart after final utterance completion while user session remains active; recover gracefully from timeout, permission denial and network failure. Avoid feedback and unbounded retries. Stop/mute immediately on demand. Use a supported streaming speech API for true realtime interruption/full duplex; do not promise native ChatGPT voice via the Responses authorization. Android SpeechRecognizer is not designed for indefinite capture, so test several consecutive turns, lifecycle transitions and device-specific recognition behavior before release.
For ESP32 I2S audio, stream audio frames over authenticated local Wi-Fi through the phone app; BLE for provisioning/control. Bluetooth headset routing to an official AI app is a separate optional mode requiring compatible audio hardware; C3 BLE alone doesn't implement Classic HFP. Do not intercept other apps' private transcripts.

## Robot protocol
Authenticated pairing with per-device secret, local session/replay protection and constrained messages. A provider adapter supplies text and permitted emotion/action values; classifier fallback for plain text. JSON response schema: speech, face (neutral/happy/sad/curious/thinking/sleepy), action (idle/wave_left/wave_right/dance/rock), optional short caption. Unknown/invalid action becomes idle. Firmware maps allowlisted actions to fixed bounded trajectories; no raw model-generated servo angles. Stop on disconnect or fall, and require explicit user enablement for movement. No API keys on robot.

## Validation gates
1. Confirm specific board and module pinout; update KiCad for C3 (the initial S3 schematic is historical only).
2. Bench test separate servo power/current, I2S mic/amp shared clocks, OLED and IMU.
3. Test Android app permission, repeated turns, stop/restart, audio echo, network failure, and provider credentials with separate opt-in.
4. Test ESP pairing, reconnect, malformed/replayed command rejection, payload and audio latency, movement limits.
5. Confirm fit and gait in physical body. No release or fabrication claims until verified.
