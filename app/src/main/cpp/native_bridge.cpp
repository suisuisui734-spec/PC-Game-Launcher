#include <jni.h>
#include <string>
#include "pcgame/device_inspector.hpp"

extern "C" JNIEXPORT jstring JNICALL
Java_com_pcgame_launcher_MainActivity_nativeDeviceReport(JNIEnv* env, jobject) {
    const auto r = pcgame::inspect_android_device();
    std::string s =
        "Android API: " + std::to_string(r.android_api) +
        "\nABI: " + r.abi +
        "\nGPU: " + r.gpu_name +
        "\nOpenGL vendor: " + r.gl_vendor +
        "\nOpenGL version: " + r.gl_version +
        "\nMediaTek: " + (r.mediatek_detected ? "detected" : "not confirmed") +
        "\nVulkan: " + (r.vulkan_available ? "available" : "not detected") +
        "\nVulkan device: " + r.vulkan_device +
        "\nVulkan API: " + r.vulkan_api_version +
        "\n\nProbe status: runtime hardware query. Windows game execution is not implemented.";
    return env->NewStringUTF(s.c_str());
}
