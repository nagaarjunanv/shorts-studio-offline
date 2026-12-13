package com.shortsgen.offline.pipeline

import com.shortsgen.offline.model.EnergyBucket
import com.shortsgen.offline.model.OfflineHighlight
import kotlin.math.max
import kotlin.math.min

/**
 * 100% offline, zero-API highlight scorer.
 * Scores sliding windows on:
 * 1) Opening hook energy (first 3s jump)
 * 2) Average vocal/audio energy
 * 3) Dynamic excitement peaks (high peak-to-average contrast)
 * 4) Low dead-air ratio
 * Then applies >50% overlap deduplication (same dedupe rule as AI-Youtube-Shorts-Generator).
 */
object OfflineHighlightScorer {

    fun selectHighlights(
        buckets: List<EnergyBucket>,
        totalDurationSec: Double,
        clipDurationSec: Int,
        numClips: Int
    ): List<OfflineHighlight> {
        if (buckets.isEmpty()) return emptyList()

        val targetLen = min(clipDurationSec.toDouble(), totalDurationSec).coerceAtLeast(10.0)
        val globalMeanRms = buckets.map { it.rmsEnergy }.average().coerceAtLeast(1e-5)

        val candidates = mutableListOf<OfflineHighlight>()
        val stepSec = 5
        val maxStart = (totalDurationSec - targetLen).toInt().coerceAtLeast(0)

        var start = 0
        while (start <= maxStart) {
            val end = min(totalDurationSec, start + targetLen)
            val window = buckets.filter { it.startSec >= start && it.startSec < end }
            if (window.isNotEmpty()) {
                val avgRms = window.map { it.rmsEnergy }.average()
                val maxPeak = window.maxOf { it.peakEnergy }
                val hookRms = window.take(3).map { it.rmsEnergy }.average()
                val activeRatio = window.count { it.rmsEnergy > globalMeanRms * 0.45 }.toDouble() / window.size

                val energyScore = ((avgRms / globalMeanRms) * 35.0).coerceIn(0.0, 40.0)
                val hookScore = ((hookRms / globalMeanRms) * 20.0).coerceIn(0.0, 25.0)
                val peakScore = (maxPeak * 20.0).coerceIn(0.0, 20.0)
                val pacingScore = (activeRatio * 15.0).coerceIn(0.0, 15.0)

                val totalScore = (energyScore + hookScore + peakScore + pacingScore).toInt().coerceIn(50, 99)
                val reason = buildReason(hookScore, energyScore, pacingScore)

                candidates.add(
                    OfflineHighlight(
                        title = "Highlight @ ${formatMinSec(start.toDouble())}",
                        startTimeSec = start.toDouble(),
                        endTimeSec = end,
                        score = totalScore,
                        peakReason = reason
                    )
                )
            }
            start += stepSec
        }

        val sorted = candidates.sortedByDescending { it.score }
        val selected = mutableListOf<OfflineHighlight>()
        for (cand in sorted) {
            val overlaps = selected.any { existing -> overlapRatio(existing, cand) > 0.50 }
            if (!overlaps) selected.add(cand)
            if (selected.size >= numClips) break
        }
        return selected
    }

    private fun buildReason(hook: Double, energy: Double, pacing: Double): String {
        return when {
            hook >= 18.0 && energy >= 28.0 -> "Strong 3s opening hook + high vocal energy"
            energy >= 30.0 -> "Sustained high-energy peak & excitement"
            pacing >= 12.0 -> "Fast-paced delivery with minimal dead air"
            else -> "Balanced dynamic moment"
        }
    }

    private fun overlapRatio(a: OfflineHighlight, b: OfflineHighlight): Double {
        val interStart = max(a.startTimeSec, b.startTimeSec)
        val interEnd = min(a.endTimeSec, b.endTimeSec)
        if (interEnd <= interStart) return 0.0
        val intersection = interEnd - interStart
        val minDur = min(a.endTimeSec - a.startTimeSec, b.endTimeSec - b.startTimeSec)
        return if (minDur <= 0.0) 0.0 else intersection / minDur
    }

    private fun formatMinSec(sec: Double): String {
        val total = sec.toInt()
        return "%d:%02d".format(total / 60, total % 60)
    }
}
