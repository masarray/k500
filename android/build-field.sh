#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
: "${SDK:?Set ANDROID_HOME to installed Android SDK}"
BT="${K500_BUILD_TOOLS:-$SDK/build-tools/35.0.0}"
JAR="$SDK/platforms/android-35/android.jar"
SRC="$ROOT/android/app/src/main"
OUT="${K500_ANDROID_OUT:-$ROOT/android/build}"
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
"$BT/apksigner" sign --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --ks "$KEYSTORE" --ks-key-alias k500-field --ks-pass pass:android --key-pass pass:android --out "$OUT/SonKuPik-K500-0.7-FIELD.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT/SonKuPik-K500-0.7-FIELD.apk"
"$BT/aapt2" dump badging "$OUT/SonKuPik-K500-0.7-FIELD.apk" | head -8
sha256sum "$OUT/SonKuPik-K500-0.7-FIELD.apk"
