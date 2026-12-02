# Runtime payloads and installation

## Build output

Run the **Build PC Game runtime payloads** workflow. A successful run publishes one artifact named `pcgame-runtime-payloads` containing:

| Component ID | Payload | Install target | Purpose |
|---|---|---|---|
| `proot` | `proot-arm64-android.tar.zst` | `files/pcgame/bin` | Android ARM64 PRoot executable |
| `linux-rootfs` | `linux-rootfs-arm64.tar.zst` | `files/pcgame/rootfs` | Ubuntu 24.04 ARM64 minimal userspace |
| `box64` | `box64-arm64.tar.zst` | `rootfs/usr/bin/box64-runtime` | Box64 ARM64 DynaRec plus x86_64 smoke test |
| `wine-11` | `wine-11-x86_64.tar.zst` | `rootfs/opt/wine` | Wine 11.0 x86_64 build and bundled guest shared libraries |
| `dxvk` | `dxvk-3.2.tar.zst` | `files/pcgame/runtimes/dxvk` | Direct3D 9/10/11 to Vulkan DLLs |
| `vkd3d-proton` | `vkd3d-proton-3.1.tar.zst` | `files/pcgame/runtimes/vkd3d-proton` | Direct3D 12 to Vulkan DLLs |

The artifact also contains `components.json` with the SHA-256 value for every generated archive and `SHA256SUMS`. Use those generated values; do not use a sample hash.

## Installation order

Import each archive from the app's **Impor payload runtime ZIP** action. The picker accepts compressed TAR formats; enter the exact archive format, component ID, and SHA-256 from `components.json`.

1. `proot`
2. `linux-rootfs`
3. `box64`
4. `wine-11`
5. `dxvk`
6. `vkd3d-proton`

Install the base rootfs before Box64 and Wine. The installer verifies SHA-256, rejects unsafe archive paths, preserves relative symlinks, and applies executable permissions from TAR metadata. It intentionally does not create device nodes; PRoot binds Android `/dev` and `/proc` at runtime.

## Graphics profiles

Per-game graphics profiles now support:

- `auto`: leave Wine's built-in Direct3D implementation in place.
- `dxvk`: stage DXVK x64 DLLs in that game's Wine prefix and set native DLL overrides.
- `vkd3d`: stage VKD3D-Proton x64 DLLs and set native DLL overrides.
- `dxvk-vkd3d`: stage both sets for games using D3D9/10/11 and D3D12.
- `wined3d`: restore previously staged DLLs and prefer Wine built-ins.

The profile installer backs up existing prefix DLLs before replacing them and restores them when switching away from a native wrapper. DXVK/VKD3D are only attempted when their expected DLLs exist. This does not guarantee Mali driver support; the device Vulkan extension report and real-game tests remain required.

## Important limitations

- Wine 11.0 is built as x86_64 Linux userspace code and is intended to run through Box64. Wine 11's unified loader is `bin/wine`; a compatibility `wine64` symlink is included for older callers.
- The build workflow must pass before its payload artifact is considered available. A workflow definition is not a binary.
- CI smoke tests can validate architectures and basic ELF execution on a hosted ARM64 runner, but cannot prove compatibility with the Infinix Hot 50 4G.
- The current project still needs an Android display/X server path for actual game frames, full Windows input mapping, and Wine-to-Android audio routing. Installing all runtime archives alone does not make the emulator release-ready.
- DXVK and VKD3D-Proton require Vulkan capabilities supported by the device driver. The app must fall back to WineD3D when required extensions are missing.
- Do not bundle these large payloads into the APK. Keep them as separately installable archives so the APK remains small and the user can install them offline.
