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
        val shell = listOf(File(rootfs, "bin/sh"), File(rootfs, "usr/bin/sh"))
            .firstOrNull { it.isFile }
            ?: return Check(false, "Shell tidak ditemukan: rootfs harus menyediakan /bin/sh.")
        if (!File(rootfs, "lib").exists() && !File(rootfs, "usr/lib").exists())
            return Check(false, "Library directory rootfs tidak ditemukan.")

        val command = listOf(
            proot.absolutePath, "-0", "-r", rootfs.absolutePath,
            "-b", "/dev", "-b", "/proc", "-b", "/sys",
            "-w", "/root",
            "/bin/sh", "-lc",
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
}
