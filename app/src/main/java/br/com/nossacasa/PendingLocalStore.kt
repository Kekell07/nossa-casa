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
    val ownerId: String = "",
    val dueDate: String? = null,
    val priority: String = "normal",
    val assignedTo: String? = null,
    val eventDate: String? = null,
    val eventTime: String? = null,
    val recurrence: String = "none",
    val customRecurrence: String? = null,
    val isReminder: Boolean = false,
    val reminderMinutesBefore: Int? = null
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
                    PendingLocalEntry(type, id, title, item.optLong("amountMinor"), item.optString("category"), item.optString("frequency", "daily"), item.optString("ownerId"), item.optString("dueDate").takeIf { it.isNotBlank() }, item.optString("priority", "normal"), item.optString("assignedTo").takeIf { it.isNotBlank() }, item.optString("eventDate").takeIf { it.isNotBlank() }, item.optString("eventTime").takeIf { it.isNotBlank() }, item.optString("recurrence", "none"), item.optString("customRecurrence").takeIf { it.isNotBlank() }, item.optBoolean("isReminder", false), item.optInt("reminderMinutesBefore", -1).takeIf { it >= 0 }) .takeIf { it.ownerId == ownerId } else null
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun put(context: Context, entry: PendingLocalEntry, ownerId: String) {
        if (ownerId.isBlank()) return
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val out = JSONArray()
        runCatching {
            val current = JSONArray(raw)
            for (index in 0 until current.length()) {
                val item = current.optJSONObject(index) ?: continue
                if (item.optString("ownerId") != ownerId || item.optString("id") != entry.id) out.put(item)
            }
        }
        val owned = entry.copy(ownerId = ownerId)
        out.put(JSONObject().put("type", owned.type).put("id", owned.id).put("title", owned.title)
            .put("amountMinor", owned.amountMinor).put("category", owned.category)
            .put("frequency", owned.frequency).put("ownerId", owned.ownerId).put("dueDate", owned.dueDate).put("priority", owned.priority) .put("assignedTo", owned.assignedTo).put("eventDate", owned.eventDate).put("eventTime", owned.eventTime).put("recurrence", owned.recurrence).put("customRecurrence", owned.customRecurrence).put("isReminder", owned.isReminder).put("reminderMinutesBefore", owned.reminderMinutesBefore))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, out.toString()).apply()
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
                .put("amountMinor", entry.amountMinor).put("category", entry.category).put("frequency", entry.frequency).put("ownerId", entry.ownerId).put("dueDate", entry.dueDate).put("priority", entry.priority) .put("assignedTo", entry.assignedTo).put("eventDate", entry.eventDate).put("eventTime", entry.eventTime).put("recurrence", entry.recurrence).put("customRecurrence", entry.customRecurrence).put("isReminder", entry.isReminder).put("reminderMinutesBefore", entry.reminderMinutesBefore))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
    }
}
