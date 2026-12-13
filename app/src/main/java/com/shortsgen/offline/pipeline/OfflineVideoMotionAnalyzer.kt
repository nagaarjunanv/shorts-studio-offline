package com.shortsgen.offline.pipeline

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * 100% offline visual motion & scene-cut analyzer using MediaMetadataRetriever.
 * Samples low-res frames every ~2 seconds to measure visual dynamism without heavy CPU/API cost.
 */
class OfflineVideoMotionAnalyzer(private val context: Context) {

    suspend fun computeMotionBySecond(
        sourceUri: Uri,
        totalDurationSec: Double
    ): Map<Int, Double> = withContext(Dispatchers.Default) {
        val retriever = MediaMetadataRetriever()
        val motionMap = mutableMapOf<Int, Double>()
        runCatching {
            retriever.setDataSource(context, sourceUri)
            var prevLuma: IntArray? = null
            val stepSec = 2
            var sec = 0
            while (sec < totalDurationSec.toInt()) {
                val frame = retriever.getFrameAtTime(
                    sec * 1_000_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
                if (frame != null) {
                    val scaled = Bitmap.createScaledBitmap(frame, 32, 18, false)
                    val luma = extractLuma(scaled)
                    val diff = if (prevLuma != null) meanAbsDiff(prevLuma!!, luma) else 0.25
                    motionMap[sec] = diff
                    motionMap[sec + 1] = diff
                    prevLuma = luma
                    if (scaled != frame) scaled.recycle()
                    frame.recycle()
                }
                sec += stepSec
            }
        }
        runCatching { retriever.release() }
        motionMap
    }

    private fun extractLuma(bmp: Bitmap): IntArray {
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        return IntArray(pixels.size) { i ->
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            (r * 30 + g * 59 + b * 11) / 100
        }
    }

    private fun meanAbsDiff(a: IntArray, b: IntArray): Double {
        if (a.size != b.size || a.isEmpty()) return 0.0
        var sum = 0L
        for (i in a.indices) {
            sum += abs(a[i] - b[i])
        }
        return (sum.toDouble() / (a.size * 255.0)).coerceIn(0.0, 1.0)
    }
}
