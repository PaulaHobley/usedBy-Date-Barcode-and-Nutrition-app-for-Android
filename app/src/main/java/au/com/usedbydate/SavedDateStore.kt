package au.com.usedbydate

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class SavedDate(val id: String, val foodName: String, val date: LocalDate, val kind: DateKind)

class SavedDateStore(context: Context) {
    private val preferences = context.getSharedPreferences("saved dates", Context.MODE_PRIVATE)

    fun all(): List<SavedDate> = runCatching {
        val array = JSONArray(preferences.getString("items", "[]"))
        buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val date = runCatching { LocalDate.parse(item.optString("date")) }.getOrNull() ?: continue
                val kind = runCatching { DateKind.valueOf(item.optString("kind")) }.getOrDefault(DateKind.OTHER)
                add(SavedDate(item.optString("id"), item.optString("foodName"), date, kind))
            }
        }.sortedBy { it.date }
    }.getOrDefault(emptyList())

    fun add(foodName: String, date: LocalDate, kind: DateKind) {
        val items = JSONArray()
        all().forEach { items.put(toJson(it)) }
        items.put(toJson(SavedDate("${System.currentTimeMillis()}-${items.length()}", foodName, date, kind)))
        preferences.edit().putString("items", items.toString()).apply()
    }

    fun remove(id: String) {
        val items = JSONArray()
        all().filterNot { it.id == id }.forEach { items.put(toJson(it)) }
        preferences.edit().putString("items", items.toString()).apply()
    }

    private fun toJson(item: SavedDate) = JSONObject().apply {
        put("id", item.id); put("foodName", item.foodName); put("date", item.date.toString()); put("kind", item.kind.name)
    }
}
