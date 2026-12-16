#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
GBRECOMP_COMMIT="9150f87d82fa98abcb6ea22329170463f9702eb8"
ENGINE_DIR="${GBRECOMP_SOURCE_DIR:-${XDG_CACHE_HOME:-$HOME/.cache}/gameport-studio/gb-recompiled-$GBRECOMP_COMMIT}"
ROM=""
OUTPUT=""
SDL2_SOURCE="${SDL2_SOURCE_DIR:-}"
PACKAGE=""
APP_NAME=""

usage() {
  cat <<'EOF'
GamePort Studio — GB / GBC native Android port builder

Usage:
  bash tools/build-gb-android-port.sh --rom GAME.gb|GAME.gbc --sdl2-source /path/to/SDL [options]

Options:
  --rom PATH            Local GB or GBC ROM you are authorized to use (required)
  --output PATH         Output directory (default: ./build/gb-<rom-name>)
  --sdl2-source PATH    SDL2 source checkout (or set SDL2_SOURCE_DIR)
  --package ID          Android application ID
  --app-name NAME       Android app label
  -h, --help            Show this help

The ROM and generated project stay on this machine. This script does not upload
ROMs or generated game code to GitHub.
EOF
}

while (($#)); do
  case "$1" in
    --rom) ROM="${2:?Missing value for --rom}"; shift 2 ;;
    --output) OUTPUT="${2:?Missing value for --output}"; shift 2 ;;
    --sdl2-source) SDL2_SOURCE="${2:?Missing value for --sdl2-source}"; shift 2 ;;
    --package) PACKAGE="${2:?Missing value for --package}"; shift 2 ;;
    --app-name) APP_NAME="${2:?Missing value for --app-name}"; shift 2 ;;
    -h|--help) usage; exit 0 ;;
    *) echo "Unknown option: $1" >&2; usage >&2; exit 2 ;;
  esac
done

if [[ -z "$ROM" ]]; then echo "ERROR: --rom is required." >&2; usage >&2; exit 2; fi
if [[ ! -f "$ROM" ]]; then echo "ERROR: ROM not found: $ROM" >&2; exit 2; fi
ROM_ABS="$(cd "$(dirname "$ROM")" && pwd)/$(basename "$ROM")"
if [[ -z "$SDL2_SOURCE" || ! -f "$SDL2_SOURCE/CMakeLists.txt" ]]; then
  echo "ERROR: Provide the root of an SDL2 source checkout with --sdl2-source or SDL2_SOURCE_DIR." >&2
  exit 2
fi
SDL2_SOURCE="$(cd "$SDL2_SOURCE" && pwd)"

for tool in git cmake ninja c++ python3 gradle; do
  command -v "$tool" >/dev/null 2>&1 || { echo "ERROR: Required tool not found: $tool" >&2; exit 2; }
done
if [[ -z "${ANDROID_HOME:-}" && -z "${ANDROID_SDK_ROOT:-}" ]]; then
  echo "ERROR: Set ANDROID_HOME or ANDROID_SDK_ROOT before building an Android APK." >&2
  exit 2
fi

if [[ ! -d "$ENGINE_DIR/.git" ]]; then
  mkdir -p "$(dirname "$ENGINE_DIR")"
  git clone --filter=blob:none --no-checkout https://github.com/arcanite24/gb-recompiled.git "$ENGINE_DIR"
fi
if ! git -C "$ENGINE_DIR" cat-file -e "$GBRECOMP_COMMIT^{commit}" 2>/dev/null; then
  git -C "$ENGINE_DIR" fetch --depth 1 origin "$GBRECOMP_COMMIT"
fi
git -C "$ENGINE_DIR" checkout --detach "$GBRECOMP_COMMIT"
ACTUAL_COMMIT="$(git -C "$ENGINE_DIR" rev-parse HEAD)"
if [[ "$ACTUAL_COMMIT" != "$GBRECOMP_COMMIT" ]]; then
  echo "ERROR: GB Recompiled checkout is not the pinned revision." >&2
  echo "Expected: $GBRECOMP_COMMIT" >&2
  echo "Found:    $ACTUAL_COMMIT" >&2
  echo "Set GBRECOMP_SOURCE_DIR to a checkout at the pinned revision." >&2
  exit 2
