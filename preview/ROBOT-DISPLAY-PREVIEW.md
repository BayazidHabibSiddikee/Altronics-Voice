# Altronics Robot Preview 0.4.8

The combined app contains the Kaia face and continuous voice test from 0.4.7, plus a display connection test. It installs separately from earlier phone pilots. No account, AI model, ESP32, or card is needed.

## Phone check
Open **Altronics Robot Preview**, tap **Try robot display (mock)** and then **Test mock robot**. The status must say `Mock received: happy · 2000 ms`. The face changes only after a paired loopback mock returns the correct pose. The text reply appears; the handset can speak it if an offline English voice is already installed. Press Stop or go back to cancel and stop speech. Airplane mode works; no mic is needed for this display test.

## Compatibility
- Reference: the user's own [CupCake source at 42d131e](https://github.com/BayazidHabibSiddikee/CupCake/tree/42d131e3a05d25b23fd12513682059561c4d0f73), specifically its [WebSocket sender](https://github.com/BayazidHabibSiddikee/CupCake/blob/42d131e3a05d25b23fd12513682059561c4d0f73/app/src/main/java/com/cupcake/network/EspWebSocketServer.kt) and [firmware decoder](https://github.com/BayazidHabibSiddikee/CupCake/blob/42d131e3a05d25b23fd12513682059561c4d0f73/firmware/src/net.cpp).
- The board is the WebSocket client. The phone sends a `face` message, with a **stringified** JSON payload containing `expression` and `duration`. The fixture maps Altronics idle/happy/sad/think to neutral/happy/sad/thinking and uses a 2000 ms duration.
- A phone-local WebSocket server accepts only the loopback peer and a randomly generated mock pairing token. The mock sends a minimal status envelope and decodes the same display frame. Wrong tokens and non-display payloads are rejected. This is not real board pairing, provisioning or a LAN discovery service.
- The pinned firmware drops binary audio frames (comment: no amp in this build). No PCM is sent to the board and no motor or hardware command is implemented.

## Verification
The Java test `RELAY_JARS=/path/to/pinned/jars robot-display/test/run-jvm.sh` exercises a real local WebSocket server and client for all four face expressions, wrong-token rejection, and malformed/disallowed frames. The Android APK is built with SDK 35 via `tools/build-robot-preview.sh` and a local test key. See the 0.4.7 guide for existing phone-only audio fixture and pinned dependencies.

Phone UI/audio, physical hardware, OLED compatibility and ESP32 provisioning have not been verified. The next hardware test depends on which board is used (the pinned CupCake firmware is S3, not a confirmed C3 target). Verify the board/firmware combination before enabling local LAN transport. Do not enable motors or assume board speaker support from the phone's successful mock.
