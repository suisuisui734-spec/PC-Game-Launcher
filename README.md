# PC Game Launcher

Android ARM64 compatibility-engine foundation focused on MediaTek devices and Mali GPUs.

## Integrated source
- Android launcher, JNI bridge and MediaTek/OpenGL ES/Vulkan probe.
- Graphics backend selection rules for DXVK, VKD3D-Proton and WineD3D.
- Private app storage layout for Linux rootfs, PRoot, runtimes, prefixes, games, cache and logs.
- Persistent game document selection through Android Storage Access Framework.
- Runtime chain preflight and experimental PRoot → Box64 → Wine process bridge.
- Native deployment manifest/path validation and GitHub Actions build/test workflow.

## Runtime status
The runtime chain source is scaffolded but is not yet a working emulator. No PRoot, Linux rootfs, Box64, Wine 11, DXVK or VKD3D-Proton binaries are bundled. The app can diagnose expected runtime paths but does not yet launch a Windows game. The process bridge has not been tested on a physical device.

A real integration still needs authentic pinned runtime payloads, checksum/signature verification, safe archive extraction, valid Wine prefix initialization, game-folder import, process monitoring, Android rendering/audio/input integration, and Mali-specific compatibility testing. Placeholder manifest hashes are not valid release metadata.

Turnip is Adreno-specific and must not be treated as a Mali driver. Vulkan availability alone does not guarantee DXVK/VKD3D compatibility.

## Build
Requires Android Studio, Android SDK 35, NDK 27.2.12479018 and CMake 3.22.1.

Host native tests:
```sh
cmake -S native -B build
cmake --build build
ctest --test-dir build --output-on-failure
```
