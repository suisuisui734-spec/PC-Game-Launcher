#include "pcgame/device_inspector.hpp"

#if defined(__ANDROID__)
#include <sys/system_properties.h>
#include <EGL/egl.h>
#include <GLES2/gl2.h>
#include <vulkan/vulkan.h>
#endif

#include <algorithm>\n#include <cstdio>\n#include <vector>
#include <cctype>
#include <string>

namespace pcgame {
namespace {
std::string lower(std::string value) {
    std::transform(value.begin(), value.end(), value.begin(),
        [](unsigned char c) { return static_cast<char>(std::tolower(c)); });
    return value;
}

#if defined(__ANDROID__)
void probe_gles(DeviceReport& report) {
    EGLDisplay display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    EGLint major = 0, minor = 0;
    if (display == EGL_NO_DISPLAY || eglInitialize(display, &major, &minor) != EGL_TRUE) return;

    const EGLint configAttributes[] = {
        EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
        EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8,
        EGL_NONE
    };
    EGLConfig config = nullptr;
    EGLint configCount = 0;
    const bool hasConfig = eglChooseConfig(display, configAttributes, &config, 1, &configCount) == EGL_TRUE &&
                           configCount > 0;
    EGLSurface surface = EGL_NO_SURFACE;
    EGLContext context = EGL_NO_CONTEXT;
    if (hasConfig) {
        const EGLint surfaceAttributes[] = {EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE};
        surface = eglCreatePbufferSurface(display, config, surfaceAttributes);
        const EGLint contextAttributes[] = {EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE};
        if (surface != EGL_NO_SURFACE) context = eglCreateContext(display, config, EGL_NO_CONTEXT, contextAttributes);
    }
    if (surface != EGL_NO_SURFACE && context != EGL_NO_CONTEXT &&
        eglMakeCurrent(display, surface, surface, context) == EGL_TRUE) {
        const auto* vendor = reinterpret_cast<const char*>(glGetString(GL_VENDOR));
        const auto* renderer = reinterpret_cast<const char*>(glGetString(GL_RENDERER));
        const auto* version = reinterpret_cast<const char*>(glGetString(GL_VERSION));
        if (vendor && *vendor) report.gl_vendor = vendor;
        if (renderer && *renderer) report.gpu_name = renderer;
        if (version && *version) report.gl_version = version;
    }
    eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context);
    if (surface != EGL_NO_SURFACE) eglDestroySurface(display, surface);
    eglTerminate(display);
}

void probe_vulkan(DeviceReport& report) {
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
    if (vkCreateInstance(&createInfo, nullptr, &instance) != VK_SUCCESS) return;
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
            report.vulkan_driver = std::to_string(properties.driverVersion);
            report.vulkan_vendor = "0x";
            char vendorHex[16] = {};
            std::snprintf(vendorHex, sizeof(vendorHex), "%04x", properties.vendorID);
            report.vulkan_vendor += vendorHex;

            uint32_t extensionCount = 0;
            if (vkEnumerateDeviceExtensionProperties(physicalDevice, nullptr, &extensionCount, nullptr) == VK_SUCCESS) {
                std::vector<VkExtensionProperties> extensions(extensionCount);
                if (vkEnumerateDeviceExtensionProperties(physicalDevice, nullptr, &extensionCount, extensions.data()) == VK_SUCCESS) {
                    bool timeline = false;
                    bool dynamicRendering = false;
                    std::string names;
                    for (const auto& ext : extensions) {
                        const std::string name(ext.extensionName);
                        if (name == VK_KHR_SWAPCHAIN_EXTENSION_NAME) report.vulkan_swapchain = true;
                        if (name == "VK_KHR_timeline_semaphore") timeline = true;
                        if (name == "VK_KHR_dynamic_rendering") dynamicRendering = true;
                        if (name == "VK_KHR_get_physical_device_properties2" ||
                            name == VK_KHR_SWAPCHAIN_EXTENSION_NAME ||
                            name == "VK_KHR_timeline_semaphore" ||
                            name == "VK_KHR_dynamic_rendering" ||
                            name == "VK_KHR_maintenance1" ||
                            name == "VK_KHR_maintenance2" ||
                            name == "VK_KHR_maintenance3") {
                            if (!names.empty()) names += ", ";
                            names += name;
                        }
                    }
                    report.vulkan_timeline_semaphore = timeline;
                    report.vulkan_dynamic_rendering = dynamicRendering;
                    report.vulkan_extensions = names.empty() ? "no relevant extensions reported" : names;
                }
            }
            if (report.gpu_name == "unavailable") report.gpu_name = properties.deviceName;
        }
    }
    vkDestroyInstance(instance, nullptr);
}
#endif
}

DeviceReport inspect_android_device() {
    DeviceReport report;
#if defined(__ANDROID__)
    char value[PROP_VALUE_MAX] = {};
    if (__system_property_get("ro.build.version.sdk", value) > 0) {
        try { report.android_api = std::stoi(value); } catch (...) {}
    }
    if (__system_property_get("ro.product.cpu.abi", value) > 0) report.abi = value;

    __system_property_get("ro.hardware", value);
    const std::string hardware = lower(value);
    report.mediatek_detected = hardware.find("mediatek") != std::string::npos ||
                               hardware.rfind("mt", 0) == 0;
    __system_property_get("ro.board.platform", value);
    const std::string platform = lower(value);
    report.mediatek_detected = report.mediatek_detected || platform.rfind("mt", 0) == 0;

    probe_gles(report);
    probe_vulkan(report);
#endif
    return report;
}
}
