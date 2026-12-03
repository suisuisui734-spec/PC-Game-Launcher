package com.pcgame.launcher

import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

/** Owns the private X11/VNC server and Wine desktop processes for one container. */
class DesktopSessionManager(private val layout: RuntimeLayout) {
    data class Result(val ok: Boolean, val message: String)

    companion object {
        @Volatile private var xServer: Process? = null
        @Volatile private var windowManager: Process? = null
        @Volatile private var wineDesktop: Process? = null
        @Volatile private var activeContainer: String? = null
        const val DISPLAY = ":1"
        const val PORT = 5901
    }

    @Synchronized
    fun start(container: PcContainer): Result {
        if (xServer?.isAlive == true && activeContainer == container.id &&
            wineDesktop?.isAlive == true) return Result(true, "Desktop container sudah berjalan.")
        stop()
        val proot = File(layout.bin, "proot")
        val box64 = File(layout.rootfs, "usr/bin/box64-runtime/box64")
        val wine = File(layout.rootfs, "opt/wine/bin/wine")
        val xserver = File(layout.rootfs, "usr/bin/Xtigervnc")
        val openbox = File(layout.rootfs, "usr/bin/openbox")
        val prefix = File(layout.prefixes, container.id)
        val shm = File(layout.cache, "shm").apply { mkdirs() }
        if (!proot.canExecute()) return Result(false, "PRoot ARM64 belum tersedia.")
        if (!box64.isFile || !wine.isFile) return Result(false, "Box64 atau Wine 11 belum tersedia.")
        if (!xserver.isFile) return Result(false, "Xvnc belum tersedia. Pasang ulang payload Linux rootfs PC Game yang menyertakan TigerVNC.")
        if (!openbox.isFile) return Result(false, "Openbox belum tersedia di Linux rootfs.")
        if (!File(prefix, "system.reg").isFile) return Result(false, "Prefix container belum diinisialisasi.")

        fun command(vararg guest: String): List<String> = listOf(
            proot.absolutePath, "-0", "-r", layout.rootfs.absolutePath,
            "-b", "/dev", "-b", "/proc", "-b", "/sys", "-b", layout.cache.absolutePath + ":/tmp",
            "-b", prefix.absolutePath + ":/pcgame-prefix",
            "-b", layout.games.absolutePath + ":/pcgame-games",
            "-b", shm.absolutePath + ":/dev/shm",
            "-w", "/root"
        ) + guest.toList()
        return try {
            val xLog = File(layout.logs, "xvnc-${container.id}.log")
            xLog.parentFile?.mkdirs()
            xServer = ProcessBuilder(command(
                "/usr/bin/Xtigervnc", DISPLAY, "-geometry", container.resolution,
                "-depth", "24", "-rfbport", PORT.toString(), "-localhost",
                "-SecurityTypes", "None", "-AlwaysShared"
            )).redirectErrorStream(true).redirectOutput(xLog).apply {
                environment()["PROOT_NO_SECCOMP"] = "1"
                environment()["HOME"] = "/root"
            }.start()
            if (!waitForVnc()) {
                val detail = xLog.takeIf { it.isFile }?.readText()?.takeLast(3000).orEmpty()
                stop()
                return Result(false, "Xvnc gagal membuka port lokal $PORT.\n$detail")
            }

            val wmLog = File(layout.logs, "openbox-${container.id}.log")
            windowManager = ProcessBuilder(command("/usr/bin/openbox"))
                .redirectErrorStream(true).redirectOutput(wmLog).apply {
                    environment()["PROOT_NO_SECCOMP"] = "1"
                    environment()["HOME"] = "/root"
                    environment()["DISPLAY"] = DISPLAY
                }.start()

            val wineLog = File(layout.logs, "desktop-wine-${container.id}.log")
            wineDesktop = ProcessBuilder(command(
                "/usr/bin/box64-runtime/box64", "/opt/wine/bin/wine",
                "explorer", "/desktop=PCGame,${container.resolution}"
            )).redirectErrorStream(true).redirectOutput(wineLog).apply {
                environment()["PROOT_NO_SECCOMP"] = "1"
                environment()["HOME"] = "/root"
                environment()["PATH"] = "/opt/wine/bin:/usr/bin:/bin"
                environment()["DISPLAY"] = DISPLAY
                environment()["WINEPREFIX"] = "/pcgame-prefix"
                environment()["WINEARCH"] = "win64"
                environment()["WINEDEBUG"] = "-all"
                environment()["BOX64_DYNAREC"] = "1"
                environment()["BOX64_DYNACACHE"] = "1"
                environment()["BOX64_RCFILE"] = "/usr/bin/box64-runtime/box64-mediatek.box64rc"
                environment()["BOX64_LD_LIBRARY_PATH"] = "/opt/wine/lib/box64:/opt/wine/lib/wine/x86_64-unix:/opt/wine/lib64"
            }.start()
            if (wineDesktop?.waitFor(3, TimeUnit.SECONDS) == true) {
                val exitCode = wineDesktop?.exitValue()
                val detail = wineLog.takeIf { it.isFile }?.readText()?.takeLast(3000).orEmpty()
                stop()
                return Result(false, "Wine Explorer berhenti saat startup (exit code $exitCode).\n$detail")
            }
            activeContainer = container.id
            Result(true, "X11/Xvnc aktif pada 127.0.0.1:$PORT. Wine Explorer masih berjalan.\nLog: ${wineLog.absolutePath}")
        } catch (e: Exception) {
            stop()
            Result(false, "Gagal memulai desktop: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun waitForVnc(): Boolean {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12)
        while (System.nanoTime() < deadline) {
            if (xServer?.isAlive != true) return false
            try {
                Socket().use { it.connect(InetSocketAddress("127.0.0.1", PORT), 250) }
                return true
            } catch (_: Exception) { Thread.sleep(150) }
        }
        return false
    }

    @Synchronized
    fun stop() {
        listOf(wineDesktop, windowManager, xServer).forEach { process ->
            try {
                if (process?.isAlive == true) {
                    process.destroy()
                    if (!process.waitFor(2, TimeUnit.SECONDS)) process.destroyForcibly()
                }
            } catch (_: Exception) { process?.destroyForcibly() }
        }
        wineDesktop = null
        windowManager = null
        xServer = null
        activeContainer = null
    }

    fun isRunning(): Boolean = xServer?.isAlive == true
}
