#!/usr/bin/env bash
# Smoke test for one Memory Leak Fix Continued module.
#
# Builds the module, starts a dedicated server headless (./gradlew runServer), waits until the
# server reports "Done (" and then checks the log:
#   - the mod is listed and its "is active" line is printed (entrypoint ran, config loaded),
#   - the mixin config applied without "Mixin apply failed" / transformation errors,
#   - no mod dependency or incompatibility errors.
#
# Usage: scripts/smoke-test.sh [module-dir]
#   module-dir defaults to the repository root (Fabric 26.4.1).
# Environment:
#   SMOKE_TIMEOUT=420        seconds to wait for the server to start
#   SMOKE_OFFLINE=1          pass --offline to Gradle
#   SMOKE_EXTRA_MODS=dir     copy the *.jar files of that directory into run/mods before starting
#   SMOKE_JAVA_HOME=path     JAVA_HOME to use (defaults to the current JAVA_HOME)
set -uo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODULE_DIR="$(cd "${1:-$REPO_ROOT}" && pwd)"
TIMEOUT="${SMOKE_TIMEOUT:-420}"
cd "$MODULE_DIR"

if [ -n "${SMOKE_JAVA_HOME:-}" ]; then
    export JAVA_HOME="$SMOKE_JAVA_HOME"
    export PATH="$JAVA_HOME/bin:$PATH"
fi
unset JAVA_TOOL_OPTIONS

if [ -x ./gradlew ]; then
    GRADLE=./gradlew
else
    GRADLE="$REPO_ROOT/gradlew"
fi
GRADLE_ARGS=(--console=plain)
if [ "${SMOKE_OFFLINE:-0}" = "1" ]; then
    GRADLE_ARGS+=(--offline)
fi

echo "==> [$MODULE_DIR] java: $(java -version 2>&1 | head -1)"
echo "==> building"
if ! "$GRADLE" build "${GRADLE_ARGS[@]}" > build-smoke.log 2>&1; then
    echo "FAIL: gradle build failed, see $MODULE_DIR/build-smoke.log"
    tail -30 build-smoke.log
    exit 1
fi
JAR=$(ls -t build/libs/memoryleakfix-continued-*.jar 2>/dev/null | grep -Ev -- '-(sources|unobfuscated)\.jar$' | head -1)
if [ -z "$JAR" ]; then
    echo "FAIL: no mod jar in $MODULE_DIR/build/libs"
    exit 1
fi
echo "==> built $JAR"

RUN_DIR="${SMOKE_RUN_DIR:-$MODULE_DIR/run}"
mkdir -p "$RUN_DIR/logs" "$RUN_DIR/mods"
echo "eula=true" > "$RUN_DIR/eula.txt"
cat > "$RUN_DIR/server.properties" <<'EOF'
level-name=smoke-world
level-type=minecraft\:flat
online-mode=false
server-ip=127.0.0.1
server-port=25575
max-players=2
spawn-protection=0
sync-chunk-writes=false
EOF
if [ -n "${SMOKE_EXTRA_MODS:-}" ] && [ -d "${SMOKE_EXTRA_MODS}" ]; then
    cp "${SMOKE_EXTRA_MODS}"/*.jar "$RUN_DIR/mods/" 2>/dev/null
    echo "==> extra mods: $(ls "$RUN_DIR/mods" | tr '\n' ' ')"
fi
LOG="$RUN_DIR/logs/latest.log"
rm -f "$LOG"
# Always start from a fresh world so a killed previous run cannot leave a half-written save behind.
rm -rf "$RUN_DIR/smoke-world"

echo "==> starting dedicated server (timeout ${TIMEOUT}s)"
setsid "$GRADLE" runServer "${GRADLE_ARGS[@]}" > "$RUN_DIR/smoke-gradle.log" 2>&1 &
PID=$!

UP=0
FAILED_EARLY=""
for ((i = 0; i < TIMEOUT; i += 2)); do
    if [ -f "$LOG" ]; then
        if grep -q 'Done (' "$LOG"; then
            UP=1
            break
        fi
        if grep -qE 'Mixin apply failed|Mixin transformation of|Incompatible mods found|Missing or unsupported mandatory dependencies|A potential solution has been found|Could not execute entrypoint|ModLoadingException|Failed to start the minecraft server' "$LOG"; then
            FAILED_EARLY="log"
            break
        fi
    fi
    if ! kill -0 "$PID" 2>/dev/null; then
        FAILED_EARLY="process exited"
        break
    fi
    sleep 2
done

if [ "$UP" = "1" ]; then
    sleep 3
fi
kill -TERM -- "-$PID" 2>/dev/null
sleep 3
kill -KILL -- "-$PID" 2>/dev/null
wait "$PID" 2>/dev/null

RESULT=0
if [ "$UP" != "1" ]; then
    echo "FAIL: server did not reach 'Done (' (${FAILED_EARLY:-timeout})"
    RESULT=1
fi
if [ ! -f "$LOG" ]; then
    echo "FAIL: no server log at $LOG"
    tail -30 "$RUN_DIR/smoke-gradle.log"
    exit 1
fi

check() {
    local label="$1" pattern="$2" want="$3"
    local found=0
    if grep -qE "$pattern" "$LOG"; then found=1; fi
    if [ "$found" = "$want" ]; then
        echo "  ok   $label"
    else
        echo "  FAIL $label (pattern: $pattern)"
        RESULT=1
    fi
}

echo "==> checks on $LOG"
check "mod listed" 'memoryleakfixcontinued|Memory Leak Fix Continued' 1
check "mod active line" 'Memory Leak Fix Continued is active' 1
check "config loaded" 'Config .*memoryleakfix-continued\.json' 1
check "server started" 'Done \(' 1
check "no mixin apply failures" 'Mixin apply failed' 0
check "no mixin transformation errors" 'Mixin transformation of' 0
check "no incompatibility errors" 'Incompatible mods found' 0
check "no missing dependencies" 'Missing or unsupported mandatory dependencies' 0
check "no entrypoint errors" 'Could not execute entrypoint' 0
check "no server crash" 'Failed to start the minecraft server' 0

grep -E 'Memory Leak Fix Continued|Config .*memoryleakfix-continued|Done \(' "$LOG" | tail -5 | sed 's/^/    /'
if [ "$RESULT" = "0" ]; then
    echo "PASS: $MODULE_DIR ($JAR)"
else
    echo "FAIL: $MODULE_DIR ($JAR)"
fi
exit "$RESULT"
