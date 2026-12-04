# Hardware and compatibility

Recorded 2026-12-04. Owner-confirmed behavior, manufacturer specifications and engineering proposals are separated below. No alternative board was connected to this vehicle during development.

## Current working installation

| Component | Owner-provided configuration |
|---|---|
| Vehicle | 2013 Fiat 500, US market, 1.4 MultiAir gasoline |
| Phone | Samsung Galaxy S25 Ultra, Android 16 |
| Serial adapter | Generic ELM327 advertised as v1.5 and Bluetooth device `OBDII`; Bluetooth Classic SPP |
| Routing cable | Yellow Fiat OBD adapter, vehicle body-CAN pair on pins 1 and 9 |
| CAN reception | 50 kbps, extended 29-bit identifier `0x06284000` |
| Audio | Samsung → Bluetooth D300 → optical TOSLINK → Musway D8 V2 DSP |

The owner received steering-wheel frames through Windows Tera Term and an Android Bluetooth serial terminal, individually confirmed volume up/down, and reports that the delivered app works wonderfully. The ELM serial link and D300 audio link have separate roles. The application controls native media and volume; it does not transport audio or configure the DSP.

The clone's label does not establish genuine ELM firmware, exact transceiver circuitry or electrical silence. `ATCSM1` returns `?` on this adapter. **Unverified adapters are intended for parked testing. Permanent driving use requires electrically compatible listen-only hardware.** The application shows an informational warning; it has no recurring acceptance dialogs or timer gates.

## Yellow adapter and electrical unknowns

The established routing fact is the vehicle-side pair **1/9**. Do not substitute standard OBD CAN pins 6/14 in the application documentation or use an unverified cable diagram. The precise continuity through this particular cable, CAN-H/CAN-L polarity, voltage levels, termination and physical-layer variant were not measured or supplied. A cable's color alone is not a verified wiring specification.

50 kbps describes the bit rate; it does not identify the physical-layer standard or prove compatibility with a conventional high-speed CAN transceiver. An external board needs both the correct logical CAN settings and a transceiver compatible with the actual bus. Do not add termination resistors to a vehicle network speculatively. Software listen-only settings alone do not establish the absence of electrical ACK/error activity on an undocumented clone.

The exact successful ELM commands are preserved in [FIAT_CAN_PROTOCOL.md](FIAT_CAN_PROTOCOL.md). Keep `ATPBE00A`; a different board's advertised ELM compatibility does not prove support for that command or this 50 kbps setup.

## ESP32 bridge: possible future engineering project

An original ESP32 can implement Bluetooth Classic SPP, and its TWAI controller needs an external CAN transceiver. Espressif provides SPP examples and describes the controller/transceiver separation. [ESP32 SPP documentation](https://docs.espressif.com/projects/esp-idf/en/v5.5/esp32/api-reference/bluetooth/esp_spp.html), [TWAI documentation](https://docs.espressif.com/projects/esp-idf/en/v5.5/esp32/api-reference/peripherals/twai.html).

Engineering inference: a suitable original-ESP32 board plus an electrically compatible transceiver and purpose-built receive-only firmware could form an alternative. It would still need verified 50 kbps timing, extended-ID filtering, controlled startup/reset behavior, automotive power protection and an appropriate enclosure. Controller listen-only configuration and any transceiver hardware mode must be evaluated and electrically verified together. No firmware or measurements for such a bridge were produced in this project.

For compatibility with the current APK, a bridge would need the expected Classic SPP serial/prompt behavior, initialization responses and frame format. Otherwise a separately designed transport/protocol implementation would be required. Advertising a serial service alone is insufficient. Do not implement fake responses that misrepresent electrical verification.

ESP32 family names are not interchangeable: the ESP32-C3 provides Bluetooth LE, not Classic SPP. Select an exact chip and board revision before planning compatibility. [ESP32-C3 datasheet](https://documentation.espressif.com/esp32-c3_datasheet_en.pdf).

## LILYGO T-CAN485

The vendor repository describes an ESP32 board with onboard CAN and RS485 interfaces and supplies example firmware. This makes it a possible development platform, not a ready-made Fiat ELM replacement. [LILYGO T-CAN485 repository](https://github.com/Xinyuan-LilyGO/T-CAN485).

Before choosing a specific revision, inspect its schematic, transceiver part, termination, power-input protection and exposed mode pins. Verify compatibility with this vehicle's measured physical bus and support for a genuine receive-only configuration. RS485 capability does not itself help with Fiat CAN. Existing examples may transmit; never run an unreviewed CAN example on the car.

No T-CAN485 was purchased, flashed, wired or tested in this session. Its onboard transceiver's compatibility with the owner's body CAN remains unknown. Firmware implementing the app's serial contract would also be needed; the current APK has no T-CAN485-specific support.

## MeatPi WiCAN

The original WiCAN is based on ESP32-C3 and offers Wi-Fi, BLE and USB-related interfaces depending on form factor. The manufacturer's comparison lists OBD CAN pins 6/14 and ELM emulation capabilities, but those claims do not verify the owner's pin-1/9, 50 kbps command sequence or electrical listen-only behavior. WiCAN Pro is a different product and must be evaluated separately. [Manufacturer product information](https://www.meatpi.com/products/wican/), [firmware repository](https://github.com/meatpiHQ/wican-fw).

Engineering inference: **the original WiCAN is not a drop-in transport replacement for this APK**, because the app requires Bluetooth Classic SPP and the C3's Bluetooth transport is BLE. A future BLE/Wi-Fi/USB transport would require deliberate application and protocol work. The current app has no Internet permission, Wi-Fi transport or BLE GATT implementation.

Pin routing, supported bit timing, frame output format and passive electrical behavior need independent verification. Diagnostic/PID-query features in alternative firmware are outside this application's receive-only scope and must not be enabled as part of steering-wheel monitoring. Review the relevant firmware license before deriving code; the WiCAN firmware repository uses GPL-3.0, while this Android app is MIT-licensed. No WiCAN code was copied into the app.

## Decision record and next evidence

The delivered app needs no additional hardware for its existing functionality. Alternatives above are future investigation, not recommendations backed by a vehicle test. The highest-value hardware evidence would be the actual cable continuity and bus electrical characteristics, followed by an independently verified compatible listen-only interface. Record exact board revision, firmware, transceiver, wiring and measurement method before claiming a replacement works. Such work must preserve the prohibition on application-generated vehicle CAN frames and diagnostic requests.
