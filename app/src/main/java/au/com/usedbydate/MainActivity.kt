package au.com.usedbydate

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.Locale

private enum class Page { HOME, DATE, BARCODE, PRODUCE, SETTINGS, SAVED, SAVED_DATES }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { UsedByDateApp() }
    }
}

@Composable
private fun UsedByDateApp() {
    val context = LocalContext.current
    val view = LocalView.current
    val preferences = remember { context.getSharedPreferences("app", 0) }
    val feedback = remember { Feedback(context) }
    val savedFoods = remember { SavedFoodStore(context) }
    val savedDates = remember { SavedDateStore(context) }
    val feedbackPreferences = remember { context.getSharedPreferences("feedback", 0) }
    val haptics = remember { mutableStateOf(feedbackPreferences.getBoolean("haptics", true)) }
    val sounds = remember { mutableStateOf(feedbackPreferences.getBoolean("sounds", true)) }
    val supportedCountries = remember { Locale.getISOCountries().toSet() }
    val countryCode = remember { mutableStateOf(preferences.getString("country", null)?.takeIf { it in supportedCountries } ?: Locale.getDefault().country.takeIf { it in supportedCountries } ?: "AU") }
    val themeChoice = remember { mutableStateOf(runCatching { ThemeChoice.valueOf(preferences.getString("theme", "SYSTEM")!!) }.getOrDefault(ThemeChoice.SYSTEM)) }
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeChoice.value) {
        ThemeChoice.SYSTEM -> systemDark
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
    }
    var ttsStatus by remember { mutableStateOf<Int?>(null) }
    var pendingSpeech by remember { mutableStateOf<String?>(null) }
    val tts = remember { TextToSpeech(context) { status -> ttsStatus = status } }
    LaunchedEffect(ttsStatus) {
        if (ttsStatus == TextToSpeech.SUCCESS) {
            tts.language = Locale.forLanguageTag("en-AU")
            pendingSpeech?.let { tts.speak(it, TextToSpeech.QUEUE_FLUSH, null, "usedbydate-feedback") }
        }
        if (ttsStatus != null) pendingSpeech = null
    }
    DisposableEffect(Unit) { onDispose { tts.shutdown(); feedback.close() } }
    val announce: (String) -> Unit = { message ->
        val manager = context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager
        when {
            manager.isEnabled && manager.isTouchExplorationEnabled -> view.announceForAccessibility(message)
            ttsStatus == TextToSpeech.SUCCESS -> tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "usedbydate-feedback")
            ttsStatus == null -> pendingSpeech = message
        }
    }

    UsedByDateTheme(dark) {
        var page by remember { mutableStateOf(Page.HOME) }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when (page) {
                Page.HOME -> HomeScreen(
                    onDate = { page = Page.DATE }, onBarcode = { page = Page.BARCODE },
                    onProduce = { page = Page.PRODUCE }, onSettings = { page = Page.SETTINGS }, onSaved = { page = Page.SAVED }, onSavedDates = { page = Page.SAVED_DATES }
                )
                Page.DATE -> DateScanScreen(savedDates, feedback, announce, { page = Page.HOME })
                Page.BARCODE -> BarcodeScreen(countryCode.value, savedFoods, feedback, announce, { page = Page.HOME })
                Page.PRODUCE -> ProduceScreen(feedback, announce, { page = Page.HOME })
                Page.SAVED -> SavedFoodsScreen(savedFoods, announce, { page = Page.HOME })
                Page.SAVED_DATES -> SavedDatesScreen(savedDates, announce, { page = Page.HOME })
                Page.SETTINGS -> SettingsScreen(
                    choice = themeChoice.value,
                    countryCode = countryCode.value,
                    haptics = haptics,
                    sounds = sounds,
                    onTheme = { choice ->
                        themeChoice.value = choice
                        preferences.edit().putString("theme", choice.name).apply()
                    }, onCountry = { code -> countryCode.value = code; preferences.edit().putString("country", code).apply() },
                    onBack = { page = Page.HOME }, onHaptics = feedback::setHaptics, onSounds = feedback::setSounds
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(onDate: () -> Unit, onBarcode: () -> Unit, onProduce: () -> Unit, onSettings: () -> Unit, onSaved: () -> Unit, onSavedDates: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Use By Date", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { heading() })
        Text("Choose what you want to do. Each action has a spoken label.", style = MaterialTheme.typography.bodyLarge)
        AppButton("Scan a package date", "Find use by, best before, packed on and other printed dates", onDate)
        AppButton("Identify a packaged item", "Scan its barcode and look up the product name", onBarcode)
        AppButton("Check produce photo", "Get guidance about lighting and focus", onProduce)
        AppButton("Saved foods", "Hear products you saved for later", onSaved)
        AppButton("Saved package dates", "Review the dates you have saved", onSavedDates)
        OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Settings") }
    }
}

@Composable
private fun AppButton(title: String, hint: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp)) {
        Column(Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(hint, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun ScreenColumn(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) { Text("Back to home") }
        Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { heading() })
        content()
    }
}

@Composable
internal fun CameraGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    if (granted) content() else {
        Text("Camera access is needed for this scan. You can still go back without granting it.")
        Button(onClick = { request.launch(Manifest.permission.CAMERA) }, modifier = Modifier.heightIn(min = 56.dp)) { Text("Allow camera access") }
    }
}

