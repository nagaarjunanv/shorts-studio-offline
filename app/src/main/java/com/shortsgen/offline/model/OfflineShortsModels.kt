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

/**
 * Self-Audience Niche presets that tune how the offline virality scorer
 * weights opening hooks, vocal pacing, energy spikes, and visual motion.
 */
enum class AudienceNiche(
    val label: String,
    val description: String,
    val hookWeight: Double,
    val energyWeight: Double,
    val pacingWeight: Double,
    val motionWeight: Double
) {
    PODCAST_TALKING(
        label = "Podcast / Talking",
        description = "Prioritizes crisp vocal pacing, hooks & clean pause cuts",
        hookWeight = 0.30,
        energyWeight = 0.25,
        pacingWeight = 0.35,
        motionWeight = 0.10
    ),
    COMEDY_REACTIONS(
        label = "Comedy / Reactions",
        description = "Prioritizes sudden laugh/reaction spikes & expressive motion",
        hookWeight = 0.25,
        energyWeight = 0.35,
        pacingWeight = 0.20,
        motionWeight = 0.20
    ),
    GAMING_ACTION(
        label = "Gaming / High Energy",
        description = "Prioritizes fast scene changes, visual action & hype peaks",
        hookWeight = 0.20,
        energyWeight = 0.30,
        pacingWeight = 0.15,
        motionWeight = 0.35
    ),
    FACTS_TUTORIAL(
        label = "Facts / Tutorial",
        description = "Prioritizes strong 3s hook & dense zero-dead-air delivery",
        hookWeight = 0.35,
        energyWeight = 0.20,
        pacingWeight = 0.35,
        motionWeight = 0.10
    )
}

enum class PipelineStage(val title: String) {
    IDLE("Ready (100% Offline)"),
    SCANNING_AUDIO("1. Scanning audio energy & silence valleys"),
    ANALYZING_MOTION("2. Detecting visual motion & scene cuts"),
    SCORING_CLIPS("3. Ranking audience fit, hooks & deduplicating"),
    RENDERING_CLIPS("4. Rendering 9:16 clips on-device"),
    COMPLETED("Done — Ranked & Ready"),
    FAILED("Error")
}

data class EnergyBucket(
    val startSec: Double,
    val endSec: Double,
    val rmsEnergy: Double,
    val peakEnergy: Double
)

data class ScoreBreakdown(
    val hookScore: Int,
    val energyScore: Int,
    val pacingScore: Int,
    val motionScore: Int
)

data class OfflineHighlight(
    val rank: Int,
    val title: String,
    val startTimeSec: Double,
    val endTimeSec: Double,
    val score: Int,
    val audienceLabel: String,
    val peakReason: String,
    val breakdown: ScoreBreakdown
)

data class GeneratedShort(
    val id: String,
    val rank: Int,
    val title: String,
    val startTimeSec: Double,
    val endTimeSec: Double,
    val viralScore: Int,
    val audienceLabel: String,
    val peakReason: String,
    val breakdown: ScoreBreakdown,
    val outputMp4Path: String
)
