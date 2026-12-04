package au.com.usedbydate

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class DateKind(val spokenLabel: String) {
    USE_BY("Use by"), BEST_BEFORE("Best before"), BAKED_ON("Baked on"),
    BAKED_FOR("Baked for"), PACKED_ON("Packed on"), PREPARED_ON("Prepared on"),
    MANUFACTURED_ON("Manufactured on"), OTHER("Date found")
}

data class DateCandidate(
    val date: LocalDate,
    val kind: DateKind,
    val source: String,
    val corrected: Boolean = false
) {
    fun spokenText(): String = (if (corrected) "Possible " else "") + "${kind.spokenLabel}, ${date.format(spokenDate)}"

    companion object {
        val spokenDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("en-AU"))
    }
}

data class DateOcrLine(
    val text: String,
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0
)

data class DateParseDecision(val text: String, val reason: String)
data class DateFrame(val candidates: List<DateCandidate>, val hasClue: Boolean, val locateStamp: String?,
    val decisions: List<DateParseDecision> = emptyList())

object DateTextParser {
    private val labels = listOf(
        DateKind.USE_BY to Regex("\\b(?:USE\\s*[-–]?\\s*BY|UB)\\b"),
        DateKind.BEST_BEFORE to Regex("\\b(?:BEST\\s*[-–]?\\s*BEFORE|BBE?)\\b"),
        DateKind.PACKED_ON to Regex("\\b(?:PACK(?:AG)?ED(?:\\s+ON)?|PKD)\\b"),
        DateKind.PREPARED_ON to Regex("\\b(?:PREPARED(?:\\s+ON)?|PREP)\\b"),
        DateKind.MANUFACTURED_ON to Regex("\\b(?:(?:MANUFACTURED|PRODUCED)(?:\\s+ON)?|MFG)\\b"),
        DateKind.BAKED_ON to Regex("\\bBAKED\\s+ON\\b"),
        DateKind.BAKED_FOR to Regex("\\bBAKED\\s+FOR\\b")
    )
    private const val DIGIT = "[0-9OI]"
    private const val YEAR = "($DIGIT{4}|$DIGIT{2})"
    private const val MONTH = "JAN(?:UARY)?|FEB(?:RUARY)?|MAR(?:CH)?|APR(?:IL)?|MAY|JUN(?:E)?|JUL(?:Y)?|AUG(?:UST)?|SEP(?:T(?:EMBER)?)?|[O0]CT(?:OBER)?|NOV(?:EMBER)?|DEC(?:EMBER)?"
    private val separated = Regex("\\b($DIGIT{1,2})\\s*[/.-]\\s*($DIGIT{1,2})\\s*[/.-]\\s*$YEAR\\b")
    private val named = Regex("\\b($DIGIT{1,2})\\s*[-./]?\\s*($MONTH)\\s*[-./,]?\\s*$YEAR\\b")
    private val spaced = Regex("\\b($DIGIT{1,2}) +($DIGIT{1,2}) +$YEAR\\b")
    private val compact = Regex("\\b(\\d{2})(\\d{2})(\\d{2}|\\d{4})\\b")
    private val partial = Regex("\\b\\d{1,2}\\s*(?:[/.-]\\s*\\d{1,4}|$MONTH)\\b")
    private val location = Regex("^\\s*(?::|DATE)?\\s*(?:SEE|REFER\\s+TO|PRINTED\\s+ON)\\s+(?:THE\\s+)?(?:CAN\\s+)?(BASE|BOTTOM|LID|TOP|SIDE|END|CAP|NECK|SEAM)\\b")
    private val reference = Regex("^\\s*(?::|DATE)?\\s*(?:SEE|REFER\\s+TO|PRINTED\\s+ON)\\b")
    private val monthNumbers = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")

