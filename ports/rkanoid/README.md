# @rkanoid Modern — native Android port

This is the first title-specific GamePort Studio integration. It uses the
MIT-licensed modern @rkanoid GBA homebrew project as a clean test target;
it is not a commercial cartridge dump.

## What the build does

1. Reads the source project's published `rkanoid-modern.bin`.
2. Copies it to a local ignored `.gba` input and generates the exact ROM
   SHA-1, size, cartridge code and GBARecomp TOML configuration.
3. Runs GBARecomp to emit native ARM/Thumb C++.
4. Builds that generated cartridge code with the shared GBA runtime and
   Android SDL host, then packages an ARM64 APK.
5. The installed app asks the player to select the matching ROM. The APK
   does not include the ROM.

This is a native recompilation project, not an emulator wrapper. The runtime
still has interpreter fallback for code that has not been statically
recompiled; the title needs further gameplay validation before claiming
complete native coverage.

## Build locally

Clone this repository with submodules, then prepare the MIT homebrew ROM:

```sh
python3 ports/rkanoid/tools/prepare.py \
  --rom /path/to/gbadev/@rkanoid/current-modern/rkanoid-modern.bin
```

Build the host recompiler:

```sh
cmake -S native/gbarecomp -B native/gbarecomp/build -G Ninja -DCMAKE_BUILD_TYPE=Release
cmake --build native/gbarecomp/build --target gba_recompile --parallel 2
```

Build the Android APK with Android SDK, NDK 27.1.12297006, CMake 3.24+ and
JDK 17 installed:

```sh
gradle --no-daemon -p ports/rkanoid/android :app:assembleDebug \
  -PgbaRom="$PWD/ports/rkanoid/roms/rkanoid-modern.gba" \
  -PgbaRecompiler="$PWD/native/gbarecomp/build/gba_recompile" \
  -PgbaPython="$(command -v python3)" \
  -PgbaCmakeVersion=3.24.0 -PgbaAbis=arm64-v8a -PgbaNativeJobs=2
```

GitHub Actions runs the same build and uploads
`RKanoid-Native-Android-ARM64` from the workflow run.

## Licensing

- @rkanoid source and modernized homebrew build: MIT, by Ben Orozco.
- GBARecomp engine: PolyForm Noncommercial 1.0.0.
- The APK is for noncommercial testing under the engine's license. Check all
  upstream notices before redistributing builds.
- The source ROM and generated build output are kept out of this repository.
