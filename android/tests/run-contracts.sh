#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$WORK/classes" "$WORK/presets"
cp "$ROOT"/resources/presets/*.k500 "$WORK/presets/"
python3 "$ROOT/tools/generate_uaudio_presets.py" --source "$ROOT/resources/presets" --output "$WORK/generated"
cp "$WORK"/generated/*.k500 "$WORK/presets/"
SRC="$ROOT/android/app/src/main/java/com/sonkupik/k500"
if command -v javac >/dev/null; then
 javac -d "$WORK/classes" "$SRC/Protocol.java" "$SRC/State.java" "$SRC/Workspace.java" "$SRC/Viewport.java" "$SRC/GraphMath.java" "$ROOT/android/tests/ProtocolTest.java"
else
 : "${K500_ECJ:?Set K500_ECJ or install JDK}"
 java -jar "$K500_ECJ" -source 17 -target 17 -proc:none -d "$WORK/classes" "$SRC/Protocol.java" "$SRC/State.java" "$SRC/Workspace.java" "$SRC/Viewport.java" "$SRC/GraphMath.java" "$ROOT/android/tests/ProtocolTest.java"
fi
java -cp "$WORK/classes" com.sonkupik.k500.ProtocolTest "$WORK/presets" > "$WORK/hashes"
PYTHONDONTWRITEBYTECODE=1 python3 - "$ROOT" "$WORK" <<'PY'
import hashlib,pathlib,sys
root,work=map(pathlib.Path,sys.argv[1:])
sys.path.insert(0,str(root/'tools'))
from k500_preset_lab import build_device_slot_image
java=dict(line.split() for line in (work/'hashes').read_text().splitlines())
canonical={f.name:hashlib.sha256(build_device_slot_image(f.read_bytes())).hexdigest() for f in (work/'presets').glob('*.k500')}
assert len(java)==len(canonical)==51 and java==canonical
print('51/51 official preset native slot projections byte-identical to canonical Python codec')
PY
