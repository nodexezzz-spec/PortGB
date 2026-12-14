cmake_minimum_required(VERSION 3.20)
project(RKanoidNative VERSION 1.0.0 LANGUAGES C CXX)

set(GBARECOMP_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../../native/gbarecomp" CACHE PATH "Pinned GBARecomp engine")
set(RECOMP_UI_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../../native/recomp-ui" CACHE PATH "Pinned shared launcher UI")
set(GBARECOMP_RUNTIME_UI_ROOT "${RECOMP_UI_ROOT}" CACHE PATH "Shared runtime UI")

include("${GBARECOMP_ROOT}/cmake/GbaGame.cmake")

gbarecomp_add_game(main
    CONFIG variants/rkanoid/game.toml
    WINDOW_TITLE "@rkanoid Modern — Native"
    STACK 33554432
    SOURCES src/main.cpp
)
