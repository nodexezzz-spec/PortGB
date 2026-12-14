#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ROM="" OUT="" SDL2="" PACKAGE="" APP_NAME="" CONFIG="" SYMBOLS=""
usage(){ cat <<'EOF'
GamePort Studio — automatic GB / GBC / GBA native build router
Usage: tools/build-native-rom.sh --rom FILE --output DIR [--sdl2-source DIR] [--package ID] [--app-name NAME] [--config FILE] [--symbols FILE]
Detects the cartridge header, then selects the matching native recompilation backend.
GB/GBC: generates and builds an Android APK.
GBA: generates and compiles native C++ only; a playable Android host is still title-specific.
EOF
}
while (($#)); do case "$1" in
 --rom) ROM="${2:?}"; shift 2;; --output) OUT="${2:?}"; shift 2;;
 --sdl2-source) SDL2="${2:?}"; shift 2;; --package) PACKAGE="${2:?}"; shift 2;;
 --app-name) APP_NAME="${2:?}"; shift 2;; --config) CONFIG="${2:?}"; shift 2;;
 --symbols) SYMBOLS="${2:?}"; shift 2;; -h|--help) usage; exit 0;;
 *) echo "Unknown option: $1" >&2; usage >&2; exit 2;; esac; done
[[ -n "$ROM" && -f "$ROM" ]] || { echo "ERROR: --rom must point to an existing local ROM." >&2; exit 2; }
[[ -n "$OUT" ]] || { echo "ERROR: --output is required." >&2; exit 2; }
python3 - "$ROM" <<'PY'
import sys
p=sys.argv[1]
with open(p,'rb') as f: h=f.read(0x200)
if len(h)<0x150:
 print("ERROR: file is too small to contain a supported cartridge header.",file=sys.stderr); sys.exit(2)
gb_logo=bytes([0xCE,0xED,0x66])
if h[0x104:0x107]==gb_logo:
 print("GB_GBC")
elif len(h)>=0xC0:
 code=h[0xAC:0xB0]
 complement=(-sum(h[0xA0:0xBD])-0x19)&0xFF
 valid=all((48<=c<=57) or (65<=c<=90) for c in code) and any(65<=c<=90 for c in code)
 if valid and h[0xBD]==complement: print("GBA")
 else:
  print("ERROR: no valid GB/GBC/GBA cartridge header found (including GBA header complement).",file=sys.stderr); sys.exit(2)
else:
 print("ERROR: unsupported or truncated cartridge image.",file=sys.stderr); sys.exit(2)
PY
PLATFORM="$(python3 - "$ROM" <<'PY'
import sys
h=open(sys.argv[1],'rb').read(0x200)
if len(h)>=0x150 and h[0x104:0x107]==bytes([0xCE,0xED,0x66]): print("GB_GBC")
elif len(h)>=0xC0 and h[0xBD]==((-sum(h[0xA0:0xBD])-0x19)&0xFF): print("GBA")
else: sys.exit(2)
PY
)"
case "$PLATFORM" in
 GB_GBC)
  args=(--rom "$ROM" --output "$OUT")
  [[ -z "$SDL2" ]] || args+=(--sdl2-source "$SDL2")
  [[ -z "$PACKAGE" ]] || args+=(--package "$PACKAGE")
  [[ -z "$APP_NAME" ]] || args+=(--app-name "$APP_NAME")
  exec bash "$ROOT/tools/build-gb-android-port.sh" "${args[@]}";;
 GBA)
  args=(--rom "$ROM" --output "$OUT")
  [[ -z "$CONFIG" ]] || args+=(--config "$CONFIG")
  [[ -z "$SYMBOLS" ]] || args+=(--symbols "$SYMBOLS")
  exec bash "$ROOT/tools/build-native-port.sh" "${args[@]}";;
esac
