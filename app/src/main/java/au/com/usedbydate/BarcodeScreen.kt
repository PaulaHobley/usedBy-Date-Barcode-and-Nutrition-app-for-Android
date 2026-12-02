package au.com.usedbydate

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun BarcodeScreen(
    countryCode: String,
    savedFoods: SavedFoodStore,
    feedback: Feedback,
    announce: (String) -> Unit,
    onBack: () -> Unit
) {
    var scanning by remember { mutableStateOf(true) }
    var cameraReady by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf(false) }
    var targetSeenAt by remember { mutableStateOf<Long?>(null) }
    var isLookingUp by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var manualBarcode by remember { mutableStateOf("") }
    var manualItem by remember { mutableStateOf("") }
    var currentProduct by remember { mutableStateOf<FoodProduct?>(null) }
    var isSaved by remember { mutableStateOf(false) }
    var alternatives by remember { mutableStateOf<List<FoodAlternative>>(emptyList()) }
    var comparisonStatus by remember { mutableStateOf("") }
    var comparisonJob by remember { mutableStateOf<Job?>(null) }
    var isComparing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val country = countryName(countryCode)

    fun clearProduct() {
        comparisonJob?.cancel()
        isComparing = false
        comparisonStatus = ""
        alternatives = emptyList()
        currentProduct = null
        isSaved = false
    }

    fun lookup(code: String, fromCamera: Boolean) {
        if (isLookingUp || (fromCamera && !scanning)) return
        scanning = false
        cameraReady = false
        targetSeenAt = null
        clearProduct()
        isLookingUp = true
        result = if (fromCamera) "Barcode captured. Looking up the product." else "Looking up the barcode."
        if (fromCamera) feedback.productFound()
        announce(result)
        scope.launch {
            val product = try {
                OpenFoodFacts.lookup(code, countryCode)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                isLookingUp = false
                result = "Open Food Facts is unavailable right now. Try looking up the barcode again."
                manualBarcode = code
                feedback.warning()
                announce(result)
                return@launch
            }

            isLookingUp = false
            if (product == null) {
                result = "Open Food Facts has no product information for barcode $code."
                feedback.warning()
            } else {
                currentProduct = product
                isSaved = savedFoods.contains(product.barcode)
                result = buildString {
                    append("${product.name}.")
                    product.brand?.let { append(" Brand $it.") }
                    product.quantity?.let { append(" Pack size $it.") }
                    append(" ${product.ratingSummary()}")
                }
            }
            announce(result)
        }
    }

    ScreenColumn("Identify a packaged item", onBack) {
        Text("Move the package slowly past the rear camera. Pulses get faster when a likely barcode is detected. The capture chime means the barcode was read.")
        if (scanning) CameraGate {
            CameraPanel(
                CameraMode.BARCODE,
                onBarcode = { lookup(it, fromCamera = true) },
                onPotentialBarcode = { targetSeenAt = SystemClock.elapsedRealtime() },
                onReady = { cameraReady = true },
                onError = { cameraError = true; announce("Could not start the camera.") }
            )
        }
        ScanCues(cameraReady, feedback, targetSeenAt) { scanning && cameraReady }
        if (cameraError && scanning) Text("Could not start the camera. Enter the barcode below, or reopen the scanner.")
        if (result.isNotBlank()) Text(result, style = MaterialTheme.typography.bodyLarge)
        if (!scanning && !isLookingUp) {
            OutlinedButton(onClick = {
                clearProduct()
                result = ""
                cameraError = false
                scanning = true
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Scan another barcode") }
        }

        currentProduct?.let { product ->
            key(product.barcode) {
                var showRating by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { showRating = !showRating },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(if (showRating) "Hide rating explanation" else "Explain these ratings")
                }
                if (showRating) {
                    Text(NUTRI_SCORE_EXPLANATION)
                    product.additiveCount?.let { Text("Open Food Facts records $it additives for this product.") }
                    TextButton(onClick = { announce("${product.ratingSummary()} $NUTRI_SCORE_EXPLANATION") }) {
                        Text("Hear rating explanation")
                    }
                }
                NutritionDetails(product.nutrition, announce)
                TextButton(onClick = {
                    isSaved = savedFoods.toggle(product)
                    announce(if (isSaved) "${product.name} saved to favourites." else "${product.name} removed from favourites.")
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(if (isSaved) "Remove from favourites" else "Save to favourites")
                }
            }

            when {
                product.categories.isEmpty() -> Text("Open Food Facts has no category for this product, so a similar product search is unavailable.")
                product.nutriScore == null -> Text("A Nutri-Score is needed to look for higher-rated alternatives.")
                else -> Button(onClick = {
                    isComparing = true
                    alternatives = emptyList()
                    comparisonStatus = "Searching for higher-rated alternatives in $country."
                    comparisonJob = scope.launch {
                        try {
                            alternatives = OpenFoodFacts.findAlternatives(product, countryCode)
                            comparisonStatus = if (alternatives.isEmpty()) {
                                "No higher-rated alternatives were found in Open Food Facts for $country."
                            } else {
                                val count = alternatives.size
                                "Found $count higher-rated ${if (count == 1) "alternative" else "alternatives"} listed for $country."
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            comparisonStatus = "Could not complete the alternatives search. Try again shortly."
                        }
                        isComparing = false
                        announce(comparisonStatus)
                    }
                }, enabled = !isComparing, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(if (isComparing) "Finding alternatives" else "Find higher-rated alternatives")
                }
            }
            if (comparisonStatus.isNotEmpty()) Text(comparisonStatus)
            if (alternatives.isNotEmpty()) {
                Text("Retailer names come from Open Food Facts. Check with the retailer for stock.")
                alternatives.forEach { alternative ->
                    key(alternative.product.barcode) { AlternativeCard(product, alternative, announce) }
                }
            }
        }
        OutlinedTextField(value = manualBarcode, onValueChange = { manualBarcode = it.filter { digit -> digit in '0'..'9' } },
            label = { Text("Enter barcode digits") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth())
        Button(onClick = { lookup(manualBarcode, fromCamera = false) }, enabled = !isLookingUp && manualBarcode.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Look up barcode") }
        OutlinedTextField(value = manualItem, onValueChange = { manualItem = it },
            label = { Text("Item name if not found") }, modifier = Modifier.fillMaxWidth())
        if (manualItem.isNotBlank()) Text("Item entered: $manualItem")
    }
}

@Composable
fun NutritionDetails(nutrition: FoodNutrition, announce: (String) -> Unit, collapsed: Boolean = false) {
    var expanded by remember { mutableStateOf(!collapsed) }
    if (collapsed) {
        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(if (expanded) "Hide nutrition breakdown" else "Show nutrition breakdown")
        }
    }
    if (!expanded) return
    Text("Nutrition breakdown", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    if (nutrition.per100.isEmpty() && nutrition.perServing.isEmpty()) {
        Text("Open Food Facts has no nutrition amounts for this product.")
        return
    }
    val groups = buildList {
        if (nutrition.per100.isNotEmpty()) add("Per ${nutrition.basisLabel}" to nutrition.per100)
        if (nutrition.perServing.isNotEmpty()) {
            val serving = nutrition.servingSize?.let { "Per serving, $it" } ?: "Per serving"
            add(serving to nutrition.perServing)
        }
    }
    val lines = groups.map { (label, values) ->
        label to values.map { (nutrient, value) -> "${nutrient.label}, ${nutrient.amount(value)}" }
    }
    for ((label, amounts) in lines) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        amounts.forEach { Text(it) }
    }
    TextButton(onClick = {
        announce(lines.joinToString(". ") { (label, amounts) -> "$label. ${amounts.joinToString(". ")}" } + ".")
    }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Hear nutrition breakdown") }
    Text("Amounts come from Open Food Facts. A missing nutrient has no recorded value.")
}

@Composable
private fun AlternativeCard(base: FoodProduct, alternative: FoodAlternative, announce: (String) -> Unit) {
    val product = alternative.product
    val grade = product.nutriScore?.uppercase(Locale.ROOT)
    val original = base.nutriScore?.uppercase(Locale.ROOT)
    val comparison = buildList {
        if (grade != original) add("Nutri-Score $grade compared with $original for ${base.name}.")
        else add("Both are grade $grade. This product has a more favourable underlying Nutri-Score.")
        alternative.broaderCategory?.let { add("Broader category match, $it.") }
        if (product.nutrition.volumeBasis == base.nutrition.volumeBasis) {
            for (nutrient in listOf(Nutrient.SODIUM, Nutrient.SUGARS, Nutrient.SATURATED_FAT, Nutrient.FIBRE)) {
                val originalAmount = base.nutrition.per100[nutrient] ?: continue
                val amount = product.nutrition.per100[nutrient] ?: continue
                if (amount == originalAmount) continue
                val change = if (amount < originalAmount) "less" else "more"
                add("${nutrient.label}, ${nutrient.amount(amount)} versus ${nutrient.amount(originalAmount)} per ${product.nutrition.basisLabel}. This product has $change.")
            }
        }
    }.joinToString(" ")
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(product.name, style = MaterialTheme.typography.titleMedium)
            product.brand?.let { Text("Brand $it") }
            Text(comparison)
            Text(product.stores?.let { "Retailers listed: $it." } ?: "Open Food Facts lists no retailer for this product.")
            OutlinedButton(onClick = { announce("${product.name}. $comparison") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text("Hear comparison for ${product.name}")
            }
            NutritionDetails(product.nutrition, announce, collapsed = true)
        }
    }
}
