# Altronics C3 LAN Preview 0.4.9

Two matching compile-verified artifacts:
- [Android APK](Altronics-C3-LAN-Preview-0.4.9.apk), signed for a separate package `com.altronics.c3lanpreview`, min SDK 26, target 35. SHA-256 `573d09ee9a6fa3ef7200996860c8e38d8d6113364c5ae8665b360ab172a42c30`.
- [C3 firmware reference package](../firmware-c3-display/preview/Altronics-C3-LAN-Firmware-0.4.9.zip). SHA-256 `bc5683421c3f1548f78dadf856cad45dfd75c7474e476c938db901dbb793d6e1`.

This is a genuine LAN implementation for the selected SuperMini and 0.96-inch SSD1306 reference (SDA4/SCL5), with OLED/MPU6050 diagnostics and virtual-joint simulation retained. It is **not** a production robot release. No C3 or physical handset/LAN test was available. No motor GPIO, board audio, real AI replies or cloud calls are enabled.

## Local pairing after hardware is available

Confirm actual 4 MB SuperMini, native USB, SSD1306 128×64 and compatible 3.3 V I²C modules before flashing. Follow the [reference hardware guide](../firmware-c3-display/README.md) and [sensor guide](../firmware-c3-display/SENSOR-MOTION-BENCH.md). Keep servos and audio disconnected. Use a trusted private Wi-Fi network, not public Wi-Fi, a forwarded port, or a shared untrusted network. Do not send passwords or pairing keys in chat.

1. Prefer building from source with `pio run -e c3_supermini_lan`; use PlatformIO upload only after checking the board. USB serial at 115200 baud, newline terminated. Wi-Fi starts off. Locally enter `wifi SSID|password` (ASCII SSID max 32, WPA passphrase 8–63 chars; delimiter not supported inside either). No credentials are written to source or logged by firmware; a serial terminal's own input history/echo may show them, so use a private console. The firmware requests RAM-only Wi-Fi configuration and disables auto-reconnect; no external/cloud calls.
2. On the isolated board's serial console, wait for `LAN ready at ...:8765`; enter `pair` to generate a new 128-bit key valid for five minutes. Keep it private. End with `wifi-off`; a link loss also closes the listener, pairing expires, and a new pair replaces the old key.
3. Install APK (separate app, existing 0.4.8 stays intact). Open **Connect C3 robot (Wi-Fi)**, enter the board's private IPv4 and 32-character pairing key. Send neutral, happy, sad or thinking. The handset accepts only an authenticated reply. A reply with `panel-ready` means OLED initialization succeeded, not proof of a physical render. Observe and record the screen. If pairing expires, use the local console to rotate it. The phone clears its key and closes the active connection when leaving the screen or tapping End. The board-side key remains valid until expiry, replacement or Wi-Fi shutdown.
4. No CPL/Cloud service is involved. Use the existing phone-only local voice fixture for interruption and the old CupCake mock via their separate buttons. Real reply-to-robot dispatch, full board microphone/speaker, physical servo calibration and powered movement remain unfinished.

## Protocol (display only)

Plain TCP on port 8765, station-mode private IPv4 only. HMAC-SHA256 per random server nonce, using a 16-byte shared session key entered locally. The key itself never crosses the socket. One bounded request per connection. Board's authenticated reply includes pose and panel initialization status. Replayed request from a prior nonce, wrong HMAC, unknown gesture or malformed/oversized input is rejected. No general RPC, motor or audio fields. Not encrypted: a local observer can see expressions, addresses and timing; no sensitive conversation data should be sent. Do not reuse this transport for speech; a protected audio transport is a future milestone. A hostile LAN can still deny service or relay traffic; this does not constitute production security.

## Verification

C3 target compiled at 41,460 bytes static RAM (12.7%) and 751,230 bytes flash (57.3% of configured app partition); esptool app image checksum and validation hash passed. All six host firmware suites passed. The `robot-display/test/run-c3-lan.sh` host test uses the actual Android client's Java socket against a C++ server using the exact shared firmware protocol parsing/signing code and OpenSSL. It verified all four faces, wrong key rejection, a forged acknowledgement rejected, panel missing status, malformed/replayed requests and private address checks. The actual hardware Wi-Fi stack was compiled, not exercised. APK passed v2/v3 signature verification, SDK/manifest inspection, and existing CupCake loopback and phone-only voice fixture tests. Reran the existing USB local relay fixture with pinned dependencies, Wrangler dry-run only and local Miniflare. The JVM Android client received first PCM, flushed it at simulated speech onset, received the second PCM and blocked further audio after End. See the existing relay fixture guide on the separate `android-live-relay-local` branch. This is not an end-to-end physical test or a live provider test.

No GitHub Actions, paid model requests, account billing changes, motor movement or purchases.
