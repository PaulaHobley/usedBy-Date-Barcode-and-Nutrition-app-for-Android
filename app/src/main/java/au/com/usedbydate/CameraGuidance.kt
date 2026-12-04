package au.com.usedbydate

enum class DateFocus { UNKNOWN, FOCUSING, FOCUSED, FAILED }

data class DateCameraFrame(
    val lines: List<DateOcrLine>,
    val width: Int,
    val height: Int,
    val dark: Boolean = false,
    val readingLines: List<DateOcrLine> = lines,
    val readingRotation: Int = 0,
    val sensorRotation: Int = 0,
    val focus: DateFocus = DateFocus.UNKNOWN,
    val focusFailures: Int = 0,
    val zoomRatio: Float = 1f,
    val adjustingZoom: Boolean = false,
    val frameId: Long = 0L
)

internal fun DateOcrLine.cameraCoordinates(width: Int, height: Int, rotation: Int): DateOcrLine =
    when (rotation) {
        90 -> copy(left = top, top = height - right, right = bottom, bottom = height - left)
        180 -> copy(left = width - right, top = height - bottom, right = width - left, bottom = height - top)
        270 -> copy(left = width - bottom, top = left, right = width - top, bottom = right)
        else -> this
    }

/** Uses the on-device text model's coordinates in the upright rear-camera image. */
class CameraGuidance {
    private var pending = ""
    private var pendingSince = 0L
    private var lastSpoken = ""
    private var lastSpokenAt = 0L
    private var holdingSince = 0L
    private var startedAt: Long? = null

    fun next(camera: DateCameraFrame, parsed: DateFrame, now: Long): String? {
        if (camera.width <= 0 || camera.height <= 0) return null
        val start = startedAt ?: now.also { startedAt = it }
        val clues = camera.lines.filter { DateTextParser.read(listOf(it)).hasClue }
        val target = clues.sortedWith(compareByDescending<DateOcrLine> {
            DateTextParser.read(listOf(it)).candidates.isNotEmpty()
        }.thenBy { kotlin.math.abs((it.left + it.right) / 2.0 / camera.width - 0.5) }).firstOrNull()
        val centered = target != null && !camera.dark &&
            target.left >= camera.width * 0.08 && target.right <= camera.width * 0.92 &&
            target.top >= camera.height * 0.08 && target.bottom <= camera.height * 0.92
        if (!centered) holdingSince = 0
        val message = when {
            camera.dark -> "Move the package into brighter light."
            target == null -> {
                holdingSince = 0
                if (now - start < 4_000) return null
                "Turn the package a little to bring another part in front of the rear camera."
            }
            camera.adjustingZoom -> "Hold the phone steady while I zoom and focus."
            target.left < camera.width * 0.08 && target.right > camera.width * 0.92 ->
                "Hold the phone steady while I widen the camera view."
            target.left < camera.width * 0.08 -> "Move the phone slightly left."
            target.right > camera.width * 0.92 -> "Move the phone slightly right."
            target.top < camera.height * 0.08 -> "Move the phone slightly up."
            target.bottom > camera.height * 0.92 -> "Move the phone slightly down."
            camera.focus == DateFocus.FAILED && camera.focusFailures >= 2 && camera.zoomRatio <= 1.05f ->
                "The camera cannot focus at this distance. Move the phone back slightly."
            camera.focus == DateFocus.FOCUSING -> "Hold the phone still while the camera focuses."
            else -> {
                if (holdingSince == 0L) holdingSince = now
                val partial: String? = null // Partial text is spoken only by the opt-in diagnostic path.
                when {
                    now - holdingSince > 7_000 -> "Tilt the phone slightly to try a clearer reading."
                    partial != null && parsed.candidates.isEmpty() -> "$partial. Hold the phone still."
                    parsed.candidates.map { it.date }.distinct().size > 1 ->
                        "I can read more than one date. Move the phone closer to one printed date."
                    parsed.candidates.isNotEmpty() ->
                        "Possible date, ${parsed.candidates.first().date.format(DateCandidate.spokenDate)}. Hold the phone still."
                    else -> "I found a date label. Hold the phone steady while I try a closer reading."
                }
            }
        }
        if (message != pending) {
            pending = message
            pendingSince = now
            return null
        }
        // Wait for stable evidence, then leave time for speech and the user's movement.
        if (now - pendingSince < 650 || (lastSpokenAt != 0L && now - lastSpokenAt < 5_000)) return null
        if (message == lastSpoken && now - lastSpokenAt < 12_000) return null
        lastSpoken = message
        lastSpokenAt = now
        return message
    }

    fun pause(now: Long) {
        lastSpokenAt = now
    }
}
