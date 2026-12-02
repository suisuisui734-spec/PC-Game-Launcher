# PC Game Launcher

Android ARM64 launcher and native compatibility-engine foundation focused on MediaTek devices and Mali GPUs.

## Status
This is an engineering foundation, not yet a working Windows-game emulator. Wine, Box64/Box86, DXVK, VKD3D-Proton, and Mali driver binaries are not bundled. Wine-prefix management and Windows process launching are not implemented. No APK build or physical-device test is claimed.

## Structure
- `app/`: Android Kotlin launcher and JNI bridge.
- `native/`: C++ device inspection, launch planning, payload manifest validation, and host tests.

## Build
Requires Android Studio, Android SDK 35, NDK 27.2.12479018, and CMake 3.22.1. Open the repository in Android Studio and build the `app` module.

Host native tests: `cmake -S native -B build && cmake --build build && ctest --test-dir build --output-on-failure`.

## MediaTek/Mali policy
Inspect actual hardware and capabilities at runtime. Do not assume all MediaTek devices share the same GPU or Vulkan support. Turnip is Adreno-specific and must not be treated as a Mali driver.
