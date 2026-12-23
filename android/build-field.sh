#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
: "${SDK:?Set ANDROID_HOME to installed Android SDK}"
BT="${K500_BUILD_TOOLS:-$SDK/build-tools/35.0.0}"
JAR="$SDK/platforms/android-36/android.jar"
SRC="$ROOT/android/app/src/main"
OUT="${K500_ANDROID_OUT:-$ROOT/android/build}"
# Release filenames follow the canonical versionName in AndroidManifest.xml.
VERSION_NAME="$(python3 - "$SRC/AndroidManifest.xml" <<'PY'
import sys
import xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
print(root.attrib["{http://schemas.android.com/apk/res/android}versionName"])
PY
)"
[[ "$VERSION_NAME" =~ ^[0-9]+(\.[0-9]+)*$ ]] || {
  echo "Invalid Android versionName" >&2; exit 1
}
FIELD_APK="$OUT/SonKuPik-K500-$VERSION_NAME-FIELD.apk"
UNSIGNED_AAB="$OUT/SonKuPik-K500-$VERSION_NAME-UNSIGNED.aab"

mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/assets"
rm -rf "$OUT/classes" "$OUT/dex" "$OUT/assets"; mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/assets/presets"
cp -a "$SRC/assets/." "$OUT/assets/"
git -C "$ROOT" rev-parse HEAD^{tree} > "$OUT/assets/source-tree.txt"
for f in "$ROOT"/resources/presets/*.k500; do
  [[ "$(basename "$f")" == "41_GOLDEN_D2R.k500" ]] || cp "$f" "$OUT/assets/presets/"
done
rm -rf "$OUT/generated-presets"
PYTHONDONTWRITEBYTECODE=1 python3 "$ROOT/tools/generate_uaudio_presets.py" --source "$ROOT/resources/presets" --output "$OUT/generated-presets"
cp "$OUT"/generated-presets/*.k500 "$OUT/assets/presets/"
PYTHONDONTWRITEBYTECODE=1 python3 "$ROOT/android/tools/generate_pro_presets.py" "$OUT/assets/pro-presets"
# Optional ECJ compiler for SDK-only systems without javac. A JDK 17/21 is preferred.
mapfile -t SOURCES < <(find "$SRC/java" -name '*.java' | sort)
if command -v javac >/dev/null; then
  javac --release 8 -cp "$JAR" -d "$OUT/classes" "${SOURCES[@]}"
else
  : "${K500_ECJ:?Install JDK or set K500_ECJ to Eclipse compiler jar}"
  java -jar "$K500_ECJ" -source 8 -target 8 -bootclasspath "$JAR:$BT/core-lambda-stubs.jar" -proc:none -d "$OUT/classes" "${SOURCES[@]}"
fi
"$BT/d8" --min-api 28 --lib "$JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class' | sort)
mkdir -p "$OUT/res/drawable-nodpi"
cp "$ROOT/assets/SonKuPik-k500-logo.png" "$OUT/res/drawable-nodpi/k500_icon.png"
"$BT/aapt2" compile --dir "$OUT/res" -o "$OUT/resources.zip"
"$BT/aapt2" link "$OUT/resources.zip" -o "$OUT/unsigned.apk" -I "$JAR" --manifest "$SRC/AndroidManifest.xml" -A "$OUT/assets"
(cd "$OUT/dex" && zip -q -0 "$OUT/unsigned.apk" classes.dex)
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
KEYSTORE="${K500_FIELD_KEYSTORE:-$OUT/field-debug.jks}"
if [[ ! -f "$KEYSTORE" ]]; then
  keytool -genkeypair -keystore "$KEYSTORE" -alias k500-field -storepass android -keypass android -dname "CN=K500 Field Test,O=SonKuPik" -keyalg RSA -keysize 2048 -validity 3650 >/dev/null
fi
"$BT/apksigner" sign --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --ks "$KEYSTORE" --ks-key-alias k500-field --ks-pass pass:android --key-pass pass:android --out "$FIELD_APK" "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose "$FIELD_APK"
"$BT/aapt2" dump badging "$FIELD_APK" | head -8
sha256sum "$FIELD_APK"

# Optional Play bundle from exactly the same compilation and assets.
# Unsigned by default; supply the owner's actual upload key separately.
if [[ -n "${K500_BUNDLETOOL:-}" ]]; then
  MODULE="$OUT/play-module"
  rm -rf "$MODULE"; mkdir -p "$MODULE/manifest" "$MODULE/dex"
  "$BT/aapt2" link --proto-format "$OUT/resources.zip" -o "$OUT/play-proto.apk" -I "$JAR" --manifest "$SRC/AndroidManifest.xml" -A "$OUT/assets"
  unzip -q "$OUT/play-proto.apk" -d "$MODULE"
  mv "$MODULE/AndroidManifest.xml" "$MODULE/manifest/AndroidManifest.xml"
  cp "$OUT/dex/classes.dex" "$MODULE/dex/"
  rm -f "$OUT/play-base.zip" "$UNSIGNED_AAB"
  (cd "$MODULE" && zip -q -r "$OUT/play-base.zip" manifest dex assets res resources.pb)
  java -jar "$K500_BUNDLETOOL" build-bundle --modules="$OUT/play-base.zip" --output="$UNSIGNED_AAB"
  java -jar "$K500_BUNDLETOOL" validate --bundle="$UNSIGNED_AAB"
  sha256sum "$UNSIGNED_AAB"
fi
