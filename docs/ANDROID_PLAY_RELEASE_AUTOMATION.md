# SonKuPik K500 — signed AAB via GitHub Actions

Manual release workflow: https://github.com/masarray/k500/actions/workflows/windows-build.yml

The workflow builds Android directly from the live feature branch and produces a **Google Play-signed AAB** for download from GitHub Actions. It **does not upload to Google Play**, publish a release, change Windows desktop code or contact testers.

## One-time setup (two GitHub Actions secrets)

Reuse the **same upload key already accepted by Google Play for SonKuPik K500 v0.8**. Never generate another key for ordinary updates.

1. Download and back up the original files from the ChatGPT signing delivery: SonKuPik-K500-Play-Upload-Key.p12 and SonKuPik-K500-Upload-Key-Password.txt.
2. On Windows, place both files in Downloads. Open PowerShell and run the following **local** command to copy the PKCS#12 file as base64:

       [Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\Downloads\SonKuPik-K500-Play-Upload-Key.p12")) | Set-Clipboard

3. Open https://github.com/masarray/k500/settings/secrets/actions and select **New repository secret**.
4. Create secret **K500_ANDROID_UPLOAD_KEYSTORE_B64**. Paste the clipboard result and save.
5. Create secret **K500_ANDROID_UPLOAD_PASSWORD**. Paste the exact password string (no extra spaces or newline) from the TXT backup and save.
6. Keep both source files in offline encrypted backups. **Never share them in issues, messages to testers, or a public repository.** Only the base64 form and password belong in encrypted GitHub Actions Secrets, not in source files.

The pinned certificate already accepted by Google Play is:

    Alias: sonkupik-k500-upload
    SHA256: 9E:D6:49:8B:CE:4E:73:B2:12:9D:4E:41:F2:6A:DC:60:CA:18:A4:24:88:F2:66:C5:F1:19:FC:4B:06:D5:33:B0

The signing script rejects any different certificate. SHA256 certificate fingerprint is safe public metadata; the P12 and password are secret.

## Build a new version

1. Work on branch **feat/android-k500-ble-field**. To upload another version to Google Play, increase BOTH android:versionCode (for example 8 → 9) and android:versionName in android/app/src/main/AndroidManifest.xml. Play will reject a reused versionCode.
2. Open the workflow URL above, select **Run workflow** on **main**, choose **ci_mode = android-play**, and leave expected_sha/base_sha blank. The run resolves and pins the live Android branch HEAD. Only the repository owner account is permitted to run it.
3. When both jobs are green, open the run's **Artifacts** section and download **k500-play-vX-codeY-signed**. The artifact ZIP contains a signed AAB, SHA256SUMS.txt, and BUILD_INFO.txt.
4. Upload only the signed AAB to the correct Play Console testing track. There is no automatic Play submission or production promotion.

## Security and validation

- Job 1 (build) runs without signing secrets, checks exact source SHA, package and manifest version, compiles with Android API 36 and build-tools 35.0.0, and validates the unsigned AAB using SHA256-pinned Google bundletool 1.18.3.
- Job 2 (sign) runs on a **fresh isolated runner**, verifies source has not moved, checks the upload certificate against the accepted v0.8 signer, signs the AAB using jarsigner, verifies its signature and validates that every original AAB entry remains byte-identical.
- GitHub Secrets are never available in feature/PR builds. The workflow can only be manually started from main and is not connected to push events, GitHub Releases or Google Play API.
- FIELD APKs use a separate test-only key. Installing them over the Play-signed application directly is not a supported in-place update.

**Not yet configured:** the two repository secrets require owner action; the installed GitHub connector cannot create or modify Actions secrets. The workflow cannot produce a signed artifact until those secrets exist. The first full cloud run, Android device acceptance and Play review remain unverified.
