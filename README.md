# GamePort Studio

GamePort Studio is an Android app and experimental toolchain for building native Android game projects from ROMs. It is not a universal converter: each console and game still needs a compatible native recompiler/runtime and device testing.

## Current app

- Android app version: **0.8.0**.
- Imports and identifies supported Game Boy, Game Boy Color and Game Boy Advance ROM files.
- Uses GitHub Actions workflows in the private `PortGB` repository to run supported build pipelines.
- Can retrieve the resulting APK from a GitHub Release and save it to the device's Downloads area.
- Stores the GitHub token using Android Keystore-backed encryption. Use a fine-grained token limited to this repository; never share it in chat or commit it to the repository.
- The app and build workflows are experimental. A successful compilation does not guarantee that a generated game starts or is fully playable.

## Build the Android app

The **Build GamePort Studio APK** workflow compiles the app, checks the APK archive, signature and alignment, then publishes the APK artifact and release.

- [Build workflow](https://github.com/nodexezzz-spec/PortGB/actions/workflows/android.yml)
- [App emulator smoke test](https://github.com/nodexezzz-spec/PortGB/actions/workflows/android-app-smoke.yml)

The app build is deliberately independent of the emulator smoke test. If GitHub's emulator infrastructure cannot boot, that test may fail without blocking the APK artifact or release.

## GB / GBC native build

The GB/GBC workflow uses the pinned native recompiler and creates a per-game Android project. Compatibility is experimental and depends on the game's code paths and the runtime implementation.

- [GB/GBC port build workflow](https://github.com/nodexezzz-spec/PortGB/actions/workflows/build-gb-port.yml) and [GB/GBC recompiler regression workflow](https://github.com/nodexezzz-spec/PortGB/actions/workflows/gb-gbc-recompiler.yml)
- [GB/GBC Android guide](docs/GB_GBC_ANDROID.md)

## GBA native build

The GBA pipeline uses the pinned [GBARecomp](https://github.com/mstan/gbarecomp) engine and the shared runtime UI. The Android project generator validates the ROM header and checksum, creates a per-ROM application ID, and stages the selected ROM in the private build output.

- [GBA workflow](https://github.com/nodexezzz-spec/PortGB/actions/workflows/build-gba-port.yml)
- [ROM compatibility notes](docs/ROM_COMPATIBILITY.md)
- [Native pipeline notes](docs/PORTING_PIPELINE.md)

### GBA BIOS handling

The automatic Android port workflow uses GBARecomp's built-in BIOS HLE mode. It does not require the original Nintendo BIOS file or a repository Actions secret. Implemented BIOS services are handled by the open-source runtime; services outside its HLE catalog may still require a recompiled BIOS and can remain unsupported.

The BIOS HLE path avoids blocking the build on a missing secret, but it does **not** guarantee that every ROM starts. The recompiler still has code-generation gaps that must be fixed and tested per game. A build artifact is not considered playable until it passes an Android launch test.

The GBARecomp license is PolyForm Noncommercial 1.0.0; check it before using or distributing builds.

## Local native compiler build

Clone with submodules:

```bash
git clone --recurse-submodules https://github.com/nodexezzz-spec/PortGB.git
```

Build the host GBA compiler:

```bash
cmake -S native/gbarecomp -B native/gbarecomp/build -G Ninja -DCMAKE_BUILD_TYPE=Release
cmake --build native/gbarecomp/build --target gba_recompile --parallel 2
```

The generated native library is not, by itself, a complete playable Android port.

## ROM and privacy safety

- Use only ROMs and assets you are legally authorized to use.
- Keep the repository private whenever a build workflow uploads a ROM.
- Do not commit commercial ROMs, ROM-derived generated code or copyrighted game assets.
- Do not publish ROM-bearing APKs or artifacts.
- Check the license of every engine and game-specific component before distributing a build.
