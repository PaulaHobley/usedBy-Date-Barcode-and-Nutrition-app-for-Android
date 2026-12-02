package au.com.usedbydate

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.util.Locale

enum class DateKind(val spokenLabel: String) {
    USE_BY("Use by"), BEST_BEFORE("Best before"), BAKED_ON("Baked on"),
    BAKED_FOR("Baked for"), PACKED_ON("Packed on"), PREPARED_ON("Prepared on"),
    MANUFACTURED_ON("Manufactured on"), OTHER("Date found")
}

data class DateCandidate(val date: LocalDate, val kind: DateKind, val source: String, val confidence: Int) {
    fun spokenText(): String = "${kind.spokenLabel}, ${date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("en", "AU")))}"
}

object DateTextParser {
    private val partialDate = Regex("\\b[0-3]?\\d\\s*[/.-]\\s*[01]?\\d\\b")
    private val datePatterns = listOf(
        Regex("\\b([0-3]?\\d)\\s*[/.-]\\s*([01]?\\d)\\s*[/.-]\\s*(\\d{2}|\\d{4})\\b"),
        Regex("\\b([0-3]?\\d)\\s*(JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|SEPT|OCT|NOV|DEC)[A-Z]*\\s*(\\d{2}|\\d{4})\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(\\d{6})\\b"),
        Regex("\\b([01]?\\d)\\s*[/.-]\\s*(\\d{2}|\\d{4})\\b")
    )
    private val monthNumbers = mapOf("JAN" to 1, "FEB" to 2, "MAR" to 3, "APR" to 4, "MAY" to 5, "JUN" to 6,
        "JUL" to 7, "AUG" to 8, "SEP" to 9, "SEPT" to 9, "OCT" to 10, "NOV" to 11, "DEC" to 12)

    fun find(text: String): List<DateCandidate> {
        val corpus = text.replace('\n', ' ').replace(Regex("\\s+"), " ").uppercase(Locale.ROOT)
        val results = mutableListOf<DateCandidate>()
        for ((index, regex) in datePatterns.withIndex()) {
            for (match in regex.findAll(corpus)) {
                val context = corpus.substring(maxOf(0, match.range.first - 70), minOf(corpus.length, match.range.last + 71))
                val kind = detectKind(context)
                val candidateDate = runCatching {
                    when (index) {
                        0 -> LocalDate.of(expandYear(match.groupValues[3]), match.groupValues[2].toInt(), match.groupValues[1].toInt())
                        1 -> LocalDate.of(expandYear(match.groupValues[3]), monthNumbers[match.groupValues[2].take(4).let { if (it.startsWith("SEPT")) "SEPT" else it.take(3) }]!!, match.groupValues[1].toInt())
                        2 -> {
                            val digits = match.groupValues[1]
                            LocalDate.of(2000 + digits.substring(4).toInt(), digits.substring(2, 4).toInt(), digits.substring(0, 2).toInt())
                        }
                        else -> YearMonth.of(expandYear(match.groupValues[2]), match.groupValues[1].toInt()).atEndOfMonth()
                    }
                }.getOrNull() ?: continue
                val year = candidateDate.year
                val todayYear = LocalDate.now().year
                if (year !in (todayYear - 2)..(todayYear + 10)) continue
                if (index >= 2 && kind == DateKind.OTHER) continue
                results += DateCandidate(candidateDate, kind, context.trim(), if (kind == DateKind.OTHER) 50 else 88)
            }
        }
        return results.distinctBy { it.date to it.kind }.sortedByDescending { it.confidence }
    }

    fun hasDateHint(text: String): Boolean =
        detectKind(text) != DateKind.OTHER || partialDate.containsMatchIn(text)

    private fun expandYear(raw: String): Int = raw.toInt().let { if (raw.length == 2) 2000 + it else it }

    private fun detectKind(text: String): DateKind {
        val normalized = text.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()
        val compact = normalized.replace(" ", "")
        return when {
            "use by" in normalized || "useby" in compact -> DateKind.USE_BY
            "best before" in normalized || "bestbefore" in compact || Regex("\\b(bb|bbe)\\b").containsMatchIn(normalized) -> DateKind.BEST_BEFORE
            "baked on" in normalized || "bakedon" in compact -> DateKind.BAKED_ON
            "baked for" in normalized || "bakedfor" in compact -> DateKind.BAKED_FOR
            "packed on" in normalized || "packaged on" in normalized || "pkd" in normalized || "packed" in normalized -> DateKind.PACKED_ON
            "prepared on" in normalized || "prepared" in normalized || "prep" in normalized -> DateKind.PREPARED_ON
            "manufactured on" in normalized || "produced on" in normalized || "manufactured" in normalized || "mfg" in normalized -> DateKind.MANUFACTURED_ON
            else -> DateKind.OTHER
        }
    }
}
