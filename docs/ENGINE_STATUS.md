# Engine integration status

## Implemented application plumbing
- Android ARM64 launcher and JNI bridge.
- MediaTek, OpenGL ES and Vulkan device probing.
- Graphics backend selection rules for DXVK, VKD3D-Proton and WineD3D.
- App-private directory layout for runtimes, prefixes, games, cache, logs and staging.
- Persistent game document selection through Android Storage Access Framework.
- Prefix directory skeleton creation (not Wine prefix initialization).
- Runtime component manifest example and native manifest/path validation.

## Still required for real Windows game execution
- Authentic upstream Wine, Box64, DXVK and VKD3D-Proton payloads with pinned versions and verified hashes.
- Secure archive extraction with traversal and symlink defenses.
- Wine prefix initialization and lifecycle management.
- Box64 + Wine process execution and process monitoring.
- Windows executable launch integration.
- Vulkan feature/extension validation and Mali driver compatibility testing.
- Audio bridge from Wine audio to Android.
- Render surface, orientation, resize and frame pacing integration.
- Touch overlay and keyboard/mouse/gamepad event translation.
- Per-game profiles, shader cache, crash reports and performance telemetry.
- Physical device build and game compatibility benchmarks.

## Provenance
Do not package placeholder binaries, fabricated checksums, or releases with unclear licensing. The example manifest deliberately contains placeholders and is not an installable runtime index.

## Private storage layout
The app uses files/pcgame/ with runtimes/, prefixes/, games/, cache/, logs/ and staging/ subdirectories. Selecting a game stores a document URI only; it does not copy or execute the file.
