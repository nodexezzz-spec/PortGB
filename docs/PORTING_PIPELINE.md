# Port development status

## GBA: native static recompilation

The project now tracks the maintained GBARecomp framework. Its native CLI analyzes a GBA image, discovers ARM/Thumb functions, and emits C++ shards plus a static-library build project.

The pipeline has three separate stages:

1. Recompile: analyze the original GBA image and emit native C++.
2. Link a game host: connect the generated gbarecomp_game library to the shared GBA hardware runtime and a title-specific host. Configure entry points, cartridge/save hardware, BIOS behavior and title-specific hooks.
3. Qualify Android: build the Android host with NDK/SDL, then verify boot, menus, gameplay, touch/gamepad input, audio and saves on a device.

Stage 1 is automated by tools/recompile-gba.sh. The generated C++ can now be compiled into libgbarecomp_game.a with tools/build-native-port.sh. Stages 2 and 3 still need title-specific integration. The shared engine includes an SDL-based Android host; see ANDROID_RUNTIME_INTEGRATION.md for the required project wiring. The upstream getting-started guide explicitly distinguishes a generated static library from a complete playable game.

## GB/GBC

Not covered by GBARecomp. Game Boy and Game Boy Color use the LR35902 CPU and a different hardware model; they need a separate native translation backend and runtime.

## Safety and distribution

Use ROM and BIOS dumps you are authorized to use. Keep them outside Git and CI artifacts. Do not publish generated ROM-derived code or game APKs unless you have distribution rights and have checked the framework and title-specific licenses.
