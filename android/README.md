# SonKuPik K500 Android — 0.7 FIELD
Native landscape remote, Android 9+; no WebView, DSP engine, account or network dependency. Desktop source remains untouched.

- Figma version `2434967937369581754`, nine 932×430 design frames, original hardware assets and Plus Jakarta Sans. Scene JSON preserves editable element geometry and exact exported asset references. Canvas draws the elements, not a full-screen screenshot. Scene model built once, artwork cached, static glow bitmap cached, event-driven invalidation only.
- The Android UI is a field candidate, not pixel-qualified. Advanced dialogs and non-Music EQ pages extend the design because the provided nine frames did not specify every desktop editor. Accessibility, physical display and FrameMetrics acceptance remain outstanding.
- Native BT command frames `AA len8 body checksum` and K500 response parser `55 len16LE body checksum` follow desktop golden vectors; Bluetooth Read mode 0x63, USB mode 0x00. No direct USB-HID framing is transmitted through GATT. The native Android BLE read packet and 20/40-byte GATT envelope explicitly differ from desktop SPP.
- FIELD 0.6: manufacturer Android KTV K500 3.20 APK (owner-supplied SHA-256 f1fae8922677ffabfdc015fcee60861b562c284c1280f4ba3dcd66b69fe8295b) confirms AE00 service, AE01 TX, AE02 notify; discover → CCCD enable → MTU 68 request → heartbeat 0x1C → handshake 0x3F → 52-byte BLE read blocks (CMD 0x40, body length 5 with no desktop SPP suffix). Native outgoing packets are zero-padded to 20 or 40 bytes. Require supported identity, 939-byte data and manufacturer handshake checksum before enabling LIVE. No arbitrary UUID combinations. The scan is non-modal; auto-connect a single KTV_BLE/K500 name, ask only to select an ambiguous or custom-named device. Physical BLE acceptance remains pending. Desktop code and golden vectors unchanged.
- Single serialized GATT/session owner. One in-flight ATT write and K500 request; bounded timeout, epoch invalidates stale callbacks, latest-value coalescing, no lock or blocking sleep, no replay of pending edits on reconnect. Bounded automatic reconnect after a live link loss, remembered successful device on next launch. UI desired values are not claimed as fresh device readback.
- FIELD 0.7: Android catalog packages 50 presets only; the desktop-protected 41_GOLDEN_D2R.k500 stays untouched in the PC catalog. Android shows five banks of ten, with canonical IDs 42–51 displayed as 41–50 (asset paths and content unchanged); every bank opens the same graphical selection page. 51-preset desktop codec validation remains intact. Select is separate from offline editable preview and explicit permanent single-slot transfer. Upload uses proven 0x41 -> 11 chunks 0x42/BD -> 0x43/BC -> recall/C0 -> full readback. No retry of uncertain permanent writes.
- FIELD 0.2: an independent local workspace is initialized from the first official preset, survives disconnect and is editable while connecting or transferring. Complete device readback atomically assumes authority; offline edits are never pushed automatically. A connected preset preview remains detached until the status header is tapped to sync again. Offline numbered slots preview catalog 01–10, not assumed physical slot contents. Local edited previews can export using the original PC donor and native checksum; explicit hardware Send retains selected-file semantics.
- Responsive Canvas: original Figma header and footer maintain proportions, body expands or compresses to available landscape height. Rendering and inverse touch mapping share one viewport; no fixed-aspect letterbox. Full real-display visual acceptance still pending.
- Current live coverage: master volumes, source/input, pitch, known Music bass/gate, EQ bands incl. pinch Q and A/B, captured crossovers, mic dynamics and anti-feedback, reverb/echo block controls, output level/routing/compression/delay, verified record/VR settings, single-slot store/recall. Read-only/unmapped: Music mid/mid-frequency/treble, output EQ link, BLE name and unsupported device features. Full desktop parity, multi-slot batch, exact device UUID/profile, actual Android rendering and performance are not yet qualified.
- Android BLE APIs: https://developer.android.com/develop/connectivity/bluetooth/ble/ble-overview and https://developer.android.com/reference/android/bluetooth/BluetoothGatt.

## Build and test
Install Android SDK platform 35/build-tools 35.0.0 and JDK 17 or 21, Python 3, zip. No Gradle dependency is necessary.

    export ANDROID_HOME=/path/to/sdk
    bash android/tests/run-contracts.sh
    bash android/build-field.sh

The local field signing key is generated into ignored `android/build/`; retain it for same-signature field upgrades. It is not a production signing key. On an SDK-only host, set `K500_ECJ` to Eclipse compiler 3.38.0. Optional `K500_BUILD_TOOLS` handles SDK archive directory naming.

## First field acceptance
1. Install the signed FIELD APK and verify all nine landscape pages against Figma and gesture handling.
2. Choose System → Find K500 → actual K500 BLE device. Record whether connection progresses through service discovery, heartbeat, handshake and 939-byte hydration.
3. With a non-critical sound output, change one master volume, then verify device response/readback and disconnect/reconnect. Test EQ drag, pinch, rapidly changing faders.
4. Confirm 10 native slots and 51 bundled presets; preview offline. Only test Store on an explicitly selected sacrificial slot after the normal live path is confirmed.
5. Do not promote this APK to stable until real BLE device, visual, performance and complete feature acceptance.

### FIELD 0.3 — direct graphical editors
DSP parameter editing no longer uses nested native list/value dialogs: crossover frequency and filter type, compressor threshold/ratio plus attack/release, routing level, per-output impulse delay, anti-feedback level, FX frequency/extra parameters and basic scalar levels are native graph/slider workspaces. PEQ inspector is directly draggable. MIC tile previews are computed from the actual workspace (not decorative curves). Graph response is modeled from desktop contracts; it is not measured K500 DSP response. EQ and compressor previews are editable offline via the same source of truth and native command path. On narrow/wide aspect ratios, fader/knob/metal-key artwork and associated tint/glow use uniform physical scaling; only rack layout/graph axes expand. The decorative footer is reduced to a small inset. Android physical rendering and BLE wire verification are still required.

## 0.5 graphical editors
The delay cabinet is the unchanged owner-owned ArSonMix DLMS asset `assets/lms/dlms-v72-speaker-skeleton.png` (ArSonMix HEAD fd27b7a9955c176a69b7afa63a8e209f19c1e48e). The equivalent path uses 343 m/s; the K500 delay remains 0–50 ms as in the existing editor.
