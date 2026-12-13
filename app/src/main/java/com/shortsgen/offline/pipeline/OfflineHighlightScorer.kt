package com.shortsgen.offline.pipeline

import com.shortsgen.offline.model.AudienceNiche
import com.shortsgen.offline.model.EnergyBucket
import com.shortsgen.offline.model.OfflineHighlight
import com.shortsgen.offline.model.ScoreBreakdown
import kotlin.math.max
import kotlin.math.min

/**
 * 100% offline 4-signal Virality & Audience-Retention Scorer with:
 * - Hook delta detection (first 3s jump vs prior 3s)
 * - Vocal/audio energy & dynamic crest factor
 * - Active speech pacing (low dead-air ratio)
 * - Visual motion / scene-cut score
 * - Silence-valley boundary snapping (±3s) so clips don't cut mid-sentence
 * - >50% overlap deduplication
 */
object OfflineHighlightScorer {

    fun selectHighlights(
        buckets: List<EnergyBucket>,
        motionBySecond: Map<Int, Double>,
        totalDurationSec: Double,
        clipDurationSec: Int,
        numClips: Int,
        niche: AudienceNiche
    ): List<OfflineHighlight> {
        if (buckets.isEmpty()) return emptyList()

        val targetLen = min(clipDurationSec.toDouble(), totalDurationSec).coerceAtLeast(10.0)
        val globalMeanRms = buckets.map { it.rmsEnergy }.average().coerceAtLeast(1e-5)

        val candidates = mutableListOf<OfflineHighlight>()
        val stepSec = 4
        val maxStart = (totalDurationSec - targetLen).toInt().coerceAtLeast(0)

        var rawStart = 0
        while (rawStart <= maxStart) {
            val snappedStart = snapToSilenceValley(buckets, rawStart, searchRadiusSec = 3)
            val rawEnd = min(totalDurationSec, snappedStart + targetLen).toInt()
            val snappedEnd = snapToSilenceValley(buckets, rawEnd, searchRadiusSec = 3)
                .toDouble()
                .coerceAtMost(totalDurationSec)

            if (snappedEnd - snappedStart >= 10.0) {
                val window = buckets.filter { it.startSec >= snappedStart && it.startSec < snappedEnd }
                if (window.isNotEmpty()) {
                    val prevWindow = buckets.filter {
                        it.startSec >= (snappedStart - 3).coerceAtLeast(0) && it.startSec < snappedStart
                    }
                    val prevRms = if (prevWindow.isNotEmpty()) prevWindow.map { it.rmsEnergy }.average() else globalMeanRms
                    val hookRms = window.take(3).map { it.rmsEnergy }.average()
                    val hookNorm = ((hookRms / max(prevRms, globalMeanRms * 0.5)) * 55.0).coerceIn(25.0, 100.0)

                    val avgRms = window.map { it.rmsEnergy }.average()
                    val maxPeak = window.maxOf { it.peakEnergy }
                    val energyNorm = (((avgRms / globalMeanRms) * 55.0) + (maxPeak * 30.0)).coerceIn(25.0, 100.0)

                    val activeRatio = window.count { it.rmsEnergy > globalMeanRms * 0.45 }.toDouble() / window.size
                    val pacingNorm = (activeRatio * 100.0).coerceIn(20.0, 100.0)

                    val motionValues = (snappedStart until snappedEnd.toInt()).mapNotNull { motionBySecond[it] }
                    val avgMotion = if (motionValues.isNotEmpty()) motionValues.average() else 0.15
                    val motionNorm = ((avgMotion / 0.25) * 75.0).coerceIn(20.0, 100.0)

                    val weighted = (
                        hookNorm * niche.hookWeight +
                            energyNorm * niche.energyWeight +
                            pacingNorm * niche.pacingWeight +
                            motionNorm * niche.motionWeight
                        ).toInt().coerceIn(50, 99)

                    val breakdown = ScoreBreakdown(
                        hookScore = hookNorm.toInt(),
                        energyScore = energyNorm.toInt(),
                        pacingScore = pacingNorm.toInt(),
                        motionScore = motionNorm.toInt()
                    )

                    candidates.add(
                        OfflineHighlight(
                            rank = 0,
                            title = "Clip @ ${formatMinSec(snappedStart.toDouble())}",
                            startTimeSec = snappedStart.toDouble(),
                            endTimeSec = snappedEnd,
                            score = weighted,
                            audienceLabel = niche.label,
                            peakReason = buildReason(breakdown, niche),
                            breakdown = breakdown
                        )
                    )
                }
            }
            rawStart += stepSec
        }

        val sorted = candidates.sortedByDescending { it.score }
        val selected = mutableListOf<OfflineHighlight>()
        for (cand in sorted) {
            val overlaps = selected.any { existing -> overlapRatio(existing, cand) > 0.50 }
            if (!overlaps) {
                selected.add(cand.copy(rank = selected.size + 1))
            }
            if (selected.size >= numClips) break
        }
        return selected
    }

    private fun snapToSilenceValley(
        buckets: List<EnergyBucket>,
        targetSec: Int,
        searchRadiusSec: Int
    ): Int {
        val minSec = (targetSec - searchRadiusSec).coerceAtLeast(0)
        val maxSec = (targetSec + searchRadiusSec).coerceAtMost((buckets.size - 1).coerceAtLeast(0))
        var bestSec = targetSec.coerceIn(minSec, maxSec)
        var lowestRms = Double.MAX_VALUE
        for (s in minSec..maxSec) {
            val rms = buckets.getOrNull(s)?.rmsEnergy ?: continue
            if (rms < lowestRms) {
                lowestRms = rms
                bestSec = s
            }
        }
        return bestSec
    }

    private fun buildReason(b: ScoreBreakdown, niche: AudienceNiche): String {
        val top = listOf(
            "Strong 3s hook" to b.hookScore,
            "High vocal energy" to b.energyScore,
            "Tight pacing" to b.pacingScore,
            "Dynamic visual motion" to b.motionScore
        ).maxByOrNull { it.second }?.first ?: "Balanced highlight"
        return "$top • Tuned for ${niche.label}"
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
