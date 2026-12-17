package br.com.nossacasa

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class PendingLocalEntry(
    val type: String,
    val id: String,
    val title: String,
    val amountMinor: Long = 0,
    val category: String = "",
    val frequency: String = "daily",
    val ownerId: String = ""
)

internal object PendingLocalStore {
    private const val PREFS = "nossa_casa_pending"
    private const val KEY = "entries"

    fun all(context: Context, ownerId: String): List<PendingLocalEntry> {
        if (ownerId.isBlank()) return emptyList()
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val type = item.optString("type")
                val id = item.optString("id")
                val title = item.optString("title")
                if (type in setOf("task", "shopping", "event", "expense", "habit", "budget") && id.isNotBlank() && title.isNotBlank())
                    PendingLocalEntry(type, id, title, item.optLong("amountMinor"), item.optString("category"), item.optString("frequency", "daily"), item.optString("ownerId")) .takeIf { it.ownerId == ownerId } else null
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun put(context: Context, entry: PendingLocalEntry, ownerId: String) {
        if (ownerId.isBlank()) return
        val entries = all(context, ownerId).filterNot { it.id == entry.id }.toMutableList()
        entries.add(entry.copy(ownerId = ownerId))
        write(context, entries)
    }

    @Synchronized
    fun remove(context: Context, id: String) {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val remaining = runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { array.optJSONObject(it) }.filterNot { it.optString("id") == id }
        }.getOrDefault(emptyList())
        val out = JSONArray()
        remaining.forEach { out.put(it) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, out.toString()).apply()
    }

    private fun write(context: Context, entries: List<PendingLocalEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(JSONObject().put("type", entry.type).put("id", entry.id).put("title", entry.title)
                .put("amountMinor", entry.amountMinor).put("category", entry.category).put("frequency", entry.frequency).put("ownerId", entry.ownerId))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
    }
}
