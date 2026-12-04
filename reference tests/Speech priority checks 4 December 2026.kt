package au.com.usedbydate
import android.content.Context
import android.os.Handler
import android.speech.tts.TextToSpeech

fun main() {
    val fallback = mutableListOf<String>()
    val events = mutableListOf<String>()
    val speech = SpokenFeedback(Context(), fallback::add) { stage, _ -> events.add(stage) }
    val engine = TextToSpeech.last
    engine.init(TextToSpeech.SUCCESS); Handler.advance()
    speech.beginDateScan()
    speech.speakGuidance("position")
    val guidanceId = engine.calls.last().second
    speech.speakDate("Use by 9 December 2026")
    speech.speakGuidance("stale position")
    Handler.advance(249)
    check(engine.calls.size == 1)
    Handler.advance(1)
    check(engine.calls.last().first == "Use by 9 December 2026")
    val resultId = engine.calls.last().second
    engine.listener!!.onDone(guidanceId); Handler.advance()
    speech.speak("saved notice")
    check(engine.calls.last().first == "Use by 9 December 2026")
    engine.listener!!.onStart(resultId); Handler.advance()
    engine.listener!!.onDone(resultId); Handler.advance()
    check(engine.calls.last().first == "saved notice")
    val before = engine.calls.size
    speech.speakGuidance("late guidance after result")
    check(engine.calls.size == before)
    check(fallback.isEmpty())
    println("PASS: result preempts guidance; stale callbacks ignored; guidance stays closed; other speech deferred")
    speech.beginDateScan()
    speech.speakGuidance("new scan")
    check(engine.calls.last().first == "new scan")
    speech.repeatDate("Last result")
    val repeat = engine.calls.last().second
    engine.listener!!.onStart(repeat); engine.listener!!.onDone(repeat); Handler.advance()
    speech.speakGuidance("continue scan")
    check(engine.calls.last().first == "continue scan")
    println("PASS: repeat preserves active scan guidance lane")
    speech.speakDate("Completed before leaving")
    speech.endDateScan(); Handler.advance(250)
    check(engine.calls.last().first == "Completed before leaving")
    val leave = engine.calls.last().second
    engine.listener!!.onStart(leave); Handler.advance()
    Handler.advance(45_000)
    check(fallback.isEmpty())
    check("speech_error" in events)
    println("PASS: navigation preserves completed result; missing completion callback does not duplicate speech")
    speech.speakDate("No start")
    Handler.advance(10_250)
    check(fallback == listOf("No start"))
    Handler.advance(60_000)
    check(fallback.size == 1)
    speech.close()
    println("PASS: no-start fallback once; speech cleanup")
}
