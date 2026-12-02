#include "pcgame/deployment.hpp"
#include "pcgame/graphics_selector.hpp"
#include "pcgame/runtime_plan.hpp"
#include "pcgame/runtime_chain.hpp"
#include <cassert>
int main() {
 assert(pcgame::safe_relative_path("bin/wine"));
 assert(!pcgame::safe_relative_path("../escape"));
 assert(!pcgame::safe_relative_path("bin\\wine"));
 assert(!pcgame::safe_relative_path("/absolute/path"));
 pcgame::PayloadManifest manifest{"wine","11","arm64-v8a","bin/wine",
  "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"};
 assert(pcgame::validate_manifest(manifest,"arm64-v8a"));
 assert(!pcgame::validate_manifest(manifest,"x86_64"));
 pcgame::RuntimeConfig missing; assert(!pcgame::make_launch_plan(missing).ready);
 pcgame::GraphicsCapabilities caps;
 auto fallback=pcgame::select_graphics_backend(pcgame::GraphicsApi::Direct3D11,caps);
 assert(!fallback.supported);
 caps.vulkan_available=true; caps.dxvk_payload_available=true;
 auto dxvk=pcgame::select_graphics_backend(pcgame::GraphicsApi::Direct3D11,caps);
 assert(dxvk.supported && dxvk.backend=="DXVK");
 auto d3d12_missing=pcgame::select_graphics_backend(pcgame::GraphicsApi::Direct3D12,caps);
 assert(!d3d12_missing.supported);
 caps.vkd3d_payload_available=true;
 auto vkd3d=pcgame::select_graphics_backend(pcgame::GraphicsApi::Direct3D12,caps);
 assert(vkd3d.supported && vkd3d.backend=="VKD3D-Proton");
 pcgame::RuntimeConfig ready;
 ready.wine_binary="bin/wine"; ready.prefix_path="prefix"; ready.executable_path="game.exe";
 ready.box64_available=true; ready.vulkan_available=true; ready.dxvk_available=true;
 auto plan=pcgame::make_launch_plan(ready);
 assert(plan.ready && plan.graphics_backend=="DXVK");
 pcgame::RuntimePaths chain;
 auto preflight=pcgame::inspect_runtime_chain(chain);
 assert(!preflight.ready && preflight.missing.size()>=7);
 chain.proot="/app/bin/proot"; chain.rootfs="/app/rootfs";
 chain.box64_guest="/usr/bin/box64"; chain.wine_guest="/opt/wine/bin/wine";
 chain.prefix_guest="/pcgame/prefixes/default";
 chain.executable_guest="/pcgame/games/game.exe";
 chain.working_directory_guest="/pcgame/games";
 auto argv=pcgame::build_runtime_argv(chain);
 assert(argv.size()==17 && argv[0]=="/app/bin/proot");
 assert(argv[1]=="-r" && argv[2]=="/app/rootfs");
 assert(argv[argv.size()-3]==chain.box64_guest);
 assert(argv[argv.size()-2]==chain.wine_guest && argv.back()==chain.executable_guest);
}
