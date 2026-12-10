#!/usr/bin/env bash
# Builds every UltimateImprovements plugin JAR and deploys the fresh set to the
# Minecraft server's plugins directory over SSH (key auth, no sudo needed).
#
# Pipeline:
#   1. rm -rf build/                      (always start from a clean artifact tree)
#   2. ./gradlew build                    (compile + test + shadow jars into build/libs)
#   3. ssh: rm -f <remote>/UI-*.jar       (drop the old plugin jars before upload)
#   4. scp: upload build/libs/UI-*-all.jar
#   5. ssh: verify the remote plugin list
#
# Usage:
#   bash scripts/build/deploy_to_server.sh         # asks for confirmation
#   bash scripts/build/deploy_to_server.sh --yes   # no prompt
#
# Environment overrides:
#   SSH_KEY          login key (default: ~/.ssh/id_ed25519)
#   REMOTE_TARGET    ssh destination (default: user@rizer001.opik.net)
#   REMOTE_PLUGINS   remote plugins dir (default: /opt/mcservers/minecraft/plugins)
#
# The remote delete only touches UI-*.jar, so unrelated plugins in that
# directory are never affected.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT"

REMOTE_TARGET="${REMOTE_TARGET:-user@rizer001.opik.net}"
REMOTE_PLUGINS="${REMOTE_PLUGINS:-/opt/mcservers/minecraft/plugins}"
KEY_PATH="${SSH_KEY:-$HOME/.ssh/id_ed25519}"

ASSUME_YES=0
for arg in "$@"; do
  case "$arg" in
    -y|--yes) ASSUME_YES=1 ;;
    -h|--help) sed -n '2,30p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) echo "Unknown argument: $arg (try --help)" >&2; exit 2 ;;
  esac
done

if [[ ! -f "$KEY_PATH" ]]; then
  echo "[deploy] ERROR: SSH key not found at $KEY_PATH (set SSH_KEY to override)" >&2
  exit 1
fi

SSH_OPTS=(-o BatchMode=yes -o ConnectTimeout=30 -o StrictHostKeyChecking=accept-new)
SSH_OPTS+=(-i "$KEY_PATH" -o IdentitiesOnly=yes)

echo "[deploy] Target: $REMOTE_TARGET:$REMOTE_PLUGINS"

if [[ "$ASSUME_YES" != 1 ]]; then
  echo "[deploy] This will:"
  echo "           - delete the local build/ directory"
  echo "           - run ./gradlew build"
  echo "           - delete REMOTE $REMOTE_PLUGINS/UI-*.jar"
  echo "           - upload the freshly built UI-*-all.jar files"
  read -r -p "[deploy] Continue? [y/N] " answer
  case "$answer" in
    y|Y|yes|YES) ;;
    *) echo "[deploy] Aborted."; exit 1 ;;
  esac
fi

# Fail before a long build if the host is unreachable or the key is rejected.
echo "[deploy] Checking SSH connectivity..."
ssh "${SSH_OPTS[@]}" "$REMOTE_TARGET" "test -d '$REMOTE_PLUGINS'" \
  || { echo "[deploy] ERROR: cannot access $REMOTE_PLUGINS on $REMOTE_TARGET" >&2; exit 1; }

echo "[deploy] Removing local build/ ..."
rm -rf build

echo "[deploy] Building (./gradlew build) ..."
./gradlew build

mapfile -t JARS < <(find build/libs -maxdepth 1 -type f -name 'UI-*-all.jar' -printf '%f\n' | sort)
if (( ${#JARS[@]} == 0 )); then
  echo "[deploy] ERROR: no UI-*-all.jar found in build/libs" >&2
  exit 1
fi

CORE_JAR="$(printf '%s\n' "${JARS[@]}" | grep '^UI-Core-' || true)"
VERSION="${CORE_JAR#UI-Core-}"
VERSION="${VERSION%-all.jar}"

echo "[deploy] Version $VERSION — ${#JARS[@]} JAR(s) to upload:"
printf '           %s\n' "${JARS[@]}"

echo "[deploy] Deleting old remote UI-*.jar ..."
ssh "${SSH_OPTS[@]}" "$REMOTE_TARGET" "rm -f '$REMOTE_PLUGINS'/UI-*.jar"

echo "[deploy] Uploading ..."
(
  cd build/libs
  scp "${SSH_OPTS[@]}" UI-*-all.jar "$REMOTE_TARGET:$REMOTE_PLUGINS/"
)

echo "[deploy] Remote plugins directory now contains:"
ssh "${SSH_OPTS[@]}" "$REMOTE_TARGET" "ls -1 '$REMOTE_PLUGINS'/UI-*.jar | sed 's#.*/##'"

echo "[deploy] Done: version $VERSION deployed."
