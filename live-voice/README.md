# Altronics live voice backend prototype
Separate from the 0.4.2 APK and from Android capture/playback changes. This Worker is disabled by default, not deployed, and does not add Google/Firebase credentials, payment, or GitHub Actions.

## Interface for the Android branch
Connect an authenticated native WebSocket to `GET /v1/live?provider=cloudflare&lang=en` with the existing Altronics bearer session in the Upgrade request's Authorization header. Never put the session in a URL. This prototype accepts exactly one speaking provider and English. The Worker checks the session against the existing pilot before opening a fresh, private call room. Each attempt reserves one of three daily pilot calls. Active calls are limited to 60 seconds and five replies. Conversation text is kept in memory during the call only; the application's SDK persistence is overridden. Provider retention policies are separate.

- Send JSON `{"type":"start_call"}` and wait for a `status: listening` and `audio_config` frame.
- Send little-endian, signed 16-bit mono PCM at 16 kHz in ordinary 20 ms frames. The backend rejects frames over 6,400 bytes, bursts, and audio beyond the 60-second byte limit. Capture remains active during playback; Android should enable available acoustic echo cancellation.
- On a binary frame, queue output using the announced format (this sandbox announces `pcm16`, 16 kHz). Flush queued audio immediately on `playback_interrupt` from speech onset. Invalidate any app-side queued buffers for the interrupted turn. Do not treat old playback as a new user turn.
- Send `{"type":"end_call"}` and close the socket on End, app backgrounding, or disconnect. Do not auto-reopen the microphone after leaving the screen.
- Keep multi-provider comparison a separate, explicit text action. Do not send microphone audio to other providers through this route.

## Checks
Install the pinned dependencies once with `npm ci`. Then run `npm run test:offline`. It checks authorization and capture limits, dry-runs both bundles, and exercises the SDK WebSocket with simulated speech onset and PCM. It sends no real voice or model requests, does not use the Cloudflare account, and never deploys anything. A pass proves that the Worker can stop the canceled reply and deliver the next one in a local fixture; it does not prove Android microphone capture, echo cancellation, or actual device playback. Never publish the fixture Worker.

## Before enabling
Confirm the account's Workers Free allocation and no paid overage; the current connector cannot inspect Cloudflare billing. Confirm that the existing pilot can serve as a secure internal binding. Do not enable payments or add a card. Only use an isolated authenticated staging deployment after budget and data-handling checks. Validate actual audio, echo cancellation, interrupt discard, failure recovery, call timeout, and mic release on Android. Bangla (`bn-BD`) needs a separate STT/TTS evaluation; the English voice path must not claim Bangla support.
