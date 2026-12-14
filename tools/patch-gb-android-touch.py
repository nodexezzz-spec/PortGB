#!/usr/bin/env python3
"""Patch the pinned GB runtime with Android touch controls and an always-visible FPS HUD."""
from pathlib import Path
import sys

path = Path(sys.argv[1])
source = path.read_text()
if "GAMEPORT_ANDROID_TOUCH_FPS_PATCH" in source:
    print(f"Already patched: {path}")
    raise SystemExit(0)

def replace_once(old, new, label):
    global source
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"Touch/FPS patch stopped: expected one {label}, found {count}")
    source = source.replace(old, new, 1)

replace_once(
    "#include <vector>\n#include \"imgui.h\"",
    "#include <vector>\n#include <unordered_map>\n#include \"imgui.h\"",
    "standard include anchor",
)

replace_once(
    "static uint8_t g_script_joypad_buttons = 0xFF;\nstatic uint8_t g_script_joypad_dpad = 0xFF;",
    """static uint8_t g_script_joypad_buttons = 0xFF;
static uint8_t g_script_joypad_dpad = 0xFF;
#if defined(__ANDROID__)
static std::unordered_map<SDL_FingerID, GBInputAction> g_touch_fingers;
static bool g_touch_action_pressed[GB_INPUT_ACTION_COUNT] = {};
#endif""",
    "joypad state anchor",
)

replace_once(
    """        if (g_keyboard_binding_pressed[action][slot] ||
            g_controller_button_binding_pressed[action][slot] ||
            g_controller_axis_binding_pressed[action][slot]) {""",
    """        if (g_keyboard_binding_pressed[action][slot] ||
            g_controller_button_binding_pressed[action][slot] ||
            g_controller_axis_binding_pressed[action][slot]) {""",
    "input action binding block",
)

# Include touch state in the common input path, so interrupts, multi-input and
# the existing joypad mapping all behave exactly like physical controls.
replace_once(
    """    }
    return false;
}

static void update_runtime_action_state(GBContext* ctx) {""",
    """    }
#if defined(__ANDROID__)
    if (g_touch_action_pressed[action]) return true;
#endif
    return false;
}

static void update_runtime_action_state(GBContext* ctx) {""",
    "input action return block",
)

# Add a small, transparent controller overlay plus a permanent FPS badge.
replace_once(
    """    if (g_port_frame_valid &&
        g_port_frame.abi_version == GB_PORT_ABI_VERSION &&""",
    """/* GAMEPORT_ANDROID_TOUCH_FPS_PATCH */
#if defined(__ANDROID__)
    {
        ImDrawList* controls = ImGui::GetForegroundDrawList();
        const ImVec2 display = ImGui::GetIO().DisplaySize;
        const float unit = (display.y < display.x ? display.y : display.x);
        const float radius = unit * 0.060f;
        const ImU32 idle = IM_COL32(18, 22, 32, 132);
        const ImU32 active = IM_COL32(72, 145, 255, 205);
        const ImU32 edge = IM_COL32(235, 240, 255, 175);
        const ImU32 ink = IM_COL32(255, 255, 255, 235);
        auto button = [&](float x, float y, const char* label, GBInputAction action) {
            const bool down = g_touch_action_pressed[action];
            const ImVec2 center(x, y);
            controls->AddCircleFilled(center, radius, down ? active : idle, 32);
            controls->AddCircle(center, radius, edge, 32, 2.0f);
            const ImVec2 text_size = ImGui::CalcTextSize(label);
            controls->AddText(ImVec2(x - text_size.x * 0.5f, y - text_size.y * 0.5f), ink, label);
        };
        const float left_x = unit * 0.18f;
        const float dpad_y = display.y - unit * 0.19f;
        const float d = radius * 1.12f;
        button(left_x, dpad_y - d, "↑", GB_INPUT_ACTION_UP);
        button(left_x, dpad_y + d, "↓", GB_INPUT_ACTION_DOWN);
        button(left_x - d, dpad_y, "←", GB_INPUT_ACTION_LEFT);
        button(left_x + d, dpad_y, "→", GB_INPUT_ACTION_RIGHT);
        button(display.x - unit * 0.18f, display.y - unit * 0.23f, "A", GB_INPUT_ACTION_A);
        button(display.x - unit * 0.32f, display.y - unit * 0.13f, "B", GB_INPUT_ACTION_B);
        const float small = radius * 0.72f;
        const float mid_y = display.y - unit * 0.055f;
        controls->AddRectFilled(ImVec2(display.x * 0.43f, mid_y - small * 0.42f),
                                ImVec2(display.x * 0.43f + small * 1.8f, mid_y + small * 0.42f),
                                g_touch_action_pressed[GB_INPUT_ACTION_SELECT] ? active : idle, small * 0.35f);
        controls->AddRect(ImVec2(display.x * 0.43f, mid_y - small * 0.42f),
                          ImVec2(display.x * 0.43f + small * 1.8f, mid_y + small * 0.42f), edge, small * 0.35f);
        controls->AddText(ImVec2(display.x * 0.43f + small * 0.28f, mid_y - ImGui::GetTextLineHeight() * 0.5f), ink, "SELECT");
        controls->AddRectFilled(ImVec2(display.x * 0.57f, mid_y - small * 0.42f),
                                ImVec2(display.x * 0.57f + small * 1.8f, mid_y + small * 0.42f),
                                g_touch_action_pressed[GB_INPUT_ACTION_START] ? active : idle, small * 0.35f);
        controls->AddRect(ImVec2(display.x * 0.57f, mid_y - small * 0.42f),
                          ImVec2(display.x * 0.57f + small * 1.8f, mid_y + small * 0.42f), edge, small * 0.35f);
        controls->AddText(ImVec2(display.x * 0.57f + small * 0.42f, mid_y - ImGui::GetTextLineHeight() * 0.5f), ink, "START");
        char fps_text[32];
        snprintf(fps_text, sizeof(fps_text), "%.0f FPS", ImGui::GetIO().Framerate);
        const ImVec2 fps_size = ImGui::CalcTextSize(fps_text);
        controls->AddRectFilled(ImVec2(12.0f, 12.0f), ImVec2(24.0f + fps_size.x, 20.0f + fps_size.y),
                                IM_COL32(0, 0, 0, 145), 6.0f);
        controls->AddText(ImVec2(18.0f, 16.0f), IM_COL32(130, 255, 160, 255), fps_text);
    }
#endif

    if (g_port_frame_valid &&
        g_port_frame.abi_version == GB_PORT_ABI_VERSION &&""",
    "foreground HUD insertion point",
)

