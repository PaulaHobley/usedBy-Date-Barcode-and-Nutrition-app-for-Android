package au.com.usedbydate

import android.graphics.Bitmap
import kotlin.math.abs

data class PhotoQuality(val isUsable: Boolean, val guidance: String)

object PhotoQualityChecker {
    fun assess(bitmap: Bitmap): PhotoQuality {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 80 || h < 80) return PhotoQuality(false, "The photo is too small. Move the camera a little closer and take another photo.")
        var lum = 0.0
        var edge = 0.0
        var samples = 0
        val stepX = maxOf(1, w / 40)
        val stepY = maxOf(1, h / 40)
        var y = 0
        while (y < h - stepY) {
            var x = 0
            while (x < w - stepX) {
                val a = luminance(bitmap.getPixel(x, y))
                val b = luminance(bitmap.getPixel(x + stepX, y))
                val c = luminance(bitmap.getPixel(x, y + stepY))
                lum += a
                edge += abs(a - b) + abs(a - c)
                samples++
                x += stepX
            }
            y += stepY
        }
        if (samples == 0) return PhotoQuality(false, "I couldn’t check that photo. Hold the camera steady and try again.")
        val average = lum / samples
        val sharpness = edge / (samples * 2)
        return when {
            average < 42 -> PhotoQuality(false, "The photo looks too dark. Move to brighter, even lighting and try again.")
            average > 240 -> PhotoQuality(false, "Bright glare may hide details. Tilt the item away from the light and try again.")
            sharpness < 8 -> PhotoQuality(false, "The photo looks blurry or too far away. Hold still and bring the item closer.")
            else -> PhotoQuality(true, "The photo looks clear enough for a freshness check.")
        }
    }

    private fun luminance(color: Int): Double {
        val r = (color shr 16) and 0xff
        val g = (color shr 8) and 0xff
        val b = color and 0xff
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
}
