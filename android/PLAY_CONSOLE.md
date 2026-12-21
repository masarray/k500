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


## GitHub Actions — signed Google Play AAB

The manually dispatched workflow [K500 CI → android-play mode](../.github/workflows/windows-build.yml) lives on the default \`main\` branch, builds the live \`feat/android-k500-ble-field\` branch on an unprivileged runner, and signs its unsigned AAB **on a separate clean runner** using the registered Play Console upload key. The workflow never publishes to Play automatically, never edits the desktop stable release, and refuses a moved source branch. Current signer fingerprint is locked to the Play-accepted 0.8 upload certificate.

One-time repository **Actions secrets** (Settings → Secrets and variables → Actions) required:
- \`K500_ANDROID_UPLOAD_KEYSTORE_B64\`: base64 content of \`SonKuPik-K500-Play-Upload-Key.p12\` generated for the Play-accepted 0.8 build.
- \`K500_ANDROID_UPLOAD_PASSWORD\`: exact trimmed string from \`SonKuPik-K500-Upload-Key-Password.txt\`. PKCS#12 private-key password is the same.
Never commit or paste these secret values into issues or chat. Backup the original \`.p12\` and password securely off GitHub.

Manual operation: Actions → K500 CI → Run workflow → main → ci_mode = android-play (expected_sha/base_sha optional). Download the signed AAB from the successful run's artifact. For Play updates, increase both AndroidManifest.xml \`versionCode\` and \`versionName\` on the Android branch before running. Release files are named dynamically from manifest \`versionName\`.

Checks are targeted: source SHA and package/version, Android compile + bundletool validation, exact original AAB payload preservation, JAR signature, and immutable upload certificate fingerprint. The Google Play upload key cannot be automatically configured by this repository's ordinary GitHub connection. See \`docs/ANDROID_PLAY_RELEASE_AUTOMATION.md\` on main for the user setup guide.
