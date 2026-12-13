# Shorts Studio Offline V2 (100% No-API Android APK)

A completely **offline, API-free, unlimited** Android Shorts generator combining the best open-source clipping heuristics (`AI-Youtube-Shorts-Generator`, `PeakCut`, `oneclip`) into a standalone on-device app.

## What Makes V2 More Accurate
1. **Self-Audience Niche Tuning**: Choose *Podcast / Talking*, *Comedy / Reactions*, *Gaming / High Energy*, or *Facts / Tutorial* to automatically re-weight scoring signals.
2. **4-Signal Virality Ranker**: Scores every window (`50–99`) on **Hook Delta** (first 3s jump), **Vocal Energy**, **Active Pacing**, and **Visual Motion / Scene Cuts** (`MediaMetadataRetriever` frame diff).
3. **Silence-Valley Boundary Snapping**: Snaps clip start/end points to the quietest nearby pause (`±3s`) so clips don't cut mid-sentence.
4. **In-App ExoPlayer Preview & Fine-Trim**: Preview ranked `#1–#5` clips inside the app and nudge `-2s/+2s` Start/End before saving or sharing.
