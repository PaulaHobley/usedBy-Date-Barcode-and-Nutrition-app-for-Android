package au.com.usedbydate

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

class Feedback(context: Context) {
    private val preferences = context.getSharedPreferences("feedback", Context.MODE_PRIVATE)
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    } else @Suppress("DEPRECATION") { context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator }
    private val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 75) }.getOrNull()
    private val searchTone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 35) }.getOrNull()

    fun searchStarted() {
        if (preferences.getBoolean("sounds", true)) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 65)
    }
    fun searchPulse(targetDetected: Boolean) {
        if (preferences.getBoolean("haptics", true)) {
            pulse(longArrayOf(0, if (targetDetected) 75 else 45), intArrayOf(0, if (targetDetected) 200 else 125))
        }
        if (preferences.getBoolean("sounds", true)) {
            val tick = if (targetDetected) ToneGenerator.TONE_DTMF_5 else ToneGenerator.TONE_PROP_BEEP
            searchTone?.startTone(tick, 40)
        }
    }
    fun dateFound() {
        searchTone?.stopTone()
        if (preferences.getBoolean("haptics", true)) pulse(longArrayOf(0, 150, 110, 150), intArrayOf(0, 255, 0, 255))
        if (preferences.getBoolean("sounds", true)) tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 90)
    }
    fun saved() {
        if (preferences.getBoolean("haptics", true)) pulse(longArrayOf(0, 120, 90, 120, 90, 230), intArrayOf(0, 190, 0, 255, 0, 255))
        if (preferences.getBoolean("sounds", true)) tone?.startTone(ToneGenerator.TONE_PROP_ACK, 180)
    }
    fun productFound() {
        searchTone?.stopTone()
        if (preferences.getBoolean("haptics", true)) pulse(longArrayOf(0, 180), intArrayOf(0, 255))
        if (preferences.getBoolean("sounds", true)) tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 90)
    }
    fun warning() {
        if (preferences.getBoolean("haptics", true)) pulse(longArrayOf(0, 320, 140, 320), intArrayOf(0, 255, 0, 255))
        if (preferences.getBoolean("sounds", true)) tone?.startTone(ToneGenerator.TONE_PROP_NACK, 260)
    }

    fun setHaptics(enabled: Boolean) { preferences.edit().putBoolean("haptics", enabled).apply() }
    fun setSounds(enabled: Boolean) { preferences.edit().putBoolean("sounds", enabled).apply() }
    fun close() {
        searchTone?.release()
        tone?.release()
    }

    private fun pulse(timings: LongArray, amplitudes: IntArray) {
        if (!vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
        else @Suppress("DEPRECATION") vibrator.vibrate(timings, -1)
    }
}

@Composable
fun ScanCues(active: Boolean, feedback: Feedback, targetSeenAt: Long?, quietUntil: Long = 0L, isStillScanning: () -> Boolean) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestTarget by rememberUpdatedState(targetSeenAt)
    val latestIsScanning by rememberUpdatedState(isStillScanning)
    val latestQuietUntil by rememberUpdatedState(quietUntil)
    LaunchedEffect(lifecycle, active) {
        if (!active) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!latestIsScanning()) return@repeatOnLifecycle
            feedback.searchStarted()
            var lastPulse = SystemClock.elapsedRealtime()
            while (latestIsScanning()) {
                delay(90)
                val now = SystemClock.elapsedRealtime()
                if (now < latestQuietUntil) continue
                val targetDetected = latestTarget?.let { now - it < 850 } == true
                val interval = if (targetDetected) 450 else 2_000
                if (latestIsScanning() && now - lastPulse >= interval) {
                    feedback.searchPulse(targetDetected)
                    lastPulse = now
                }
            }
        }
    }
}
