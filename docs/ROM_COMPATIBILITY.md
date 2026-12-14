# ROM compatibility and automatic backend selection

GamePort Studio routes local cartridge images by their internal headers, not by a hard-coded game title list or filename extension.

| System | Backend | Current output |
|---|---|---|
| Game Boy | GB Recompiled (LR35902) | Native-recompiled Android project and debug APK |
| Game Boy Color | GB Recompiled (LR35902/CGB) | Native-recompiled Android project and debug APK; CGB compatibility is incomplete |
| Game Boy Advance | GBARecomp (ARM/Thumb) | Generated native C++ and static library; playable Android host remains title-specific |

Run `tools/build-native-rom.sh --rom /local/path/game-file --output /local/path/output`. For GB/GBC, also provide an SDL2 source checkout using `--sdl2-source` or `SDL2_SOURCE_DIR`, plus Android SDK/NDK and Java/Gradle. For GBA, the selected backend produces a native cartridge library, not a finished APK.

The router checks the Nintendo logo bytes in a GB/GBC header and the GBA game-code/header-complement fields. This accepts valid dumps even if the filename extension is unusual. It rejects archives, patches, save files, truncated files, and images with invalid headers; extract/apply patches before building.

"Any ROM" means no title allowlist: any correctly structured ROM is sent to its system backend. It does **not** mean every title is guaranteed to compile or run correctly. Mappers, CGB features, unusual cartridge hardware, dynamic code, BIOS behavior, saves, audio, timing, and game-specific host integration can still cause failures. Each produced game must be tested. The Android app itself currently analyzes files; the command-line build pipeline performs compilation.

Keep commercial ROMs and generated ROM-derived code local. Only use dumps you are authorized to use; never commit them or publish them as CI artifacts.
