package com.pcgame.launcher

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class GameSessionManager(private val layout: RuntimeLayout) {
    data class LaunchResult(val ok: Boolean, val message: String)
    private val processes = ConcurrentHashMap<String, Process>()

    fun launch(game: GameEntry, profile: GameProfile, container: PcContainer? = null): LaunchResult {
        if (processes[game.id]?.isAlive == true) return LaunchResult(false, "Game ini sudah berjalan.")
        val proot = File(layout.bin, "proot")
        if (!proot.canExecute()) return LaunchResult(false, "PRoot ARM64 belum tersedia.")
        if (!File(layout.rootfs, "usr/bin/box64-runtime/box64").isFile) return LaunchResult(false, "Box64 belum tersedia.")
        if (!File(layout.rootfs, "opt/wine/bin/wine").isFile) return LaunchResult(false, "Wine 11 belum tersedia.")
        if (!game.executable.isFile) return LaunchResult(false, "Executable game tidak ditemukan.")
        val prefix = File(layout.prefixes, container?.id ?: game.id)
        if (!File(prefix, "system.reg").isFile) return LaunchResult(false, "Prefix game belum dibuat.")
        val graphics = configureGraphics(prefix, container?.graphics ?: profile.graphics)
        if (!graphics.ok) return LaunchResult(false, graphics.message)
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
        // Launch the selected PE executable directly. Passing it to Wine's
        // explorer shell is unreliable for games and can open the file manager
        // instead of creating the game process.
        val command = listOf(
            proot.absolutePath, "-0", "-r", layout.rootfs.absolutePath,
            "-b", "/dev", "-b", "/proc", "-b", "/sys",
            "-b", layout.cache.absolutePath + ":/tmp",
            "-b", File(layout.cache, "shm").apply { mkdirs() }.absolutePath + ":/dev/shm",
            "-b", prefix.absolutePath + ":/pcgame-prefix",
            "-b", layout.games.absolutePath + ":/pcgame-games",
            "-w", guestWorkingDirectory,
            "/usr/bin/box64-runtime/box64", "/opt/wine/bin/wine", guestGame
        )
        return try {
            val logFile = File(layout.logs, "game-${container?.id ?: "legacy"}-${game.id}.log")
            logFile.parentFile?.mkdirs()
            val process = ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(logFile).apply {
                    environment()["PROOT_NO_SECCOMP"] = "1"
                    environment()["HOME"] = "/root"
                    environment()["PATH"] = "/opt/wine/bin:/usr/bin:/bin"
                    environment()["WINEPREFIX"] = "/pcgame-prefix"
                    if (File(layout.cache, ".X11-unix/X1").exists()) environment()["DISPLAY"] = ":1"
                    environment()["WINEARCH"] = "win64"
                    environment()["WINEDEBUG"] = "-all"
                    environment()["BOX64_LD_LIBRARY_PATH"] = "/opt/wine/lib/box64:/opt/wine/lib/wine/x86_64-unix:/opt/wine/lib64"
                    environment()["BOX64_DYNAREC"] = "1"
                    environment()["BOX64_DYNACACHE"] = "1"
                    environment()["BOX64_RCFILE"] = "/usr/bin/box64-runtime/box64-mediatek.box64rc"
                    environment()["PCGAME_GRAPHICS_PROFILE"] = container?.graphics ?: profile.graphics
                    environment()["PCGAME_RESOLUTION"] = container?.resolution ?: "1280x720"
                    environment()["PCGAME_AUDIO_PROFILE"] = container?.audio ?: "default"
                    graphics.dllOverrides?.let { environment()["WINEDLLOVERRIDES"] = it }
                    environment()["PCGAME_CONTROL_PROFILE"] = profile.controls
                }.start()
            // Give Wine/Box64 a short startup window. A successful ProcessBuilder.start()
            // alone does not prove that the guest process survived initialization.
            if (process.waitFor(3, TimeUnit.SECONDS)) {
                val exitCode = process.exitValue()
                val details = logFile.takeIf { it.isFile }?.readText()?.takeLast(5000).orEmpty()
                logFile.appendText("\nPC GAME STARTUP EXIT CODE: $exitCode\n")
                return LaunchResult(false, "Game berhenti saat pemeriksaan startup (exit code $exitCode).\nLog: ${logFile.absolutePath}\n$details")
            }
            processes[game.id] = process
            Thread {
                try {
                    val exitCode = process.waitFor()
                    if (exitCode != 0) {
                        logFile.appendText("\nPC GAME PROCESS EXIT CODE: $exitCode\n")
                    }
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                } finally {
                    processes.remove(game.id, process)
                }
            }.apply { name = "pcgame-watch-" + game.id.take(8); isDaemon = true; start() }
            LaunchResult(true, "Proses container ${game.name} masih aktif setelah pemeriksaan startup 3 detik.\nLog: ${logFile.absolutePath}")
        } catch (e: Exception) {
            LaunchResult(false, "Gagal memulai game: " + (e.message ?: e.javaClass.simpleName))
        }
    }

    private data class GraphicsSetup(val ok: Boolean, val message: String, val dllOverrides: String? = null)

    /** Installs native DXVK/VKD3D DLLs into the per-game prefix and restores them when switching back. */
    private fun configureGraphics(prefix: File, profile: String): GraphicsSetup {
        val system32 = File(prefix, "drive_c/windows/system32")
        val backupDir = File(system32, ".pcgame-original-dlls")
        val stateFile = File(system32, ".pcgame-managed-dlls")

        fun restoreManaged(): Boolean {
            if (!stateFile.isFile) return true
            val names = stateFile.readLines().filter { it.matches(Regex("[A-Za-z0-9_.-]{1,80}")) }
            for (name in names) {
                val installed = File(system32, name)
                val backup = File(backupDir, name)
                if (backup.isFile) {
                    installed.delete()
                    if (!backup.renameTo(installed)) return false
                } else {
                    installed.delete()
                }
            }
            stateFile.delete()
            backupDir.listFiles()?.forEach { it.delete() }
            backupDir.delete()
            return true
        }

        if (profile !in setOf("auto", "dxvk", "vkd3d", "dxvk-vkd3d", "wined3d"))
            return GraphicsSetup(false, "Profil grafis tidak dikenal: " + profile)
        if (profile == "auto" || profile == "wined3d") {
            if (!restoreManaged()) return GraphicsSetup(false, "Gagal memulihkan DLL bawaan prefix.")
            val overrides = if (profile == "wined3d")
                "d3d9,d3d10,d3d10_1,d3d10core,d3d11,dxgi,d3d12,d3d12core=b"
            else null
            return GraphicsSetup(true, "Grafis: " + profile, overrides)
        }

        val sourceDirs = ArrayList<File>()
        if (profile == "dxvk" || profile == "dxvk-vkd3d")
            sourceDirs.add(File(layout.runtimes, "dxvk/x64"))
        if (profile == "vkd3d" || profile == "dxvk-vkd3d")
            sourceDirs.add(File(layout.runtimes, "vkd3d-proton/x64"))
        val sources = sourceDirs.flatMap { dir ->
            dir.listFiles()?.filter { it.isFile && it.extension.equals("dll", true) } ?: emptyList()
        }.distinctBy { it.name.lowercase() }

        if (profile == "dxvk" || profile == "dxvk-vkd3d") {
            if (sources.none { it.name.equals("d3d11.dll", true) } ||
                sources.none { it.name.equals("dxgi.dll", true) })
                return GraphicsSetup(false, "Payload DXVK x64 belum lengkap. Pasang komponen dxvk terlebih dahulu.")
        }
        if (profile == "vkd3d" || profile == "dxvk-vkd3d") {
            if (sources.none { it.name.equals("d3d12.dll", true) } ||
                sources.none { it.name.equals("d3d12core.dll", true) })
                return GraphicsSetup(false, "Payload VKD3D-Proton x64 belum lengkap atau tidak memiliki d3d12core.dll.")
        }

        if (!system32.exists() && !system32.mkdirs())
            return GraphicsSetup(false, "Tidak dapat menyiapkan direktori Windows system32.")
        if (!restoreManaged()) return GraphicsSetup(false, "Gagal memulihkan DLL grafis sebelumnya.")
        val installedNames = ArrayList<String>()
        try {
            for (source in sources) {
                val destination = File(system32, source.name)
                if (destination.exists()) {
                    check(backupDir.exists() || backupDir.mkdirs()) { "Gagal membuat backup DLL asli." }
                    check(destination.renameTo(File(backupDir, source.name))) {
                        "Gagal mencadangkan DLL " + source.name
                    }
                }
                installedNames.add(source.name)
                source.copyTo(destination, overwrite = true)
            }
            stateFile.writeText(installedNames.joinToString("\n"))
        } catch (e: Exception) {
            installedNames.forEach { name ->
                File(system32, name).delete()
                val backup = File(backupDir, name)
                if (backup.exists()) backup.renameTo(File(system32, name))
            }
            backupDir.listFiles()?.forEach { it.delete() }
            backupDir.delete()
            return GraphicsSetup(false, "Pemasangan DLL grafis gagal: " + (e.message ?: "unknown"))
        }

        val overrides = when (profile) {
            "dxvk" -> "d3d9,d3d10,d3d10_1,d3d10core,d3d11,dxgi=n,b"
            "vkd3d" -> "d3d12,d3d12core=n,b"
            else -> "d3d9,d3d10,d3d10_1,d3d10core,d3d11,dxgi,d3d12,d3d12core=n,b"
        }
        return GraphicsSetup(true, "DLL grafis " + profile + " dipasang ke prefix.", overrides)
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
