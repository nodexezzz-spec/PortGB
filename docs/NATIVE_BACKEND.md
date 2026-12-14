# Native port backend plan

## Why GBARecompX

GamePort Studio now pins the upstream GBARecompX static recompilation framework. It recompiles GBA ARM/Thumb instructions into host-native code and provides an Android NativeActivity shell. This is the closest existing foundation found for the requested *native port*, rather than embedding a conventional emulator.

Upstream:
- Repository: https://github.com/james2doyle/gbarecompx
- Pinned revision: f2a1e0ef4ca6f19e964348c7fd9fc1bf96bbc630
- License: PolyForm Noncommercial 1.0.0 (non-commercial use only)

## What is and is not implemented

Implemented in this repository:
1. Pin the upstream framework as a Git submodule.
2. Keep the upstream license and source attached to its exact revision.
3. Add a CI workflow that builds and runs the framework's own tests.
4. Keep the Android APK build independent from native backend tests.

Not implemented yet:
1. Automatic analysis of arbitrary GBA games into a complete game-specific recompilation project.
2. A generic Android APK generator that can package any GBA ROM.
3. A Game Boy / Game Boy Color recompiler.
4. A native backend invocation from the Android UI.

A ROM is not enough to guarantee a successful port. Static recompilers need a title-specific project/configuration and all executed code paths must be supported or handled by the framework. The upstream project explicitly uses a game-specific consumer project and pins ROM identity/configuration. Therefore GamePort Studio must first target a known homebrew/open-source GBA title with permission to use its source/assets, establish a reproducible native build, and verify actual gameplay before claiming support.

## Next engineering milestones

1. Validate the pinned GBARecompX build in CI.
2. Add a game-project manifest format (ROM SHA-1, title, region, expected size, engine revision, game config and asset provenance).
3. Add a supported-title registry; unknown ROMs remain analysis-only.
4. Build one legally redistributable homebrew title end-to-end as a native Android APK.
5. Add a repeatable per-title pipeline and device smoke tests.
6. Design a separate GB/GBC backend rather than pretending the GBA engine handles those formats.
