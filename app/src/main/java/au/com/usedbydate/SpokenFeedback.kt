package au.com.usedbydate

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** A completed date closes the guidance lane until the next scan. Main-thread owner. */
class SpokenFeedback(context: Context, private val fallback: (String) -> Unit,
    private val diagnostic: (String, String) -> Unit = { _, _ -> }) {
    private val main = Handler(Looper.getMainLooper())
    private val timer = Handler(Looper.getMainLooper())
    private val delay = Handler(Looper.getMainLooper())
    private var ready: Boolean? = null
    private var closed = false
    private var sequence = 0L
    private var pending: String? = null
    private var deferred: String? = null
    private var protectedResult = false
    private var guidanceOpen = false
    private var waitingForChime = false
    private var started = false
    private var engine: TextToSpeech? = null

    init {
        engine = TextToSpeech(context.applicationContext) { status -> main.post {
            if (!closed) {
                val tts = engine
                ready = status == TextToSpeech.SUCCESS && tts != null &&
                    listOf(Locale.forLanguageTag("en-AU"), Locale.getDefault(), Locale.ENGLISH)
                        .any { tts.setLanguage(it) >= TextToSpeech.LANG_AVAILABLE }
                tts?.setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) { main.post {
                        if (isCurrent(id)) {
                            started = true
                            timer.removeCallbacksAndMessages(null)
                            diagnostic("speech_start", "utterance=$id")
                            timer.postDelayed({ fail(id, "completion_timeout") }, 45_000)
                        }
                    } }
                    override fun onDone(id: String?) { main.post {
                        if (isCurrent(id)) {
                            diagnostic("speech_done", "utterance=$id")
                            finish()
                        }
                    } }
                    @Deprecated("Required by Android")
                    override fun onError(id: String?) { main.post { fail(id, "engine_error") } }
                    override fun onError(id: String?, errorCode: Int) { main.post { fail(id, "engine_error_$errorCode") } }
                })
                diagnostic("speech_initialised", "ready=$ready")
                if (!waitingForChime) pending?.let { deliver(it) }
            }
        } }
    }

    private fun isCurrent(id: String?) = !closed && pending != null && id == sequence.toString()

    fun beginDateScan() {
        if (!protectedResult) cancel()
        guidanceOpen = true
        diagnostic("scan_speech_begin", "guidance_open")
    }
    fun endDateScan() {
        guidanceOpen = false
        // Navigation must not cancel a completed date still being delivered.
        if (!protectedResult) cancel()
    }
    fun speakGuidance(message: String) {
        if (!guidanceOpen || protectedResult || closed) {
            diagnostic("guidance_suppressed", "result_locked_or_scan_inactive")
            return
        }
        if (pending == null) request(message, false, 0)
    }
    fun speakDate(message: String) {
        guidanceOpen = false
        if (protectedResult && pending == message) return
        request(message, true, 250)
    }
    fun repeatDate(message: String) {
        if (protectedResult) return
        request(message, true, 0)
    }
    fun speak(message: String) {
        if (closed) return
        if (protectedResult) {
            deferred = message
            diagnostic("speech_deferred", "completed_date_has_priority")
            return
        }
        request(message, false, 0)
    }
    private fun request(message: String, result: Boolean, pause: Long) {
        if (closed) return
        cancel()
        protectedResult = result
        pending = message
        started = false
        waitingForChime = pause > 0
        val id = sequence
        diagnostic("speech_request", "utterance=$id result=$result text=$message")
        if (pause > 0) delay.postDelayed({
            if (!closed && sequence == id && pending != null) {
                waitingForChime = false
                deliver(message)
            }
        }, pause) else deliver(message)
    }
    private fun deliver(message: String) {
        timer.removeCallbacksAndMessages(null)
        val id = sequence.toString()
        if (ready == false) { fail(id, "initialisation_failed"); return }
        if (ready == true) {
            val status = engine?.speak(message, TextToSpeech.QUEUE_FLUSH, null, id)
            diagnostic("speech_enqueue", "utterance=$id status=$status")
            if (status == TextToSpeech.ERROR) { fail(id, "enqueue_failed"); return }
        }
        timer.postDelayed({ fail(id, "start_timeout") }, 10_000)
    }
    private fun fail(id: String?, reason: String) {
        if (!isCurrent(id)) return
        val message = pending ?: return
        engine?.stop()
        diagnostic("speech_error", "utterance=$id reason=$reason started=$started")
        // Do not duplicate spoken text if an engine simply omitted onDone.
        if (!started) {
            diagnostic("speech_fallback", "utterance=$id")
            fallback(message)
        }
        finish()
    }
    private fun finish() {
        pending = null
        protectedResult = false
        waitingForChime = false
        timer.removeCallbacksAndMessages(null)
        val next = deferred
        deferred = null
        if (next != null) speak(next)
    }
    private fun cancel() {
        sequence++
        delay.removeCallbacksAndMessages(null)
        timer.removeCallbacksAndMessages(null)
        pending = null
        deferred = null
        protectedResult = false
        waitingForChime = false
        engine?.stop()
    }
    fun close() {
        cancel()
        closed = true
        guidanceOpen = false
        engine?.shutdown()
    }
}
