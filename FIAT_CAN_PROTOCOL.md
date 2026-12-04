# Fiat 500 body-CAN protocol record

Last consolidated: 2026-12-04. Scope: the owner's **2013 US-market Fiat 500, 1.4 MultiAir gasoline**, with the specific ELM327 clone and yellow routing adapter described in [HARDWARE.md](HARDWARE.md). Do not generalize these findings to every Fiat model or ELM clone.

## Evidence labels

- **Owner-confirmed:** reported by the owner from physical terminal/vehicle experiments. The development agent did not perform those experiments.
- **Software-verified:** supported by repository code, unit tests, or the Android emulator. This does not establish electrical behavior.
- **Reference-supported:** corroborated by an external project; not independently confirmed for every button on this vehicle.
- **Unknown / inferred:** no measurement or complete capture was supplied. Never relabel this as confirmed merely because the application works.

## Confirmed setup and observations

| Finding | Evidence and scope |
|---|---|
| Body CAN bitrate: **50 kbps** | Owner's successful terminal setup |
| Steering-wheel CAN identifier: **`0x06284000`**, extended 29-bit | Owner-supplied capture/configuration |
| Yellow Fiat OBD adapter routes access to vehicle pins **1 and 9** | Owner's working hardware arrangement |
| ELM327 v1.5 clone, Bluetooth Classic SPP, advertised as **OBDII** | Owner's adapter identification; the advertised version does not prove genuine ELM firmware |
| Windows Tera Term receives steering-wheel messages | Owner-confirmed |
| A modern Android Bluetooth serial terminal also receives messages | Owner-confirmed |
| CarBusInterface installs but fails to establish Bluetooth connectivity | Owner-reported; its root cause was not established |
| `ATPBE00A` works in the successful command sequence | Owner-confirmed; preserve this exact value |
| `ATCSM1` returns `?` on this clone | Owner-confirmed; unsupported command, not proof of either silent or active electrical behavior |
| Previous incorrect initialization produced repeated `000 RTR` and `BUFFER FULL` | Owner-reported; the exact causal command/transceiver state was not isolated |
| Volume-up/down bit mappings | Individually confirmed in the physical vehicle |

The owner subsequently reported that the original application and the updated application work wonderfully. This is positive real-world acceptance, but no exhaustive per-player, per-button, locked-screen, or electrical-silence test matrix was supplied.

## OBD routing: what is and is not known

The **vehicle-side CAN pair is pins 1/9 through the yellow adapter**. This is the working routing arrangement, not a generic claim that every OBD adapter uses those pins directly. Conventional CAN interfaces often expose pins 6/14; the current setup uses a routing adapter between the scanner and vehicle.

| Item | Recorded status |
|---|---|
| Vehicle-side pair | Pins 1 and 9, owner-confirmed |
| Exact continuity from scanner-side pins to vehicle-side pins | No measured continuity table was supplied |
| CAN-H versus CAN-L assignment on pins 1/9 | Not independently recorded in this session; verify the actual cable before building a replacement |
| Connector orientation/view and all other pin assignments | No photographed/measured pinout preserved |
| Bus voltages, termination, transceiver type, electrical standard and fault-tolerant behavior | Not measured here |

Do not infer the physical layer from the 50 kbps bitrate alone, add termination by habit, or connect MCU GPIO directly to OBD conductors. A replacement needs the correct electrical interface, not just a matching bit rate. See [HARDWARE.md](HARDWARE.md).

## Working terminal initialization

Send **each line separately**, terminated by one carriage return (`\r`). Wait for the ELM `>` prompt before the next initialization command. Do not transmit a semicolon-separated command list.

```text
ATZ
ATI
ATE0
ATL1
ATH1
ATS1
ATCAF0
ATPBE00A
ATM0
ATTPB
ATCRA06284000
ATMA
```

| Command | Role in the preserved sequence |
|---|---|
| `ATZ` | Reset adapter |
| `ATI` | Read adapter identification |
| `ATE0` | Disable command echo |
| `ATL1` | Enable output line feeds |
| `ATH1` | Include CAN header |
| `ATS1` | Include spaces in output |
| `ATCAF0` | Disable CAN auto-formatting |
| `ATPBE00A` | Preserve the owner's successful protocol-B parameter setting exactly |
| `ATM0` | Disable memory, as used in the successful sequence |
| `ATTPB` | Select/try protocol B as in the working capture |
| `ATCRA06284000` | Receive filter for the steering-wheel identifier |
| `ATMA` | Start continuous monitoring; do not wait for a prompt while it streams |

**Do not substitute `ATPB600A`.** That alternative was explicitly rejected as an unjustified change to the successful configuration. No controlled experiment demonstrating its suitability was supplied. Do not derive a replacement parameter from a genuine-chip datasheet while ignoring the observed clone behavior.

Sending another character interrupts `ATMA`. The application uses a space, never a bare carriage return that could repeat an earlier request. Silence on the bus does not authorize sending a wake-up or diagnostic request.

## Application additions to the terminal sequence

These are implementation decisions, distinct from the owner's original terminal transcript:

