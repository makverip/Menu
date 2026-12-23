#!/usr/bin/env bash
# Installs the app in an iPhone simulator, starts it and takes a screenshot.
# Usage: simulator-run.sh <Spizarnia.app> <folder for the results>
set -euo pipefail
app=$1 out=$2
mkdir -p "$out"
udid=$(xcrun simctl list devices available -j | python3 -c '
import json, sys
devices = [d for runtime, ds in json.load(sys.stdin)["devices"].items() if "iOS" in runtime for d in ds if d["name"].startswith("iPhone")]
print(devices[-1]["udid"])')
xcrun simctl list devices | grep "$udid"
xcrun simctl boot "$udid"
xcrun simctl bootstatus "$udid" -b > /dev/null
xcrun simctl install "$udid" "$app"
xcrun simctl launch --stdout="$PWD/$out/app.log" --stderr="$PWD/$out/app-err.log" "$udid" pl.spizarnia.app
sleep 15
xcrun simctl io "$udid" screenshot "$out/01-start.png"
xcrun simctl spawn "$udid" launchctl list | grep -q pl.spizarnia.app || { echo "The app is not running"; tail -50 "$out"/*.log; exit 1; }
echo "The app is running"
