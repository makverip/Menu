#!/usr/bin/env bash
# Installs the app in a fresh iPhone simulator and walks through its screens (app/UITests/ScreenTour.swift).
# Run in ios/app after `xcodegen generate`. Usage: simulator-run.sh <folder for the results>
set -euo pipefail
mkdir -p "$1"
out=$(cd "$1" && pwd)
read -r runtime type < <(xcrun simctl list -j | python3 -c '
import json, sys
all = json.load(sys.stdin)
runtime = max((r for r in all["runtimes"] if r["isAvailable"] and r["platform"] == "iOS"),
              key=lambda r: [int(n) for n in r["version"].split(".")])
phones = [t["identifier"] for t in runtime["supportedDeviceTypes"] if t["name"].startswith("iPhone")]
wanted = [t for t in phones if t.endswith("iPhone-16")]
print(runtime["identifier"], (wanted or phones)[0])')
udid=$(xcrun simctl create Spizarnia "$type" "$runtime")
echo "simulator: $type, $runtime"
trap 'xcrun simctl delete "$udid" || true' EXIT
xcrun simctl boot "$udid"
xcrun simctl bootstatus "$udid" -b > /dev/null
( xcrun simctl spawn "$udid" log stream --level info --predicate 'process == "Spizarnia"' > "$out/app.log" 2>&1 ) &
stream=$!
result=0
TEST_RUNNER_SHOTS_DIR="$out" xcodebuild -project Spizarnia.xcodeproj -scheme Spizarnia -configuration Debug \
  -destination "id=$udid" -derivedDataPath build ARCHS=arm64 test-without-building > "$out/xcodebuild.log" 2>&1 || result=$?
kill $stream 2>/dev/null || true
grep -E '^TOUR|error:|Fatal|crash' "$out/xcodebuild.log" || true
cp -R ~/Library/Logs/DiagnosticReports/Spizarnia* "$out/" 2>/dev/null || true
exit $result
