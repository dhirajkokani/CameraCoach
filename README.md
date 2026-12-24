# CameraCoach

Personal, 100% offline Android camera coaching app for Samsung Galaxy A07 5G (`arm64-v8a`, `minSdk 26`, `targetSdk 35`).

## Download Latest Build
- Direct APK download (rolling pre-release): [Releases — `latest`](https://github.com/dhirajkokani/CameraCoach/releases/tag/latest)

## Privacy
- Zero network permissions (`INTERNET` and `ACCESS_NETWORK_STATE` are stripped with `tools:node="remove"` and enforced in CI via `aapt2 dump permissions`).
- No analytics, telemetry, or cloud APIs.

## Milestones
- **Milestone 1 — Camera** (done): Full-screen CameraX preview, full-resolution JPEG capture via `MediaStore`, front/back switch, flash, tap-to-focus, exposure slider, rule-of-thirds grid, stock camera shortcut, and horizon / automatic >60° flat-lay bubble level (green within 1.5°).
- **Milestone 2 — Live Coach** (done): Offline MediaPipe Face/Pose landmarker coaching (`face_landmarker.task`, `pose_landmarker_lite.task` bundled in assets), ~6 fps `STRATEGY_KEEP_ONLY_LATEST` analysis with `SurfaceView` preview optimization, `Portrait` / `Full body` / `Food` / `Scenery` modes, prioritized single-tip overlay with ~1 s stabilization, move/tilt front/back direction checks, green `Ready` state, and optional auto-shutter (off by default).
- **Milestone 3 — Shot Ideas** (current): On-demand EmbeddingGemma 2 Text-Vision 440M via MediaPipe Tasks Retrieval (`UniversalEmbedder`, CPU delegate), user-imported `.litertlm` copied to app-private storage, 60 original shot recipes (top 3 ideas to try), "My Style" (5–50 private resized thumbnails, top 3 visual framing guides + optional ghost overlay), disk-cached vectors, and graceful OOM/error fallback.