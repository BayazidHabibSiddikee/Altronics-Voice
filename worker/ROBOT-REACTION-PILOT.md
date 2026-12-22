# Altronics reply-to-robot preview
The response remains provider-independent. The handset displays the model's selected reply and reads it aloud through existing Android TTS. The Worker adds at most one optional simulator hint, derived server-side from that same reply. It does not make another inference request.

Example completion shape (abbreviated):
```json
{
  "answer": "Well done! The light is ready.",
  "model": "selected-model",
  "results": [],
  "reaction": {"v":1,"gesture":"happy","preview_only":true}
}
```

## Android handoff
- Keep existing text and audio unchanged. Treat a missing hint, wrong version, unknown gesture, or missing/false `preview_only` as idle. Animate only the on-screen simulator; do not forward this object to Bluetooth, Wi-Fi, serial, or a motor service.
- The only automatic preview values are `idle`, `happy`, `sad`, and `think`. One hint comes from the reply selected for playback, not other comparison results. When the user ends the call or interrupts the reply, clear the preview. A repeat can be ignored.
- English and Bangla greeting cues are deliberately narrow. Arbitrary commands, angles, model-generated JSON, and unknown emotion wording stay idle. The preview is optional decoration, not a reliable emotion detector.
- The prescribed physical BLE channel remains separate: service `4c545200-7b5d-4e92-a5aa-85992454aa00`, characteristic `4c545201-7b5d-4e92-a5aa-85992454aa00`. Do not map the preview straight to its JSON command format. First verify a paired ESP32-S3 with an LED-only test and a real stop path. Any later manual gesture needs explicit user action; firmware must reject malformed packets and stop on timeout/disconnect before connecting a servo.
- Spoken audio stays on Android in this change. Sending audio to an ESP speaker requires a separate transport and a physical device test.

## Verification and cost
Run `node --test worker/providers.test.mjs worker/reactions.test.mjs`. The eight tests exercised mocked replies, the selected-answer contract, and English/Bangla preview behavior. This branch does not deploy a Worker, enable a model provider, add billing, or make a model request. The existing pilot's real reply and mic tests remain distinct.
