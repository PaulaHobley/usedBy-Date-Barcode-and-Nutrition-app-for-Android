package au.com.usedbydate

import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

enum class Nutrient(val key: String, val label: String, val unit: String, val multiplier: Double = 1.0) {
    ENERGY_KJ("energy-kj", "Energy", "kilojoules"),
    ENERGY_KCAL("energy-kcal", "Energy", "calories"),
    PROTEIN("proteins", "Protein", "grams"),
    FAT("fat", "Total fat", "grams"),
    SATURATED_FAT("saturated-fat", "Saturated fat", "grams"),
    CARBS("carbohydrates", "Carbohydrate", "grams"),
    SUGARS("sugars", "Total sugars", "grams"),
    FIBRE("fiber", "Fibre", "grams"),
    SODIUM("sodium", "Sodium", "milligrams", 1_000.0),
    SALT("salt", "Salt", "grams"),
    POTASSIUM("potassium", "Potassium", "milligrams", 1_000.0),
    CALCIUM("calcium", "Calcium", "milligrams", 1_000.0),
    IRON("iron", "Iron", "milligrams", 1_000.0);

    fun amount(value: Double): String {
        val scaled = value * multiplier
        val formatted = if (scaled > 0 && scaled < 0.01) "less than 0.01" else
            NumberFormat.getNumberInstance(Locale.forLanguageTag("en-AU")).apply {
                maximumFractionDigits = 2
            }.format(scaled)
        return "$formatted $unit"
    }
}

data class FoodNutrition(
    val per100: Map<Nutrient, Double> = emptyMap(),
    val perServing: Map<Nutrient, Double> = emptyMap(),
    val servingSize: String? = null,
    val volumeBasis: Boolean = false,
    val score: Int? = null,
    val scoreVersion: String? = null
) {
    val basisLabel: String get() = if (volumeBasis) "100 millilitres" else "100 grams"

    fun toJson(): JSONObject = JSONObject().apply {
        put("per100", JSONObject(per100.mapKeys { it.key.key }))
        put("perServing", JSONObject(perServing.mapKeys { it.key.key }))
        put("servingSize", servingSize)
        put("volumeBasis", volumeBasis)
        put("score", score)
        put("scoreVersion", scoreVersion)
    }

    companion object {
        fun fromProduct(item: JSONObject): FoodNutrition {
            val facts = item.optJSONObject("nutriments")
            val servingSize = item.stringOrNull("serving_size")
            return FoodNutrition(
                per100 = nutrientValues(facts, "_100g"),
                perServing = if (servingSize != null || (item.numberOrNull("serving_quantity") ?: 0.0) > 0) {
                    nutrientValues(facts, "_serving")
                } else emptyMap(),
                servingSize = servingSize,
                volumeBasis = item.stringOrNull("product_quantity_unit") == "ml" ||
                    (item.stringOrNull("product_quantity_unit") == null &&
                        item.stringOrNull("serving_quantity_unit") == "ml"),
                score = item.optInt("nutriscore_score", Int.MIN_VALUE).takeUnless { it == Int.MIN_VALUE },
                scoreVersion = item.stringOrNull("nutriscore_version")
            )
        }

        fun fromSaved(item: JSONObject): FoodNutrition {
            val stored = item.optJSONObject("nutrition")
            if (stored == null) return FoodNutrition(per100 = buildMap {
                item.numberOrNull("sugar")?.let { put(Nutrient.SUGARS, it) }
                item.numberOrNull("carbs")?.let { put(Nutrient.CARBS, it) }
            })
            return FoodNutrition(
                per100 = nutrientValues(stored.optJSONObject("per100"), ""),
                perServing = nutrientValues(stored.optJSONObject("perServing"), ""),
                servingSize = stored.stringOrNull("servingSize"),
                volumeBasis = stored.optBoolean("volumeBasis"),
                score = stored.optInt("score", Int.MIN_VALUE).takeUnless { it == Int.MIN_VALUE },
                scoreVersion = stored.stringOrNull("scoreVersion")
            )
        }

        private fun nutrientValues(json: JSONObject?, suffix: String): Map<Nutrient, Double> = buildMap {
            for (nutrient in Nutrient.entries) {
                val key = nutrient.key + suffix
                val value = json?.numberOrNull(key) ?: if (nutrient == Nutrient.ENERGY_KJ) {
                    json?.numberOrNull("energy$suffix")
                } else null
                if (value != null) put(nutrient, value)
            }
        }
    }
}

internal fun JSONObject.stringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).trim().takeIf { it.isNotEmpty() }

internal fun JSONObject.numberOrNull(key: String): Double? =
    optDouble(key).takeIf { it.isFinite() && it >= 0.0 }

internal fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { index ->
        if (isNull(index)) null else optString(index).trim().takeIf { it.isNotEmpty() }
    }

fun FoodProduct.ratingSummary(): String {
    val gradeMeaning = when (nutriScore) {
        "a" -> "most favourable grade"
        "b" -> "second most favourable grade"
        "c" -> "middle grade"
        "d" -> "second least favourable grade"
        "e" -> "least favourable grade"
        else -> null
    }
    val grade = if (gradeMeaning == null) "No Nutri-Score is recorded." else
        "Nutri-Score ${nutriScore?.uppercase(Locale.ROOT)}, $gradeMeaning on the A to E scale."
    val processing = when (novaGroup) {
        1 -> "unprocessed or minimally processed foods"
        2 -> "processed culinary ingredients"
        3 -> "processed foods"
        4 -> "ultra-processed foods"
        else -> null
    }
    val nova = if (processing == null) "No NOVA processing group is recorded." else
        "NOVA group $novaGroup, $processing."
    return "$grade $nova"
}

const val NUTRI_SCORE_EXPLANATION =
    "Nutri-Score compares the nutritional profile of similar foods. It weighs factors such as energy, sugars, saturated fat and salt against factors such as fibre, protein and the proportion of fruit, vegetables and legumes. NOVA describes how the food is processed."
