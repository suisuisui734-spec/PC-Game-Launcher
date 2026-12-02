# PC Game Launcher

Android ARM64 compatibility-engine project focused on MediaTek devices and Mali GPUs.

## Integrated source modules
- Android launcher, JNI bridge and device/GPU capability probe.
- Graphics backend selection for DXVK, VKD3D-Proton and WineD3D fallback.
- App-private runtime/prefix/game/cache/log/staging directory layout.
- Persistent game-file selection using Android Storage Access Framework.
- Prefix directory skeleton (not a Wine-initialized prefix).
- Runtime component manifest example and native deployment path validation.
- GitHub Actions workflow for native tests and Android debug APK build.

## Important status
This repository is still an engineering foundation, not a functional Windows PC game emulator. The app can inspect hardware, prepare private directories and remember a selected game document URI. It cannot yet execute Windows games.

Wine 11, Box64, DXVK, VKD3D-Proton and WineD3D binaries are not bundled. Runtime downloading, SHA-256 payload verification, safe archive extraction, Wine prefix initialization, Box64/Wine process execution, graphics surface integration, Android audio bridge, touch/gamepad translation and game benchmarking remain unimplemented.

The example runtime manifest intentionally contains placeholders. Never treat placeholder hashes or URLs as release metadata. Use authentic upstream releases with pinned versions, verified checksums/signatures and compatible licenses.

Turnip is Adreno-specific and must not be treated as a Mali driver. Vulkan availability alone does not prove that the GPU supports the features required by DXVK or VKD3D-Proton.

## Build
Requires Android Studio, Android SDK 35, NDK 27.2.12479018 and CMake 3.22.1. Open the repository in Android Studio and build the app module.

Host native tests:
\`\`\`sh
cmake -S native -B build
cmake --build build
ctest --test-dir build --output-on-failure
\`\`\`
