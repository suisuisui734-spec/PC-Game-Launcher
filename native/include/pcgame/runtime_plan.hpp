#pragma once
#include <string>
namespace pcgame {
struct RuntimeConfig { std::string wine_binary,prefix_path,executable_path; bool box64_available=false,dxvk_available=false,vkd3d_available=false; };
struct LaunchPlan { bool ready=false; std::string cpu_backend,graphics_backend,reason; };
LaunchPlan make_launch_plan(const RuntimeConfig&);
}
