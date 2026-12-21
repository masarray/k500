# Play Console submission — 0.8 candidate

- Package: com.sonkupik.k500; version code 8; target API 36, min API 28.
- Build: Android SDK platform 36, build-tools 35.0.0, JDK/ECJ, bundletool 1.18.2.
  Run `K500_BUNDLETOOL=/path/bundletool.jar bash android/build-field.sh` to produce the signed FIELD APK and structurally validated unsigned AAB.
- The FIELD signing key is test-only. Sign the AAB with the owner's existing Play upload key (or generate and securely retain a new upload key for first publication). Never commit credentials. Play App Signing must be configured in Console. FIELD and Play installs with different signers cannot update one another in-place.
- Publish the Android-only privacy page at `https://sonkupik-k500.pages.dev/android-privacy/` and confirm it responds publicly before entering it in Play Console. System → Privacy & App Info contains the local policy.
- Data safety draft: no collection/sharing by app; nearby-device discovery, local remembered address, and local preset file access. Confirm against actual distribution configuration and Google definitions. No ads or login; hardware is optional for offline preview, required for live control. Explain this in App Access/reviewer instructions. Declare target audience and content rating accurately. Use actual screenshots and seller/support contact in listing.
- Validate on actual K500 BLE hardware: connect, authoritative readback, all nine PEQ sections, pinch and release, disconnect/reconnect, preset selection and one owner-approved sacrificial slot if needed.
- Validate phone/tablet Android 9–16 incl. API 36 immersive insets, rotation/windowing, permissions, offline, screen reader/accessibility and sustained interaction. API 36 restricted resizability opt-out is temporary while this landscape console is optimized for wide screens.
- New personal accounts created after 2023-11-13 require closed test with 12 continuously opted-in testers for 14 days before applying for production access. Confirm account-specific requirements.
- No publication or claim of production qualification until these gates, Play review and owner acceptance.
