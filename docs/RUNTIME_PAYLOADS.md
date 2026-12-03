# Runtime payloads and installation

## Build output

Run the **Build PC Game runtime payloads** workflow. The Linux ARM64 rootfs now also installs:
- TigerVNC standalone X server: /usr/bin/Xtigervnc
- Openbox window manager
- XTerm, dbus-x11, X11 utilities and DejaVu fonts

The rootfs workflow fails if Xtigervnc, Openbox or XTerm is missing. The existing runtime artifact still contains six top-level archives and the Linux rootfs archive carries these desktop packages.

| Component ID | Payload | Install target | Purpose |
|---|---|---|---|
| `proot` | `proot-arm64-android.tar.zst` | `files/pcgame/bin` | Android ARM64 PRoot executable |
| `linux-rootfs` | `linux-rootfs-arm64.tar.zst` | `files/pcgame/rootfs` | Ubuntu 24.04 ARM64 userspace + Xvnc desktop |
| `box64` | `box64-arm64.tar.zst` | `rootfs/usr/bin/box64-runtime` | Box64 ARM64 DynaRec |
| `wine-11` | `wine-11-x86_64.tar.zst` | `rootfs/opt/wine` | Wine 11.0 x86_64 build |
| `dxvk` | `dxvk-3.2.tar.zst` | `files/pcgame/runtimes/dxvk` | Direct3D 9/10/11 to Vulkan DLLs |
| `vkd3d-proton` | `vkd3d-proton-3.1.tar.zst` | `files/pcgame/runtimes/vkd3d-proton` | Direct3D 12 to Vulkan DLLs |

The artifact also contains `components.json` with SHA-256 values and `SHA256SUMS`. Use those generated values; do not use a sample hash.

## Desktop launch
1. Rebuild and install the Linux rootfs payload after the Xvnc package change.
2. Initialize the selected container's Wine prefix.
3. Tap **Buka desktop Windows (X11 / VNC)**.
4. PC Game starts Xtigervnc on display :1, starts Openbox, then starts Wine Explorer with a virtual desktop.
5. Android connects its built-in RFB viewer to 127.0.0.1:5901. Touch acts as a pointer; the keyboard field sends basic ASCII keys.

The VNC server uses no-auth security only while bound to loopback. Never bind it to 0.0.0.0 or forward port 5901 to a LAN or public network.

## Limitations
- The built-in viewer currently supports Raw RFB encoding only and basic keyboard/pointer input.
- Clipboard, audio, advanced encodings, gamepad mapping and accelerated rendering are not yet implemented.
- A workflow definition is not a binary: wait for the runtime-payload workflow to succeed before installing its artifact.
- CI cannot prove desktop rendering or game compatibility on an Infinix Hot 50 4G.
- DXVK/VKD3D require supported Vulkan capabilities; WineD3D remains the fallback.
