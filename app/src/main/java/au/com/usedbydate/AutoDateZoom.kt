package au.com.usedbydate

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Keeps the date and its neighbouring stamp inside the image while enlarging it. */
class AutoDateZoom {
    private var lastChangeAt: Long? = null
    private var lastSeenAt: Long? = null

    fun next(frame: DateCameraFrame, current: Float, minimum: Float, maximum: Float, now: Long): Float? {
        if (frame.width <= 0 || frame.height <= 0 || !current.isFinite() ||
            current <= 0f || !minimum.isFinite() || !maximum.isFinite() || minimum <= 0f || maximum <= minimum) return null
        val baseline = 1f.coerceIn(minimum, maximum)
        val limit = min(maximum, max(baseline, 3f))
        val target = frame.lines.filter {
            it.right > it.left && it.bottom > it.top && DateTextParser.read(listOf(it)).hasClue
        }.sortedWith(compareByDescending<DateOcrLine> {
            DateTextParser.read(listOf(it)).candidates.isNotEmpty()
        }.thenBy { abs((it.left + it.right) / 2f / frame.width - 0.5f) }).firstOrNull()
        if (target != null) lastSeenAt = now
        // Do not disturb a readable date while the tracker confirms repeat frames.
        if (DateTextParser.read(frame.readingLines).candidates.isNotEmpty()) return null
        if (lastChangeAt?.let { now - it < 1_500 } == true) return null
        val proposed: Float
        if (target == null) {
            if (current <= baseline + 0.03f) return null
            if (lastSeenAt?.let { now - it < 1_500 } == true) return null
            proposed = max(baseline, current / 1.4f)
        } else {
            val width = (target.right - target.left).toFloat() / frame.width
            val height = (target.bottom - target.top).toFloat() / frame.height
            val centerX = (target.left + target.right) / 2f / frame.width
            val centerY = (target.top + target.bottom) / 2f / frame.height
            if (width > 0.70f || height > 0.40f) {
                if (current <= minimum + 0.03f) return null
                proposed = max(minimum, current / 1.25f)
            } else if (frame.focus == DateFocus.FAILED) {
                if (current <= baseline + 0.03f) return null
                proposed = max(baseline, current / 1.25f)
            } else {
                // Reserve room on both sides of the label for the actual stamp.
                val horizontalExtent = abs(centerX - 0.5f) + width / 2 + 0.04f
                val verticalExtent = abs(centerY - 0.5f) + max(height * 3, 0.10f) + 0.04f
                val safeFactor = 0.48f / max(horizontalExtent, verticalExtent)
                val step = min(1.25f, min(0.55f / width, safeFactor))
                if (safeFactor < 0.96f && current > minimum + 0.03f) {
                    proposed = max(minimum, current * max(0.8f, safeFactor))
                } else {
                    if (step < 1.08f || current >= limit - 0.03f) return null
                    proposed = min(limit, current * step)
                }
            }
        }
        if (abs(proposed - current) < 0.04f) return null
        lastChangeAt = now
        return proposed.coerceIn(minimum, maximum)
    }
}
