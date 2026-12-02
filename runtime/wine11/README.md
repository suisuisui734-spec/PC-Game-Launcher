# Wine 11 runtime payload contract

PC Game runs the Linux x86_64 Wine binaries through the ARM64 Box64 executable inside PRoot.
The Wine payload is a separate ZIP and is installed with component ID `wine-11`.

## Required payload layout

The ZIP must contain these paths at its archive root:

- `bin/wine64` — x86_64 Linux Wine loader (ELF, not a Windows PE file)
- Wine's matching `lib/`, `share/`, and other runtime files required by that build
- The Wine build must be Wine 11.x x86_64 and must match the Linux rootfs ABI.
- The payload must be prepared with symlinks dereferenced into regular files because the current Android ZIP installer deliberately does not create archive symlinks.

After installation the expected executable path is `rootfs/opt/wine/bin/wine64`.
The app sets `WINEARCH=win64`, binds an app-private prefix at `/pcgame-prefix`, and starts
`wineboot.exe -u` through Box64 to initialize it.

## Smoke test

The separate `wine-smoke` component installs `pcgame-wine-smoke.exe` into the app-private
`runtimes/wine-tests` directory. The launcher binds that directory at `/pcgame-tests` and
runs the PE test through Wine. The fixture checks loading and symbol lookup from
`kernel32.dll`, `ntdll.dll`, `user32.dll`, and `advapi32.dll`.

The Wine smoke ZIP is built by the `Wine Windows PE smoke fixture` GitHub Actions workflow.
Import it with component ID `wine-smoke` and the SHA-256 from its workflow artifact.
Import the actual Wine runtime separately with component ID `wine-11` and its verified SHA-256.

## Important compatibility boundary

The smoke fixture verifies basic Wine process startup and a small set of Windows system DLLs.
It does not certify arbitrary game compatibility, DirectX support, Vulkan support, or performance.
Wine's x86_64 Linux shared-library dependencies must exist in the installed ARM64 Linux rootfs;
the ZIP installer does not resolve or fetch missing ELF dependencies automatically.
