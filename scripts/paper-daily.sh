#!/bin/bash
# Advance the forward paper run by one day and print the status block. Safe to run any number of
# times a day — it only processes genuinely new trading sessions. Designed to be driven by launchd
# (see install-launchd.sh), but you can also run it by hand.
#
# It needs a Java 26 runtime. A launchd job inherits none of your shell environment (no sdkman, no
# JAVA_HOME), so this resolves a JDK 26 itself. Override with TS_JAVA=/path/to/java if needed.
#
# Defaults suit the live daily run. Override via environment variables to replay PAST data:
#   TS_DATA_SOURCE  yahoo (default, live) | csv (bundled offline history, 2023-01-02..2024-12-27)
#   TS_AS_OF        pretend "today" is this date (YYYY-MM-DD); only sessions up to it are processed
#   TS_STATE        state file path (use a separate one for replays so it won't touch the live record)
#   TS_SYMBOLS      comma-separated tickers (default AAPL,MSFT,SPY; ignored by the csv source)
#   TS_CAPITAL      starting capital (default 10000)
# Any extra arguments are passed straight through, e.g. --trade-sentinel.yahoo.from=2022-01-01
#
# Replay the bundled history in one go:
#   TS_DATA_SOURCE=csv TS_AS_OF=2024-12-27 TS_STATE=data/paper-replay.json ./scripts/paper-daily.sh
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$REPO"

is_java26() { [ -x "$1" ] && "$1" -version 2>&1 | grep -q 'version "26'; }

find_java26() {
    if [ -n "${TS_JAVA:-}" ] && is_java26 "$TS_JAVA"; then echo "$TS_JAVA"; return 0; fi
    if [ -n "${JAVA_HOME:-}" ] && is_java26 "$JAVA_HOME/bin/java"; then echo "$JAVA_HOME/bin/java"; return 0; fi
    local c
    for c in "$HOME"/.sdkman/candidates/java/*/bin/java \
             /opt/homebrew/opt/sdkman-cli/libexec/candidates/java/*/bin/java; do
        if is_java26 "$c"; then echo "$c"; return 0; fi
    done
    local h; h="$(/usr/libexec/java_home -v 26 2>/dev/null || true)"
    if [ -n "$h" ] && is_java26 "$h/bin/java"; then echo "$h/bin/java"; return 0; fi
    if command -v java >/dev/null 2>&1 && is_java26 "$(command -v java)"; then command -v java; return 0; fi
    return 1
}

JAVA="$(find_java26 || true)"
if [ -z "$JAVA" ]; then
    echo "ERROR: no Java 26 runtime found. Set TS_JAVA=/path/to/jdk26/bin/java." >&2
    exit 1
fi
export JAVA_HOME="$(dirname "$(dirname "$JAVA")")"

JAR="$REPO/target/trade-sentinel-0.1.0-SNAPSHOT.jar"
if [ ! -f "$JAR" ]; then
    echo "Jar missing — building once..."
    "$REPO/mvnw" -q -B -ntp -DskipTests package
fi

args=(
    --trade-sentinel.mode=paper
    --trade-sentinel.broker=paper
    --trade-sentinel.data-source="${TS_DATA_SOURCE:-yahoo}"
    --trade-sentinel.yahoo.symbols="${TS_SYMBOLS:-AAPL,MSFT,SPY}"
    --trade-sentinel.initial-capital="${TS_CAPITAL:-10000}"
    --trade-sentinel.paper.state-path="${TS_STATE:-$REPO/data/paper-state.json}"
)
[ -n "${TS_AS_OF:-}" ] && args+=(--trade-sentinel.paper.as-of="$TS_AS_OF")

echo "=== $(date '+%Y-%m-%d %H:%M:%S %z') ==="
exec "$JAVA" -jar "$JAR" "${args[@]}" "$@"
