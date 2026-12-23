#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$WORK/classes" "$WORK/presets"
cp "$ROOT"/resources/presets/*.k500 "$WORK/presets/"
python3 "$ROOT/tools/generate_uaudio_presets.py" --source "$ROOT/resources/presets" --output "$WORK/generated"
cp "$WORK"/generated/*.k500 "$WORK/presets/"
python3 "$ROOT/android/tools/generate_pro_presets.py" "$WORK/pro"
SRC="$ROOT/android/app/src/main/java/com/sonkupik/k500"
if command -v javac >/dev/null; then
 javac -d "$WORK/classes" "$SRC/Protocol.java" "$SRC/State.java" "$SRC/Workspace.java" "$SRC/Viewport.java" "$SRC/GraphMath.java" "$SRC/OutputProfile.java" "$SRC/CrossoverSafety.java" "$SRC/PresetCatalog.java" "$SRC/PrecisionTouch.java" "$ROOT/android/tests/PrecisionTouchTest.java" "$ROOT/android/tests/ProtocolTest.java"
else
 : "${K500_ECJ:?Set K500_ECJ or install JDK}"
 java -jar "$K500_ECJ" -source 17 -target 17 -proc:none -d "$WORK/classes" "$SRC/Protocol.java" "$SRC/State.java" "$SRC/Workspace.java" "$SRC/Viewport.java" "$SRC/GraphMath.java" "$SRC/OutputProfile.java" "$SRC/PresetCatalog.java" "$SRC/PrecisionTouch.java" "$ROOT/android/tests/PrecisionTouchTest.java" "$ROOT/android/tests/ProtocolTest.java"
fi
java -cp "$WORK/classes" com.sonkupik.k500.PrecisionTouchTest
java -cp "$WORK/classes" com.sonkupik.k500.ProtocolTest "$WORK/presets" "$WORK/pro" > "$WORK/hashes"
PYTHONDONTWRITEBYTECODE=1 python3 - "$ROOT" "$WORK" <<'PY'
import hashlib,pathlib,sys
root,work=map(pathlib.Path,sys.argv[1:])
sys.path.insert(0,str(root/'tools'))
from k500_preset_lab import build_device_slot_image
java=dict(line.split() for line in (work/'hashes').read_text().splitlines())
canonical={f.name:hashlib.sha256(build_device_slot_image(f.read_bytes())).hexdigest() for f in (work/'presets').glob('*.k500')}
assert len(java)==len(canonical)==51 and java==canonical
print('51/51 official preset native slot projections byte-identical to canonical Python codec')
import json
scene=json.loads((root/'android/app/src/main/assets/scenes/198_6480.json').read_text())
panel=next(x for x in scene['k'] if x['name']=='Official preset library')
banks=[x for x in panel['k'] if x['id'] in {'198:6573','198:6578','198:6583','198:6588','198:6598'}]
assert len(banks)==5 and {x['h'] for x in banks}=={35}
assert [x['y'] for x in banks]==[77,116,155,194,233]
assert [b['k'][1]['t'] for b in banks]==['01–10','11–20','21–30','31–40','41–50']
assert all(x['id']!='198:6593' for x in panel['k'])
assert next(x for x in panel['k'] if x['id']=='198:6556')['t']=='PRESET LIBRARY · 50 PRESETS'
print('Android preset scene: five equal rows, continuous ranges, no protected row')
activity=(root/'android/app/src/main/java/com/sonkupik/k500/MainActivity.java').read_text()
startup=activity.split('void onCreate(Bundle b){',1)[1].split('@Override public void onBackPressed',1)[0]
assert 'immersive()' not in startup, 'Fullscreen must not access decor from onCreate'
assert startup.rindex('setContentView(')<startup.index('getOnBackInvokedDispatcher()'), 'Back dispatcher must follow content installation'
immersive=activity.split('void immersive(){',1)[1].split('@Override public void onAttachedToWindow',1)[0]
assert immersive.index('decor==null||!decor.isAttachedToWindow()')<immersive.index('decor.getWindowInsetsController()')
assert 'getWindow().getInsetsController()' not in activity
assert 'if(has)immersive();' in activity and 'super.onAttachedToWindow();immersive();' in activity
print('Immersive startup lifecycle: attached decor only, focus recovery, no premature window controller')
PY
PYTHONDONTWRITEBYTECODE=1 python3 - "$ROOT" <<'PY'
import pathlib,sys,json
root=pathlib.Path(sys.argv[1]);src=root/'android/app/src/main'
scene=json.loads((src/'assets/scenes/198_6682.json').read_text());tone=next(n for n in scene['k'] if n['id']=='198:6764')
for row in range(5):
    id=6777+row*5
    value,track,thumb=[next(n for n in tone['k'] if n['id']=='198:'+str(i)) for i in (id,id+2,id+3)]
    assert tone['x']+track['x']==559 and track['w']<=350
    y=tone['y']+track['y']+track['h']/2
    assert int((y-151)/45)==row and 151<=y<=377
    assert value['y']+26==track['y'] and thumb['y']+5==track['y']
print('Music Tone: all five slider tracks align with row hitboxes')
PY
