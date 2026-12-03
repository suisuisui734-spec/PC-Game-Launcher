package com.pcgame.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.File
import java.util.UUID

data class GameEntry(val id: String, val name: String, val executable: File)

class GameLibrary(private val context: Context) {
    private val prefs = context.getSharedPreferences("pcgame_library", Context.MODE_PRIVATE)
    private val gamesRoot = File(context.filesDir, "pcgame/games")

    @Synchronized
    fun importGame(uri: Uri): GameEntry {
        if (!gamesRoot.exists() && !gamesRoot.mkdirs()) error("Tidak dapat membuat direktori game.")
        val displayName = try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        } catch (_: Exception) { null } ?: "Windows-game.exe"
        require(displayName.lowercase().endsWith(".exe")) { "Pilih file executable Windows .exe." }
        val id = UUID.randomUUID().toString()
        val dir = File(gamesRoot, id)
        check(dir.mkdirs()) { "Tidak dapat membuat direktori game." }
        val exe = File(dir, "game.exe")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: error("File tidak dapat dibaca.")
            input.use { source -> exe.outputStream().use { target -> source.copyTo(target) } }
            check(exe.isFile && exe.length() > 0L) { "File game kosong atau gagal disalin." }
            File(dir, "game.name").writeText(displayName)
            File(dir, "game.executable-source").writeText("game.exe")
            prefs.edit().putString("selected_game_id", id).apply()
            return GameEntry(id, displayName, exe)
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
    }

    /**
     * Copies a complete SAF directory tree while preserving relative paths.
     * The first discovered .exe is mirrored to game.exe for the existing launcher contract.
     */
    @Synchronized
    fun importGameFolder(treeUri: Uri): GameEntry {
        if (!gamesRoot.exists() && !gamesRoot.mkdirs()) error("Tidak dapat membuat direktori game.")
        val id = UUID.randomUUID().toString()
        val dir = File(gamesRoot, id)
        check(dir.mkdirs()) { "Tidak dapat membuat direktori game." }
        try {
            val rootDocumentId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocumentId)
            val rootName = queryDocumentName(rootUri) ?: "Windows game"
            var firstExe: File? = null
            var copiedFiles = 0
            copyTreeDocument(treeUri, rootUri, dir, "", onFileCopied = { file ->
                copiedFiles++
                if (firstExe == null && file.extension.equals("exe", ignoreCase = true)) firstExe = file
            })
            val sourceExe = firstExe ?: error("Folder tidak berisi file .exe.")
            val launcherExe = File(dir, "game.exe")
            if (sourceExe.canonicalFile != launcherExe.canonicalFile) {
                sourceExe.inputStream().use { input ->
                    launcherExe.outputStream().use { output -> input.copyTo(output) }
                }
            }
            check(launcherExe.isFile && launcherExe.length() > 0L) { "Executable utama gagal disalin." }
            File(dir, "game.name").writeText(rootName)
            File(dir, "game.executable-source").writeText(sourceExe.relativeTo(dir).path)
            File(dir, "game.imported-file-count").writeText(copiedFiles.toString())
            prefs.edit().putString("selected_game_id", id).apply()
            return GameEntry(id, rootName, launcherExe)
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
    }

    private fun copyTreeDocument(
        treeUri: Uri,
        documentUri: Uri,
        destination: File,
        relativePath: String,
        onFileCopied: (File) -> Unit
    ) {
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val documentId = DocumentsContract.getDocumentId(documentUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
        val children = context.contentResolver.query(childrenUri, columns, null, null, null)
            ?: error("Tidak dapat membaca isi folder game.")
        children.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeColumn = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val childId = cursor.getString(idColumn)
                val rawName = cursor.getString(nameColumn) ?: "unnamed"
                val safeName = rawName.replace("/", "_").replace("\\\\", "_")
                    .filter { it >= ' ' && it.code != 0 }
                    .ifBlank { "unnamed" }
                val childMime = cursor.getString(mimeColumn)
                val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                val childRelative = if (relativePath.isEmpty()) safeName else "$relativePath/$safeName"
                val target = File(destination, childRelative)
                check(target.canonicalPath.startsWith(destination.canonicalPath + File.separator)) {
                    "Nama file tidak valid pada folder game."
                }
                if (childMime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    check(target.mkdirs() || target.isDirectory) { "Gagal membuat subfolder: $safeName" }
                    copyTreeDocument(treeUri, childUri, destination, childRelative, onFileCopied)
                } else {
                    target.parentFile?.let { check(it.mkdirs() || it.isDirectory) }
                    val input = context.contentResolver.openInputStream(childUri)
                        ?: error("File tidak dapat dibaca: $childRelative")
                    input.use { source -> target.outputStream().use { output -> source.copyTo(output) } }
                    check(target.isFile) { "Gagal menyalin: $childRelative" }
                    onFileCopied(target)
                }
            }
        }
    }

    private fun queryDocumentName(uri: Uri): String? {
        return context.contentResolver.query(
            uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    fun games(): List<GameEntry> {
        if (!gamesRoot.isDirectory) return emptyList()
        return gamesRoot.listFiles()?.filter { it.isDirectory }?.mapNotNull { dir ->
            val launcherExe = File(dir, "game.exe")
            val sourcePath = File(dir, "game.executable-source")
                .takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.isNotEmpty() } ?: "game.exe"
            val sourceExe = File(dir, sourcePath)
            val safeExe = try {
                sourceExe.canonicalPath.startsWith(dir.canonicalPath + File.separator) &&
                    sourceExe.isFile
            } catch (_: Exception) { false }
            if (!launcherExe.isFile || !safeExe) null else GameEntry(
                dir.name,
                File(dir, "game.name").takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { "Windows game" } ?: "Windows game",
                sourceExe
            )
        }?.sortedBy { it.name.lowercase() } ?: emptyList()
    }

    /** Returns every PE executable inside an imported game directory. */
    fun executables(id: String): List<File> {
        val dir = File(gamesRoot, id).canonicalFile
        require(dir.path.startsWith(gamesRoot.canonicalFile.path + File.separator)) {
            "ID game tidak valid."
        }
        if (!dir.isDirectory) return emptyList()
        return dir.walkTopDown().filter { file ->
            file.isFile && file.extension.equals("exe", ignoreCase = true) &&
                try { file.canonicalPath.startsWith(dir.path + File.separator) } catch (_: Exception) { false }
        }.sortedBy { it.relativeTo(dir).invariantSeparatorsPath.lowercase() }.toList()
    }

    /** Sets the actual game executable chosen by the user, not merely the first EXE found. */
    fun setExecutable(id: String, executable: File): GameEntry {
        val dir = File(gamesRoot, id).canonicalFile
        val candidate = executable.canonicalFile
        require(candidate.isFile && candidate.extension.equals("exe", ignoreCase = true) &&
            candidate.path.startsWith(dir.path + File.separator)) {
            "Executable harus berupa file .exe di dalam folder game yang diimpor."
        }
        File(dir, "game.executable-source").writeText(candidate.relativeTo(dir).invariantSeparatorsPath)
        return game(id) ?: error("Game tidak ditemukan setelah executable dipilih.")
    }

    fun game(id: String): GameEntry? = games().firstOrNull { it.id == id }
    fun selectedId(): String? = prefs.getString("selected_game_id", null)
    fun select(id: String) { if (game(id) != null) prefs.edit().putString("selected_game_id", id).apply() }
    fun selectedGame(): GameEntry? = selectedId()?.let { game(it) }

    fun remove(id: String): Boolean {
        val dir = File(gamesRoot, id)
        if (!dir.canonicalPath.startsWith(gamesRoot.canonicalPath + File.separator)) return false
        val ok = dir.deleteRecursively()
        if (selectedId() == id) prefs.edit().remove("selected_game_id").apply()
        return ok
    }

    companion object {
        const val PICK_GAME_REQUEST = 4101
        const val PICK_GAME_FOLDER_REQUEST = 4102

        fun pickerIntent() = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }

        fun folderPickerIntent() = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
    }
}
