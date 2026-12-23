# Altronics Mini: sensor and four-servo dry-run bench

## Existing hardware selection

Bayazid previously selected C3 SuperMini, SSD1306 0.96-inch 128×64 I²C OLED, MPU6050, two MG90S leg servos, two SG90 arm servos, INMP441 I²S mic, MAX98357A I²S amplifier, 4 Ω 3 W speaker, a fixed head and no neck servo. No hardware has been purchased for this C3 build. No new components or purchases are required for software testing.

## Reference allocation — not an electrically validated wiring diagram

The two I²C modules can use the same bus when the actual breakouts are 3.3 V-compatible and correctly pulled up. The current compile profile retains OLED SDA=4, SCL=5. MPU6050 address/identity is detected independently at 0x68/0x69; SSD1306 uses 0x3C/0x3D. Verify module pin labels and logic supply, address straps and pull-ups before connection. The IMU may be powered and tested with actuators and audio gear disconnected.

Candidate GPIO budget for a conventional SuperMini (subject to exact board, power and boot verification):

| Function | Candidate |
| --- | --- |
| OLED + MPU6050 I²C | GPIO4 SDA / GPIO5 SCL |
| Two leg + two arm servo signals | GPIO0, GPIO1, GPIO3, GPIO10 (not electrically tested; not enabled in this build) |
| Shared I²S bit/frame clocks | GPIO6 / GPIO7 |
| Microphone data in and amplifier data out | GPIO20 / GPIO21 (these are UART0 pins; must verify native USB console and boot behavior before assigning) |
| Boot strap pins | GPIO2, GPIO8, GPIO9 intentionally not used |
| Native USB | GPIO18/19 reserved |

ESP32-C3 has six hardware PWM channels and one I²S peripheral. The planned I²S mic/amp share BCLK/WS on a compatible full-duplex bus; use a 16 kHz, two-slot 32-bit I²S format as a future design candidate (64 clocks per frame). This is not an audio implementation or an echo-cancellation test. The direct allocation has no spare non-strapping exposed GPIO for a safety enable or extra sensors. First retain phone mic/speaker to free pins. An optional PCA9685 I²C PWM board would free four signal pins, but adds cost and needs a deliberate fail-safe output-enable design. Do not buy it yet.

## What this build actually does

Run `pio run -e c3_supermini_sensor_dryrun`. The new profile retains the OLED rendering and adds MPU6050 identity check, configuration, and raw 6-axis accelerometer/gyro reads on the same bus. Samples are approximately 10 Hz; this is diagnostics, **not** a calibrated attitude estimate, gait controller or balancing loop.

In USB serial at 115200 baud (newline):
- `face happy 2000` keeps existing display behavior.
- `simulate wave`, `simulate happy`, `simulate leg-check`: print four bounded, virtual joint values, not degrees or servo pulse widths. Require recent valid IMU data; no raw motor commands accepted.
- `simulate stop`: stop the virtual demo. The demo also stops on a missing, stale or failed sample and at 1.2 seconds; a renewed sensor does not automatically restart it.

The firmware contains **no servo PWM driver, position-to-pulse mapping, actuator initialization or Wi-Fi/AI commands**. Do not attach actuators to this bench. No actual motion or safety control is certified by these tests.

## Power and mechanical acceptance (future)

Original TowerPro MG90S and SG90 specifications reference 4.8 V and an external supply; clone requirements and stall currents can differ. Do not run servo power from C3 GPIO, 3V3 pin, or USB/board regulator. Design a separately regulated servo rail with common signal ground, adequate protection and an accessible physical power cutoff. Determine regulator/battery current capability from actual servo peak/stall/load measurements and audio/logic demand; no guessed rating or unsafe battery charging connections. Verify 3.3 V control compatibility and boot/reset signals, mechanical limits, center, travel, torque, linkage and pinch clearance. Test one unloaded servo with the robot supported before any combined motion. Do not enable AI-generated raw motor values; only locally validated predefined gestures after hardware safety tests.

## Verification

2026-12-23: all six host test executables passed (face pixels/timing; firmware entry generic and OLED mock; motion/IMU decoder; mock MPU6050 I²C identity and register reads; integrated OLED + IMU + virtual joints entry). Actual generic C3 RISC-V firmware target compiled successfully: 16,300 bytes static RAM, 266,198 bytes flash (20.3% of configured app partition). esptool validated checksum and image hash. No real IMU, servos, mic, speaker, phone pairing or physical robot were tested.

[Compile-verified package](preview/Altronics-C3-Sensor-DryRun.zip) SHA-256: `49abfcf45075a1b2baa3658d8a9d776bf2cd66ccbe4b0f26f625f8244779a413`. No card or AI requests.

Primary references: [MPU6050 register map](https://invensense.tdk.com/wp-content/uploads/2015/02/MPU-6000-Register-Map.pdf), [INMP441 datasheet](https://invensense.tdk.com/wp-content/uploads/2015/02/INMP441.pdf), [MAX98357A](https://www.analog.com/en/products/MAX98357A.html), [ESP32-C3 LEDC](https://docs.espressif.com/projects/esp-idf/en/v4.4.3/esp32c3/api-reference/peripherals/ledc.html), [ESP32-C3 I²S](https://docs.espressif.com/projects/esp-idf/en/v5.4/esp32c3/api-reference/peripherals/i2s.html), [TowerPro MG90S](https://towerpro.com.tw/product/mg90s-3/), [SG90](https://towerpro.com.tw/product/sg90-analog/), [NXP PCA9685](https://www.nxp.com/docs/en/data-sheet/PCA9685.pdf). The pinned Arduino 2.0.17 uses an older ESP-IDF driver; full-duplex audio behavior needs real verification before enabling.
