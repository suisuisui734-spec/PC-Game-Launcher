# Engine integration status

## Implemented application plumbing
- Android ARM64 launcher and JNI bridge.
- MediaTek, OpenGL ES and Vulkan device probing.
- Graphics backend selection rules for DXVK, VKD3D-Proton and WineD3D.
- App-private directory layout for runtimes, prefixes, games, cache, logs and staging.
- Persistent game document selection through Android Storage Access Framework.
- Runtime component manifest example and native manifest/path validation.
- X11 desktop process orchestration: Xtigervnc, Openbox and Wine Explorer through PRoot + Box64.
- Android local RFB viewer for raw framebuffer updates, touch pointer events and basic ASCII soft keyboard.

## Desktop display limitations
- The Linux rootfs artifact must be rebuilt after the TigerVNC package additions and installed on the device.
- The RFB client currently supports RFB 3.8 with no-auth loopback security and Raw encoding only. It must never be exposed outside 127.0.0.1.
- No clipboard synchronization, multi-touch gestures, hardware mouse wheel, gamepad translation, advanced VNC encodings, or accelerated Surface renderer yet.
- The X11 server startup and Wine Explorer display path need physical-device validation.
- The viewer is a remote framebuffer transport, not proof that Wine or any specific game is compatible.

## Still required for real Windows game execution
- Authentic upstream Wine, Box64, DXVK and VKD3D-Proton payloads with pinned versions and verified hashes.
- Full ELF dependency and ABI validation on the target device.
- Per-container prefix lifecycle and game process supervision.
- Vulkan feature/extension validation and Mali driver compatibility testing.
- Wine-to-Android audio routing.
- Complete keyboard, mouse, touch and gamepad event translation.
- Frame pacing, resize/orientation handling, shader cache, crash reports and performance telemetry.
- Physical device build and game compatibility benchmarks.

## Provenance
Do not package placeholder binaries, fabricated checksums, or releases with unclear licensing. The example manifest deliberately contains placeholders and is not installable metadata.

## Private storage layout
The app uses files/pcgame/ with runtimes/, prefixes/, games/, cache/, logs/ and staging/ subdirectories. Selecting a game stores a document URI only; it does not copy or execute the file.
