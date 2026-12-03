package com.pcgame.launcher

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream
import java.util.zip.GZIPInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import com.github.luben.zstd.ZstdInputStream
import android.system.Os

/**
 * Installs runtime archives only after SHA-256, path-safety and component-layout checks.
 * TAR symlinks are retained safely inside the staged guest root filesystem.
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
    fun installZip(uri: Uri, component: String, expectedSha256: String): Result =
        installArchive(uri, component, expectedSha256, "zip")

    @Synchronized
    fun installArchive(uri: Uri, component: String, expectedSha256: String, format: String): Result {
        val input = context.contentResolver.openInputStream(uri)
            ?: return Result(false, "Tidak dapat membaca arsip.")
        return input.use { installArchive(it, component, expectedSha256, format) }
    }

    @Synchronized
    fun installArchive(input: java.io.InputStream, component: String, expectedSha256: String, format: String): Result {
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
        val archive = File(layout.staging, "${target.id}.upload.archive")
        val unpacked = File(stage, "payload")
        val backup = File(layout.staging, "${target.id}.backup")
        try {
            layout.prepare()
            deleteTree(stage); archive.delete(); deleteTree(backup)
            val digest = MessageDigest.getInstance("SHA-256")
            var copied = 0L
            input.use { source ->
                FileOutputStream(archive).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = source.read(buffer)
                        if (n < 0) break
                        copied += n
                        if (copied > MAX_ARCHIVE_BYTES) error("Arsip melebihi batas 2 GiB.")
                        digest.update(buffer, 0, n)
                        output.write(buffer, 0, n)
                    }
                    output.fd.sync()
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(expectedSha256, ignoreCase = true))
                error("SHA-256 tidak cocok. Arsip ditolak. Aktual: $actual")

            check(unpacked.mkdirs()) { "Tidak dapat membuat direktori staging." }
            when (format.trim().lowercase(Locale.ROOT)) {
                "zip" -> extractZip(archive, unpacked)
                "tar.xz" -> extractTar(archive, unpacked, "tar.xz")
                "tar.zst", "tar.zstd" -> extractTar(archive, unpacked, "tar.zst")
                "tar.gz", "tgz" -> extractTar(archive, unpacked, "tar.gz")
                else -> error("Format arsip tidak didukung: $format")
            }
            verifyPayload(target.id, unpacked)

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


    private fun verifyPayload(component: String, root: File) {
        when (component) {
            "proot" -> verifyElf(File(root, "proot"), 183, "PRoot harus berupa ELF Android ARM64.")
            "linux-rootfs" -> {
                check(File(root, "bin/sh").isFile) { "Rootfs tidak memiliki /bin/sh." }
                check(File(root, "etc/os-release").isFile) { "Rootfs tidak memiliki /etc/os-release." }
            }
            "box64" -> {
                verifyElf(File(root, "box64"), 183, "Box64 harus berupa ELF Linux AArch64.")
                verifyElf(File(root, "pcgame-elf-smoke"), 62, "Fixture harus berupa ELF x86_64.")
                check(File(root, "box64-mediatek.box64rc").isFile) { "Profil Box64 MediaTek tidak ditemukan." }
            }
            "wine-11" -> {
                verifyElf(File(root, "bin/wine"), 62, "Wine harus berupa ELF Linux x86_64.")
                check(File(root, "bin/wine64").exists()) { "Symlink kompatibilitas wine64 tidak ditemukan." }
                check(File(root, "lib/box64/ld-linux-x86-64.so.2").isFile) {
                    "Dynamic loader x86_64 untuk Box64 tidak ditemukan."
                }
            }
            "dxvk" -> {
                verifyPeX64(File(root, "x64/d3d11.dll"))
                verifyPeX64(File(root, "x64/dxgi.dll"))
            }
            "vkd3d-proton" -> verifyPeX64(File(root, "x64/d3d12.dll"))
            else -> Unit
        }
    }

    private fun verifyElf(file: File, expectedMachine: Int, message: String) {
        if (!file.isFile) error("Payload ELF tidak ditemukan: ${file.name}")
        RandomAccessFile(file, "r").use { raf ->
            if (raf.length() < 20 || raf.readUnsignedByte() != 0x7f ||
                raf.readUnsignedByte() != 0x45 || raf.readUnsignedByte() != 0x4c ||
                raf.readUnsignedByte() != 0x46) error(message)
            raf.seek(18)
            val machine = raf.readUnsignedByte() or (raf.readUnsignedByte() shl 8)
            if (machine != expectedMachine) error(message)
        }
    }

    private fun verifyPeX64(file: File) {
        if (!file.isFile) error("DLL grafis tidak ditemukan: ${file.name}")
        RandomAccessFile(file, "r").use { raf ->
            if (raf.length() < 64 || raf.readUnsignedByte() != 0x4d || raf.readUnsignedByte() != 0x5a)
                error("DLL bukan file PE: ${file.name}")
            raf.seek(0x3c)
            val peOffset = raf.readUnsignedByte() or (raf.readUnsignedByte() shl 8) or
                (raf.readUnsignedByte() shl 16) or (raf.readUnsignedByte() shl 24)
            if (peOffset < 0 || peOffset + 6 > raf.length()) error("Header PE tidak valid: ${file.name}")
            raf.seek(peOffset.toLong())
            val signature = ByteArray(4)
            raf.readFully(signature)
            if (signature[0] != 0x50.toByte() || signature[1] != 0x45.toByte() ||
                signature[2] != 0.toByte() || signature[3] != 0.toByte())
                error("Signature PE tidak valid: ${file.name}")
            val machine = raf.readUnsignedByte() or (raf.readUnsignedByte() shl 8)
            if (machine != 0x8664) error("DLL bukan PE x86_64: ${file.name}")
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

    private fun extractTar(archive: File, destination: File, format: String) {
        val raw = FileInputStream(archive).buffered()
        val decoded = when (format) {
            "tar.xz" -> XZCompressorInputStream(raw, true)
            "tar.zst" -> ZstdInputStream(raw)
            "tar.gz" -> GZIPInputStream(raw)
            else -> error("Kompresi TAR tidak dikenal.")
        }
        val pendingHardLinks = ArrayList<Pair<File, String>>()
        val seen = HashSet<String>()
        var entries = 0
        var expanded = 0L
        TarArchiveInputStream(decoded).use { tar ->
            while (true) {
                val entry = tar.nextTarEntry ?: break
                entries++
                if (entries > MAX_ENTRIES) error("Arsip TAR memiliki terlalu banyak entri.")
                val name = entry.name
                if (!safeEntryName(name)) error("Path TAR tidak aman: $name")
                val normalized = name.removeSuffix("/")
                if (!seen.add(normalized)) error("Entri TAR duplikat: $name")
                val out = File(destination, normalized)
                ensureInside(destination, out)
                when {
                    entry.isDirectory -> {
                        check(out.exists() || out.mkdirs()) { "Gagal membuat direktori TAR." }
                        out.setReadable(true, true)
                        out.setWritable(true, true)
                        out.setExecutable(true, true)
                    }
                    entry.isSymbolicLink -> {
                        val link = entry.linkName
                        if (link.isEmpty() || link.startsWith("\\\\") ||
                            link.contains('\\') || link.contains(':')) {
                            error("Target symlink tidak aman: $name -> $link")
                        }
                        // Absolute Linux symlinks belong to the guest rootfs.
                        // Rewrite them relative to staging so they cannot target Android paths.
                        val safeTarget = if (link.startsWith("/")) {
                            val guestTarget = File(destination, link.removePrefix("/"))
                            ensureInside(destination, guestTarget)
                            out.parentFile.canonicalFile.toPath()
                                .relativize(guestTarget.canonicalFile.toPath()).toString()
                        } else {
                            val resolved = File(out.parentFile, link)
                            ensureInside(destination, resolved)
                            link
                        }
                        check(out.parentFile?.exists() == true || out.parentFile?.mkdirs() == true) {
                            "Gagal membuat direktori symlink."
                        }
                        Os.symlink(safeTarget, out.absolutePath)
                    }
                    entry.isLink -> {
                        val link = entry.linkName
                        if (!safeEntryName(link)) error("Hardlink TAR tidak aman: $name -> $link")
                        pendingHardLinks.add(out to link)
                    }
                    entry.isFile -> {
                        check(out.parentFile?.exists() == true || out.parentFile?.mkdirs() == true) {
                            "Gagal membuat direktori file TAR."
                        }
                        FileOutputStream(out).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var fileBytes = 0L
                            while (true) {
                                val n = tar.read(buffer)
                                if (n < 0) break
                                fileBytes += n
                                expanded += n
                                if (fileBytes > MAX_FILE_BYTES || expanded > MAX_EXPANDED_BYTES)
                                    error("Ukuran hasil ekstraksi TAR melampaui batas.")
                                output.write(buffer, 0, n)
                            }
                            output.fd.sync()
                        }
                        out.setReadable(true, true)
                        out.setWritable(true, true)
                        if ((entry.mode and 0b001001001) != 0 ||
                            out.name in EXECUTABLE_NAMES || out.name.startsWith("ld-linux")) {
                            out.setExecutable(true, true)
                        }
                    }
                    else -> {
                        // Device nodes and FIFOs are not created inside Android app storage.
                        // PRoot supplies the Android /dev and /proc mounts at runtime.
                        if (entry.isCharacterDevice || entry.isBlockDevice || entry.isFIFO) continue
                        error("Tipe entri TAR tidak didukung: $name")
                    }
                }
            }
        }
        pendingHardLinks.forEach { (link, targetName) ->
            val targetFile = File(destination, targetName)
            ensureInside(destination, targetFile)
            if (!targetFile.isFile) error("Target hardlink tidak ditemukan: $targetName")
            check(link.parentFile?.exists() == true || link.parentFile?.mkdirs() == true) {
                "Gagal membuat direktori hardlink."
            }
            targetFile.inputStream().use { input ->
                FileOutputStream(link).use { output -> input.copyTo(output) }
            }
            link.setReadable(true, true)
            link.setWritable(true, true)
            if (targetFile.canExecute()) link.setExecutable(true, true)
        }
        if (entries == 0) error("Arsip TAR kosong.")
    }

    private fun ensureInside(root: File, candidate: File) {
        val rootPath = root.canonicalFile.path
        val candidatePath = candidate.canonicalFile.path
        if (candidatePath != rootPath && !candidatePath.startsWith(rootPath + File.separator))
            error("Path arsip keluar dari direktori staging.")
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
