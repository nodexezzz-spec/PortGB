# Native recompilation backends

GamePort Studio uses the maintained GBARecomp framework and its shared Android UI dependency:

- `native/gbarecomp`: pinned at upstream commit `8f01eb65fae062a9f0f6cff0e3088edcf16d2195`. It recompiles GBA ARM/Thumb cartridge code into native C++ and supplies the shared GBA hardware runtime plus SDL-based Android host.
- `native/recomp-ui`: pinned at `8e64092ddb793be4e8ae3777a733c57e7053af90`; shared launcher UI required by the runtime.

The first title-specific integration lives in `ports/rkanoid`; see its README and the `Build @rkanoid native Android port` GitHub Actions workflow.

## Build the compiler

```sh
git submodule update --init --recursive
cmake -S native/gbarecomp -B native/gbarecomp/build -G Ninja -DCMAKE_BUILD_TYPE=Release
cmake --build native/gbarecomp/build --target gba_recompile --parallel 2
```

## Generate and compile native C++ from a GBA image

```sh
tools/build-native-port.sh --rom /private/path/game.gba --output /private/path/game-native
```

Optional title-specific analysis inputs:

```sh
tools/build-native-port.sh --rom game.gba --output game-native --config game.toml --symbols symbols.tsv
```

The generated `gbarecomp_game` static library is native cartridge code, not by itself a complete playable game. A game-specific host must connect it to the shared runtime and supply the matching ROM identity and cartridge configuration.

GB and GBC are not supported by this backend. They require a separate native LR35902 recompilation/runtime project.
