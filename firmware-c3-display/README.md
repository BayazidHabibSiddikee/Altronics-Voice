# Altronics ESP32-C3 display-only bench

This is a separate no-cost bench target for the selected C3 SuperMini concept.
It is **not** the existing ESP32-S3 CupCake firmware, not a complete robot,
and not an Android pairing release. It has no Wi-Fi, cloud, microphone,
speaker, motor, servo, or actuator code. The 0.4.8 Android APK remains the
phone-local WebSocket mock.

## What is implemented

- Four 128×64 monochrome expressions using original programmatic drawing:
  neutral, happy, sad and thinking; blink and thinking-dot animation.
- Latest timed expression wins; repeated expressions refresh their duration.
  Expiry restores the explicit persistent base, not another transient.
  Duration 0 sets a new base; durations above 10,000 ms are rejected.
- Unsigned elapsed-time arithmetic handles millis() wrap.
- A bounded serial bench input accepts only `face <expression> <ms>`.
- No I2C is started with the default build flags. Once pins are explicitly
  configured, probe only 0x3C and 0x3D; absent/ambiguous displays and failed
  transfer are reported, not treated as successful visual rendering.

## Automated checks (host only)

Run `bash test/run.sh` with a C++11 compiler. Tests exercise the actual
state and pixel code, plus the firmware entry point using fake Serial and Wire.
They cover normal expiry, repeats, overlaps, latch, timer wrap, invalid input,
four different buffers and blink, no configured pins, no OLED, both addresses,
each unique address, I2C failure and overlong/invalid serial input.

## Target compile verification (2026-12-23)

Both the default pin-disabled C3 target and a compile-only variant with dummy GPIO definitions built using PlatformIO 6.2.0, Espressif32 6.10.0, Arduino ESP32 2.0.17 and RISC-V GCC 8.4.0. The compile-only image used 15,236 bytes static RAM (4.6%) and 261,770 bytes flash (20.0% of the configured app partition). Host regression tests passed again. Neither image was flashed. Dummy GPIO definitions are not wiring recommendations, and no firmware binary is distributed until the physical board and OLED wiring are confirmed.

## Board bring-up (not yet performed)

The PlatformIO config pins Espressif32 6.10.0 and uses the generic ESP32-C3
DevKitM-1 build profile with USB CDC; this is not proof of compatibility
with any specific SuperMini clone or flash size. Confirm exact board, OLED
controller (SSD1306 128×64), supply and pull-ups, pinout, and USB/flash settings
before any connection or upload. Disconnect all actuators and audio hardware
from the board for this bench. Do not flash the stock CupCake firmware for
this test: that firmware initializes its servos on boot.

After verifying electrical details, pass explicit OLED_SDA and OLED_SCL
GPIO numbers in platformio.ini. Defaults intentionally do not drive an I2C
bus. Build with `pio run` in this directory. The generic C3 target compiled successfully; actual board-specific build and flash verification remain required. No hardcoded board pin assumptions or secrets
are included. Run the physical test only after a compatible image is verified.

Serial terminal: 115200 baud, newline terminated.
- `face neutral 0`
- `face happy 2000`, repeat after one second; happy must persist a further two seconds.
- `face happy 2000`, then `face sad 2000` before expiry; after two seconds sad must return to neutral.
- `face thinking 1000`
- `motor 90` must be rejected (no movement code exists).

An accepted message or I2C ACK is **not** evidence that an OLED rendered.
Observe the physical display, and note controller/address or any error log.
Phone-based voice and the next authenticated local phone-to-board transport
are separate milestones. No model calls are made by this firmware.

References: [Arduino ESP32 Wire API](https://docs.espressif.com/projects/arduino-esp32/en/latest/api/i2c.html),
[PlatformIO Espressif32 platform](https://docs.platformio.org/page/platforms/espressif32.html).
