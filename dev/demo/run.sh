#!/usr/bin/env bash
# Runs the scripted ghost scenes in the real client, off-screen (headless KWin via ModTest/client.py): stills, checks, frame times.
# Usage: dev/demo/run.sh <out> [scene,scene...]   (scenes: house, perf)
# Env: PERF (perf builds, e.g. "solid:80,shell:160:2,noise:100"), PERF_EDIT=1 (measure with the handles showing), MEASURE (frames per timing, 300), FPS (260 = unlimited),
#      WIDTH/HEIGHT (1280x720), XMX (3G; big builds need more), MODS (extra jars, colon-separated), FABRIC_API=0 (on by default now),
#      WORK_TAG (own game dir, for parallel runs), SKIP_BUILD=1, TIMEOUT (s), PROFILE=1 (the user's Fabric 26.3 mods;
#      EXCLUDE=regex drops some), SHADERS=1 (Complementary Reimagined, with PROFILE=1 for Iris).
#      PONDER (lesson ids for ponder-stills, default all), PONDER_STEP (seconds between stills, 2), TAKE (takes of ponder-take: place,layers,edit),
#      PROFILE_NAME (ModrinthApp profile for PROFILE/SHADERS, default "Fabric $MC"),
#      MC (26.3 default, or 26.2; 26.2 needs dev/demo/.work/world-26.2, a copy of BeltLantern's flat world),
#      LOADER (fabric default, neoforge, forge), CLIENT (quilt runs the Fabric jar on Quilt),
#      WS (the workspace folder holding tools/; needed when running from a git worktree under .claude/worktrees). Gradle always runs on /usr/lib/jvm/java-25-openjdk.
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
ROOT=$(cd "$HERE/../.." && pwd)
WS=${WS:-$(cd "$ROOT/../.." && pwd)}
OUT=$(realpath -m "${1:?usage: run.sh <out> [scenes]}")
SCENES=${2:-house}
MC=${MC:-26.3}
PNAME=${PROFILE_NAME:-Fabric $MC}
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk
if [ -z "${SKIP_BUILD:-}" ]; then (cd "$ROOT" && ./gradlew -q --console=plain ":$MC-${LOADER:-fabric}:build" --offline); fi
LIBS="$ROOT/versions/$MC-${LOADER:-fabric}/build/libs"
# Forge for 1.20.1 and 1.21.1 is a build of its own beside the version folders
[ "${LOADER:-}" = forge ] && [ -d "$ROOT/forge-$MC" ] && LIBS="$ROOT/forge-$MC/build/libs"
JAR=$(ls -t "$LIBS"/buildbuddy-*.jar | grep -v -- -sources | sed -n 1p)
WORLD="$HERE/.work/world-$MC"
# 26.2's GLFW dies with SIGBUS in glfwPollEvents when the game dir is on the home disk (vanilla too, 2026-10-29): use /tmp
GAME="$HERE/.work/game"; [ "$MC" != 26.3 ] && GAME="${TMPDIR:-/tmp}/buildbuddy-demo/game-$MC"
args=("$MC" "${CLIENT:-${LOADER:-fabric}}" "$OUT" --game "$GAME${WORK_TAG:+-$WORK_TAG}" --jar "$JAR" --world "$WORLD"
      -D "buildbuddy.demo=$OUT" -D "buildbuddy.demo.scenes=$SCENES" -D "buildbuddy.demo.measure=${MEASURE:-300}"
      --opt "fps=${FPS:-260}" --opt volume=0.0001 --opt render_distance=8 --opt "xmx=${XMX:-3G}" --width "${WIDTH:-1280}" --height "${HEIGHT:-720}"
      --user Builder --log-errors "Build Buddy.*(cannot|failed|error)" --timeout "${TIMEOUT:-900}" --label "buildbuddy $SCENES")
[ -n "${FILE:-}" ] && args+=(-D "buildbuddy.demo.file=$FILE")
[ -n "${SINK:-}" ] && args+=(-D "buildbuddy.demo.sink=$SINK")
[ -n "${PERF:-}" ] && args+=(-D "buildbuddy.demo.perf=$PERF")
[ -n "${PERF_EDIT:-}" ] && args+=(-D "buildbuddy.demo.perf.edit=true")
[ -n "${PONDER:-}" ] && args+=(-D "buildbuddy.demo.ponder=$PONDER")
[ -n "${PONDER_STEP:-}" ] && args+=(-D "buildbuddy.demo.ponder.step=$PONDER_STEP")
[ -n "${TAKE:-}" ] && args+=(-D "buildbuddy.demo.take=$TAKE")
# the mod needs Fabric API (its resource loader serves the art and sounds), so every run has it unless FABRIC_API=0
[ "${FABRIC_API:-1}" != "0" ] && args+=(--fabric-api)
if [ -n "${MODS:-}" ]; then IFS=: read -ra extra <<< "$MODS"; for m in "${extra[@]}"; do args+=(--mod "$m"); done; fi
if [ -n "${SHADERS:-}" ]; then args+=(--shaders "$(ls -t "$HOME"/.local/share/ModrinthApp/profiles/"$PNAME"/shaderpacks/ComplementaryReimagined_*.zip | sed -n 1p)"); fi
if [ -n "${PROFILE:-}" ]; then
  P="$HOME/.local/share/ModrinthApp/profiles/$PNAME/mods"
  for m in "$P"/*.jar; do
    case "$(basename "$m")" in buildbuddy*) continue ;; esac
    [ -n "${EXCLUDE:-}" ] && basename "$m" | grep -qiE "$EXCLUDE" && continue
    args+=(--mod "$m")
  done
fi
exec python3 "$WS/tools/ModTest/client.py" "${args[@]}"