@Composable
private fun DateScanScreen(savedDates: SavedDateStore, feedback: Feedback, announce: (String) -> Unit, onBack: () -> Unit) {
    var candidate by remember { mutableStateOf<DateCandidate?>(null) }
    var selectedKind by remember { mutableStateOf(DateKind.OTHER) }
    var previousDate by remember { mutableStateOf<DateCandidate?>(null) }
    var previousDateAt by remember { mutableLongStateOf(0L) }
    var targetSeenAt by remember { mutableStateOf<Long?>(null) }
    var cameraReady by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf(false) }
    var itemName by remember { mutableStateOf("") }
    var savedMessage by remember { mutableStateOf("") }
    val scanBuffer = remember { DateScanBuffer(retentionMillis = 1_200L) }
    fun handleText(text: String) {
        if (candidate != null || text.isBlank()) return
        val now = SystemClock.elapsedRealtime()
        val direct = DateTextParser.find(text).firstOrNull()
        val nearbyText = scanBuffer.add(text, now)
        if (direct != null || DateTextParser.hasDateHint(text)) targetSeenAt = now
        if (direct == null) return
        val result = if (direct.kind == DateKind.OTHER) {
            DateTextParser.find(nearbyText).firstOrNull { it.date == direct.date && it.kind != DateKind.OTHER } ?: direct
        } else direct
        val previous = previousDate
        val matches = previous?.date == result.date &&
            (previous.kind == result.kind || previous.kind == DateKind.OTHER) &&
            now - previousDateAt <= 1_200L
        if (matches) {
            candidate = result
            selectedKind = result.kind
            cameraReady = false
            feedback.dateFound()
            announce(if (result.kind == DateKind.OTHER) {
                "${result.spokenText()}. Label unclear. Choose the label before saving."
            } else result.spokenText())
        } else {
            previousDate = result
            previousDateAt = now
        }
    }
    ScreenColumn("Scan a package date", onBack) {
        Text("Move the packet slowly past the rear camera. Pulses get faster when likely date text is detected. Hold still for the capture chime and spoken date.")
        if (candidate == null) CameraGate {
            CameraPanel(CameraMode.DATE, onText = ::handleText, onReady = { cameraReady = true },
                onError = { cameraError = true; announce("Could not start the camera.") })
        }
        ScanCues(cameraReady, feedback, targetSeenAt) { cameraReady && candidate == null }
        if (cameraError && candidate == null) Text("Could not start the camera. Go back and reopen the scanner to try again.")
        candidate?.let { found ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val dateSpoken = found.date.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("en", "AU")))
                    Text("${selectedKind.spokenLabel}: $dateSpoken", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(onClick = { announce("${selectedKind.spokenLabel}, $dateSpoken") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Hear date again") }
                    Text("Source text: ${found.source}")
                    if (found.kind == DateKind.OTHER) {
                        Text("I found a date but couldn’t confidently read its label. Choose the label before saving.")
                        DateKind.entries.forEach { kind ->
                            if (kind != DateKind.OTHER) {
                                Row(Modifier.fillMaxWidth().selectable(selected = selectedKind == kind, role = Role.RadioButton, onClick = { selectedKind = kind }), horizontalArrangement = Arrangement.Start) {
                                    RadioButton(selected = selectedKind == kind, onClick = null)
                                    Text(kind.spokenLabel, modifier = Modifier.padding(top = 12.dp))
                                }
                            }
                        }
                    }
                    OutlinedTextField(value = itemName, onValueChange = { itemName = it }, label = { Text("Product name (optional)") }, modifier = Modifier.fillMaxWidth())
                    Button(onClick = {
                        val name = itemName.ifBlank { "Food item" }
                        val datePhrase = "${selectedKind.spokenLabel}, $dateSpoken"
                        savedDates.add(name, found.date, selectedKind)
                        savedMessage = "Saved $name, $datePhrase."
                        feedback.saved()
                        announce(savedMessage)
                    }, enabled = selectedKind != DateKind.OTHER, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Save this date") }
                    OutlinedButton(onClick = {
                        candidate = null
                        previousDate = null
                        targetSeenAt = null
                        cameraError = false
                        savedMessage = ""
                        selectedKind = DateKind.OTHER
                        scanBuffer.clear()
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Keep scanning") }
                }
            }
        }
        if (savedMessage.isNotEmpty()) Text(savedMessage, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ProduceScreen(feedback: Feedback, announce: (String) -> Unit, onBack: () -> Unit) {
    var photoStatus by remember { mutableStateOf("") }
    var photoQualityGood by remember { mutableStateOf(false) }
    ScreenColumn("Check produce photo", onBack) {
        Text("Centre one piece of produce close to the rear camera and hold the phone steady. A local check will look for blur, darkness and glare and give retake guidance.")
        CameraGate {
            CameraPanel(CameraMode.PRODUCE, onPhoto = { bitmap ->
                val check = PhotoQualityChecker.assess(bitmap)
                photoStatus = check.guidance
                photoQualityGood = check.isUsable
                if (check.isUsable) feedback.productFound() else feedback.warning()
                announce(check.guidance)
            })
        }
        if (photoStatus.isNotBlank()) Text(photoStatus, style = MaterialTheme.typography.bodyLarge)
        if (photoQualityGood) Text("Freshness assessment: not available yet. This is a photo quality result only, not an assessment of food condition or safety.")
    }
}

@Composable
private fun SavedFoodsScreen(store: SavedFoodStore, announce: (String) -> Unit, onBack: () -> Unit) {
    var foods by remember { mutableStateOf(store.all()) }
    ScreenColumn("Saved foods", onBack) {
        if (foods.isEmpty()) Text("You have not saved any foods yet. Scan a barcode and choose Save to favourites.")
        foods.forEach { food ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(food.name, style = MaterialTheme.typography.titleLarge)
                    food.brand?.let { Text("Brand: $it") }
                    val rating = food.ratingSummary()
                    Text(rating)
                    NutritionDetails(food.nutrition, announce, collapsed = true)
                    OutlinedButton(onClick = {
                        val message = "${food.name}. $rating"
                        announce(message)
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Hear product rating") }
                    TextButton(onClick = {
                        store.toggle(food)
                        foods = store.all()
                        announce("${food.name} removed from saved foods.")
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Remove ${food.name} from saved foods") }
                }
            }
        }
    }
}

@Composable
private fun SavedDatesScreen(store: SavedDateStore, announce: (String) -> Unit, onBack: () -> Unit) {
    var dates by remember { mutableStateOf(store.all()) }
    val formatter = remember { java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("en", "AU")) }
    ScreenColumn("Saved package dates", onBack) {
        if (dates.isEmpty()) Text("No package dates saved yet. Scan a date and choose Save this date.")
        dates.forEach { item ->
            val spoken = "${item.foodName}. ${item.kind.spokenLabel}, ${item.date.format(formatter)}."
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(item.foodName, style = MaterialTheme.typography.titleLarge)
                    Text("${item.kind.spokenLabel}: ${item.date.format(formatter)}")
                    OutlinedButton(onClick = { announce(spoken) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Hear saved date") }
                    TextButton(onClick = {
                        store.remove(item.id)
                        dates = store.all()
                        announce("Saved date for ${item.foodName} removed.")
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Remove saved date for ${item.foodName}") }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    choice: ThemeChoice, countryCode: String, haptics: MutableState<Boolean>, sounds: MutableState<Boolean>,
    onTheme: (ThemeChoice) -> Unit, onCountry: (String) -> Unit, onBack: () -> Unit,
    onHaptics: (Boolean) -> Unit, onSounds: (Boolean) -> Unit
) {
    var countryDialog by remember { mutableStateOf(false) }
    ScreenColumn("Settings", onBack) {
        Text("Colour theme", style = MaterialTheme.typography.titleLarge)
        ThemeChoice.entries.forEach { option ->
            Row(Modifier.fillMaxWidth().selectable(selected = choice == option, role = Role.RadioButton, onClick = { onTheme(option) }), horizontalArrangement = Arrangement.Start) {
                RadioButton(selected = choice == option, onClick = null)
                Text(option.name.lowercase().replaceFirstChar(Char::uppercase), modifier = Modifier.padding(top = 12.dp))
            }
        }
        Text("Country for product recommendations", style = MaterialTheme.typography.titleLarge)
        Text("Selected country: ${countryName(countryCode)}")
        OutlinedButton(onClick = { countryDialog = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Choose country") }
        if (countryDialog) CountryChoiceDialog(countryCode, onSelect = { onCountry(it); countryDialog = false }, onDismiss = { countryDialog = false })
        Text("Feedback cues", style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Vibration cues", modifier = Modifier.padding(top = 12.dp))
            Switch(checked = haptics.value, onCheckedChange = { haptics.value = it; onHaptics(it) }, modifier = Modifier.semantics { contentDescription = "Vibration cues" })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Sound cues", modifier = Modifier.padding(top = 12.dp))
            Switch(checked = sounds.value, onCheckedChange = { sounds.value = it; onSounds(it) }, modifier = Modifier.semantics { contentDescription = "Sound cues" })
        }
        Text("The scanner plays a start sound, then repeats a soft tick and vibration while searching. Pulses speed up when a likely date or barcode is detected. A distinct chime and stronger vibration mark capture.")
    }
}

@Composable
private fun CountryChoiceDialog(selectedCode: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val countries = remember {
        Locale.getISOCountries().map { code -> code to Locale("", code).getDisplayCountry(Locale.ENGLISH) }
            .filter { it.second.isNotBlank() }
            .sortedBy { it.second.lowercase(Locale.ROOT) }
    }
    val filtered = countries.filter { it.second.contains(query, ignoreCase = true) || it.first.contains(query, ignoreCase = true) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Choose country", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search countries") }, modifier = Modifier.fillMaxWidth())
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(filtered.size) { index ->
                        val (code, name) = filtered[index]
                        TextButton(onClick = { onSelect(code) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(if (code == selectedCode) "$name, selected" else name, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Cancel") }
            }
        }
    }
}

internal fun countryName(code: String): String = Locale("", code).getDisplayCountry(Locale.ENGLISH).ifBlank { code }
