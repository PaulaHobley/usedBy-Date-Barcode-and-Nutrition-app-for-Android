package au.com.usedbydate

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class SavedFoodStore(context: Context) {
    private val preferences = context.getSharedPreferences("saved foods", Context.MODE_PRIVATE)

    fun all(): List<FoodProduct> = runCatching {
        val array = JSONArray(preferences.getString("items", "[]"))
        buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("name").takeIf { it.isNotBlank() } ?: continue
                val categories = buildList {
                    val values = item.optJSONArray("categories") ?: JSONArray()
                    for (j in 0 until values.length()) values.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                }
                add(FoodProduct(
                    name = name, brand = item.optString("brand").takeIf { it.isNotBlank() },
                    quantity = item.optString("quantity").takeIf { it.isNotBlank() },
                    barcode = item.optString("barcode"), nutriScore = item.optString("nutriScore").takeIf { it.isNotBlank() },
                    novaGroup = item.optInt("novaGroup").takeIf { item.has("novaGroup") },
                    additiveCount = item.optInt("additiveCount").takeIf { item.has("additiveCount") },
                    categories = categories, stores = item.optString("stores").takeIf { it.isNotBlank() },
                    nutrition = FoodNutrition.fromSaved(item)
                ))
            }
        }
    }.getOrDefault(emptyList())

    fun contains(barcode: String): Boolean = all().any { it.barcode == barcode }

    fun toggle(product: FoodProduct): Boolean {
        val foods = all().toMutableList()
        val existing = foods.indexOfFirst { it.barcode == product.barcode }
        val saved: Boolean
        if (existing >= 0) { foods.removeAt(existing); saved = false }
        else { foods.add(product); saved = true }
        val array = JSONArray()
        foods.forEach { food ->
            array.put(JSONObject().apply {
                put("barcode", food.barcode); put("name", food.name)
                food.brand?.let { put("brand", it) }; food.quantity?.let { put("quantity", it) }
                food.nutriScore?.let { put("nutriScore", it) }; food.novaGroup?.let { put("novaGroup", it) }
                food.additiveCount?.let { put("additiveCount", it) }; food.stores?.let { put("stores", it) }
                put("nutrition", food.nutrition.toJson())
                put("categories", JSONArray(food.categories))
            })
        }
        preferences.edit().putString("items", array.toString()).apply()
        return saved
    }
}
