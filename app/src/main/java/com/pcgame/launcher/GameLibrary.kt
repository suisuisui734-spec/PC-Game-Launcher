package com.pcgame.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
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
            prefs.edit().putString("selected_game_id", id).apply()
            return GameEntry(id, displayName, exe)
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
    }

    fun games(): List<GameEntry> {
        if (!gamesRoot.isDirectory) return emptyList()
        return gamesRoot.listFiles()?.filter { it.isDirectory }?.mapNotNull { dir ->
            val exe = File(dir, "game.exe")
            if (!exe.isFile) null else GameEntry(
                dir.name,
                File(dir, "game.name").takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { "Windows game" } ?: "Windows game",
                exe
            )
        }?.sortedBy { it.name.lowercase() } ?: emptyList()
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
        fun pickerIntent() = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
    }
}
