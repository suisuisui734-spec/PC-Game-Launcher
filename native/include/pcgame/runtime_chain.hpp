#pragma once
#include <string>
#include <vector>
namespace pcgame {
struct RuntimePaths {
 std::string app_root, rootfs, proot, box64_guest, wine_guest;
 std::string prefix_guest, executable_guest, working_directory_guest;
 std::string host_working_directory;
};
struct RuntimePreflight { bool ready=false; std::vector<std::string> missing; std::string summary; };
RuntimePreflight inspect_runtime_chain(const RuntimePaths&);
std::vector<std::string> build_runtime_argv(const RuntimePaths&);
}
