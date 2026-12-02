#pragma once
#include <string>
namespace pcgame {
struct DeviceReport {
 int android_api=0;
 std::string abi="unknown";
 std::string gpu_name="not probed";
 bool vulkan_available=false;
 bool mediatek_detected=false;
};
DeviceReport inspect_android_device();
}
