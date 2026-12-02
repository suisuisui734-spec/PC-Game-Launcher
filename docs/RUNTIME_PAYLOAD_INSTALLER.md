# Runtime payload installer

The Android app currently accepts **local ZIP archives only**. It does not download runtime files, and it does not treat example manifest hashes as real checksums.

## Import flow
1. Obtain an archive from the component's trusted upstream release.
2. Obtain its SHA-256 from that same trusted release channel, independently of the archive file.
3. In the app, choose **Impor payload runtime ZIP**, select the archive, enter the allowlisted component ID and the 64-character SHA-256.
4. The installer copies the archive to app-private staging, hashes the bytes with SHA-256, and refuses to extract on mismatch.
5. ZIP entries are validated against absolute paths, traversal segments, backslashes, drive prefixes, duplicate names and canonical-path escape. The extractor writes regular files only and does not create archive symlinks.
6. Limits: 2 GiB compressed archive, 4 GiB expanded data, 1 GiB per file and 50,000 entries.
7. Extraction happens in staging. The existing component directory is renamed to a backup, then the new directory is moved into place. A failed move attempts rollback.

## Component IDs and install roots
- `proot` → `files/pcgame/bin/`
- `linux-rootfs` → `files/pcgame/rootfs/`
- `box64` → `files/pcgame/rootfs/usr/bin/`
- `wine-11` → `files/pcgame/rootfs/opt/wine/`
- `dxvk`, `vkd3d-proton`, `wined3d` → component-specific directories under `files/pcgame/runtimes/`

The archive must have paths relative to its install root. For example, the Box64 archive should contain `box64` at its ZIP root; the Wine archive should contain `bin/wine` at its ZIP root.

## Current limitations
- ZIP only; common Linux releases are often `.tar.xz` or `.tar.zst`, which are not supported yet.
- ZIP does not reliably preserve Unix ownership, modes, symlinks or hardlinks. The installer creates regular files only and sets executable permission on a small allowlist of known runtime entrypoints. It is not suitable for arbitrary complete Linux rootfs archives that require symlinks and precise modes.
- SHA-256 proves byte equality with the supplied hash, not publisher authenticity. Verify the hash through an authenticated official release channel.
- There is no built-in release manifest signature verification, automatic download, dependency validation, ELF ABI check, Wine prefix initialization, or runtime execution test.
- The installer is plumbing for controlled payload import, not evidence that Wine 11 or a game runs.
