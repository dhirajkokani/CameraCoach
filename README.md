# CameraCoach

Personal, 100% offline Android camera coaching app for Samsung Galaxy A07 5G (`arm64-v8a`, `minSdk 26`, `targetSdk 35`).

## Download Latest Build
- Direct APK download (rolling pre-release): [Releases — `latest`](https://github.com/dhirajkokani/CameraCoach/releases/tag/latest)

## Privacy
- Zero network permissions (`INTERNET` and `ACCESS_NETWORK_STATE` are stripped with `tools:node="remove"` and enforced in CI via `aapt2 dump permissions`).
- No analytics, telemetry, or cloud APIs.

## Milestones
- **Milestone 1 — Camera** (current): Full-screen CameraX preview, full-resolution JPEG capture via `MediaStore`, front/back switch, flash, tap-to-focus, exposure slider, rule-of-thirds grid, stock camera shortcut, and horizon / automatic >60° flat-lay bubble level (green within 1.5°).
- **Milestone 2 — Live Coach** (next): Offline MediaPipe face/pose landmarker coaching with prioritized single-tip overlay, steady/light checks, and optional auto-shutter.
- **Milestone 3 — Shot Ideas** (planned): Offline EmbeddingGemma 2 Text-Vision 440M shot recipe matching and "My Style" reference framing guides.