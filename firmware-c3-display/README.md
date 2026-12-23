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

Both the default pin-disabled C3 target and a compile-only variant with dummy GPIO definitions built using PlatformIO 6.2.0, Espressif32 6.10.0, Arduino ESP32 2.0.17 and RISC-V GCC 8.4.0. The compile-only image used 15,236 bytes static RAM (4.6%) and 261,770 bytes flash (20.0% of the configured app partition). Host regression tests passed again. Neither image was flashed. Dummy GPIO definitions are not wiring recommendations. See the newer explicit reference profile below.

## Selected reference: ESP32-C3 SuperMini + 0.96-inch OLED

Bayazid selected the standard SuperMini and a 0.96-inch I²C display, before buying hardware. For this reference only, assume 4 MB flash, native USB, and a 3.3 V-compatible 128×64 SSD1306 module. SuperMini clones and OLED modules can differ; verify actual markings, controller, voltage and pull-ups before connecting or flashing.

| OLED header | ESP32-C3 SuperMini reference |
| --- | --- |
| GND | GND |
| VCC | 3V3 (only if module accepts 3.3 V) |
| SDA | GPIO4 |
| SCL | GPIO5 |

Use header labels, not assumed header order. GPIO4/5 were deliberately chosen as general-purpose I/O instead of boot strapping GPIO2/8/9 or native USB GPIO18/19. The reference [SuperMini pinout and schematic](https://www.th3dstudio.com/wp-content/uploads/2024/05/ESP32-C3-SuperMini-datasheet.pdf) and [Espressif GPIO documentation](https://docs.espressif.com/projects/esp-idf/en/stable/esp32c3/api-reference/peripherals/gpio.html) support the design choice; they do not identify an unpurchased board. Power the isolated verified board via USB only, no actuators or audio peripherals connected.

Build from source with `pio run -e c3_supermini_oled096`. The profile uses 4 MB, DIO, 40 MHz flash and native USB CDC. The prior pin-disabled `c3_display_bench` target remains available. The [reference build archive](preview/Altronics-C3-OLED096-reference.zip) contains the compiled image and matching bootloader/partition artifacts, hashes and manifest. It is a compile-verified reference, not a physical release. Prefer PlatformIO source upload once the actual hardware is verified; do not flash blindly or use any dummy GPIO test configuration.

On 2026-12-23, both current targets compiled successfully. The reference target uses 16,260 bytes static RAM (5.0%) and 261,890 bytes flash (20.0% of app partition). The host regression suite passed, including skipping byte-identical framebuffer transfers and handling I²C faults. The reference app image checksum and validation hash were checked with esptool; the archive SHA-256 is `30ea5ff3768d13857ada4dca47f05f914bae7db99df2948ec62c275f83d6e455`. No physical hardware or phone-to-board network test was run.

## Board bring-up (not yet performed)

The PlatformIO config pins Espressif32 6.10.0 and uses the generic ESP32-C3
DevKitM-1 build profile with USB CDC; this is not proof of compatibility
with any specific SuperMini clone or flash size. Confirm exact board, OLED
controller (SSD1306 128×64), supply and pull-ups, pinout, and USB/flash settings
before any connection or upload. Disconnect all actuators and audio hardware
from the board for this bench. Do not flash the stock CupCake firmware for
this test: that firmware initializes its servos on boot.

After verifying electrical details, use the reference profile only if the hardware matches, or configure the verified OLED_SDA and OLED_SCL GPIO numbers in platformio.ini. The generic pin-disabled target intentionally does not drive an I2C bus. Build with `pio run -e c3_supermini_oled096` in this directory for matching reference hardware, or `pio run -e c3_display_bench` for the pin-disabled compile. The generic C3 target compiled successfully; actual board-specific build and flash verification remain required. No hardcoded board pin assumptions or secrets
are included. Run the physical test only after a compatible image is verified.

### Serial first, display second

Before attaching the display, verify the isolated board's USB connection and console. The current build uses native USB CDC (`ARDUINO_USB_CDC_ON_BOOT=1`), while the reference DevKitM-1 uses a USB-to-UART bridge. The selected SuperMini must be checked independently. A successful upload and silent monitor can mean a serial-route mismatch, not a failed OLED. If unclear, compare `pio device list` before and after plugging in the board using a data cable, and identify the interface from the board documentation and enumerated device. Select the matching console profile before flashing; USB-C by itself does not identify the interface. See [Espressif board reference](https://docs.espressif.com/projects/esp-dev-kits/en/latest/esp32c3/esp32-c3-devkitm-1/user_guide.html) and [USB CDC behavior](https://docs.espressif.com/projects/arduino-esp32/en/latest/guides/tools_menu.html#usb-cdc-on-boot). Confirm the startup banner and reject invalid input with no peripherals connected before checking OLED wiring.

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

### Future shared-bus and audio testing

The current display loop sends 64 short data transfers for a 1,024-byte framebuffer at 100 kHz, so wire time alone is roughly 104 ms per full frame before software overhead (not a measured latency). The current revision skips byte-identical frames; before adding a shared sensor or audio workload, measure actual frame timing and bus occupancy and consider updating changed pages where possible. A successful memory-size check does not verify combined workload latency.

References: [Arduino ESP32 Wire API](https://docs.espressif.com/projects/arduino-esp32/en/latest/api/i2c.html),
[PlatformIO Espressif32 platform](https://docs.platformio.org/page/platforms/espressif32.html).
