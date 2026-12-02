#include "pcgame/runtime_plan.hpp"
namespace pcgame {
LaunchPlan make_launch_plan(const RuntimeConfig& c) {
 LaunchPlan p;
 if(c.wine_binary.empty()||c.prefix_path.empty()||c.executable_path.empty()){p.reason="Wine, prefix, and executable paths are required.";return p;}
 if(!c.box64_available){p.reason="Box64 is unavailable; x86_64 execution cannot start.";return p;}
 p.cpu_backend="Box64";
 p.graphics_backend=c.dxvk_available?"DXVK":(c.vkd3d_available?"VKD3D-Proton":"WineD3D");
 p.reason="Configuration checks passed; process launch is not implemented.";
 return p;
}
}
