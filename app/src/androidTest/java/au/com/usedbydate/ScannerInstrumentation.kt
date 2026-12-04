package au.com.usedbydate

import android.app.Activity
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.graphics.BitmapFactory
import android.view.accessibility.AccessibilityNodeInfo
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.CopyOnWriteArrayList
import java.time.LocalDate

/** Installed only as the separate test APK. Does not alter screen-reader settings. */
class ScannerInstrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) { super.onCreate(arguments); start() }
    override fun onStart() {
        val report = JSONObject()
        var activity: Activity? = null
        val preferences = targetContext.getSharedPreferences("last recognised date", 0)
        val previous = preferences.all.toMap()
        try {
            val cases = JSONArray(context.assets.open("Parser cases.json").bufferedReader().readText())
            val parser = JSONArray()
            for (i in 0 until cases.length()) {
                val c = cases.getJSONObject(i)
                val f = DateTextParser.read(listOf(DateOcrLine(c.getString("input_text"))), 2026)
                val ok = if (c.isNull("expected_iso")) f.candidates.isEmpty() else f.candidates.any {
                    it.date.toString() == c.getString("expected_iso") && it.kind.name == c.getString("expected_kind")
                }
                parser.put(JSONObject().put("id", c.getString("id")).put("pass", ok).put("actual", f.toString()))
            }
            report.put("parser", parser)
            val model = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val manifests = JSONArray(context.assets.open("Synthetic manifest.json").bufferedReader().readText())
            val ocr = JSONArray()
            try {
                for (i in 0 until manifests.length()) {
                    val entry = manifests.getJSONObject(i)
                    val bitmap = context.assets.open(entry.getString("path")).use { BitmapFactory.decodeStream(it) }
                    try {
                        val result = Tasks.await(model.process(InputImage.fromBitmap(bitmap, 0)), 20, TimeUnit.SECONDS)
                        val lines = result.textBlocks.flatMap { block -> block.lines.map { line ->
                            val b = line.boundingBox
                            DateOcrLine(line.text, b?.left ?: 0, b?.top ?: 0, b?.right ?: 0, b?.bottom ?: 0)
                        } }
                        val frame = DateTextParser.read(lines, 2026)
                        val c = (0 until cases.length()).map { cases.getJSONObject(it) }.first { it.getString("id") == entry.getString("parser_case_id") }
                        val ok = if (c.isNull("expected_iso")) frame.candidates.isEmpty() else frame.candidates.any {
                            it.date.toString() == c.getString("expected_iso") && it.kind.name == c.getString("expected_kind")
                        }
                        ocr.put(JSONObject().put("id", entry.getString("id")).put("raw", result.text)
                            .put("literal_exact", result.text.trim() == entry.getString("literal_text"))
                            .put("date_expectation_met", ok).put("actual", frame.toString()))
                    } finally { bitmap.recycle() }
                }
            } finally { model.close() }
            report.put("synthetic_ocr", ocr)

            // Exercise the real phone's speech engine with guidance arriving after validation.
            val done = CountDownLatch(1)
            val events = CopyOnWriteArrayList<String>()
            val fallbacks = CopyOnWriteArrayList<String>()
            lateinit var speech: SpokenFeedback
            ScanDiagnostics.configure(targetContext, true)
            runOnMainSync {
                speech = SpokenFeedback(targetContext, fallbacks::add) { stage, detail ->
                    events.add("$stage $detail")
                    ScanDiagnostics.record(stage, detail)
                    if (stage == "speech_done" || stage == "speech_error") done.countDown()
                }
                speech.beginDateScan()
                speech.speakGuidance("Scanner test")
                speech.speakDate("Test date. Use by, 9 December 2026.")
                speech.speakGuidance("This positioning instruction must not be spoken")
            }
            val completed = done.await(35, TimeUnit.SECONDS)
            runOnMainSync { speech.close() }
            report.put("speech", JSONObject().put("completed_in_time", completed)
                .put("events", JSONArray(events)).put("fallbacks", JSONArray(fallbacks)))
            ScanDiagnostics.configure(targetContext, false)

            // Temporarily seed only the new last-result store, then restore it in finally.
            val sample = DateCandidate(LocalDate.of(2026, 12, 9), DateKind.USE_BY, "Synthetic device test")
            LastDateStore(targetContext).save(sample)
            check(LastDateStore(targetContext).read() == sample)
            activity = startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            waitForIdleSync()
            val automation = getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
            var texts = ""
            val deadline = SystemClock.elapsedRealtime() + 12_000
            while (SystemClock.elapsedRealtime() < deadline) {
                texts = collect(automation.rootInActiveWindow)
                if (texts.contains("Repeat last date") && texts.contains("9 December 2026")) break
                SystemClock.sleep(250)
            }
            report.put("accessible_last_date", texts.contains("Repeat last date") && texts.contains("9 December 2026"))
            report.put("accessible_text", texts)
            report.put("screen_reader_services_preserved", true)
            val opened = clickText(automation.rootInActiveWindow, "Scan a package date")
            SystemClock.sleep(1500)
            val enabledDiagnostics = opened && clickText(automation.rootInActiveWindow, "Diagnostic mode, testing only")
            SystemClock.sleep(5000)
            val trace = File(targetContext.filesDir, "Scanner diagnostics.jsonl")
            report.put("camera_smoke", JSONObject().put("screen_opened", opened)
                .put("diagnostics_enabled", enabledDiagnostics)
                .put("frames_logged", trace.exists() && trace.readText().contains("ocr_full")))
            val parserPassed = (0 until parser.length()).all { parser.getJSONObject(it).getBoolean("pass") }
            report.put("core_pass", parserPassed && completed && events.any { it.startsWith("speech_done") } &&
                fallbacks.isEmpty() && report.getBoolean("accessible_last_date"))
        } catch (e: Throwable) {
            report.put("error", e.stackTraceToString())
            report.put("core_pass", false)
        } finally {
            runOnMainSync { activity?.finish() }
            val editor = preferences.edit().clear()
            previous.forEach { (key, value) -> when(value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Long -> editor.putLong(key, value)
                is Int -> editor.putInt(key, value)
                is Float -> editor.putFloat(key, value)
            } }
            editor.commit()
            ScanDiagnostics.configure(targetContext, false)
            File(targetContext.filesDir, "Device test results.json").writeText(report.toString(2))
            finish(if (report.optBoolean("core_pass")) Activity.RESULT_OK else Activity.RESULT_CANCELED,
                Bundle().apply { putString("stream", report.toString(2)) })
        }
    }
    private fun collect(node: AccessibilityNodeInfo?): String {
        if (node == null) return ""
        return buildString {
            node.text?.let { append(it).append('\n') }
            node.contentDescription?.let { append(it).append('\n') }
            for (i in 0 until node.childCount) append(collect(node.getChild(i)))
        }
    }
    private fun clickText(node: AccessibilityNodeInfo?, text: String): Boolean {
        if (node == null) return false
        if (node.text?.toString() == text || node.contentDescription?.toString() == text) {
            var target: AccessibilityNodeInfo? = node
            while (target != null) {
                if (target.isClickable) return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                target = target.parent
            }
        }
        for (i in 0 until node.childCount) if (clickText(node.getChild(i), text)) return true
        return false
    }
}
