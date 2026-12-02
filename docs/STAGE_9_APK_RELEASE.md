# Stage 9 — APK integration and release candidate

## What this pipeline produces
The Android CI builds the ARM64 Android application, audits the APK ZIP structure, verifies the APK signature with Android build-tools, confirms an ARM64 native library entry exists, and writes a SHA-256 sidecar file. The uploaded artifact is named `pc-game-launcher-apk-candidate`.

The artifact is a **debug/test APK candidate**, not a production release. It can be installed for launcher UI and Android-side smoke testing, but it does not contain the Linux/Windows runtime payloads listed below.

## Payload integration gate
The current repository has no verified distributable payloads for:
- PRoot ARM64
- Linux ARM64 rootfs
- Box64 ARM64 DynaRec
- Wine 11 x86_64
- DXVK / VKD3D-Proton

The sample component manifest contains placeholders, not trusted hashes or download URLs. The APK build must not silently package placeholder, empty, or unverified runtime files. Until each component has a pinned upstream source, license review, verified SHA-256, architecture/ELF checks and correct filesystem metadata, it must remain an external payload and the app must report it as missing.

The current ZIP importer is not a general rootfs installer: it does not preserve symlinks, hardlinks, ownership or arbitrary Unix mode bits. Do not package a Linux rootfs as a ZIP and assume it is runnable.

## Validation coverage
| Check | CI coverage |
|---|---|
| Android ARM64 APK compilation | Yes, when CI run passes |
| APK archive integrity | Yes |
| APK signature structure | Yes (debug signature) |
| ARM64 native library presence | Yes |
| SHA-256 sidecar | Yes |
| Offline install on Android device | Not yet |
| Runtime payload integrity / ELF ABI | Not yet |
| Wine 11 prefix + Windows PE smoke test on Android | Not yet |
| Physical MediaTek/Mali device test | Not yet |

## Offline and device acceptance checklist
1. Install the exact candidate APK while airplane mode is enabled.
2. Confirm first launch, storage picker, game library and diagnostics UI work without network.
3. Import each runtime payload from local storage and verify SHA-256 before installation.
4. Confirm PRoot and Box64 execute ARM64 smoke binaries.
5. Confirm Wine 11 reports its version, creates a win64 prefix, runs `cmd.exe`, and executes the PE smoke fixture.
6. Record Vulkan/GLES capabilities and test WineD3D first; test DXVK/VKD3D only with verified payloads and supported Mali Vulkan extensions.
7. Repeat cold start, install, prefix creation and launch/stop cycles; record thermal status and frame pacing on the Infinix Hot 50 4G.

A successful GitHub build does not replace these device tests. No physical device can be controlled by this CI job, so the device acceptance results must be recorded separately.

## Release decision
Do not label an artifact "final / ready for users" until runtime payloads are available, offline install is verified, Wine smoke tests pass on target hardware, and the device acceptance checklist is signed off.
