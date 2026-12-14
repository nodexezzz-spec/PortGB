#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENGINE="$ROOT/native/gbarecomp"
ROM="" OUT="" CONFIG="" SYMBOLS="" COMPILE=0
usage() {
cat <<'EOF'
GamePort Studio — native GBA static recompilation
Usage: tools/recompile-gba.sh --rom /path/game.gba --output /path/output [--config game.toml] [--symbols symbols.tsv] [--compile]
Generates native C++ from a GBA image. It is not a complete playable Android port.
EOF
}
while [[ $# -gt 0 ]]; do
 case "$1" in
  --rom) ROM="${2:?}"; shift 2 ;;
  --output) OUT="${2:?}"; shift 2 ;;
  --config) CONFIG="${2:?}"; shift 2 ;;
  --symbols) SYMBOLS="${2:?}"; shift 2 ;;
  --compile) COMPILE=1; shift ;;
  -h|--help) usage; exit 0 ;;
  *) echo "Unknown argument: $1" >&2; usage >&2; exit 2 ;;
 esac
done
[[ -n "$ROM" && -n "$OUT" ]] || { usage >&2; exit 2; }
[[ -f "$ROM" ]] || { echo "ROM not found: $ROM" >&2; exit 1; }
[[ -f "$ENGINE/tools/cli.py" ]] || { echo "Missing native/gbarecomp submodule; run git submodule update --init --recursive." >&2; exit 1; }
[[ -z "$CONFIG" || -f "$CONFIG" ]] || { echo "Config not found: $CONFIG" >&2; exit 1; }
[[ -z "$SYMBOLS" || -f "$SYMBOLS" ]] || { echo "Symbols file not found: $SYMBOLS" >&2; exit 1; }
if [[ -z "${GBARECOMP_CORE:-}" ]]; then
 GBARECOMP_CORE="$(find "$ENGINE/build" -type f \( -name gba_recompile -o -name gba_recompile.exe \) -perm -u+x 2>/dev/null | head -n 1 || true)"
fi
[[ -n "${GBARECOMP_CORE:-}" && -x "$GBARECOMP_CORE" ]] || {
 echo "Compiler missing. Build it with cmake -S native/gbarecomp -B native/gbarecomp/build -G Ninja && cmake --build native/gbarecomp/build --target gba_recompile" >&2
 exit 1
}
export GBARECOMP_CORE
args=(build --rom "$ROM" --output "$OUT")
[[ -z "$CONFIG" ]] || args+=(--config "$CONFIG")
[[ -z "$SYMBOLS" ]] || args+=(--symbols "$SYMBOLS")
python3 "$ENGINE/tools/cli.py" "${args[@]}"
test -s "$OUT/generated/recompiled.h"
test -s "$OUT/generated/dispatch_table.cpp"
compgen -G "$OUT/generated/recompiled_*.cpp" >/dev/null
test -s "$OUT/CMakeLists.txt"
test -s "$OUT/gbarecomp-project.json"
if [[ "$COMPILE" -eq 1 ]]; then
 cmake -S "$OUT" -B "$OUT/build" -DCMAKE_BUILD_TYPE=Release
 cmake --build "$OUT/build" --parallel 2
 LIB="$(find "$OUT/build" -type f \( -name 'libgbarecomp_game.a' -o -name 'gbarecomp_game.lib' \) | head -n 1)"
 [[ -n "$LIB" && -s "$LIB" ]] || { echo "Generated C++ did not produce gbarecomp_game static library." >&2; exit 1; }
 echo "SUCCESS: generated native cartridge library: $LIB"
 echo "NEXT: link this library into a title-specific Android host using native/gbarecomp/platform/android."
else
 echo "SUCCESS: native GBA C++ sources generated at $OUT"
 echo "NEXT: use --compile to build the static library, then integrate it with a title-specific GBARecomp host/runtime."
fi
