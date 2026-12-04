package au.com.usedbydate

import android.content.Context
import android.os.SystemClock
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Opt-in local, bounded JSON-lines trace. No network transmission. */
object ScanDiagnostics {
    @Volatile var enabled = false
        private set
    private var file: File? = null
    private var session = ""
    private var event = 0L
    @Synchronized fun configure(context: Context, value: Boolean) {
        if (!value) { record("diagnostics_disabled", ""); enabled = false; return }
        file = File(context.filesDir, "Scanner diagnostics.jsonl")
        session = UUID.randomUUID().toString()
        event = 0
        enabled = true
        record("diagnostics_enabled", "testing_only; text is not a validated result")
    }
    @Synchronized fun record(stage: String, detail: String) {
        if (!enabled) return
        runCatching {
            val target = file ?: return
            if (target.length() > 1_000_000) {
                val previous = File(target.parentFile, "Scanner diagnostics previous.jsonl")
                previous.delete()
                target.renameTo(previous)
            }
            target.appendText(JSONObject().apply {
                put("session", session); put("event", ++event)
                put("elapsed_ms", SystemClock.elapsedRealtime())
                put("stage", stage); put("detail", detail.take(16_000))
            }.toString() + "\n")
        }
    }
}
