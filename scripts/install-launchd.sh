#!/bin/bash
# Install (or refresh) a macOS launchd agent that runs the paper agent once a day on weekdays.
# Free, no cloud. Idempotent — safe to re-run. Uninstall with scripts/uninstall-launchd.sh.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "$SCRIPT_DIR/.." && pwd)"
LABEL="com.amitrangralabs.trade-sentinel.paper"
AGENTS="$HOME/Library/LaunchAgents"
PLIST="$AGENTS/$LABEL.plist"
HOUR="${TS_HOUR:-22}"      # local time; override with TS_HOUR / TS_MINUTE
MINUTE="${TS_MINUTE:-30}"

mkdir -p "$AGENTS" "$REPO/data"
chmod +x "$SCRIPT_DIR/paper-daily.sh"
touch "$REPO/data/paper-daily.log"   # so `tail -f` works before the first scheduled run

weekday_entries=""
for wd in 1 2 3 4 5; do   # Mon–Fri (launchd: 0/7 = Sunday)
    weekday_entries+="        <dict><key>Weekday</key><integer>$wd</integer><key>Hour</key><integer>$HOUR</integer><key>Minute</key><integer>$MINUTE</integer></dict>
"
done

cat > "$PLIST" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>Label</key>
    <string>$LABEL</string>
    <key>ProgramArguments</key>
    <array>
        <string>$SCRIPT_DIR/paper-daily.sh</string>
    </array>
    <key>StartCalendarInterval</key>
    <array>
$weekday_entries    </array>
    <key>StandardOutPath</key>
    <string>$REPO/data/paper-daily.log</string>
    <key>StandardErrorPath</key>
    <string>$REPO/data/paper-daily.log</string>
    <key>RunAtLoad</key>
    <false/>
    <key>ProcessType</key>
    <string>Background</string>
</dict>
</plist>
EOF

launchctl unload "$PLIST" 2>/dev/null || true
launchctl load -w "$PLIST"

echo "Installed and loaded: $PLIST"
echo "Runs Mon-Fri at $(printf '%02d:%02d' "$HOUR" "$MINUTE") local time. Log: $REPO/data/paper-daily.log"
launchctl list | grep "$LABEL" || true
