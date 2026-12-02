#include <jni.h>
#include <string>
#include <sys/stat.h>
#include "pcgame/device_inspector.hpp"
#include "pcgame/graphics_selector.hpp"

namespace {
bool exists(const std::string& path) {
    struct stat info{};
    return stat(path.c_str(), &info) == 0;
}
std::string state(bool value) { return value ? "PATH FOUND (not validated)" : "NOT INSTALLED"; }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_pcgame_launcher_MainActivity_nativeDeviceReport(JNIEnv* env, jobject) {
    const auto r = pcgame::inspect_android_device();
    const std::string s =
        "Android API: " + std::to_string(r.android_api) +
        "\nABI: " + r.abi +
        "\nGPU: " + r.gpu_name +
        "\nOpenGL vendor: " + r.gl_vendor +
        "\nOpenGL version: " + r.gl_version +
        "\nMediaTek: " + (r.mediatek_detected ? "detected" : "not confirmed") +
        "\nVulkan: " + (r.vulkan_available ? "available" : "not detected") +
        "\nVulkan device: " + r.vulkan_device +
        "\nVulkan API: " + r.vulkan_api_version;
    return env->NewStringUTF(s.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_pcgame_launcher_MainActivity_nativeRuntimeReport(JNIEnv* env, jobject, jstring rootPath) {
    const char* raw = env->GetStringUTFChars(rootPath, nullptr);
    const std::string root = raw ? raw : "";
    if (raw) env->ReleaseStringUTFChars(rootPath, raw);

    const bool wine = exists(root + "/wine/bin/wine");
    const bool box64 = exists(root + "/box64/bin/box64");
    const bool dxvk = exists(root + "/dxvk/x64/d3d11.dll") &&
                      exists(root + "/dxvk/x64/dxgi.dll");
    const bool vkd3d = exists(root + "/vkd3d-proton/x64/d3d12.dll");
    const auto device = pcgame::inspect_android_device();
    const pcgame::GraphicsCapabilities caps{
        device.vulkan_available, dxvk, vkd3d, false
    };
    const auto d3d11 = pcgame::select_graphics_backend(pcgame::GraphicsApi::Direct3D11, caps);

    const std::string s =
        "Runtime payload inventory\n"
        "Wine: " + state(wine) +
        "\nBox64: " + state(box64) +
        "\nDXVK D3D11/DXGI: " + state(dxvk) +
        "\nVKD3D-Proton D3D12: " + state(vkd3d) +
        "\n\nD3D11 backend: " + d3d11.backend +
        "\nSelection: " + d3d11.reason +
        "\n\nInventory only. File presence does not validate binary integrity, ABI, dependencies, or execution.";
    return env->NewStringUTF(s.c_str());
}
