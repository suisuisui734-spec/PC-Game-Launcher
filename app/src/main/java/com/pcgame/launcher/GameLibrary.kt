package com.pcgame.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Stores a persistable SAF URI; this does not copy or execute the selected file. */
class GameLibrary(context: Context) {
    private val prefs = context.getSharedPreferences("pcgame_library", Context.MODE_PRIVATE)

    fun remember(uri: Uri, displayName: String?) {
        prefs.edit().putString("selected_game_uri", uri.toString())
            .putString("selected_game_name", displayName ?: "Windows game").apply()
    }

    fun selectedUri(): Uri? = prefs.getString("selected_game_uri", null)?.let(Uri::parse)
    fun selectedName(): String = prefs.getString("selected_game_name", null) ?: "No game selected"

    companion object {
        const val PICK_GAME_REQUEST = 4101
        fun pickerIntent() = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
    }
}
