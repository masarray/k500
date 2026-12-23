# Android 0.10: Music Tone operation

Evidence: owner-provided manufacturer Android KTV K500 3.20 APK,
SHA-256 `f1fae8922677ffabfdc015fcee60861b562c284c1280f4ba3dcd66b69fe8295b`.
Decompiled MainActivity.DoTx(2), WriteTxCmd, UpdateParam, PARAMINDEX and PARAM2INDEX;
cross-checked with the USB capture map (docs/MUSIC_TONE_CAPTURE_MAP.md)
and native preset corpus.

- CMD 02 on vendor BLE: 12 body bytes, gate is the last byte. The PC USB
  13-byte body includes an unrelated compatibility tail; use vendor BLE
  framing for all Android CMD 02 edits. No change to desktop protocol.
- Gate at direct memory 0x05: 0 OFF, 1..41 = -90..-50 dB.
- Bass at 0xDF (LE16, raw 0..240, 120 = 0 dB): existing captured
  CMD 0x0C selector 2 retained; no write when live physical VR owns trims.
- Vendor UpdateParam decodes 143 byte values followed by 44 LE16 values.
  PARAM2 MUSIC BASS/MID_G/MID_F/TREBLE ordinals 40/41/42/43 yield direct
  offsets 0xDF/0xE1/0xE3/0xE5. File tone fields 0xE8/0xEA/0xEC/0xEE
  corroborate native preset defaults 120/120/1000/120.
- MID/MID FREQUENCY/TREBLE now have calibrated, relative precision drag
  and numeric preset values; edit only local memory (no synthetic live
  packet). Mid frequency uses the desktop 80..8000 Hz log scale, 10 Hz step.
  Changes export through the existing native .k500 round-trip, then can be
  explicitly sent as a preset to the chosen hardware slot via existing UI.
- Direct native live WRITE selectors for these three have not been
  captured; live values are read only, dimmed, and tap opens MUSIC PEQ.
  A full sync retains authoritative device truth, never replays offline intent.
  Physical VR ownership is respected per K500_SYSTEM_CONTROLS_CAPTURE_MAP.
- No desktop changes or protected preset changes.

Qualification: golden vectors and native preset round-trip are automated;
actual device BLE Gate behavior and the three native live write selectors
still require physical qualification. Do not advertise verified live tone parity.
