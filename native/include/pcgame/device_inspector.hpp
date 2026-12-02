#pragma once
#include <string>

namespace pcgame {
struct DeviceReport {
    int android_api = 0;
    std::string abi = "unknown";
    std::string gpu_name = "unavailable";
    std::string gl_vendor = "unavailable";
    std::string gl_version = "unavailable";
    std::string vulkan_device = "unavailable";
    std::string vulkan_api_version = "unavailable";
    bool vulkan_available = false;
    bool mediatek_detected = false;
};

DeviceReport inspect_android_device();
}
