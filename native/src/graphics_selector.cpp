#include "pcgame/graphics_selector.hpp"

namespace pcgame {
GraphicsSelection select_graphics_backend(GraphicsApi api, const GraphicsCapabilities& caps) {
    const bool dxvk_api = api == GraphicsApi::Direct3D9 ||
                          api == GraphicsApi::Direct3D10 ||
                          api == GraphicsApi::Direct3D11;
    if (api == GraphicsApi::Direct3D12) {
        if (!caps.vulkan_available) {
            return {false, "none", "D3D12 needs Vulkan; Vulkan was not detected."};
        }
        if (!caps.vkd3d_payload_available) {
            return {false, "none", "D3D12 needs the VKD3D-Proton component; it is not installed."};
        }
        return {true, "VKD3D-Proton", "D3D12 route selected; device feature compatibility still needs runtime validation."};
    }
    if (dxvk_api && caps.vulkan_available && caps.dxvk_payload_available) {
        return {true, "DXVK", "Vulkan and DXVK payload are present; per-game compatibility is not guaranteed."};
    }
    if (caps.wined3d_available) {
        return {true, "WineD3D", "Fallback selected; this may use OpenGL and can be slower or less compatible."};
    }
    if (dxvk_api && !caps.vulkan_available) {
        return {false, "none", "No Vulkan device detected and WineD3D is unavailable."};
    }
    return {false, "none", "No compatible graphics backend is installed for this API."};
}
}
