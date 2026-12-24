#!/usr/bin/env bash
# Assembles the web demo into one static folder (used by the GitHub Pages workflow).
# Usage (from the repository root):  bash s5/demo/build.sh _site
set -euo pipefail
OUT="${1:-_site}"
S5="$(cd "$(dirname "$0")/.." && pwd)"
rm -rf "$OUT" && mkdir -p "$OUT/py" "$OUT/phone" "$OUT/dashboard"
OUT="$(cd "$OUT" && pwd)"   # absolute path: the steps below change directory

# 1. the demo page itself
cp "$S5/demo/index.html" "$S5/demo/demo.js" "$S5/demo/demo.css" "$OUT/"

# 2. the project's real Python code, unchanged, plus the three stand-in packages
mkdir -p "$OUT/py/s5"
( cd "$S5" && cp -r --parents flock_core/*.py backend/__init__.py backend/main.py backend/db.py \
    backend/rescue.py backend/validation.py sim/__init__.py sim/rules.py sim/sensor_sim.py \
    buildings/office_tower.json buildings/medical_center.json "$OUT/py/s5/" )
cp "$S5/demo/runtime.py" "$OUT/py/s5/"
( cd "$S5/demo/py" && cp -r --parents fastapi pydantic paho "$OUT/py/" )
( cd "$OUT/py" && find . -type f \( -name '*.py' -o -name '*.json' \) | sed 's#^\./##' | sort > files.txt )

# 3. the Android app's screen (HTML/CSS/JS), unchanged; demo-bridge.js plays the role of Java
cp "$S5/android/app/src/main/assets/"{index.html,app.css,app.js} "$OUT/phone/"
cp "$S5/demo/phone-bridge.js" "$OUT/phone/"
sed -i 's#<script src="app.js"#<script src="phone-bridge.js"></script>\n<script src="app.js"#' "$OUT/phone/index.html"

# 4. Iren's operator dashboard, unchanged; dashboard-shim.js sends its requests to the in-browser backend
#    and dashboard-mobile.css (demo only) lets it fit a phone screen
cp "$S5/backend/static/dashboard.html" "$OUT/dashboard/index.html"
cp "$S5/demo/dashboard-shim.js" "$S5/demo/dashboard-mobile.css" "$OUT/dashboard/"
sed -i 's#<script>#<script src="dashboard-shim.js"></script>\n<script>#' "$OUT/dashboard/index.html"
sed -i 's#</head>#<link rel="stylesheet" href="dashboard-mobile.css">\n</head>#' "$OUT/dashboard/index.html"

touch "$OUT/.nojekyll"
echo "demo built in $OUT"