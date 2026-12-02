package com.pcgame.launcher

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class GameSessionManager(private val layout: RuntimeLayout) {
    data class LaunchResult(val ok: Boolean, val message: String)
    private val processes = ConcurrentHashMap<String, Process>()

    fun launch(game: GameEntry, profile: GameProfile): LaunchResult {
        if (processes[game.id]?.isAlive == true) return LaunchResult(false, "Game ini sudah berjalan.")
        val proot = File(layout.bin, "proot")
        if (!proot.canExecute()) return LaunchResult(false, "PRoot ARM64 belum tersedia.")
        if (!File(layout.rootfs, "usr/bin/box64-runtime/box64").isFile) return LaunchResult(false, "Box64 belum tersedia.")
        if (!File(layout.rootfs, "opt/wine/bin/wine").isFile) return LaunchResult(false, "Wine 11 belum tersedia.")
        if (!game.executable.isFile) return LaunchResult(false, "Executable game tidak ditemukan.")
        val prefix = File(layout.prefixes, game.id)
        if (!File(prefix, "system.reg").isFile) return LaunchResult(false, "Prefix game belum dibuat.")
        val gameRoot = File(layout.games, game.id)
        val executableRelative = try {
            game.executable.canonicalFile.relativeTo(gameRoot.canonicalFile).invariantSeparatorsPath
        } catch (_: Exception) {
            return LaunchResult(false, "Executable berada di luar folder game.")
        }
        if (executableRelative.startsWith("../") || executableRelative == "..") {
            return LaunchResult(false, "Path executable game tidak valid.")
        }
        val guestGame = "/pcgame-games/" + game.id + "/" + executableRelative
        val guestWorkingDirectory = guestGame.substringBeforeLast("/", "/pcgame-games/" + game.id)
        val command = listOf(
            proot.absolutePath, "-0", "-r", layout.rootfs.absolutePath,
            "-b", "/dev", "-b", "/proc",
            "-b", prefix.absolutePath + ":/pcgame-prefix",
            "-b", layout.games.absolutePath + ":/pcgame-games",
            "-w", guestWorkingDirectory,
            "/usr/bin/box64-runtime/box64", "/opt/wine/bin/wine",
            "explorer", "/desktop=PCGame," + profile.width + "x" + profile.height, guestGame
        )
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
                environment()["PCGAME_GRAPHICS_PROFILE"] = profile.graphics
                environment()["PCGAME_CONTROL_PROFILE"] = profile.controls
            }.start()
            processes[game.id] = process
            Thread {
                try { process.inputStream.bufferedReader().use { reader -> while (reader.readLine() != null) { } } }
                catch (_: Exception) { }
                finally { processes.remove(game.id, process) }
            }.apply { name = "pcgame-log-" + game.id.take(8); isDaemon = true; start() }
            LaunchResult(true, "Proses Wine dimulai untuk " + game.name + "; desktop virtual " + profile.width + "x" + profile.height + ".")
        } catch (e: Exception) {
            LaunchResult(false, "Gagal memulai game: " + (e.message ?: e.javaClass.simpleName))
        }
    }

    fun stop(gameId: String): LaunchResult {
        val process = processes[gameId] ?: return LaunchResult(false, "Game tidak tercatat sedang berjalan.")
        return try {
            process.destroy()
            if (!process.waitFor(3, TimeUnit.SECONDS)) process.destroyForcibly()
            processes.remove(gameId, process)
            LaunchResult(true, "Sinyal penghentian dikirim ke proses Wine.")
        } catch (e: Exception) {
            LaunchResult(false, "Gagal menghentikan game: " + (e.message ?: e.javaClass.simpleName))
        }
    }

    fun isRunning(gameId: String): Boolean = processes[gameId]?.isAlive == true
    fun stopAll() { processes.keys.toList().forEach { stop(it) } }
}
