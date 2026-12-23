# Android 0.13 · PRO output preview
Physical native output IDs and wiring remain fixed:
- Main L/R → HIGH (stereo)
- Surround L/R → MID (stereo)
- Center mono → LOW
- Sub mono → SUB

Three Android-only MUSIC templates are generated at build time from the existing
approved BT donor with matched LR24 boundaries; they are separate from the
50 official Android presets. No desktop preset or protected alternate block is
edited. The templates have reduced source/output levels; they are starting
points, not OEM speaker protection or a limiter calibration. Set the driver's
manufacturer-specified crossover, confirm wiring, and mute external amplifiers
before transferring a preset. Voice/effect routes start at zero.

Output selection uses fixed physical IDs. Custom aliases are local to the
phone's normal or PRO layout. The overlay uses cached native cutoff/type values.
Adjacent-edge linking applies only to a preview, only for existing matched LR24
interior edges, and only as one local state edit. Connected live adjustments
remain individual verified writes. Upload is explicit via PRESETS → SEND TO K500.

Regression: run `bash android/tests/run-contracts.sh`. This exercises the +12 dB
ceiling, active-low EQ masks, unchanged catalog, gesture contract, PRO native
slot projection, matched adjacent edges, and primary desktop crossover footer
round trip. Android compilation, physical BLE operation, and speaker-specific
acoustic calibration require separate field validation.

## 0.13 display modes
KTV (default) renders only the selected output and hides the crossover preset
menu and edge-link control. DLMS shows all four curves, with the selected
curve painted last as an opaque luminous stroke and the others translucent.
The crossover dropdown appears only in DLMS, next to ALL OUTPUTS.
The mode is a persistent local display preference; it never writes DSP
settings. Selecting a template is explicit and remains a preview until sent.
