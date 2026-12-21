#!/usr/bin/env bash
# Trusted signing stage only; run on a clean runner, never in the source-build job.
set -euo pipefail
[[ -n "$K500_PLAY_KEYSTORE" && -n "$K500_PLAY_PASSWORD" ]] || {
  echo "Missing Google Play upload key or password" >&2; exit 1
}
[[ $# -eq 2 ]] || { echo "Usage: sign-play-aab.sh UNSIGNED.aab SIGNED.aab" >&2; exit 2; }
INPUT="$1"
OUTPUT="$2"
ALIAS="sonkupik-k500-upload"
# Pinned to the certificate accepted by Google Play for K500 v0.8.
EXPECTED_CERT="9E:D6:49:8B:CE:4E:73:B2:12:9D:4E:41:F2:6A:DC:60:CA:18:A4:24:88:F2:66:C5:F1:19:FC:4B:06:D5:33:B0"
[[ -r "$INPUT" && -r "$K500_PLAY_KEYSTORE" && "$INPUT" != "$OUTPUT" ]] || {
  echo "Missing input/keystore or input equals output" >&2; exit 1
}
command -v keytool >/dev/null
command -v jarsigner >/dev/null
command -v python3 >/dev/null
umask 077
mkdir -p "$(dirname "$OUTPUT")"
CERT_DETAILS="$(keytool -list -v -storetype PKCS12 -keystore "$K500_PLAY_KEYSTORE" -alias "$ALIAS" -storepass:env K500_PLAY_PASSWORD)"
ACTUAL_CERT="$(printf '%s\n' "$CERT_DETAILS" | sed -n 's/^[[:space:]]*SHA256: //p' | head -n 1)"
if [[ "$ACTUAL_CERT" != "$EXPECTED_CERT" ]]; then
  echo "Wrong upload certificate; refusing to sign" >&2; exit 1
fi
jarsigner -keystore "$K500_PLAY_KEYSTORE" -storetype PKCS12 \
  -storepass:env K500_PLAY_PASSWORD -keypass:env K500_PLAY_PASSWORD \
  -sigalg SHA256withRSA -digestalg SHA-256 \
  -signedjar "$OUTPUT" "$INPUT" "$ALIAS" >/dev/null
VERIFY_OUTPUT="$(jarsigner -verify "$OUTPUT" 2>&1)"
grep -q '^jar verified[.]' <<< "$VERIFY_OUTPUT" || {
  echo "JAR signature verification failed" >&2; exit 1
}
python3 - "$INPUT" "$OUTPUT" <<'PY'
import hashlib
import sys
from zipfile import ZipFile
def contents(path):
    with ZipFile(path) as archive:
        bad = archive.testzip()
        if bad:
            raise ValueError(f"Corrupt AAB entry: {bad}")
        return {name: hashlib.sha256(archive.read(name)).hexdigest()
                for name in archive.namelist() if not name.endswith("/")}
original = contents(sys.argv[1])
signed = contents(sys.argv[2])
if any(signed.get(name) != digest for name, digest in original.items()):
    raise SystemExit("FAIL: a pre-existing AAB entry was modified by signing")
added = set(signed) - set(original)
if (not added or any(not name.startswith("META-INF/") for name in added)
        or not any(name.upper().endswith(".SF") for name in added)
        or not any(name.upper().endswith((".RSA", ".EC", ".DSA")) for name in added)):
    raise SystemExit("FAIL: invalid added signature entries")
print(f"PASS: {len(original)} AAB entries preserved byte-for-byte")
PY
echo "PASS: upload certificate SHA256 $EXPECTED_CERT"
sha256sum "$OUTPUT"
