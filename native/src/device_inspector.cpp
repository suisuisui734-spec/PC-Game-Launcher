#include "pcgame/device_inspector.hpp"
#if defined(__ANDROID__)
#include <sys/system_properties.h>
#endif
#include <algorithm>
#include <cctype>
namespace pcgame {
DeviceReport inspect_android_device() {
 DeviceReport r;
#if defined(__ANDROID__)
 char value[PROP_VALUE_MAX]={};
 if (__system_property_get("ro.build.version.sdk",value)>0) r.android_api=std::stoi(value);
 if (__system_property_get("ro.product.cpu.abi",value)>0) r.abi=value;
 __system_property_get("ro.hardware",value);
 std::string hw=value;
 std::transform(hw.begin(),hw.end(),hw.begin(),[](unsigned char c){return static_cast<char>(std::tolower(c));});
 r.mediatek_detected=hw.find("mediatek")!=std::string::npos || hw.rfind("mt",0)==0;
 __system_property_get("ro.board.platform",value);
 std::string platform=value;
 std::transform(platform.begin(),platform.end(),platform.begin(),[](unsigned char c){return static_cast<char>(std::tolower(c));});
 r.mediatek_detected = r.mediatek_detected || platform.rfind("mt",0)==0;
#endif
 return r;
}
}
