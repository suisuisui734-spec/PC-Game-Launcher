package com.pcgame.launcher

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Installs user-supplied ZIP payloads only after SHA-256 verification.
 * ZIP entries are written as regular files; archive symlinks are never created.
 */
class RuntimePayloadInstaller(private val context: Context, private val layout: RuntimeLayout) {
    data class Result(val installed: Boolean, val message: String)

    private data class Target(val id: String, val directory: File)
    private fun target(component: String): Target? {
        val id = component.trim().lowercase(Locale.ROOT)
        val dir = when (id) {
            "proot" -> layout.bin
            "linux-rootfs" -> layout.rootfs
            "box64" -> File(layout.rootfs, "usr/bin/box64-runtime")
            "wine-11" -> File(layout.rootfs, "opt/wine")
            "wine-smoke" -> layout.wineTests
            "dxvk", "vkd3d-proton", "wined3d" -> File(layout.runtimes, id)
            else -> return null
        }
        return Target(id, dir)
    }

    @Synchronized
    fun installZip(uri: Uri, component: String, expectedSha256: String): Result {
        val target = target(component) ?: return Result(false, "ID komponen tidak diizinkan.")
        if (!expectedSha256.matches(Regex("[0-9a-fA-F]{64}")))
            return Result(false, "SHA-256 harus berisi tepat 64 karakter heksadesimal.")

        // The rootfs is the parent filesystem for Box64 and Wine. Never allow
        // those payloads to be installed before it exists, and never replace
        // an existing rootfs after dependent components have been installed.
        if (target.id == "box64" || target.id == "wine-11") {
            if (!layout.rootfs.isDirectory)
                return Result(false, "Pasang linux-rootfs terlebih dahulu sebelum ${target.id}.")
        }
        if (target.id == "linux-rootfs" && layout.rootfs.isDirectory) {
            val hasBox64 = File(layout.rootfs, "usr/bin/box64-runtime/box64").exists()
            val hasWine = File(layout.rootfs, "opt/wine").exists()
            if (hasBox64 || hasWine)
                return Result(false, "Rootfs berisi komponen Box64/Wine. Pemasangan ulang ditolak agar runtime tidak terhapus.")
        }

        val stage = File(layout.staging, "install-${target.id}")
        val archive = File(layout.staging, "${target.id}.upload.zip")
        val unpacked = File(stage, "payload")
        val backup = File(layout.staging, "${target.id}.backup")
        try {
            layout.prepare()
            deleteTree(stage); archive.delete(); deleteTree(backup)
            val digest = MessageDigest.getInstance("SHA-256")
            var copied = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(archive).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        copied += n
                        if (copied > MAX_ARCHIVE_BYTES) error("Arsip melebihi batas 2 GiB.")
                        digest.update(buffer, 0, n)
                        output.write(buffer, 0, n)
                    }
                    output.fd.sync()
                }
            } ?: error("Tidak dapat membaca arsip.")
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(expectedSha256, ignoreCase = true))
                error("SHA-256 tidak cocok. Arsip ditolak. Aktual: $actual")

            check(unpacked.mkdirs()) { "Tidak dapat membuat direktori staging." }
            extractZip(archive, unpacked)

            val parent = target.directory.parentFile ?: error("Direktori target tidak valid.")
            check(parent.exists() || parent.mkdirs()) { "Tidak dapat membuat direktori target." }
            if (target.directory.exists()) {
                check(target.directory.renameTo(backup)) { "Tidak dapat mencadangkan komponen lama." }
            }
            if (!unpacked.renameTo(target.directory)) {
                if (backup.exists()) backup.renameTo(target.directory)
                error("Tidak dapat memindahkan payload ke direktori final.")
            }
            deleteTree(backup)
            return Result(true, "Payload ${target.id} terpasang dan SHA-256 cocok: $actual")
        } catch (e: Exception) {
            return Result(false, "Pemasangan gagal: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            archive.delete()
            deleteTree(stage)
            if (backup.exists() && !target.directory.exists()) backup.renameTo(target.directory)
        }
    }

    private fun extractZip(archive: File, destination: File) {
        var entries = 0
        var expanded = 0L
        val seen = HashSet<String>()
        ZipInputStream(FileInputStream(archive).buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries++
                if (entries > MAX_ENTRIES) error("Arsip memiliki terlalu banyak entri.")
                val name = entry.name
                if (!safeEntryName(name)) error("Path ZIP tidak aman: $name")
                val normalized = name.removeSuffix("/")
                if (!seen.add(normalized)) error("Entri ZIP duplikat: $name")
                val out = File(destination, normalized)
                val root = destination.canonicalFile
                val canonical = out.canonicalFile
                if (canonical != root && !canonical.path.startsWith(root.path + File.separator))
                    error("Path ZIP keluar dari direktori staging.")
                if (entry.isDirectory) {
                    check(out.exists() || out.mkdirs()) { "Gagal membuat direktori arsip." }
                } else {
                    check(out.parentFile?.exists() == true || out.parentFile?.mkdirs() == true) {
                        "Gagal membuat direktori file."
                    }
                    FileOutputStream(out).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var fileBytes = 0L
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            fileBytes += n
                            expanded += n
                            if (fileBytes > MAX_FILE_BYTES || expanded > MAX_EXPANDED_BYTES)
                                error("Ukuran hasil ekstraksi melampaui batas.")
                            output.write(buffer, 0, n)
                        }
                        output.fd.sync()
                    }
                    out.setReadable(true, true)
                    out.setWritable(true, true)
                    val base = name.substringAfterLast('/')
                    if (base in EXECUTABLE_NAMES || base.startsWith("ld-linux"))
                        out.setExecutable(true, true)
                }
                zip.closeEntry()
            }
        }
        if (entries == 0) error("Arsip ZIP kosong.")
    }

    private fun safeEntryName(name: String): Boolean {
        if (name.isEmpty() || name.startsWith("/") || name.startsWith("\\") ||
            name.contains('\\') || name.contains(':') || name.indexOf('\u0000') >= 0) return false
        val parts = name.removeSuffix("/").split('/')
        return parts.isNotEmpty() && parts.all { it.isNotEmpty() && it != "." && it != ".." }
    }

    private fun deleteTree(file: File) {
        if (file.isDirectory) file.listFiles()?.forEach { deleteTree(it) }
        file.delete()
    }

    companion object {
        private val EXECUTABLE_NAMES = setOf("proot", "box64", "pcgame-elf-smoke", "wine", "wine64", "wine-preloader", "wineserver")
        private const val MAX_ARCHIVE_BYTES = 2L * 1024 * 1024 * 1024
        private const val MAX_EXPANDED_BYTES = 4L * 1024 * 1024 * 1024
        private const val MAX_FILE_BYTES = 1024L * 1024 * 1024
        private const val MAX_ENTRIES = 50_000
    }
}
