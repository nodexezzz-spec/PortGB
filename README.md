# GamePort Studio

Android project focused on creating genuine native game ports, not packaging a traditional full-system emulator.

## Current development status

**Prototype 0.7.0 — automatic ROM routing for GB, GBC and GBA.**

- Android app imports and inspects GB, GBC and GBA ROM headers, including the GBA header complement byte.\n- `tools/build-native-rom.sh` detects the console from the cartridge header (not a title allowlist or filename extension) and dispatches to the matching backend.
- **GB / GBC:** integrated build path based on the MIT-licensed [GB Recompiled](https://github.com/arcanite24/gb-recompiled) static recompiler. It generates C code and can generate a single-ROM Android project.
- **GBA:** the maintained [GBARecomp](https://github.com/mstan/gbarecomp) engine is pinned at `native/gbarecomp`.
- The shared GBA Android launcher UI is pinned at `native/recomp-ui`.
- `ports/rkanoid` is the first title-specific GBA integration, using the MIT-licensed @rkanoid Modern homebrew as a test target.

**Important:** this is not yet a universal one-click converter built into the Android app. The app currently inspects ROM headers; the GB/GBC Android APK is generated with the local build script below. The GB/GBC recompiler is experimental and may use interpreter fallback for code paths it has not statically compiled. Every generated game needs compatibility and device testing. The GBA sample remains title-specific and other games need their own runtime integration.

## Automatic three-console ROM routing\n\nUse the unified script to detect the cartridge system automatically:\n\n```bash\nbash tools/build-native-rom.sh --rom /path/to/game.rom --output "$PWD/build/game-port" --sdl2-source /path/to/SDL\n```\n\nIt routes GB/GBC to the Android APK generator and GBA to native C++ recompilation. The extension is not used as the system identifier; the internal header is. See [ROM compatibility](docs/ROM_COMPATIBILITY.md) for requirements and limitations.\n\n## GB / GBC Android APK

The [GB/GBC native recompiler workflow](https://github.com/nodexezzz-spec/PortGB/actions/workflows/gb-gbc-recompiler.yml) builds the pinned upstream compiler and runs its regression tests.

Requirements: CMake, Ninja, C/C++ compiler, Python 3, Git, Java 17, Gradle, Android SDK/NDK, and an SDL2 source checkout.

To build a game from a local ROM you are authorized to use:

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export SDL2_SOURCE_DIR="/path/to/SDL"
bash tools/build-gb-android-port.sh \
  --rom "/path/to/your-game.gb" \
  --output "$PWD/build/my-gb-port" \
  --package "com.example.mygbport" \
  --app-name "My GB Port"
```

The generated APK is at:

```text
build/my-gb-port/android/app/build/outputs/apk/debug/app-debug.apk
```

The ROM and generated project stay on your machine. The script does not upload ROMs or generated game code to GitHub. See [GB/GBC Android guide](docs/GB_GBC_ANDROID.md) for details and limitations.

## GBA native compiler

The [GBA native recompiler workflow](https://github.com/nodexezzz-spec/PortGB/actions/workflows/gba-recompiler.yml) builds the pinned engine and publishes the compiler binary as a short-lived artifact.

To build locally:

```bash
git clone --recurse-submodules https://github.com/nodexezzz-spec/PortGB.git
cmake -S native/gbarecomp -B native/gbarecomp/build -G Ninja -DCMAKE_BUILD_TYPE=Release
cmake --build native/gbarecomp/build --target gba_recompile --parallel 2
```

To generate and compile native C++ from a GBA image:

```bash
tools/build-native-port.sh --rom /path/to/game.gba --output /path/to/game-native
```

The generated static library is not a complete playable game; host/runtime integration remains required. GBARecomp is PolyForm Noncommercial 1.0.0, so observe its license before using or distributing builds.

## Android app APK

The **Build GamePort Studio APK** workflow builds the Android ROM-inspector app. Download its GamePort-Studio-debug artifact from GitHub Actions. This utility APK does not itself compile arbitrary ROMs into game APKs yet.

## Licensing and ROM safety

Read the license of the engine and every game-specific project before building or distributing anything. Use only ROMs and assets you are authorized to use. Never commit commercial ROMs, generated ROM-derived code, or copyrighted game assets, and do not upload them to public CI artifacts.
