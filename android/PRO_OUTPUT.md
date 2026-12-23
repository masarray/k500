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

## 0.14 summation engineering audit
The three PRO4 MUSIC templates have matching LR24 electrical cutoffs, but that
is **not** proof of correct four-way summation. Independent high/low cascades
lack the phase equalization/allpass branches often required for multiway
Linkwitz-Riley systems (see Electro-Voice ISP-100 crossover documentation).

The Android electrical estimator evaluates each output as two analog LR24
Butterworth-second-order cascades with complex phase, combines all four at
equal normalized levels, and caches the result until any cutoff or type changes.
It checks matched internal edges and nominal summed magnitude only; it is NOT a
measurement of the K500 firmware transfer, output polarity, gain, acoustic
response, delay or loudspeaker protection. The display explicitly reads
`NOT CALIBRATED`; the upload confirmation carries the same qualification.
Synthetic contract tests require deep dip recognition in the three legacy PRO
starter templates (roughly -7.2, -6.8, -6.6 dB near SUB/LOW).

The templates deliberately remain unmodified pending device-specific verified
allpass/phase capability and speaker measurements. Do **not** claim a safe/flat
4-way crossover or auto-compensate by boosting EQ at the dip; such compensation
would increase driver stress without fixing phase. Keep KTV mode unchanged.
