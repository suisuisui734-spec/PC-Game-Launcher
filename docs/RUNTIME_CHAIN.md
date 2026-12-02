# Android → Linux Runtime → Box64 → Wine → Windows Game

## Architecture contract
- Android app owns an app-private PC Game directory.
- An Android ARM64 build of PRoot starts the Linux rootfs without requiring device root.
- PRoot binds app-private storage into the guest at /pcgame and exposes /dev, /proc and /sys.
- Box64 runs inside the rootfs and starts the selected Wine build.
- Wine receives WINEPREFIX=/pcgame/prefixes/default and the selected game path under /pcgame/games.

## Source implementation
- Runtime path contract and preflight checks for PRoot, rootfs, Box64, Wine, prefix, game executable and working directory.
- Argument builder for PRoot → Box64 → Wine → game.
- Experimental Android/Linux fork + execv bridge.
- Native preflight tests.

## Not a working emulator yet
No PRoot, Linux rootfs, Box64 or Wine binaries are bundled. The Android UI does not launch a game through this bridge yet. File presence does not prove ELF ABI, library dependencies, valid Wine prefix, PRoot compatibility, Android SELinux permissions, graphics/audio integration, or successful game startup. The process bridge has not been tested on a physical MediaTek device.

Production integration requires authentic pinned payloads, verified checksums/signatures, safe archive extraction, Wine prefix initialization with the exact runtime build, process exit monitoring and stop controls. Never use empty placeholder files as runtime binaries.
