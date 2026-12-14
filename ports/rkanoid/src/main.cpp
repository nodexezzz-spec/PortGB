#include "game_entry.h"

namespace {
void configure(gbarecomp::RunOptions& options, bool mobile) {
    options.direct_audio = true;
    options.launcher_game_config = GBARECOMP_DEFAULT_GAME_CONFIG;
    options.ui_touch_friendly = mobile;
}

int prepare_arguments(std::vector<std::string>&, gbarecomp::RunOptions&, bool) {
    return -1;
}
} // namespace

namespace gbarecomp {
GameEntry game_entry() {
    return {configure, prepare_arguments};
}
} // namespace gbarecomp
