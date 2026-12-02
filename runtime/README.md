# Runtime payload layout

The launcher checks these paths under Android app-private storage:

- `runtime/wine/bin/wine`
- `runtime/box64/bin/box64`
- `runtime/dxvk/dxvk.conf`
- `runtime/vkd3d-proton/vkd3d-proton`

These are inventory markers/entry points, not downloadable payloads. A component is shown as READY only when its expected path exists. Do not create empty marker files and treat them as working binaries: the next integration must verify architecture, executable permissions, dependencies, and cryptographic hashes before enabling launch.

No Wine, Box64, DXVK, or VKD3D-Proton binaries are included in this repository.
