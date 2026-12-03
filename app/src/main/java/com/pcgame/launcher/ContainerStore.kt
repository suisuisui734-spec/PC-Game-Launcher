package com.pcgame.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Persistent Winlator-style containers. A container owns one Wine prefix and can host many games. */
data class PcContainer(
    val id: String,
    val name: String,
    val graphics: String = "auto",
    val resolution: String = "1280x720",
    val controls: String = "touch",
    val audio: String = "default"
)

class ContainerStore(context: Context, private val layout: RuntimeLayout) {
    private val prefs = context.getSharedPreferences("pcgame_containers", Context.MODE_PRIVATE)
    private val lock = Any()

    init {
        synchronized(lock) {
            if (all().isEmpty()) create("Default")
        }
    }

    fun all(): List<PcContainer> = synchronized(lock) {
        val raw = prefs.getString("items", "[]") ?: "[]"
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            PcContainer(
                id = item.optString("id"),
                name = item.optString("name", "Container"),
                graphics = item.optString("graphics", "auto"),
                resolution = item.optString("resolution", "1280x720"),
                controls = item.optString("controls", "touch"),
                audio = item.optString("audio", "default")
            ).takeIf { it.id.matches(Regex("[A-Za-z0-9_-]{1,64}")) }
        }
    }

    fun get(id: String): PcContainer? = all().firstOrNull { it.id == id }

    fun selected(): PcContainer? {
        val id = prefs.getString("selected", null)
        return id?.let(::get) ?: all().firstOrNull()
    }

    fun select(id: String): PcContainer {
        val item = get(id) ?: error("Container tidak ditemukan.")
        prefs.edit().putString("selected", id).apply()
        return item
    }

    fun create(name: String): PcContainer = synchronized(lock) {
        val clean = name.trim().take(40).ifBlank { "Container" }
        val item = PcContainer(UUID.randomUUID().toString().replace("-", ""), clean)
        val current = all()
        save(current + item)
        File(layout.prefixes, item.id).mkdirs()
        prefs.edit().putString("selected", item.id).apply()
        item
    }

    fun update(item: PcContainer): PcContainer = synchronized(lock) {
        require(get(item.id) != null) { "Container tidak ditemukan." }
        require(item.graphics in setOf("auto", "dxvk", "vkd3d", "dxvk-vkd3d", "wined3d"))
        require(item.resolution in setOf("854x480", "960x540", "1280x720", "1600x900", "1920x1080"))
        save(all().map { if (it.id == item.id) item else it })
        item
    }

    fun delete(id: String): Boolean = synchronized(lock) {
        val entries = all()
        if (entries.size <= 1 || entries.none { it.id == id }) return false
        val prefix = File(layout.prefixes, id).canonicalFile
        require(prefix.parentFile == layout.prefixes.canonicalFile)
        val removed = prefix.deleteRecursively()
        if (!removed) return false
        save(entries.filterNot { it.id == id })
        if (prefs.getString("selected", null) == id) {
            prefs.edit().putString("selected", entries.first { it.id != id }.id).apply()
        }
        true
    }

    private fun save(items: List<PcContainer>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id); put("name", item.name)
                put("graphics", item.graphics); put("resolution", item.resolution)
                put("controls", item.controls); put("audio", item.audio)
            })
        }
        prefs.edit().putString("items", array.toString()).apply()
    }
}
