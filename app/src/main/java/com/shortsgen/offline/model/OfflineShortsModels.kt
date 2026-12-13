package com.shortsgen.offline.model

enum class AspectRatioOption(val label: String, val width: Int, val height: Int) {
    VERTICAL_9_16("9:16 Shorts / Reels", 1080, 1920),
    SQUARE_1_1("1:1 Square", 1080, 1080),
    PORTRAIT_4_5("4:5 Feed", 1080, 1350)
}

enum class ClipDurationPreset(val label: String, val seconds: Int) {
    SHORT_25S("25s Punchy", 25),
    MEDIUM_35S("35s Balanced", 35),
    LONG_50S("50s Story", 50)
}

enum class PipelineStage(val title: String) {
    IDLE("Ready (100% Offline)"),
    SCANNING_AUDIO("1. Scanning audio energy & speech peaks"),
    SCORING_CLIPS("2. Ranking top moments & removing overlaps"),
    RENDERING_CLIPS("3. Rendering 9:16 clips on-device"),
    COMPLETED("Done — Unlimited Offline Export"),
    FAILED("Error")
}

data class EnergyBucket(
    val startSec: Double,
    val endSec: Double,
    val rmsEnergy: Double,
    val peakEnergy: Double
)

data class OfflineHighlight(
    val title: String,
    val startTimeSec: Double,
    val endTimeSec: Double,
    val score: Int,
    val peakReason: String
)

data class GeneratedShort(
    val id: String,
    val title: String,
    val startTimeSec: Double,
    val endTimeSec: Double,
    val viralScore: Int,
    val peakReason: String,
    val outputMp4Path: String
)