1. Send a space to stop any leftover monitoring. Wait up to one second for a prompt.
2. If an idle interpreter buffers the space, send the local identity command `ATI\r` and await a prompt. This is not a vehicle diagnostic request. A timeout stops the attempt.
3. Execute the first eleven listed commands individually. Validate the banner for `ATZ`/`ATI` and `OK` for configuration commands.
4. Probe `ATCSM1` before `ATMA`. `?` becomes **unsupported**; `OK` becomes **reported only**. Both continue without a safety dialog. Other unexpected responses fail initialization.
5. Send `ATMA\r` and consume frames without further serial writes during normal monitoring.

There is one visible informational warning. There are **no acknowledgment states, stored safety acceptance, verification records, parked-testing timers, motion detection, GPS, or additional telemetry** in v1.1.0. Unverified adapters are intended for parked testing; permanent driving use requires electrically compatible listen-only hardware. Application-level refusal to send CAN frames does not establish absence of electrical ACK/error activity from a clone.

## Frame layout

The implemented capture format is **four header bytes followed by exactly eight payload bytes**. The first four bytes are not payload. There is no DLC field in this format.

```text
06 28 40 00 | 00 00 00 00 00 00 00 00
CAN ID       payload bytes 1–8
```

The separator above is explanatory; it is not part of a serial frame. With spaces removed, an accepted record contains 24 hexadecimal characters. The parser accepts lower/uppercase, spaced or compact frames, and fragmented CR/LF/CRLF-delimited serial input. It rejects other identifiers, invalid hex, invalid lengths and non-29-bit headers. Later payload bytes may be nonzero; they are not decoded by this application.

### Exact supplied idle example

This line was supplied by the owner as an idle-frame example:

```text
06 28 40 00 00 00 00 00 00 00 00 00
```

No complete raw terminal log or original capture file was attached to this development workspace. Do not invent timestamps, packet frequencies, capture counts or full observed press transcripts.

### Illustrative test frames, not additional vehicle captures

These combine the confirmed identifier and button values with a zero-filled tail to show parser input. They are **constructed examples**:

```text
06 28 40 00 80 00 00 00 00 00 00 00   volume up
06 28 40 00 40 00 00 00 00 00 00 00   volume down
062840000800000000000000               next, compact form
06 28 40 00 00 80 00 00 00 00 00 00   right middle
```

The labels at the right are explanatory and must not be included in parser input. Unit tests also use nonzero tails such as `00 A0 E7 FE 3F 20`; those fixtures are not proof of such bytes in this particular vehicle's supplied capture.

## Button mappings

Byte positions below are **payload-relative**, starting after `06 28 40 00`.

| Button | Payload byte 1 | Payload byte 2 | Default Android action | Evidence |
|---|---|---|---|---|
| Released | `00` | `00` | Reset state / initially arm controls | Owner-supplied mapping |
| Volume up | `80` | `00` | Increase media volume | Individually owner-confirmed |
| Volume down | `40` | `00` | Decrease media volume | Individually owner-confirmed |
| Previous | `10` | `00` | Previous track | Observed-frame/reference-supported; configurable |
| Next | `08` | `00` | Next track | Observed-frame/reference-supported; configurable |
| Left middle | `04` | `00` | Play/pause | Observed-frame/reference-supported; configurable |
| Right middle | `00` | `80` | Disabled; configurable | Observed-frame/reference-supported |
| Mute | `20` | `00` | Toggle media mute | Observed-frame/reference-supported; configurable |
| Voice | `00` | `40` | Disabled; can map to a media action | Observed-frame/reference-supported; assistant launching not implemented |

Bits are tracked independently. One rising edge triggers one non-volume action. Holding a track button never intentionally skips repeatedly. Volume repeat defaults to a 400 ms initial delay and 150 ms interval and requires fresh matching frames. A newly connected session first waits for `00/00`, preventing a held button from firing again across reconnects. Controlled `ATMA` restarts preserve button state.

## Error interpretation and permitted recovery

- `STOPPED` / `BUFFER FULL`: count and log; wait up to six seconds for a real prompt. Restart only `ATMA`, after 500 ms, at most three times per connection.
- `CAN ERROR`, other responses containing `ERROR`, `RTR`, or monitoring `?`: stop the session. They are not steering-wheel events.
- Other malformed/fault responses accumulate toward a five-fault threshold; matching valid frames reset that counter.
- Unexpected prompt without a recognized recoverable stop: halt for review.
- No matching frames for five seconds: report elapsed silence; send nothing to the bus.

More detail and practical checks: [TROUBLESHOOTING.md](TROUBLESHOOTING.md).

## References and unresolved work

The [red-and-me CAN-B notes](https://github.com/ale-jr/red-and-me/blob/main/can-reverse-engineering/can-b.md) corroborate button bit positions, but their listed IDs and vehicle observations are not substitutes for this owner's `06284000` capture. [ELM327 documentation](https://www.elmelectronics.com/wp-content/uploads/2016/07/ELM327DS.pdf) explains the genuine chip's monitoring controls; it does not certify the clone. Preserve the working command sequence until a separately recorded experiment justifies a change.

Open evidence gaps: complete raw logs, exact adapter identity/board revision, wire polarity and physical-layer measurements, electrical silence, every non-volume mapping, and a repeatable phone/player/trigger validation matrix. See [ROADMAP.md](ROADMAP.md); collecting these is future work, not a feature added by this documentation pass.