    fun partialSpeech(text: String): String? {
        val upper = text.uppercase(Locale.ROOT)
        val numeric = Regex("\\b(\\d{1,2})\\s*([./-])\\s*(\\d{2}|\\d{4})\\b").find(upper)
        if (numeric != null) {
            val month = numeric.groupValues[1].toInt()
            val year = numeric.groupValues[3]
            if (month in 1..12 && year.length == 4) {
                val date = runCatching { LocalDate.of(year.toInt(), month, 1) }.getOrNull() ?: return null
                return "I can read ${date.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("en-AU")))}. Day unclear"
            }
            val separator = when (numeric.groupValues[2]) {
                "." -> "dot"
                "/" -> "slash"
                else -> "dash"
            }
            return "I can read ${numeric.groupValues[1]} $separator $year. Date format unclear"
        }
        val match = Regex("\\b(\\d{1,2})\\s*($MONTH)\\b").find(upper) ?: return null
        val month = monthNumbers.indexOf(match.groupValues[2].take(3)) + 1
        val date = runCatching { LocalDate.of(2000, month, match.groupValues[1].toInt()) }.getOrNull() ?: return null
        return "I can read ${date.format(DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("en-AU")))}. Year unclear"
    }

    private data class Label(val kind: DateKind, val match: MatchResult)
    private data class Line(val raw: DateOcrLine, val text: String, val labels: List<Label>)

    fun read(lines: List<DateOcrLine>, currentYear: Int = LocalDate.now().year): DateFrame {
        val decisions = mutableListOf<DateParseDecision>()
        val prepared = joinNearbyLines(lines).map { raw ->
            val text = raw.text.uppercase(Locale.ROOT)
            val typeLabels = labels.flatMap { (kind, regex) -> regex.findAll(text).map { Label(kind, it) }.toList() }
            Line(raw, text, typeLabels)
        }
        var stampLocation: String? = null
        var hasClue = false
        val candidates = buildList {
            for (line in prepared) {
                if (line.labels.isNotEmpty() || partial.containsMatchIn(line.text)) hasClue = true
                for (label in line.labels) {
                    val after = line.text.substring(label.match.range.last + 1)
                    val place = location.find(after)?.groupValues?.get(1) ?: continue
                    if (label.kind == DateKind.USE_BY) stampLocation = place.lowercase(Locale.ROOT)
                }
                for ((patternIndex, pattern) in listOf(separated, named, spaced, compact).withIndex()) {
                    for (match in pattern.findAll(line.text)) {
                        val label = findLabel(line, match, prepared)
                        fun reject(reason: String) { decisions.add(DateParseDecision(match.value, reason)) }
                        val before = line.text.substring(0, match.range.first)
                        val lotPrefix = Regex("\\b(?:LOT|BATCH)(?:\\s+(?:NO|NUMBER|CODE))?[\\s.:=#-]*$")
                        val aboveLot = prepared.any { other ->
                            other !== line && lotPrefix.containsMatchIn(other.text) &&
                                line.raw.bottom > line.raw.top && other.raw.bottom > other.raw.top &&
                                line.raw.top - other.raw.bottom in 0..(line.raw.bottom - line.raw.top) * 2 &&
                                minOf(other.raw.right, line.raw.right) > maxOf(other.raw.left, line.raw.left)
                        }
                        if (lotPrefix.containsMatchIn(before) || (label == null && aboveLot)) {
                            reject("explicit_lot_context"); continue
                        }
                        if (label == null && patternIndex >= 2) { reject("label_not_associated"); continue }
                        // Compact numbers need a closely attached label to avoid reading lot codes.
                        if (patternIndex == 3 && (label == null || label.first != line)) { reject("compact_needs_same_line_label"); continue }
                        val day = digits(match.groupValues[1]) ?: continue
                        val month = if (patternIndex == 1) {
                            monthNumbers.indexOf(match.groupValues[2].take(3).replace('0', 'O')) + 1
                        } else digits(match.groupValues[2]) ?: continue
                        val yearText = match.groupValues[3]
                        val year = (digits(yearText) ?: continue) + if (yearText.length == 2) 2000 else 0
                        // A labelled historical date is still a date. Shelf-life advice is separate.
                        val years = if (label != null) 1900..2199 else (currentYear - 2)..(currentYear + 10)
                        if (year !in years) { reject("year_policy"); continue }
                        val date = runCatching { LocalDate.of(year, month, day) }.getOrNull()
                        if (date == null) { reject("invalid_calendar_date"); continue }
                        val corrected = match.groupValues[1].any { !it.isDigit() } ||
                            (patternIndex != 1 && match.groupValues[2].any { !it.isDigit() }) ||
                            (patternIndex == 1 && match.groupValues[2].startsWith("0CT")) ||
                            yearText.any { !it.isDigit() }
                        if (patternIndex == 1 && match.groupValues[2].startsWith("0CT") && label == null) {
                            reject("month_correction_needs_label"); continue
                        }
                        if (corrected && label == null) {
                            // Allow one common OCR substitution in a fully specified date.
                            // The tracker requires four readings and speaks it as "Possible".
                            val corrections = match.groupValues[1].count { !it.isDigit() } +
                                (if (patternIndex == 1) 0 else match.groupValues[2].count { !it.isDigit() }) +
                                yearText.count { !it.isDigit() }
                            if (yearText.length != 4 || corrections > 1) { reject("unlabelled_correction_ambiguous"); continue }
                        }
                        val source = if (label != null && label.first != line) {
                            "${label.first.raw.text}. ${line.raw.text}"
                        } else line.raw.text
                        add(DateCandidate(date, label?.second?.kind ?: DateKind.OTHER, source, corrected))
                        decisions.add(DateParseDecision(match.value, if (corrected) "accepted_with_correction" else "accepted"))
                    }
                }
            }
        }
        if (decisions.isEmpty()) {
            val raw = lines.joinToString(" | ") { it.text }
            val reason = when {
                Regex("\\b\\d{1,2}[/.-]\\d{4}\\b").containsMatchIn(raw) -> "partial_month_year_no_day"
                partial.containsMatchIn(raw.uppercase(Locale.ROOT)) -> "partial_date_missing_components"
                hasClue -> "clue_without_complete_date"
                else -> "no_date_pattern"
            }
            decisions.add(DateParseDecision(raw, reason))
        }
        return DateFrame(candidates.distinctBy { Triple(it.date, it.kind, it.corrected) }, hasClue || candidates.isNotEmpty(), stampLocation,
            decisions.distinct())
    }

