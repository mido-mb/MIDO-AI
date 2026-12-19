# MIDO AI

Arabic AI chat with four character engines — **Gemini, Groq, OpenRouter, Nemotron/Cohere**.

- 📱 **Android app:** `app/` (Kotlin/Compose)
- 🌐 **Website:** https://mido-mb.github.io/MIDO-AI/ — source in [`web/`](web/README.md), deployed to GitHub Pages by `.github/workflows/pages.yml`
- ☁️ **Server mode:** `worker/` (Cloudflare Worker at https://k.mido11mb.workers.dev) — Firebase Google login + activation codes, shared by app and website

> **Sync rule: every future update applies to BOTH the Android app and the website.**
> When engines, models, characters, colors, prompts, or the Worker API change on one side, update the other in the same change (`ChatModels.kt` ↔ `web/index.html`). See [`web/README.md`](web/README.md) for details and one-time owner setup (Worker redeploy for CORS, Firebase authorized domain).
