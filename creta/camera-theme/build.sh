#!/bin/bash
# Builds the passive HMG-API camera_theme folder for ccnc-creta (SU2IEV 260902):
#   - ccnc-rearcam Art.java --su2iev-260902 (controls, zoom, brightness bars, checkboxes,
#     radios, full settings screens, popups, sliders, rail, tabs, home & assist icons)
#   - ccNC's own grouped camera icons & arrows from ccnc-camera/assets/ccnc/ui/cam
# Zero stock car files are copied or patched.
set -euo pipefail
OUT=${1:?usage: build.sh <out-dir>}
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
ASSETS="$ROOT/ccnc-camera/assets/ccnc/ui/cam"
[ -d "$ASSETS" ] || { echo "missing ccNC camera assets in $ASSETS (run creta/private-assets.sh)"; exit 1; }

W=$(mktemp -d); trap 'rm -rf "$W"' EXIT
mkdir -p "$W/classes" "$W/art" "$OUT"
javac --release 8 -Xlint:-options -nowarn -d "$W/classes" \
    "$ROOT/ccnc-rearcam/src/dev/ccnc/rearcam/Png.java" \
    "$ROOT/ccnc-rearcam/src/dev/ccnc/rearcam/Vp8l.java" \
    "$ROOT/ccnc-rearcam/src/dev/ccnc/rearcam/Skin.java" \
    "$ROOT/ccnc-rearcam/src/dev/ccnc/rearcam/Paint.java" \
    "$ROOT/ccnc-rearcam/src/dev/ccnc/rearcam/Art.java"
java -cp "$W/classes" dev.ccnc.rearcam.Art "$W/art" --su2iev-260902

# Flatten generated nodpi drawables into $OUT (dark-only Creta 260902 camera app)
cp "$W/art/rearcam/res/drawable-nodpi/"* "$OUT/"

# Overlay authentic ccNC grouped camera icons (69x87) and arrows (45x45)
python3 "$ROOT/creta/camera-theme/compose_icons.py" "$ASSETS" "$OUT"

# Validate every generated file against HMG-API's CameraThemePolicy when available
if [ -n "${HMGAPI_ENGINE_CP:-}" ]; then
    cat > "$W/Check.java" <<'JAVA'
import java.io.File;
import hmgapi.engine.CameraThemePolicy;
public final class Check {
    public static void main(String[] args) throws Exception {
        File dir = new File(args[0]);
        File[] files = dir.listFiles();
        if (files == null || files.length == 0) throw new AssertionError("empty camera-theme");
        int bad = 0;
        for (File f : files) {
            if (!f.isFile()) continue;
            if (CameraThemePolicy.allowedEntryForFile(f.getName()) == null) {
                System.err.println("DISALLOWED camera-theme file: " + f.getName());
                bad++;
            }
        }
        if (bad > 0) System.exit(1);
        System.out.println("camera-theme policy: all " + files.length + " files allowlisted");
    }
}
JAVA
    javac --release 8 -Xlint:-options -nowarn -cp "$HMGAPI_ENGINE_CP" -d "$W" "$W/Check.java"
    java -cp "$W:$HMGAPI_ENGINE_CP" Check "$OUT"
fi
count=$(find "$OUT" -maxdepth 1 -type f | wc -l)
echo "camera-theme: $count drawables ready in $OUT"
