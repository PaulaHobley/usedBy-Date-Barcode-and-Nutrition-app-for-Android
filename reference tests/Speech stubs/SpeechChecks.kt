package au.com.usedbydate
import android.content.Context
import android.os.Handler
import android.speech.tts.TextToSpeech

fun main() {
    val fallback = mutableListOf<String>()
    val speech = SpokenFeedback(Context(), fallback::add)
    val engine = TextToSpeech.last
    speech.speak("guidance")
    engine.init(TextToSpeech.SUCCESS)
    // Queued initialization must survive a newer result arriving.
    speech.speak("Use by, 14 December 2026")
    Handler.advance()
    check(engine.calls.map { it.first } == listOf("Use by, 14 December 2026"))
    val id = engine.calls.last().second
    engine.listener!!.onStart(id); Handler.advance()
    engine.listener!!.onDone(id); Handler.advance(50_000)
    check(fallback.isEmpty())
    speech.speak("first")
    val stale = engine.calls.last().second
    speech.speak("second")
    engine.listener!!.onError(stale); Handler.advance()
    check(fallback.isEmpty())
    // Enqueued but never started: bounded fallback, once.
    Handler.advance(10_000)
    check(fallback == listOf("second"))
    Handler.advance(60_000); check(fallback.size == 1)
    engine.result = TextToSpeech.ERROR
    speech.speak("enqueue failure"); check(fallback.last() == "enqueue failure")
    speech.close()
    val beforeClose = fallback.size
    Handler.advance(60_000); check(fallback.size == beforeClose)
    val unavailable = SpokenFeedback(Context(), fallback::add)
    unavailable.speak("init failure")
    TextToSpeech.last.init(TextToSpeech.ERROR); Handler.advance()
    check(fallback.last() == "init failure")
    unavailable.close()
    val slow = SpokenFeedback(Context(), fallback::add)
    slow.speak("slow init"); Handler.advance(10_000)
    check(fallback.last() == "slow init")
    slow.close()
    println("Speech checks passed: initialization, latest result, completion, stale callback, enqueue failure, initialization failure, start timeout, cleanup.")
}
