#!/usr/bin/env bash
# Walks through the app's screens (app/UITests/ScreenTour.swift) in a fresh iPhone simulator.
# Run in ios/app after `xcodegen generate`:
#   simulator-run.sh start       creates the simulator and lets it start in the background (during the build)
#   simulator-run.sh <folder>    installs the built app there, walks through it and saves the results in the folder
set -euo pipefail
if [ "$1" = start ] || [ ! -s simulator-id ]; then
  read -r runtime type < <(xcrun simctl list -j | python3 -c '
import json, sys
all = json.load(sys.stdin)
runtime = max((r for r in all["runtimes"] if r["isAvailable"] and r["platform"] == "iOS"),
              key=lambda r: [int(n) for n in r["version"].split(".")])
phones = [t["identifier"] for t in runtime["supportedDeviceTypes"] if t["name"].startswith("iPhone")]
wanted = [t for t in phones if t.endswith("iPhone-16")]
print(runtime["identifier"], (wanted or phones)[0])')
  xcrun simctl create Spizarnia "$type" "$runtime" > simulator-id
  echo "simulator: $type, $runtime"
  xcrun simctl boot "$(cat simulator-id)"
fi
[ "$1" != start ] || exit 0

udid=$(cat simulator-id)
mkdir -p "$1"
out=$(cd "$1" && pwd)
trap 'xcrun simctl delete "$udid" || true' EXIT
xcrun simctl bootstatus "$udid" -b > /dev/null
echo "simulator ready: $(date +%H:%M:%S)"
# Without the keyboard's own "slide to type" introduction over the first text field.
xcrun simctl spawn "$udid" defaults write com.apple.keyboard.preferences DidShowContinuousPathIntroduction -bool true || true
xcrun simctl spawn "$udid" log stream --level info \
  --predicate 'process == "Spizarnia" AND (NOT subsystem BEGINSWITH "com.apple" OR eventMessage CONTAINS "/Timer")' > "$out/app.log" 2>&1 &
app_log=$!
xcrun simctl spawn "$udid" log stream --level info \
  --predicate '(process == "usernotificationsd" OR process == "SpringBoard") AND eventMessage CONTAINS "pl.spizarnia.app" AND eventMessage CONTAINS[c] "notif"' > "$out/notifications.log" 2>&1 &
notifications_log=$!
result=0
TEST_RUNNER_SHOTS_DIR="$out" xcodebuild -project Spizarnia.xcodeproj -scheme Spizarnia -configuration Release \
  -destination "id=$udid" -derivedDataPath build ARCHS=arm64 test-without-building > "$out/xcodebuild.log" 2>&1 || result=$?
kill $app_log $notifications_log 2>/dev/null || true
grep -E '^TOUR|error:|Fatal|crash' "$out/xcodebuild.log" || true
cp -R ~/Library/Logs/DiagnosticReports/Spizarnia* "$out/" 2>/dev/null || true
exit $result