# Translate each active finger into a virtual GB action. Finger positions are
# normalized by SDL, so the layout adapts to phone/tablet sizes and rotation.
replace_once(
    """        case SDL_CONTROLLERAXISMOTION: {
            uint8_t previous_dpad = g_joypad_dpad;""",
    """#if defined(__ANDROID__)
        case SDL_FINGERDOWN:
        case SDL_FINGERMOTION:
        case SDL_FINGERUP: {
            const uint8_t previous_dpad = g_joypad_dpad;
            const uint8_t previous_buttons = g_joypad_buttons;
            if (event->type == SDL_FINGERUP) {
                g_touch_fingers.erase(event->tfinger.fingerId);
            } else {
                const float x = event->tfinger.x;
                const float y = event->tfinger.y;
                int width = 0, height = 0;
                SDL_GetWindowSize(g_window, &width, &height);
                const float unit = (float)(height < width ? height : width);
                const float dx = x * width - unit * 0.18f;
                const float dy = y * height - (height - unit * 0.19f);
                const float dpad_radius = unit * 0.20f;
                bool assigned = false;
                if (dx * dx + dy * dy <= dpad_radius * dpad_radius) {
                    if (fabsf(dx) > fabsf(dy)) {
                        g_touch_fingers[event->tfinger.fingerId] =
                            dx < 0 ? GB_INPUT_ACTION_LEFT : GB_INPUT_ACTION_RIGHT;
                    } else {
                        g_touch_fingers[event->tfinger.fingerId] =
                            dy < 0 ? GB_INPUT_ACTION_UP : GB_INPUT_ACTION_DOWN;
                    }
                    assigned = true;
                }
                const float ax = x * width - (width - unit * 0.18f);
                const float ay = y * height - (height - unit * 0.23f);
                const float bx = x * width - (width - unit * 0.32f);
                const float by = y * height - (height - unit * 0.13f);
                const float button_radius = unit * 0.075f;
                if (!assigned && ax * ax + ay * ay <= button_radius * button_radius) {
                    g_touch_fingers[event->tfinger.fingerId] = GB_INPUT_ACTION_A;
                    assigned = true;
                }
                if (!assigned && bx * bx + by * by <= button_radius * button_radius) {
                    g_touch_fingers[event->tfinger.fingerId] = GB_INPUT_ACTION_B;
                    assigned = true;
                }
                const float sy = y * height - (height - unit * 0.055f);
                if (!assigned && fabsf(sy) <= unit * 0.055f &&
                    x > 0.40f && x < 0.54f) {
                    g_touch_fingers[event->tfinger.fingerId] = GB_INPUT_ACTION_SELECT;
                    assigned = true;
                }
                if (!assigned && fabsf(sy) <= unit * 0.055f &&
                    x > 0.55f && x < 0.69f) {
                    g_touch_fingers[event->tfinger.fingerId] = GB_INPUT_ACTION_START;
                    assigned = true;
                }
                if (!assigned) g_touch_fingers.erase(event->tfinger.fingerId);
            }
            memset(g_touch_action_pressed, 0, sizeof(g_touch_action_pressed));
            for (const auto& finger : g_touch_fingers) {
                g_touch_action_pressed[finger.second] = true;
            }
            update_effective_joypad_state();
            if (ctx && input_transition_creates_press(previous_dpad, previous_buttons,
                    g_joypad_dpad, g_joypad_buttons, dpad_selected, buttons_selected)) {
                request_joypad_interrupt(ctx);
            }
            return true;
        }
#endif

        case SDL_CONTROLLERAXISMOTION: {
            uint8_t previous_dpad = g_joypad_dpad;""",
    "SDL controller axis event anchor",
)

replace_once(
    """    g_manual_joypad_buttons = 0xFF;
    g_manual_joypad_dpad = 0xFF;
    g_script_joypad_buttons = 0xFF;""",
    """    g_manual_joypad_buttons = 0xFF;
    g_manual_joypad_dpad = 0xFF;
#if defined(__ANDROID__)
    g_touch_fingers.clear();
    memset(g_touch_action_pressed, 0, sizeof(g_touch_action_pressed));
#endif
    g_script_joypad_buttons = 0xFF;""",
    "runtime input reset anchor",
)

path.write_text(source)
print(f"Patched {path}: Android touch D-pad/A/B/Start/Select + FPS HUD")
