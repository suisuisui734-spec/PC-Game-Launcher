#pragma once
#include <string>
#include "pcgame/graphics_selector.hpp"

namespace pcgame {
struct RuntimeConfig {
    std::string wine_binary, prefix_path, executable_path;
    bool box64_available = false;
    bool dxvk_available = false;
    bool vkd3d_available = false;
    bool vulkan_available = false;
    GraphicsApi graphics_api = GraphicsApi::Direct3D11;
    bool wined3d_available = true;
};
struct LaunchPlan {
    bool ready = false;
    std::string cpu_backend, graphics_backend, reason;
};
LaunchPlan make_launch_plan(const RuntimeConfig&);
}
