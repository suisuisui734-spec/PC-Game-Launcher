#include "pcgame/device_inspector.hpp"

#if defined(__ANDROID__)
#include <sys/system_properties.h>
#include <EGL/egl.h>
#include <GLES2/gl2.h>
#include <vulkan/vulkan.h>
#endif

#include <algorithm>
#include <cctype>
#include <string>

namespace pcgame {
namespace {
std::string lower(std::string value) {
    std::transform(value.begin(), value.end(), value.begin(),
        [](unsigned char c) { return static_cast<char>(std::tolower(c)); });
    return value;
}
}

DeviceReport inspect_android_device() {
    DeviceReport report;
#if defined(__ANDROID__)
    char value[PROP_VALUE_MAX] = {};
    if (__system_property_get("ro.build.version.sdk", value) > 0) {
        try { report.android_api = std::stoi(value); } catch (...) {}
    }
    if (__system_property_get("ro.product.cpu.abi", value) > 0) {
        report.abi = value;
    }

    __system_property_get("ro.hardware", value);
    const std::string hardware = lower(value);
    report.mediatek_detected = hardware.find("mediatek") != std::string::npos ||
                               hardware.rfind("mt", 0) == 0;

    __system_property_get("ro.board.platform", value);
    const std::string platform = lower(value);
    report.mediatek_detected = report.mediatek_detected ||
                               platform.rfind("mt", 0) == 0;

    // EGL can expose the actual GLES renderer/vendor without creating a window.
    EGLDisplay display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    EGLint major = 0, minor = 0;
    if (display != EGL_NO_DISPLAY && eglInitialize(display, &major, &minor) == EGL_TRUE) {
        const auto* vendor = reinterpret_cast<const char*>(glGetString(GL_VENDOR));
        const auto* renderer = reinterpret_cast<const char*>(glGetString(GL_RENDERER));
        const auto* version = reinterpret_cast<const char*>(glGetString(GL_VERSION));
        if (vendor && *vendor) report.gl_vendor = vendor;
        if (renderer && *renderer) report.gpu_name = renderer;
        if (version && *version) report.gl_version = version;
        eglTerminate(display);
    }

    // Query Vulkan through the NDK loader. This confirms loader/device enumeration,
    // not compatibility with any particular Direct3D translation layer.
    VkApplicationInfo appInfo{};
    appInfo.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    appInfo.pApplicationName = "PC Game Launcher";
    appInfo.applicationVersion = 1;
    appInfo.pEngineName = "PC Game Hardware Probe";
    appInfo.engineVersion = 1;
    appInfo.apiVersion = VK_API_VERSION_1_0;

    VkInstanceCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    createInfo.pApplicationInfo = &appInfo;

    VkInstance instance = VK_NULL_HANDLE;
    if (vkCreateInstance(&createInfo, nullptr, &instance) == VK_SUCCESS) {
        uint32_t count = 0;
        if (vkEnumeratePhysicalDevices(instance, &count, nullptr) == VK_SUCCESS && count > 0) {
            VkPhysicalDevice physicalDevice = VK_NULL_HANDLE;
            if (vkEnumeratePhysicalDevices(instance, &count, &physicalDevice) == VK_SUCCESS) {
                VkPhysicalDeviceProperties properties{};
                vkGetPhysicalDeviceProperties(physicalDevice, &properties);
                report.vulkan_available = true;
                report.vulkan_device = properties.deviceName;
                report.vulkan_api_version =
                    std::to_string(VK_VERSION_MAJOR(properties.apiVersion)) + "." +
                    std::to_string(VK_VERSION_MINOR(properties.apiVersion)) + "." +
                    std::to_string(VK_VERSION_PATCH(properties.apiVersion));
                if (report.gpu_name == "unavailable") report.gpu_name = properties.deviceName;
            }
        }
        vkDestroyInstance(instance, nullptr);
    }
#endif
    return report;
}
