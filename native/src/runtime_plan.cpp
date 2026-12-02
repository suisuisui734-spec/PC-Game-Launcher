#include "pcgame/runtime_plan.hpp"

namespace pcgame {
LaunchPlan make_launch_plan(const RuntimeConfig& c) {
    LaunchPlan p;
    if (c.wine_binary.empty() || c.prefix_path.empty() || c.executable_path.empty()) {
        p.reason = "Wine, prefix, and executable paths are required.";
        return p;
    }
    if (!c.box64_available) {
        p.reason = "Box64 is unavailable; x86_64 execution cannot start.";
        return p;
    }
    const GraphicsCapabilities graphics{
        c.vulkan_available, c.dxvk_available, c.vkd3d_available, c.wined3d_available
    };
    const auto selected = select_graphics_backend(c.graphics_api, graphics);
    if (!selected.supported) {
        p.reason = selected.reason;
        return p;
    }
    p.cpu_backend = "Box64";
    p.graphics_backend = selected.backend;
    p.reason = selected.reason + " Process launch is not implemented.";
    return p;
}
}
