# CineForge — AI Video Studio & Multi-Track Timeline Editor

CineForge is a native, local-first AI video creation and non-linear editing (NLE) studio for Android phones, foldables, tablets, and ChromeOS.

## Transparent Cost Model

**CineForge is 100% free.**
- **No subscriptions, no hidden paywalls, no artificial usage caps, and no paywall watermarks on exports.**
- **No required account** and **no telemetry without explicit opt-in consent** (off by default).
- **Bring Your Own Keys (BYO) or Local Hardware**: All cloud video generation costs are paid directly to the provider you choose using your own API key (Google Veo, OpenAI Sora, Luma Dream Machine, Fal.ai / Replicate), or run at **$0.00 API cost** on your own local GPU inference server.
- Built-in cinematography prompt expansion and continuity assistance use Firebase AI Logic with no manual key setup required.

## Core Capabilities

1. **AI Video Generation & Batch Queue**
   - Text-to-Video, Image-to-Video (with motion strength & direction), and Video-to-Video modes.
   - Style presets, shot templates (establishing, close-up, over-the-shoulder, tracking), camera controls (pan, tilt, dolly, zoom, orbit), 720p/1080p/4K, 16:9/9:16/1:1/4:5, 24/30/60 fps, and seed reproducibility.
   - Built-in Gemini Prompt Assistant with an optional toggle to keep your original prompt unchanged, plus a project Continuity Bible for consistent characters and locations.
   - Pre-confirmation cost estimates and a priority-ordered batch queue with progress, cancel, and retry.
2. **Provider & Security Layer**
   - Pluggable `VideoGenerationProvider` SPI with cloud adapters (Google Veo, OpenAI Sora, Luma Dream Machine, Fal.ai / Replicate) and a Local Inference Server HTTP adapter (ComfyUI / Diffusers worker) featuring GPU/VRAM detection and open-source model recommendations.
   - Hardware-backed **Android Keystore (AES-256-GCM)** encrypted vault for API keys; keys are never logged or sent anywhere except the provider you select.
3. **Multi-Track Timeline Video Editor**
   - Unlimited Video, Audio, Text, and Overlay tracks (bounded only by device memory).
   - Select, Trim, Split, Ripple Delete, Slip, Slide, and Roll editing tools backed by an immutable Command Pattern with unlimited undo/redo, 30-second autosave, and crash recovery.
   - Keyframe animation (position, scale, rotation, opacity, volume), transitions (cross dissolve, wipe, zoom, glitch, custom), speed control (constant, reverse, freeze frame, speed ramp), `.cube` 3D LUT color grading with before/after split view, effects/chroma key/masking, animated text templates, editable SRT/VTT auto-captions, audio waveforms & beat auto-cutting, and customizable NLE keyboard shortcuts for tablets & ChromeOS.
4. **Hardware Export & C2PA Provenance**
   - Hardware-accelerated Android `MediaCodec`/`MediaMuxer` pipeline for MP4 (H.264 / H.265), MOV, WebM (VP9), and Animated GIF, with YouTube, TikTok, Instagram, and Shorts presets.
   - Automatic **C2PA Content Credentials** embedding (ISO BMFF UUID box + `.c2pa.json` sidecar) and optional visible `"AI-Generated"` label.
   - Open, human-readable `.cineforge.json` project import/export.
5. **Responsible Use & Safety**
   - Blocks generation requests depicting real identifiable public figures in sexual, violent, or defamatory contexts and warns on real-person likenesses.
   - Session-only face-consent checkbox (never written to disk) for uploaded images depicting real people.
   - Local policy report mechanism and explicit local-first privacy pledge.

## Quick Setup Guide

1. **Add Provider API Keys**: Open **Settings > Android Keystore API Key Vault**, paste your key for Google Veo, OpenAI Sora, Luma Dream Machine, or Fal.ai, and tap **Save**.
2. **Connect a Local Open-Source GPU Worker (Optional)**: Run a local ComfyUI or Diffusers HTTP worker (e.g., `http://10.0.2.2:8188` on emulator or your LAN workstation), enter the URL in **Settings > Local Inference Server**, and tap **Detect GPU & Recommend Open Models**.
3. **Create, Edit & Export**: Start a 24 fps project in **Studio**, generate or import clips via the zero-permission Android Photo Picker, edit on the multi-track timeline, and render with C2PA Content Credentials in **Export**.

## Third-Party Open-Source Licenses

- Android Jetpack (Compose, Navigation, Room, DataStore, Lifecycle) — Apache License 2.0
- Kotlin Standard Library & Coroutines — Apache License 2.0
- OkHttp, Retrofit, Moshi — Apache License 2.0
- Coil Compose — Apache License 2.0
- Firebase AI Logic & App Check Android SDK — Apache License 2.0
- Space Grotesk, Plus Jakarta Sans, JetBrains Mono — SIL Open Font License 1.1
