#!/bin/bash
# Remove the daily launchd agent installed by install-launchd.sh. Leaves your data/ untouched.
set -euo pipefail

LABEL="com.amitrangralabs.trade-sentinel.paper"
PLIST="$HOME/Library/LaunchAgents/$LABEL.plist"

launchctl unload "$PLIST" 2>/dev/null || true
rm -f "$PLIST"
echo "Removed $PLIST (your paper-state.json and logs are kept)."
