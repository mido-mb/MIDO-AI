# MIDO AI — Website (web/)

Live site: https://mido-mb.github.io/MIDO-AI/ (deployed from `web/` by `.github/workflows/pages.yml` on every push to `main` that touches `web/**`).

Single-file Arabic RTL website (`index.html`, no build step) mirroring the Android app:

- 4 character engines — Gemini, Groq, OpenRouter, Nemotron/Cohere — with the new character videos/images (`char_*_new.mp4` / `char_*_new.png`) loaded from this repo's raw files, so updating the app assets updates the site.
- Responsive layout: mobile = character on top, chat below; wide screens = chat on the **right**, characters on the **left**.
- Settings (theme, font size, temperature, voice readout, animations, system prompt, Worker URL, optional own API keys stored only in the browser), per-engine chat history, export/clear.
- Firebase Google login + activation code via the existing Worker `https://k.mido11mb.workers.dev` (`POST /redeem`, then `POST /ai/{engine}`), same flow as Android server mode. Own-key direct mode is the fallback.

## ⚠️ Keep app + website in sync

**Every future update must apply to BOTH the Android app and this website.** When engines, models, characters, colors, prompts, or the Worker API change in the app (`app/src/main/java/com/example/data/model/ChatModels.kt`, `ServerMode.kt`), update `ENGINES`/logic in `web/index.html` in the same change — and vice versa.

## Owner setup still needed (one-time)

1. **Worker CORS + redeploy:** `worker/src/index.js` now sends CORS headers for the website, but the live Worker only picks that up after redeploying it (Cloudflare dashboard / `wrangler deploy`). Secrets are untouched. Until then, browser calls to `/redeem` and `/ai/*` are blocked by CORS; own-key mode still works.
2. **Firebase Web app + authorized domain:** in Firebase console, register a Web app for project `gen-lang-client-0502526601`, add `mido-mb.github.io` under Authentication → Settings → Authorized domains, and replace `appId` in `web/index.html` if the console issues a web appId. Google login may fail with `auth/unauthorized-domain` until then.

## Local preview

Open `index.html` in a browser, or serve the folder: `python3 -m http.server -d web`.
