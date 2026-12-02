#pragma once
#include <string>

namespace pcgame {
enum class GraphicsApi { Direct3D9, Direct3D10, Direct3D11, Direct3D12, OpenGL, Unknown };
struct GraphicsCapabilities {
    bool vulkan_available = false;
    bool dxvk_payload_available = false;
    bool vkd3d_payload_available = false;
    bool wined3d_available = true;
};
struct GraphicsSelection {
    bool supported = false;
    std::string backend;
    std::string reason;
};
GraphicsSelection select_graphics_backend(GraphicsApi api, const GraphicsCapabilities& caps);
}
