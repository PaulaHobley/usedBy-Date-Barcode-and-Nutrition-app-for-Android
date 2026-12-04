package au.com.usedbydate

import java.time.LocalDate
import java.util.ArrayDeque

/** Counts distinct camera reads so a brief bad frame cannot erase a good observation. */
class DateScanTracker(private val retentionMillis: Long = 5_000L) {
    var status: String = "Waiting for camera text"
        private set
    private data class Reading(val at: Long, val candidates: List<DateCandidate>)
    private val readings = ArrayDeque<Reading>()

    fun observe(frame: DateFrame, now: Long): DateCandidate? {
        while (readings.peekFirst()?.let { now - it.at > retentionMillis } == true) readings.removeFirst()
        if (frame.candidates.isEmpty()) {
            status = "Parser produced no complete date"
            return null
        }
        // Limit stored samples by time so fast cameras cannot evict evidence
        // before the unlabelled-date confirmation interval has elapsed.
        if (readings.peekLast()?.let { now - it.at < 100L } == true) return null
        readings.addLast(Reading(now, frame.candidates))
        while (readings.size > 40) readings.removeFirst()

        val evidence = frame.candidates.map { it.date }.distinct().mapNotNull { date ->
            confirmDate(date, now)
        }
        val useBy = evidence.filter { it.kind == DateKind.USE_BY }
        if (useBy.isNotEmpty()) {
            if (useBy.size > 1) status = "Multiple confirmed use-by dates"
            return useBy.singleOrNull()
        }
        val typed = evidence.filter { it.kind != DateKind.OTHER }
        if (typed.size > 1 || (typed.isEmpty() && evidence.size > 1)) status = "Multiple confirmed dates"
        return if (typed.isNotEmpty()) typed.singleOrNull() else evidence.singleOrNull()
    }

    fun clear() = readings.clear()

    private fun confirmDate(date: LocalDate, now: Long): DateCandidate? {
        val matching = readings.mapNotNull { reading ->
            reading.candidates.filter { it.date == date }.takeIf { it.isNotEmpty() }?.let { reading.at to it }
        }
        if (matching.size < 2) {
            status = "Waiting for repeated date $date, readings=${matching.size}"
            return null
        }

        val all = matching.flatMap { it.second }
        val clean = all.filterNot { it.corrected }
        val correctedOnly = clean.isEmpty()
        if (correctedOnly && (matching.size < 4 || now - matching.first().first < 900L)) {
            status = "Corrected date $date, readings=${matching.size}, age=${now - matching.first().first}"
            return null
        }

        val typed = all.filter { it.kind != DateKind.OTHER }
        val kinds = typed.map { it.kind }.distinct()
        if (kinds.size > 1) {
            status = "Conflicting labels for $date: $kinds"
            return null
        }
        val labelled = typed.firstOrNull { !it.corrected } ?: typed.firstOrNull()
        if (labelled != null) {
            status = "Confirmed labelled date $date"
            return labelled.copy(corrected = correctedOnly)
        }

        // Give the camera a little time to catch a label before announcing an unlabelled date.
        if (now - matching.first().first < 1_400L) {
            status = "Unlabelled date $date, readings=${matching.size}, age=${now - matching.first().first}"
            return null
        }
        status = "Confirmed unlabelled date $date"
        // Corrected readings have already passed the stronger repeat threshold.
        // Keep the uncertainty flag so they are spoken as a possible date.
        return clean.lastOrNull() ?: all.last().copy(corrected = true)
    }
}