fi

# Add Android on-screen controls and a live FPS counter to every generated port.
python3 "$ROOT_DIR/tools/patch-gb-android-touch.py" "$ENGINE_DIR/runtime/src/platform_sdl.cpp"


BUILD_DIR="$ENGINE_DIR/build-gameport-studio"
cmake -G Ninja -S "$ENGINE_DIR" -B "$BUILD_DIR" -DCMAKE_BUILD_TYPE=Release -DBUILD_TESTS=OFF
cmake --build "$BUILD_DIR" --target gbrecomp --parallel 2
GBRECOMP_BIN="$BUILD_DIR/bin/gbrecomp"
test -x "$GBRECOMP_BIN"

ROM_NAME="$(basename "$ROM_ABS")"; ROM_NAME="${ROM_NAME%.*}"
if [[ -z "$OUTPUT" ]]; then OUTPUT="$ROOT_DIR/build/gb-$ROM_NAME"; fi
mkdir -p "$(dirname "$OUTPUT")"
OUTPUT="$(cd "$(dirname "$OUTPUT")" && pwd)/$(basename "$OUTPUT")"

GEN_ARGS=( "$ROM_ABS" --output "$OUTPUT" --android )
if [[ -n "$PACKAGE" ]]; then GEN_ARGS+=( --android-package "$PACKAGE" ); fi
if [[ -n "$APP_NAME" ]]; then GEN_ARGS+=( --android-app-name "$APP_NAME" ); fi

echo "Generating native GB/GBC Android project..."
"$GBRECOMP_BIN" "${GEN_ARGS[@]}"
test -d "$OUTPUT/android"

# Patch missing runtime translation units in the pinned upstream Android template.
python3 - "$OUTPUT/android/app/jni/src/CMakeLists.txt" <<'PY'
import pathlib, sys
p = pathlib.Path(sys.argv[1])
s = p.read_text()
needle = "    ${GBRT_DIR}/src/gbrt.c\n    ${GBRT_DIR}/src/differential.c"
replacement = "    ${GBRT_DIR}/src/gbrt.c\n    ${GBRT_DIR}/src/gbrt_data_mod.c\n    ${GBRT_DIR}/src/gbrt_hash.c\n    ${GBRT_DIR}/src/gbrt_host_configuration.c\n    ${GBRT_DIR}/src/gbrt_port.c\n    ${GBRT_DIR}/src/gbrt_presentation.c\n    ${GBRT_DIR}/src/gbrt_semantic.c\n    ${GBRT_DIR}/src/differential.c"
if needle not in s: raise SystemExit("Expected generated Android runtime source list was not found")
p.write_text(s.replace(needle, replacement, 1))
PY

# Optional ABI override, used by the emulator launch test (x86_64). Ports for phones stay arm64-v8a.
ANDROID_ABI="${GAMEPORT_ANDROID_ABI:-arm64-v8a}"
if [[ "$ANDROID_ABI" != "arm64-v8a" ]]; then
  case "$ANDROID_ABI" in
    x86_64|armeabi-v7a|x86) ;;
    *) echo "ERROR: Unsupported GAMEPORT_ANDROID_ABI: $ANDROID_ABI" >&2; exit 2 ;;
  esac
  sed -i "s/abiFilters \"arm64-v8a\"/abiFilters \"$ANDROID_ABI\"/" "$OUTPUT/android/app/build.gradle"
  grep -q "abiFilters \"$ANDROID_ABI\"" "$OUTPUT/android/app/build.gradle"
fi

echo "Compiling $ANDROID_ABI Android APK..."
SDL2_SOURCE_DIR="$SDL2_SOURCE" gradle --no-daemon -p "$OUTPUT/android" :app:assembleDebug
APK="$OUTPUT/android/app/build/outputs/apk/debug/app-debug.apk"
test -s "$APK"
echo
echo "SUCCESS: $APK"
echo "Note: generated code uses static recompilation with interpreter fallback for unresolved code."
