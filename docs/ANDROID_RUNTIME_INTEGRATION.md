# Android native host integration

## What is now available

The pinned GBARecomp engine contains a shared Android application host at
`native/gbarecomp/platform/android`. It provides the SDL-based Android shell,
Java setup/game activities, touch controls, native CMake integration, asset
staging and Gradle integration. The upstream maintained example
[WarioWareTwistedRecomp](https://github.com/mstan/WarioWareTwistedRecomp)
shows how a title-specific project connects that host.

GamePort Studio now has two working GBA source stages:

1. Build the GBARecomp compiler in GitHub Actions.
2. Run `tools/build-native-port.sh` with a legally usable GBA image to emit
   native C++ and compile it into `libgbarecomp_game.a`.

## Why the Android APK stage is still title-specific

The shared Android shell is not itself a generic ROM-to-APK converter. A game
project must supply:

- a verified ROM identity (SHA-1 and byte size) and a matching runtime TOML;
- a per-title configuration for entry points, ARM/Thumb code, indirect
  dispatch, copied-to-RAM code and cartridge save/peripheral hardware;
- a C++ game entry point that configures the shared runtime;
- an Android Gradle project that applies
  `native/gbarecomp/platform/android/gbarecomp-app.gradle`;
- the generated cartridge library and the correct runtime/launcher UI
  dependencies.

The host can then package an APK that asks the player to select the matching
ROM. The ROM and any BIOS dump remain private on the device; they must never
be committed to this repository or uploaded as public CI artifacts.

## Upstream integration references

- [GBARecomp Android shared Gradle integration](https://github.com/mstan/gbarecomp/blob/main/platform/android/gbarecomp-app.gradle)
- [Android platform tools and validation](https://github.com/mstan/gbarecomp/tree/main/platform/android/tools)
- [WarioWare Android project structure](https://github.com/mstan/WarioWareTwistedRecomp/tree/main/android)
- [GBARecomp getting started](https://github.com/mstan/gbarecomp/blob/main/docs/GETTING_STARTED.md)

The WarioWare project is an architecture example only. Its game configuration,
ROM identity, title-specific hooks and assets must not be copied into an
unrelated port.

## GB and GBC

GBARecomp only targets the GBA ARM7TDMI hardware. Game Boy and Game Boy Color
need a separate LR35902 native-recompilation backend and a matching runtime.
They are not covered by the current GBA APK path.
