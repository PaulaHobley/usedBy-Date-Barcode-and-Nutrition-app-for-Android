package android.speech.tts
import android.content.Context
import android.media.AudioAttributes
import java.util.Locale
abstract class UtteranceProgressListener {
    abstract fun onStart(id: String?)
    abstract fun onDone(id: String?)
    abstract fun onError(id: String?)
    open fun onError(id: String?, errorCode: Int) = onError(id)
}
class TextToSpeech(context: Context, val init: (Int) -> Unit) {
    var listener: UtteranceProgressListener? = null
    val calls = mutableListOf<Pair<String, String>>()
    var result = SUCCESS
    var language = LANG_AVAILABLE
    var stopped = false
    init { last = this }
    fun setLanguage(locale: Locale) = language
    fun setAudioAttributes(attributes: AudioAttributes) {}
    fun setOnUtteranceProgressListener(value: UtteranceProgressListener) { listener = value }
    fun speak(text: String, mode: Int, params: Any?, id: String): Int { calls.add(text to id); return result }
    fun stop() { stopped = true }
    fun shutdown() { stopped = true }
    companion object {
        lateinit var last: TextToSpeech
        const val SUCCESS = 0; const val ERROR = -1; const val LANG_AVAILABLE = 0; const val QUEUE_FLUSH = 0
    }
}
