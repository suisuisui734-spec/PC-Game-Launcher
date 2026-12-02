# PC Game Launcher

Android ARM64 compatibility-engine foundation focused on MediaTek devices and Mali GPUs.

## Integrated source
- Android launcher, JNI bridge and MediaTek/OpenGL ES/Vulkan probe.
- Graphics backend selection rules for DXVK, VKD3D-Proton and WineD3D.
- Private app storage layout for Linux rootfs, PRoot, runtimes, prefixes, games, cache and logs.
- Android Storage Access Framework for selecting game and runtime archives.
- Runtime chain preflight and experimental PRoot → Box64 → Wine process bridge.
- Local ZIP payload importer with SHA-256 verification, staging, path checks, extraction limits and rollback-oriented directory replacement.
- Native deployment manifest/path validation and GitHub Actions build/test workflow.

## Runtime status
The payload importer is an initial controlled-import feature, not a complete Linux runtime installer. It supports ZIP only. Common Linux runtime releases are often tar.xz or tar.zst, and ZIP does not preserve Unix symlinks, ownership or exact permissions. Do not use it to install an arbitrary full Linux rootfs and expect it to run.

No official PRoot, Linux rootfs, Box64, Wine 11, DXVK or VKD3D-Proton payload is bundled. The app does not yet initialize a real Wine prefix or prove that a game launches. The process bridge and APK have not been verified on a physical MediaTek/Mali device.

For component IDs, install paths, checksum requirements and limitations, see [Runtime payload installer](docs/RUNTIME_PAYLOAD_INSTALLER.md). Only use SHA-256 values obtained from a trusted upstream release channel; the example manifest contains placeholders and is not installable metadata.

Turnip is Adreno-specific and must not be treated as a Mali driver. Vulkan availability alone does not guarantee DXVK/VKD3D compatibility.

## Build
Requires Android Studio, Android SDK 35, NDK 27.2.12479018 and CMake 3.22.1.

Host native tests:
```sh
cmake -S native -B build
cmake --build build
ctest --test-dir build --output-on-failure
```
