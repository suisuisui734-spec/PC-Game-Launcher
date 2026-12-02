package com.pcgame.launcher

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Runs x86_64 Wine Linux binaries through the ARM64 Box64 runtime inside PRoot.
 * Wine 11 uses the unified /opt/wine/bin/wine loader; Box64 guest libraries are bundled under /opt/wine/lib/box64.
 */
class WineRuntime(private val layout: RuntimeLayout) {
    data class Check(val ok: Boolean, val output: String)

    private val box64Guest = "/usr/bin/box64-runtime/box64"
    private val wineGuest = "/opt/wine/bin/wine"

    private fun preflight(): String? {
        if (!File(layout.bin, "proot").let { it.isFile && it.canExecute() })
            return "PRoot ARM64 belum tersedia."
        if (!File(layout.rootfs, "usr/bin/box64-runtime/box64").isFile)
            return "Box64 belum dipasang di Linux rootfs."
        if (!File(layout.rootfs, "opt/wine/bin/wine").isFile)
            return "Wine 11 x86_64 belum dipasang di /opt/wine/bin/wine64."
        return null
    }

    private fun runWine(prefix: File, args: List<String>, timeoutSeconds: Long = 45): Check {
        preflight()?.let { return Check(false, it) }
        if (!prefix.exists() && !prefix.mkdirs())
            return Check(false, "Tidak dapat membuat direktori prefix: ${prefix.absolutePath}")
        val proot = File(layout.bin, "proot")
        val rootfs = layout.rootfs
        val command = listOf(
            proot.absolutePath, "-0", "-r", rootfs.absolutePath,
            "-b", "/dev", "-b", "/proc",
            "-b", prefix.absolutePath + ":/pcgame-prefix",
            "-b", layout.wineTests.absolutePath + ":/pcgame-tests",
            "-w", "/root",
            box64Guest, wineGuest
        ) + args
        return try {
            val process = ProcessBuilder(command).redirectErrorStream(true).apply {
                environment()["PROOT_NO_SECCOMP"] = "1"
                environment()["HOME"] = "/root"
                environment()["PATH"] = "/opt/wine/bin:/usr/bin:/bin"
                environment()["WINEPREFIX"] = "/pcgame-prefix"
                environment()["WINEARCH"] = "win64"
                environment()["WINEDEBUG"] = "-all"
                environment()["BOX64_LD_LIBRARY_PATH"] = "/opt/wine/lib/box64:/opt/wine/lib/wine/x86_64-unix:/opt/wine/lib64"\n                environment()["BOX64_DYNAREC"] = "1"
                environment()["BOX64_DYNACACHE"] = "1"
                environment()["BOX64_RCFILE"] = "/usr/bin/box64-runtime/box64-mediatek.box64rc"
            }.start()
            val output = StringBuilder()
            val reader = Thread {
                try {
                    process.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { output.append(it).append('\n') }
                    }
                } catch (_: Exception) { }
            }
            reader.start()
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                reader.join(1000)
                return Check(false, "Wine timeout setelah ${timeoutSeconds}s.\n$output")
            }
            reader.join(1000)
            val text = output.toString()
            Check(process.exitValue() == 0, "Exit code: ${process.exitValue()}\n$text")
        } catch (e: Exception) {
            Check(false, "Gagal menjalankan Wine melalui Box64: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun checkVersion(): Check = runWine(File(layout.prefixes, "default"), listOf("--version"), 20)

    fun initializePrefix(name: String = "default"): Check {
        val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val prefix = File(layout.prefixes, safeName)
        // wineboot.exe is a PE program shipped by Wine; launch it with wine64 via Box64.
        return runWine(prefix, listOf("wineboot.exe", "-u"), 120)
    }

    fun checkWindowsBaseAndDlls(name: String = "default"): Check {
        val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val prefix = File(layout.prefixes, safeName)
        val cmd = runWine(prefix, listOf("cmd.exe", "/c", "echo PCGAME_WINDOWS_CMD_OK"), 45)
        if (!cmd.ok) return Check(false, "Windows command/DLL smoke test gagal.\n${cmd.output}")
        val registry = runWine(prefix, listOf("reg.exe", "query", "HKLM\\Software\\Microsoft\\Windows NT\\CurrentVersion"), 45)
        if (!registry.ok) return Check(false, "Windows registry/DLL smoke test gagal.\n${registry.output}")
        return Check(true, "PCGAME_WINDOWS_CMD_OK\nPCGAME_WINDOWS_REGISTRY_OK\nCMD dan Registry berjalan melalui Wine.\n${cmd.output}\n${registry.output}")
    }
    fun checkWindowsPeSmoke(name: String = "default"): Check {
        val fixture = File(layout.wineTests, "pcgame-wine-smoke.exe")
        if (!fixture.isFile) return Check(false, "Fixture PE belum dipasang. Impor ZIP komponen wine-smoke terlebih dahulu.")
        val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return runWine(File(layout.prefixes, safeName), listOf("/pcgame-tests/pcgame-wine-smoke.exe"), 60)
    }
}
