package au.com.usedbydate

import java.util.ArrayDeque

/** Keeps short-lived OCR fragments so a printed label and its date can be read in separate frames. */
class DateScanBuffer(private val retentionMillis: Long = 8_000L, private val maxFragments: Int = 30) {
    private data class Fragment(val time: Long, val text: String)
    private val fragments = ArrayDeque<Fragment>()

    @Synchronized
    fun add(text: String, now: Long): String {
        while (fragments.peekFirst()?.let { now - it.time > retentionMillis } == true) fragments.removeFirst()
        val normalized = text.replace(Regex("\\s+"), " ").trim()
        if (normalized.isNotEmpty() && fragments.peekLast()?.text != normalized) {
            fragments.addLast(Fragment(now, normalized))
        }
        while (fragments.size > maxFragments) fragments.removeFirst()
        return fragments.joinToString(" | ") { it.text }
    }

    @Synchronized
    fun clear() = fragments.clear()
}
