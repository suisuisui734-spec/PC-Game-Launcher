package com.pcgame.launcher

import android.content.Context
import java.io.File

/** Creates private directories only; it never fabricates runtime binaries. */
class RuntimeLayout(context: Context) {
    val root = File(context.filesDir, "pcgame")
    val bin = File(root, "bin")
    val rootfs = File(root, "rootfs")
    val runtimes = File(root, "runtimes")
    val prefixes = File(root, "prefixes")
    val games = File(root, "games")
    val cache = File(root, "cache")
    val logs = File(root, "logs")
    val staging = File(root, "staging")
    val wineTests = File(runtimes, "wine-tests")

    fun prepare(): List<File> {
        val dirs = listOf(root, bin, rootfs, runtimes, prefixes, games, cache, logs, staging,
            File(runtimes, "wine-11"), File(runtimes, "box64"),
            File(runtimes, "dxvk"), File(runtimes, "vkd3d-proton"),
            File(runtimes, "wined3d"), wineTests, File(prefixes, "default"))
        dirs.forEach { check(it.exists() || it.mkdirs()) { "Cannot create ${it.absolutePath}" } }
        return dirs
    }
}
