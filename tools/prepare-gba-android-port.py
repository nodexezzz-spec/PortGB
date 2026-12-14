#!/usr/bin/env python3
"""Create an isolated per-ROM GBARecomp Android project from the shared host."""
import argparse, hashlib, re, shutil
from pathlib import Path

p=argparse.ArgumentParser()
p.add_argument("--rom",required=True)
p.add_argument("--output",required=True)
a=p.parse_args()
rom=Path(a.rom).resolve()
out=Path(a.output).resolve()
data=rom.read_bytes()
if len(data)<0xC0: raise SystemExit("GBA image is shorter than its cartridge header.")
code=data[0xAC:0xB0]
if not all((48<=b<=57 or 65<=b<=90) for b in code) or not any(65<=b<=90 for b in code):
    raise SystemExit("Invalid GBA game code.")
checksum=(-sum(data[0xA0:0xBD])-0x19)&0xFF
if data[0xBD]!=checksum: raise SystemExit("GBA header complement is invalid.")
title=data[0xA0:0xAC].decode("ascii","replace").strip(" \0") or "GBA Game"
title=re.sub(r"[^A-Za-z0-9 _.-]","",title)[:32] or "GBA Game"
digest=hashlib.sha1(data).hexdigest()
package_id="com.nodex.gameport.g"+digest[:12]
(out/"roms").mkdir(parents=True,exist_ok=True)
(out/"variants"/"usergame").mkdir(parents=True,exist_ok=True)
(out/"android").mkdir(parents=True,exist_ok=True)
shutil.copytree(Path("ports/rkanoid/android"),out/"android",dirs_exist_ok=True)

shutil.copytree(Path("ports/rkanoid/src"),out/"src",dirs_exist_ok=True)
(out/"CMakeLists.txt").write_text(f'''cmake_minimum_required(VERSION 3.20)
project(GamePortNative VERSION 1.0.0 LANGUAGES C CXX)

set(GBARECOMP_ROOT "${{CMAKE_CURRENT_SOURCE_DIR}}/../../native/gbarecomp" CACHE PATH "Pinned GBARecomp engine")
set(RECOMP_UI_ROOT "${{CMAKE_CURRENT_SOURCE_DIR}}/../../native/recomp-ui" CACHE PATH "Pinned shared launcher UI")
set(GBARECOMP_RUNTIME_UI_ROOT "${{RECOMP_UI_ROOT}}" CACHE PATH "Shared runtime UI")

include("${{GBARECOMP_ROOT}}/cmake/GbaGame.cmake")

gbarecomp_add_game(main
    CONFIG variants/usergame/game.toml
    WINDOW_TITLE "{title} — Native"
    STACK 33554432
    SOURCES src/main.cpp
)
''',encoding="utf-8")

target=out/"roms"/"usergame.gba"
shutil.copyfile(rom,target)
shared=f'''[game]
name = "{title}"
short_name = "usergame"
default_region = "usa"

[program]
name = "{title}"
id = "{code.decode('ascii')}"
load_address = 0x08000000
size = 0x{len(data):08X}
entry_pc = 0x08000000

[identity]
sha1 = "{digest}"
'''
(out/"variants"/"usergame"/"game.toml").write_text(shared,encoding="utf-8")
runtime=shared+'''
[rom]
path = "../../roms/usergame.gba"
sha1 = "'''+digest+'''"

[runtime]
debug_port = 19878
window_title = "'''+title+''' — Native"

[video]
screen = "raw"
view_width = 240
resize_view = false

[audio]
shadow = false
'''
(out/"android"/"game_android.toml").write_text(runtime,encoding="utf-8")

strings = out/"android"/"app"/"src"/"main"/"res"/"values"/"strings.xml"
strings.parent.mkdir(parents=True, exist_ok=True)
strings.write_text('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <string name="app_name">'+title+'</string>\n</resources>\n', encoding="utf-8")

build=f'''import java.security.MessageDigest

plugins {{ id "com.android.application" }}

def gameRoot = rootDir.parentFile
def romFile = new File(gameRoot, "roms/usergame.gba")
def romSha1 = MessageDigest.getInstance("SHA-1").digest(romFile.bytes).encodeHex().toString()
def engineRoot = new File(gameRoot, "../../native/gbarecomp")
def recompUiRoot = new File(gameRoot, "../../native/recomp-ui")

ext.gbaGame = [
    namespace      : "{package_id}",
    applicationId  : "{package_id}",
    versionCode    : 1,
    versionName    : "1.0.0",
    title          : "{title}",
    romLabel       : "{title} GBA ROM",
    romSha1        : [romSha1],
    romSize        : romFile.length(),
    romFile        : romFile.name,
    biosRequired   : false,
    orientation    : "landscape",
    payloadVersion : "1",
    setupNote      : "Importa la misma ROM GBA que has seleccionado en GamePort Studio.",
    variant        : "usergame",
    gameToml       : new File(rootDir, "game_android.toml"),
    gameRoot       : gameRoot,
    engineRoot     : engineRoot,
    recompUiRoot   : recompUiRoot,
    releaseAbis    : ["arm64-v8a"],
    debugAbis      : ["arm64-v8a"],
    nativeJobs     : 2,
]

apply from: new File(engineRoot, "platform/android/gbarecomp-app.gradle")
'''
(out/"android"/"app"/"build.gradle").write_text(build,encoding="utf-8")
print(f"Prepared native GBA project: {title} ({code.decode('ascii')})")
print(f"ROM SHA-1: {digest}; size: {len(data)} bytes")
