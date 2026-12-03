# PC Game Launcher

Android ARM64 compatibility-engine foundation focused on MediaTek devices and Mali GPUs.

## Standalone desktop display path
PC Game now has its own X11/VNC desktop path:
- Ubuntu ARM64 rootfs build includes TigerVNC X server (Xtigervnc), Openbox, XTerm and required X11 libraries.
- Android starts the X server inside PRoot, starts Openbox, then starts Wine 11 Explorer in a virtual desktop using Box64.
- A built-in Android RFB 3.8 viewer connects only to 127.0.0.1:5901; it supports raw true-colour framebuffer updates, touch-to-pointer, and basic ASCII soft-keyboard input.
- VNC is configured with security type None only on loopback. Do not expose or forward this port to a network interface.

The VNC viewer is intentionally a first implementation: it supports raw framebuffer encoding only, basic pointer input, and ASCII keyboard characters. It is not yet a complete multi-window compositor, gamepad mapper, clipboard bridge, audio bridge, or accelerated Android Surface renderer. Actual display operation still requires a successfully rebuilt Linux rootfs payload and device testing.

## Integrated source
- Android launcher, JNI bridge and MediaTek/OpenGL ES/Vulkan probe.
- Graphics backend selection rules for DXVK, VKD3D-Proton and WineD3D.
- Private app storage layout for Linux rootfs, PRoot, runtimes, prefixes, games, cache and logs.
- Android Storage Access Framework for selecting game and runtime archives.
- Runtime chain preflight and experimental PRoot → Box64 → Wine process bridge.
- Local archive importer with SHA-256 verification, staging, path checks, extraction limits and rollback-oriented directory replacement.
- Standalone X11/Xvnc server launch and Android RFB viewer.
- Native deployment manifest/path validation and GitHub Actions build/test workflow.

## Runtime status
The payload importer is an initial controlled-import feature. No official PRoot, Linux rootfs, Box64, Wine 11, DXVK or VKD3D-Proton payload is automatically bundled by the normal debug APK. The runtime-payload workflow builds the rootfs including Xvnc and desktop tools; the resulting artifact must be installed or embedded by the separate packaging workflow.

The app does not yet prove that every Windows game launches. Box64/Wine, the X11 desktop, Vulkan driver compatibility, audio routing, input mapping and game compatibility must be tested on a physical MediaTek/Mali device.

Turnip is Adreno-specific and must not be treated as a Mali driver. Vulkan availability alone does not guarantee DXVK/VKD3D compatibility.

## Build
Requires Android Studio, Android SDK 35, NDK 27.2.12479018 and CMake 3.22.1.

Host native tests:
```sh
cmake -S native -B build
cmake --build build
ctest --test-dir build --output-on-failure
```
