# GB / GBC native Android ports

GamePort Studio now includes a build path for **Game Boy (.gb)** and **Game Boy Color (.gbc)** based on the MIT-licensed [GB Recompiled](https://github.com/arcanite24/gb-recompiled) project.

## What this backend does

- Analyzes LR35902 cartridge code and emits generated C.
- Generates a project with a shared runtime for DMG/CGB hardware, video, audio, input, saves, RTC, and timing.
- Supports Android project generation for a single ROM, targeting `arm64-v8a`.
- Uses interpreter fallback when static analysis has not compiled a code path. This is a static-recompilation pipeline, but it is not a guarantee that every instruction path in every ROM is fully recompiled or that every game is compatible.

The upstream project reports GB and GBC support, but documents that it is experimental and that compatibility must be verified per game. CGB hardware support is functional but incomplete. See the upstream [README](https://github.com/arcanite24/gb-recompiled), [Android guide](https://github.com/arcanite24/gb-recompiled/blob/main/ANDROID.md), and [GBC status](https://github.com/arcanite24/gb-recompiled/blob/main/GBC.md).

## Build an APK locally

Requirements:

- CMake 3.20+, Ninja, C/C++ compiler, Python 3 and Git
- Java 17 and Gradle
- Android SDK and NDK configured through `ANDROID_HOME` or `ANDROID_SDK_ROOT`
- An SDL2 source checkout (the generator requires its root `CMakeLists.txt`)
- A local `.gb` or `.gbc` ROM that you are authorized to use

Run from the GamePort Studio repository:

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export SDL2_SOURCE_DIR="/path/to/SDL"
bash tools/build-gb-android-port.sh \
  --rom "/path/to/your-game.gbc" \
  --output "$PWD/build/my-gbc-port" \
  --package "com.example.mygbport" \
  --app-name "My GB Port"
```

The first run downloads the pinned GB Recompiled source into your local user cache, builds the compiler, generates the Android project, and builds the debug APK. The resulting file is:

```
build/my-gbc-port/android/app/build/outputs/apk/debug/app-debug.apk
```

You can omit `--package`, `--app-name`, and `--output`. The ROM and generated project remain local; the script does not send them to GitHub Actions or commit them to the repository.

## Validation and limitations

- The `GB/GBC native recompiler` workflow builds the pinned upstream compiler and runs its repository-owned CTest suite.
- A successful compiler build or generated APK does not prove a complete playable game. Test the actual APK on an Android device, check controls, sound, saves, RTC (if used), and representative gameplay.
- The upstream Android guide currently documents landscape, controller-first operation and no touch gameplay overlay. Do not assume on-screen touch controls are available.
- GB/GBC and GBA use different CPU architectures and separate compiler backends. The existing GBARecomp backend remains dedicated to GBA.
- Only use ROMs and assets you have permission to use. Do not upload commercial ROMs, generated ROM-derived code, or copyrighted game assets to public repositories or CI artifacts.
