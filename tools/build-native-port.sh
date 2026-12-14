#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ROM="" OUT="" CONFIG="" SYMBOLS=""
usage() {
cat <<'EOF'
GamePort Studio — GBA native cartridge build
Usage:
  tools/build-native-port.sh --rom /path/game.gba --output /path/output [--config game.toml] [--symbols symbols.tsv]

Runs the static recompiler and compiles the generated cartridge code into
libgbarecomp_game.a. A playable Android APK still requires a title-specific
GBARecomp host/runtime configuration and Android packaging.
EOF
}
while [[ $# -gt 0 ]]; do
  case "$1" in
    --rom) ROM="${2:?}"; shift 2 ;;
    --output) OUT="${2:?}"; shift 2 ;;
    --config) CONFIG="${2:?}"; shift 2 ;;
    --symbols) SYMBOLS="${2:?}"; shift 2 ;;
    -h|--help) usage; exit 0 ;;
    *) echo "Unknown argument: $1" >&2; usage >&2; exit 2 ;;
  esac
done
if [[ -z "$ROM" || -z "$OUT" ]]; then usage >&2; exit 2; fi
args=(--rom "$ROM" --output "$OUT" --compile)
[[ -z "$CONFIG" ]] || args+=(--config "$CONFIG")
[[ -z "$SYMBOLS" ]] || args+=(--symbols "$SYMBOLS")
exec "$ROOT/tools/recompile-gba.sh" "${args[@]}"
