package au.com.usedbydate

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.util.Locale

data class FoodProduct(
    val name: String,
    val brand: String?,
    val quantity: String?,
    val barcode: String,
    val nutriScore: String?,
    val novaGroup: Int?,
    val additiveCount: Int?,
    val categories: List<String>,
    val stores: String?,
    val nutrition: FoodNutrition
)

data class FoodAlternative(val product: FoodProduct, val broaderCategory: String?)

object OpenFoodFacts {
    private const val BASE = "https://world.openfoodfacts.org"
    private const val FIELDS = "product_name,product_name_en,brands,quantity,code,nutriscore_grade,nutriscore_score,nutriscore_version,nova_group,additives_n,categories_tags,countries_tags,stores,nutriments,serving_size,serving_quantity,serving_quantity_unit,product_quantity_unit"

    suspend fun lookup(barcode: String, countryCode: String): FoodProduct? = withContext(Dispatchers.IO) {
        val url = "$BASE/api/v3.4/product/$barcode?cc=${enc(countryCode.lowercase(Locale.ROOT))}&lc=en&fields=$FIELDS"
        val root = request(url, allowMissing = true)
        root?.optJSONObject("product")?.let { parseProduct(it, barcode) }
    }

    suspend fun findAlternatives(product: FoodProduct, countryCode: String): List<FoodAlternative> =
        withContext(Dispatchers.IO) {
            val currentGrade = product.nutriScore ?: return@withContext emptyList()
            val country = countryTag(countryCode)
            val categories = product.categories.map { it.substringAfter("en:") }
                .filter { it.matches(Regex("[a-z0-9][a-z0-9-]*")) }.distinct().asReversed()
            // Skip generic ancestors such as “plant-based foods” when broadening the search.
            val searchCategories = categories.take(minOf(3, maxOf(1, categories.size - 2)))
            val matches = linkedMapOf<String, FoodAlternative>()
            for ((index, category) in searchCategories.withIndex()) {
                ensureActive()
                val query = listOf(
                    "categories_tags_en=${enc(category)}",
                    "countries_tags_en=${enc(country)}",
                    "sort_by=nutriscore_score", "page_size=60",
                    "fields=$FIELDS"
                ).joinToString("&")
                val root = checkNotNull(request("$BASE/api/v2/search?$query"))
                val products = root.optJSONArray("products") ?: throw IOException("Invalid food search result")
                for (position in 0 until products.length()) {
                    val item = products.optJSONObject(position) ?: continue
                    val code = item.stringOrNull("code") ?: continue
                    if (code.trimStart('0') == product.barcode.trimStart('0') || code in matches) continue
                    if (item.optJSONArray("countries_tags").strings().none { it == "en:$country" }) continue
                    val alternative = parseProduct(item, code) ?: continue
                    val grade = alternative.nutriScore ?: continue
                    val betterGrade = grade < currentGrade
                    val betterScore = grade == currentGrade &&
                        alternative.nutrition.scoreVersion == product.nutrition.scoreVersion &&
                        product.nutrition.scoreVersion != null &&
                        alternative.nutrition.score?.let { score ->
                            product.nutrition.score?.let { score < it }
                        } == true
                    if (!betterGrade && !betterScore) continue
                    matches[code] = FoodAlternative(alternative, if (index == 0) null else category.replace('-', ' '))
                }
                if (matches.isNotEmpty()) break
            }
            matches.values.sortedWith(compareBy<FoodAlternative> { it.broaderCategory != null }
                .thenBy { it.product.nutriScore }
                .thenBy { it.product.nutrition.score?.takeIf { _ -> it.product.nutrition.scoreVersion == product.nutrition.scoreVersion } ?: Int.MAX_VALUE }
                .thenBy { it.product.name }).take(10)
        }

    private fun request(url: String, allowMissing: Boolean = false): JSONObject? {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("User-Agent", "UseByDateAndroid/0.2")
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            if (allowMissing && status == 404) return null
            if (status !in 200..299) throw IOException("Open Food Facts returned HTTP $status")
            return JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private fun parseProduct(item: JSONObject, barcode: String): FoodProduct? {
        val name = item.stringOrNull("product_name_en") ?: item.stringOrNull("product_name") ?: return null
        return FoodProduct(
            name = name,
            brand = item.stringOrNull("brands"),
            quantity = item.stringOrNull("quantity"),
            barcode = barcode,
            nutriScore = item.stringOrNull("nutriscore_grade")?.lowercase(Locale.ROOT)
                ?.takeIf { it.length == 1 && it[0] in 'a'..'e' },
            novaGroup = item.optInt("nova_group").takeIf { it in 1..4 },
            additiveCount = item.optInt("additives_n", -1).takeIf { it >= 0 },
            categories = item.optJSONArray("categories_tags").strings(),
            stores = item.stringOrNull("stores"),
            nutrition = FoodNutrition.fromProduct(item)
        )
    }

    private fun countryTag(code: String): String {
        val special = mapOf("US" to "united-states", "GB" to "united-kingdom", "KR" to "south-korea",
            "KP" to "north-korea", "CZ" to "czechia", "CI" to "cote-d-ivoire")
        val name = Locale("", code).getDisplayCountry(Locale.ENGLISH)
        return special[code] ?: Normalizer.normalize(name, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-')
    }

    private fun enc(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}
