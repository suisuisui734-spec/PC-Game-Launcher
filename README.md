# PC Game Launcher

Android ARM64 launcher and native compatibility-engine foundation focused on MediaTek devices and Mali GPUs.

## Integrated modules

- Android Kotlin launcher and JNI bridge.
- MediaTek/platform identification and OpenGL ES/Vulkan hardware probing.
- API-aware graphics selection: DXVK for D3D9/10/11 when Vulkan and DXVK are present; VKD3D-Proton for D3D12 when Vulkan and VKD3D-Proton are present; WineD3D fallback where available.
- Runtime payload inventory for Wine, Box64, DXVK, and VKD3D-Proton.
- Native deployment-manifest validation and path safety checks.
- Host-side native unit tests.

## Runtime status and limitations

The app can inspect device capabilities and check expected runtime component paths in its private storage. This is not yet a working Windows-game emulator. Runtime payload download/installation, cryptographic payload verification, Wine-prefix lifecycle, Box64 process execution, Windows executable launching, and game controller/input integration are not implemented. No runtime binaries are bundled. A READY inventory result only confirms that the expected path exists; it does not certify that a binary is functional.

Turnip is Adreno-specific and must not be treated as a Mali driver. Vulkan availability alone does not guarantee DXVK/VKD3D compatibility.

## Build

Requires Android Studio, Android SDK 35, NDK 27.2.12479018, and CMake 3.22.1. Open the repository in Android Studio and build the `app` module.

Host native tests:

```sh
cmake -S native -B build
cmake --build build
ctest --test-dir build --output-on-failure
```