    private fun digits(value: String): Int? =
        value.replace('O', '0').replace('I', '1').toIntOrNull()

    private fun joinNearbyLines(lines: List<DateOcrLine>): List<DateOcrLine> {
        val joined = mutableListOf<DateOcrLine>()
        for (first in lines) {
            val upper = first.text.uppercase(Locale.ROOT)
            if (labels.none { (_, regex) -> regex.containsMatchIn(upper) } &&
                !partial.containsMatchIn(upper)) continue
            var combined = first
            val used = mutableSetOf(first)
            repeat(2) {
                val height = maxOf(1, combined.bottom - combined.top)
                val next = lines.filter { other ->
                    other !in used && other.bottom > other.top &&
                        other.top >= combined.bottom - 3 && other.top - combined.bottom <= height &&
                        minOf(other.right, combined.right) > maxOf(other.left, combined.left) &&
                        other.text.uppercase(Locale.ROOT).matches(Regex("[0-9OI /.,-]+|(?:$MONTH)(?:[ 0-9OI/.,-]*)"))
                }.minByOrNull { it.top } ?: return@repeat
                used.add(next)
                combined = DateOcrLine(
                    combined.text + " " + next.text,
                    minOf(combined.left, next.left), combined.top,
                    maxOf(combined.right, next.right), next.bottom
                )
                joined.add(combined)
            }
        }
        return lines + joined
    }

    private fun findLabel(line: Line, date: MatchResult, lines: List<Line>): Pair<Line, Label>? {
        // Require the date immediately after a label. This keeps unrelated instructions and lot numbers out.
        val preceding = line.labels.filter { it.match.range.last < date.range.first }
            .maxByOrNull { it.match.range.last }
        if (preceding != null) {
            val gap = line.text.substring(preceding.match.range.last + 1, date.range.first)
            if (gap.matches(Regex("[\\s:=#-]*"))) return line to preceding
        }
        if (line.labels.isNotEmpty()) return null

        val height = line.raw.bottom - line.raw.top
        if (height <= 0) return null
        return lines.asSequence().filter { other ->
            val gap = line.raw.top - other.raw.bottom
            other !== line && gap in (-height / 3)..(height * 2) &&
                other.raw.top < line.raw.top &&
                minOf(other.raw.right, line.raw.right) > maxOf(other.raw.left, line.raw.left)
        }.mapNotNull { other ->
            val label = other.labels.singleOrNull() ?: return@mapNotNull null
            val after = other.text.substring(label.match.range.last + 1)
            if (reference.containsMatchIn(after) || !after.matches(Regex("[\\s:=#-]*"))) return@mapNotNull null
            other to label
        }.minByOrNull { (other) -> line.raw.top - other.raw.bottom }
    }
}
