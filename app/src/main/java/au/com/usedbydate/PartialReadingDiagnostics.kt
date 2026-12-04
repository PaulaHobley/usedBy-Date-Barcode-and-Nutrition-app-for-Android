package au.com.usedbydate

/** Only returns test speech; it cannot produce or save a DateCandidate. */
class PartialReadingDiagnostics {
    private var lastAt: Long? = null
    private var lastText = ""
    fun next(enabled: Boolean, lines: List<DateOcrLine>, frame: DateFrame, now: Long): String? {
        if (!enabled) { lastAt = null; lastText = ""; return null }
        if (frame.candidates.isNotEmpty() || !frame.hasClue) return null
        val raw = lines.firstOrNull {
            it.text.any(Char::isDigit) && DateTextParser.read(listOf(it)).hasClue
        }?.text?.take(160) ?: return null
        val elapsed = lastAt?.let { now - it }
        if (elapsed != null && (elapsed < 8_000 || (raw == lastText && elapsed < 20_000))) return null
        lastAt = now
        lastText = raw
        return "Partial reading, testing only: $raw. Not validated."
    }
}
