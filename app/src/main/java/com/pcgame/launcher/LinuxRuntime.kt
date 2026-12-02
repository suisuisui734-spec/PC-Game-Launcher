package com.pcgame.launcher

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Starts a native ARM64 Linux userspace through an Android/ARM64 PRoot binary.
 * This does not emulate a CPU: rootfs executables must be AArch64 ELF.
 */
class LinuxRuntime(private val layout: RuntimeLayout) {
    data class Check(val ok: Boolean, val output: String)

    fun checkAndRunShell(timeoutSeconds: Long = 15): Check {
        val proot = File(layout.bin, "proot")
        val rootfs = layout.rootfs
        if (!proot.isFile || !proot.canExecute())
            return Check(false, "PRoot ARM64 tidak ditemukan atau tidak executable: ${proot.absolutePath}")
        if (!rootfs.isDirectory)
            return Check(false, "Linux ARM64 rootfs belum dipasang.")
        val shell = listOf(
            "/bin/sh" to File(rootfs, "bin/sh"),
            "/usr/bin/sh" to File(rootfs, "usr/bin/sh")
        ).firstOrNull { it.second.isFile }?.first
            ?: return Check(false, "Shell tidak ditemukan: rootfs harus menyediakan /bin/sh atau /usr/bin/sh.")
        if (!File(rootfs, "lib").exists() && !File(rootfs, "usr/lib").exists())
            return Check(false, "Library directory rootfs tidak ditemukan.")

        val command = listOf(
            proot.absolutePath, "-0", "-r", rootfs.absolutePath,
            "-b", "/dev", "-b", "/proc", "-b", "/sys",
            "-w", "/root",
            shell, "-lc",
            "echo PCGAME_LINUX_SHELL_OK; uname -m 2>/dev/null || true; " +
                "test -r /etc/os-release && head -n 3 /etc/os-release; " +
                "echo ROOTFS_LIB_CHECK; ls /lib >/dev/null 2>&1 && echo LIB_OK || echo LIB_MISSING"
        )
        return try {
            val process = ProcessBuilder(command)
                .redirectErrorStream(true)
                .apply {
                    environment()["PROOT_NO_SECCOMP"] = "1"
                    environment()["HOME"] = "/root"
                }
                .start()
            val output = process.inputStream.bufferedReader().use { reader ->
                val buffer = StringBuilder()
                val thread = Thread {
                    try { reader.forEachLine { buffer.append(it).append('\n') } }
                    catch (_: Exception) { }
                }
                thread.start()
                val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
                if (!finished) {
                    process.destroyForcibly()
                    thread.join(1000)
                    return Check(false, "Linux shell timeout setelah ${timeoutSeconds}s.\n$buffer")
                }
                thread.join(1000)
                buffer.toString()
            }
            val success = process.exitValue() == 0 && output.contains("PCGAME_LINUX_SHELL_OK")
            Check(success, "Exit code: ${process.exitValue()}\n$output")
        } catch (e: Exception) {
            Check(false, "Gagal menjalankan PRoot: ${e.message ?: e.javaClass.simpleName}")
        }
    }
    /** Runs a static x86_64 test ELF through Box64 inside PRoot. */
    fun checkBox64X86Smoke(timeoutSeconds: Long = 20): Check {
        val proot = File(layout.bin, "proot")
        val rootfs = layout.rootfs
        if (!proot.isFile || !proot.canExecute()) return Check(false, "PRoot ARM64 belum tersedia.")
        if (!File(rootfs, "usr/bin/box64-runtime/box64").isFile) return Check(false, "Box64 belum dipasang: /usr/bin/box64.")
        if (!File(rootfs, "usr/bin/box64-runtime/pcgame-elf-smoke").isFile) return Check(false, "ELF x86_64 smoke test belum dipasang.")
        val command = listOf(proot.absolutePath, "-0", "-r", rootfs.absolutePath,
            "-b", "/dev", "-b", "/proc", "-w", "/root",
            "/usr/bin/box64-runtime/box64", "/usr/bin/box64-runtime/pcgame-elf-smoke")
        return try {
            val process = ProcessBuilder(command).redirectErrorStream(true).apply {
                environment()["PROOT_NO_SECCOMP"] = "1"
                environment()["HOME"] = "/root"
                environment()["BOX64_DYNAREC"] = "1"
                environment()["BOX64_DYNACACHE"] = "1"
                environment()["BOX64_RCFILE"] = "/usr/bin/box64-runtime/box64-mediatek.box64rc"
            }.start()
            val output = StringBuilder()
            val reader = Thread {
                try { process.inputStream.bufferedReader().useLines { lines -> lines.forEach { output.append(it).append('\n') } } }
                catch (_: Exception) { }
            }
            reader.start()
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly(); reader.join(1000)
                return Check(false, "Box64 smoke test timeout setelah ${timeoutSeconds}s.\n$output")
            }
            reader.join(1000)
            val text = output.toString()
            val ok = process.exitValue() == 0 && text.contains("PCGAME_BOX64_X86_64_OK")
            Check(ok, "Exit code: ${process.exitValue()}\n$text")
        } catch (e: Exception) { Check(false, "Gagal menjalankan Box64: ${e.message}") }
    }
}
