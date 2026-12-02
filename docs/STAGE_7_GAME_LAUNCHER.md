# Stage 7 — Game Launcher

## Added
- Import Windows `.exe` files through Android Storage Access Framework into app-private game folders.
- Persistent game library with selection and removal.
- Separate JSON profile per game: virtual desktop width/height, graphics preference and control preset.
- Per-game Wine prefix initialization using the Wine 11 runtime.
- Launch path through PRoot → Box64 → Wine 11 with a Wine virtual desktop resolution.
- Track and stop the launched Wine process.

## Limits to keep explicit
- Launch requires actual executable PRoot, Box64 and Wine 11 payloads and an initialized prefix.
- Import currently copies only the selected `.exe`. Games that require external data, installers, redistributables or launchers need a fuller game-install/import workflow.
- Resolution is passed to Wine's virtual desktop command. Graphics and control preferences are stored and passed as metadata only; they are not yet wired to DXVK/WineD3D DLL selection or guest input remapping.
- Stop targets the tracked Wine process; detached child processes may survive.
- CI compilation does not prove a real game starts. Device testing with valid runtime payloads remains necessary.
