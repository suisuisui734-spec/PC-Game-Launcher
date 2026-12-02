#include <jni.h>
#include <string>
#include <sys/stat.h>
#include <deque>
#include <mutex>
#include <chrono>
#include <algorithm>
#include "pcgame/device_inspector.hpp"
#include "pcgame/graphics_selector.hpp"
#include "pcgame/runtime_chain.hpp"
namespace {
bool exists(const std::string& path) { struct stat st{}; return stat(path.c_str(),&st)==0; }
std::string state(bool value) { return value ? "PATH FOUND (not validated)" : "NOT INSTALLED"; }
struct InputEvent { int type; int code; float value; float x; float y; long long timestamp_ns; };
std::mutex input_mutex;
std::deque<InputEvent> input_queue;
unsigned long long input_accepted = 0;
unsigned long long input_dropped = 0;
constexpr size_t kInputQueueLimit = 512;
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_pcgame_launcher_MainActivity_nativeDeviceReport(JNIEnv* env,jobject) {
 const auto r=pcgame::inspect_android_device();
 const std::string s="Android API: "+std::to_string(r.android_api)+"\nABI: "+r.abi+
  "\nGPU: "+r.gpu_name+"\nOpenGL vendor: "+r.gl_vendor+"\nOpenGL version: "+r.gl_version+
  "\nMediaTek: "+(r.mediatek_detected?"detected":"not confirmed")+
  "\nVulkan: "+(r.vulkan_available?"available":"not detected")+
  "\nVulkan device: "+r.vulkan_device+"\nVulkan API: "+r.vulkan_api_version+
  "\nVulkan vendor ID: "+r.vulkan_vendor+"\nVulkan driver version: "+r.vulkan_driver+
  "\nVK_KHR_swapchain: "+(r.vulkan_swapchain?"yes":"no")+
  "\nTimeline semaphore: "+(r.vulkan_timeline_semaphore?"yes":"no")+
  "\nDynamic rendering: "+(r.vulkan_dynamic_rendering?"yes":"no")+
  "\nRelevant extensions: "+r.vulkan_extensions+
  "\nARM Mali vendor ID: "+(r.vulkan_vendor=="0x13b5"?"detected":"not identified");
 return env->NewStringUTF(s.c_str());
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_pcgame_launcher_MainActivity_nativeRuntimeReport(JNIEnv* env,jobject,jstring rootPath) {
 const char* raw=env->GetStringUTFChars(rootPath,nullptr);
 const std::string root=raw?raw:""; if(raw) env->ReleaseStringUTFChars(rootPath,raw);
 const bool proot=exists(root+"/bin/proot");
 const bool wine=exists(root+"/rootfs/opt/wine/bin/wine");
 const bool box64=exists(root+"/rootfs/usr/bin/box64");
 const bool dxvk=exists(root+"/runtimes/dxvk/x64/d3d11.dll")&&exists(root+"/runtimes/dxvk/x64/dxgi.dll");
 const bool wined3d=exists(root+"/runtimes/wined3d/opengl32.dll")||exists(root+"/rootfs/opt/wine/lib/wine/opengl32.dll");
 const bool vkd3d=exists(root+"/runtimes/vkd3d-proton/x64/d3d12.dll");
 const auto device=pcgame::inspect_android_device();
 const pcgame::GraphicsCapabilities caps{device.vulkan_available,dxvk,vkd3d,wined3d};
 const auto d3d11=pcgame::select_graphics_backend(pcgame::GraphicsApi::Direct3D11,caps);
 const std::string s="Runtime payload inventory\nPRoot: "+state(proot)+
  "\nWine 11: "+state(wine)+"\nBox64: "+state(box64)+"\nDXVK: "+state(dxvk)+
  "\nVKD3D-Proton: "+state(vkd3d)+"\nD3D11 backend: "+d3d11.backend+
  "\nSelection: "+d3d11.reason+
  "\nD3D9: "+pcgame::select_graphics_backend(pcgame::GraphicsApi::Direct3D9,caps).backend+
  "\nD3D10: "+pcgame::select_graphics_backend(pcgame::GraphicsApi::Direct3D10,caps).backend+
  "\nD3D12: "+pcgame::select_graphics_backend(pcgame::GraphicsApi::Direct3D12,caps).backend+
  "\nWineD3D: "+state(wined3d)+
  "\nFile presence does not prove integrity, ABI or successful execution.";
 return env->NewStringUTF(s.c_str());
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_pcgame_launcher_MainActivity_nativeRuntimeChainReport(JNIEnv* env,jobject,jstring appRootPath) {
 const char* raw=env->GetStringUTFChars(appRootPath,nullptr);
 const std::string root=raw?raw:""; if(raw) env->ReleaseStringUTFChars(appRootPath,raw);
 pcgame::RuntimePaths p;
 p.app_root=root; p.rootfs=root+"/rootfs"; p.proot=root+"/bin/proot";
 p.box64_guest="/usr/bin/box64"; p.wine_guest="/opt/wine/bin/wine";
 p.prefix_guest="/pcgame/prefixes/default"; p.executable_guest="/pcgame/games/game.exe";
 p.working_directory_guest="/pcgame/games"; p.host_working_directory=root+"/games";
 const auto result=pcgame::inspect_runtime_chain(p);
 std::string s="Android → PRoot → Linux rootfs → Box64 → Wine 11 → Game\n"+result.summary;
 s+="\n\nPRoot: "+p.proot+"\nRootfs: "+p.rootfs+
  "\nBox64: "+p.rootfs+p.box64_guest+"\nWine: "+p.rootfs+p.wine_guest+
  "\nPrefix: "+root+"/prefixes/default\nGame: "+root+"/games/game.exe";
 s+="\n\nPreflight only; this button does not start a game.";
 return env->NewStringUTF(s.c_str());
}
extern "C" JNIEXPORT void JNICALL
Java_com_pcgame_launcher_MainActivity_nativeSubmitInput(JNIEnv*,jobject,jint type,jint code,jfloat value,jfloat x,jfloat y) {
 const auto now=std::chrono::steady_clock::now().time_since_epoch();
 const auto ns=std::chrono::duration_cast<std::chrono::nanoseconds>(now).count();
 std::lock_guard<std::mutex> lock(input_mutex);
 if(input_queue.size()>=kInputQueueLimit) { input_queue.pop_front(); ++input_dropped; }
 input_queue.push_back({type,code,value,x,y,static_cast<long long>(ns)});
 ++input_accepted;
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_pcgame_launcher_MainActivity_nativeInputReport(JNIEnv* env,jobject) {
 std::lock_guard<std::mutex> lock(input_mutex);
 const std::string s="Android input bridge\nQueued events: "+std::to_string(input_queue.size())+
  "\nAccepted events: "+std::to_string(input_accepted)+
  "\nDropped oldest events: "+std::to_string(input_dropped)+
  "\nQueue limit: "+std::to_string(kInputQueueLimit)+
  "\nTimestamp: monotonic nanoseconds"+
  "\nStatus: host queue only; not yet connected to Wine/SDL/X11.";
 return env->NewStringUTF(s.c_str());
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_pcgame_launcher_MainActivity_nativeDrainInput(JNIEnv* env,jobject,jint maximum) {
 std::lock_guard<std::mutex> lock(input_mutex);
 const int count=std::max(0,std::min(maximum,static_cast<int>(input_queue.size())));
 std::string result;
 for(int i=0;i<count;++i) {
  const auto e=input_queue.front(); input_queue.pop_front();
  result+=std::to_string(e.type)+"\t"+std::to_string(e.code)+"\t"+
   std::to_string(e.value)+"\t"+std::to_string(e.x)+"\t"+
   std::to_string(e.y)+"\t"+std::to_string(e.timestamp_ns)+"\n";
 }
 return env->NewStringUTF(result.c_str());
}
