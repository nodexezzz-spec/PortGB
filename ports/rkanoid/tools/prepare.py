#!/usr/bin/env python3
"""Prepare the MIT-licensed @rkanoid homebrew ROM for GBARecomp builds."""

from __future__ import annotations

import argparse
import hashlib
import re
from pathlib import Path


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--rom", required=True, help="Path to @rkanoid-modern.bin/.gba")
    args = parser.parse_args()

    source = Path(args.rom).resolve()
    if not source.is_file():
        raise SystemExit(f"ROM not found: {source}")
    data = source.read_bytes()
    if len(data) < 0xC0:
        raise SystemExit("Input is too small to be a valid GBA cartridge image.")

    title = data[0xA0:0xAC].decode("ascii", errors="replace").strip()
    code = data[0xAC:0xB0].decode("ascii", errors="replace").strip()
    code = re.sub(r"[^A-Za-z0-9_]", "", code) or "RKND"
    title = re.sub(r"[^\x20-\x7e]", "", title).replace('"', "'") or "@rkanoid Modern"
    digest = hashlib.sha1(data).hexdigest()
    size = len(data)

    root = Path(__file__).resolve().parents[1]
    rom_dir = root / "roms"
    variant_dir = root / "variants" / "rkanoid"
    android_dir = root / "android"
    rom_dir.mkdir(parents=True, exist_ok=True)
    variant_dir.mkdir(parents=True, exist_ok=True)
    android_dir.mkdir(parents=True, exist_ok=True)

    target_rom = rom_dir / "rkanoid-modern.gba"
    target_rom.write_bytes(data)

    shared = f'''[game]
name = "@rkanoid Modern"
short_name = "rkanoid"
default_region = "usa"

[program]
name = "{title}"
id = "{code}"
load_address = 0x08000000
size = 0x{size:08X}
entry_pc = 0x08000000

[identity]
sha1 = "{digest}"
'''
    (variant_dir / "game.toml").write_text(shared, encoding="utf-8")
    runtime = shared + f'''
[rom]
path = "../../roms/rkanoid-modern.gba"
sha1 = "{digest}"

[runtime]
debug_port = 19878
window_title = "@rkanoid Modern — Native"

[video]
screen = "raw"
view_width = 240
resize_view = false

[audio]
shadow = false
'''
    (android_dir / "game_android.toml").write_text(runtime, encoding="utf-8")
    print(f"Prepared {target_rom}")
    print(f"ROM size: {size} bytes")
    print(f"ROM SHA-1: {digest}")
    print(f"Cartridge code: {code}")


if __name__ == "__main__":
    main()
