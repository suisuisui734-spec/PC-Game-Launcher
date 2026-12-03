# Runtime payload installer

The Android app accepts local runtime archives in these formats: `ZIP`, `.tar.xz`, `.tar.zst` / `.tar.zstd`, and `.tar.gz` / `.tgz`. The importer does not download runtime files automatically. Each archive must be accompanied by its SHA-256 from a trusted release/build channel.

## Import flow

1. Obtain the component archive and its SHA-256 from the trusted artifact or release channel.
2. In the app, choose **Impor payload runtime**, select the archive, and enter its format, allowlisted component ID, and 64-character SHA-256.
3. The installer copies the archive to app-private staging while calculating SHA-256. Extraction is refused if the digest does not match.
4. Archive paths are checked against absolute paths, traversal segments, backslashes, drive prefixes, duplicate names, and canonical-path escape.
5. ZIP extraction writes regular files only. TAR extraction preserves regular files, directories, symbolic links, and hard links within the staged guest filesystem. Absolute Linux symlink targets are rewritten relative to the staging root. Device nodes and FIFOs are skipped; unsupported entry types are rejected.
6. Limits are 2 GiB compressed input, 4 GiB expanded data, 1 GiB per file, and 50,000 entries.
7. Extraction and payload validation happen in staging. The existing component directory is moved to a backup before the staged payload is promoted. A failed promotion attempts rollback.

## Supported component IDs and install roots

- `proot` → `files/pcgame/bin/`
- `linux-rootfs` → `files/pcgame/rootfs/`
- `box64` → `files/pcgame/rootfs/usr/bin/box64-runtime/`
- `wine-11` → `files/pcgame/rootfs/opt/wine/`
- `wine-smoke` → app-private Wine test directory
- `dxvk`, `vkd3d-proton`, `wined3d` → component-specific directories under `files/pcgame/runtimes/`

Archive paths must be relative to the selected component's install root. For example, the Box64 archive contains `box64`, `pcgame-elf-smoke`, and `box64-mediatek.box64rc` at its archive root. The Wine archive contains `bin/wine`, `bin/wine64`, `lib/`, and `share/` at its archive root. The Linux rootfs archive contains rootfs paths such as `bin/sh` and `etc/os-release`.

## Validation performed by the importer

- PRoot: ELF machine must be AArch64.
- Linux rootfs: requires `bin/sh` and `etc/os-release`.
- Box64: executable must be ELF AArch64; smoke fixture must be ELF x86_64; MediaTek Box64 profile must exist.
- Wine 11: Wine executable must be ELF x86_64; `bin/wine64` and the bundled x86_64 loader must exist.
- DXVK and VKD3D-Proton: required DLLs must be PE x86_64.

## Limitations

- The importer does not verify a signed publisher manifest. SHA-256 proves byte equality with the supplied digest, not publisher identity; obtain the digest through an authenticated trusted channel.
- It does not automatically download payloads, resolve dependencies, validate the full ELF dependency graph, initialize a Wine prefix, or prove that a Windows game runs.
- ZIP does not preserve Unix symlinks, hard links, ownership, or complete mode metadata. Use TAR archives for Linux rootfs and runtime payloads that need those filesystem features.
- A successful payload import is not proof of successful runtime execution or device/game compatibility. Device validation is still required.
