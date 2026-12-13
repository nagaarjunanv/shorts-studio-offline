# Shorts Studio Offline (100% No-API Android APK)

A completely **offline, API-free, unlimited** Android Shorts generator inspired by `AI-Youtube-Shorts-Generator`.

## Why Zero-API?
- **No API keys, no rate limits, no per-minute quotas.**
- **No `INTERNET` permission** in `AndroidManifest.xml` — works in Airplane Mode and keeps your videos 100% private.
- **On-Device Pipeline**:
  1. `OfflineAudioAnalyzer`: Decodes audio locally with `MediaExtractor` + `MediaCodec` to compute 1-second RMS energy and peak spikes.
  2. `OfflineHighlightScorer`: Ranks candidate windows on 3s opening hook jump, vocal energy, dynamic peaks, and low dead-air ratio, then deduplicates `>50%` overlaps.
  3. `OnDeviceMediaProcessor`: Trims and crops to `9:16`, `1:1`, or `4:5` locally using Android `Media3 Transformer`.

## Build the APK
1. Push this folder to a GitHub repository (or open in Android Studio).
2. Run **Actions → Build Offline Android APK → Run workflow**.
3. Download `AI-Shorts-Offline-Debug-APK` or `AI-Shorts-Offline-Release-APK`.
