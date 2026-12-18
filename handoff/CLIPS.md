# MIDO AI version 2 — character clips

Prepared locally on 2026-12-18. Originals were not touched, nothing went to GitHub, and no watermark was removed, covered, cropped out, or flipped away. The explaining clips still carry their big semi-transparent "OpenArt" watermark across the face (I checked an encoded frame to confirm), which is exactly why the sources are named `-temp`.

**Set: 23 video clips** (4 engines × 6 states, minus Nemotron idle, which does not exist as a video — see Missing). Sources total **39.21 MB** (39,214,844 bytes); the compressed app copies in `raw/` total **6.61 MB** (6,608,268 bytes).

## The big problem first: backgrounds do not match

The idle and working clips from the preview are VP9 WebM with a real alpha channel (`alpha_mode=1`; I verified transparent corners with the libvpx decoder). The preview lays them over a solid engine-coloured stage — blue `#0bb4f6`, orange-red `#f05138`, dark `#1e293b`, green `#76b900` — and the Android version 2 stage does the same kind of thing, with an animated engine colour and glow.

The other four states (laughing, thinking, searching, explaining) are opaque, with a near-white background baked in (corners measure 251–255). Put one of those on the coloured stage as-is and you'll see a white square with the character inside it, every time the state switches. That is the single most visible issue in this set, and I did not fix it here because fixing it means changing pixels Mido hasn't approved.

Three honest options, in the order I'd try them:

1. **Key out the white and composite onto the engine colour**, matching what I did for idle/working. The background is flat and near-pure white, so this is very doable, but the white hair, eyes, and hoodie strings are the risk — a sloppy key eats into them. It needs a flood-fill/connected-background approach, not a plain chroma key, plus a visual check per state.
2. **Keep alpha end to end** (VP9 WebM with alpha, or a sprite/animated-image route) and let the app's own stage show through, glow and gradient included. This preserves the approved preview look best, but alpha video support on Android needs real-device verification; ExoPlayer/Media3 hardware VP9 decoding often drops the alpha plane.
3. **Design around it**: present the white clips inside a deliberate white card/frame. Cheapest, but it changes the look Mido approved, and the character would visibly jump between "on the stage" and "in a card".

What I shipped in `raw/` for idle/working: H.264 can't carry alpha, so a naive conversion would have produced black (or, for Gemini, leftover green) behind the character. Instead I composited the transparency onto each engine's flat stage colour from the preview, so those clips look right on a matching stage. The catch is that the Android stage has a gradient/glow, so a flat-coloured video rectangle may show faint edges unless the video fills the stage (cover) or the stage behind it is made flat. If the team picks option 2, use the original WebM files, not these MP4s.

## Clip table

All sources are square, none has an audio track, and the character is anchored to the bottom edge in every one. SSIM/PSNR compare the first and last frames (alpha clips composited on their stage colour first); 1.0 would be a perfect loop.

| App copy | Source (under `~/workspace/`) | Dur. | Source res / fps / codec | Source size | Audio | App copy | Loop SSIM (PSNR) |
|---|---|---|---|---|---|---|---|
| `char_gemini_idle.mp4` | `ts-spaces/mido-ai/assets/gemini-idle.webm` | 5.00s | 480×480 / 24fps / vp9 | 3.34 MB | no | 480×480, 268 KB | 0.825 (17.9 dB) |
| `char_groq_idle.mp4` | `ts-spaces/mido-ai/assets/groq-idle.webm` | 5.00s | 480×480 / 24fps / vp9 | 2.12 MB | no | 480×480, 266 KB | 0.817 (18.2 dB) |
| `char_openrouter_idle.mp4` | `ts-spaces/mido-ai/assets/openrouter-idle.webm` | 5.00s | 480×480 / 24fps / vp9 | 2.06 MB | no | 480×480, 238 KB | 0.824 (18.6 dB) |
| `char_gemini_working.mp4` | `ts-spaces/mido-ai/assets/gemini-working.webm` | 5.00s | 480×480 / 24fps / vp9 | 3.07 MB | no | 480×480, 205 KB | 0.980 (30.2 dB) |
| `char_groq_working.mp4` | `ts-spaces/mido-ai/assets/groq-working.webm` | 5.00s | 480×480 / 24fps / vp9 | 1.88 MB | no | 480×480, 210 KB | 0.980 (30.2 dB) |
| `char_nemotron_working.mp4` | `ts-spaces/mido-ai/assets/nemotron-working.webm` | 5.00s | 480×480 / 24fps / vp9 | 1.92 MB | no | 480×480, 219 KB | 0.983 (30.2 dB) |
| `char_openrouter_working.mp4` | `ts-spaces/mido-ai/assets/openrouter-working.webm` | 5.00s | 480×480 / 24fps / vp9 | 1.77 MB | no | 480×480, 182 KB | 0.985 (30.7 dB) |
| `char_gemini_laughing.mp4` | `mido-ai/laugh/gemini-laugh-blue.mp4` | 5.17s | 768×768 / 24fps / h264 | 1.43 MB | no | 720×720, 281 KB | 0.979 (33.0 dB) |
| `char_groq_laughing.mp4` | `mido-ai/laugh/groq-laugh-orange.mp4` | 5.17s | 768×768 / 24fps / h264 | 1.45 MB | no | 720×720, 283 KB | 0.971 (33.0 dB) |
| `char_nemotron_laughing.mp4` | `mido-ai/laugh/nemotron-laugh.mp4` | 5.17s | 768×768 / 24fps / h264 | 3.66 MB | no | 720×720, 300 KB | 0.983 (32.9 dB) |
| `char_openrouter_laughing.mp4` | `mido-ai/laugh/openrouter-laugh-black.mp4` | 5.17s | 768×768 / 24fps / h264 | 1.33 MB | no | 720×720, 280 KB | 0.980 (33.1 dB) |
| `char_gemini_thinking.mp4` | `mido-ai/clips/gemini-thinking.mp4` | 5.17s | 768×768 / 24fps / h264 | 0.96 MB | no | 720×720, 172 KB | 0.666 (11.9 dB) |
| `char_groq_thinking.mp4` | `browser_downloads/sess-3856696564/browser-download-20261218T172257.317544723Z-1-tmpzx3fo_v1.mp4` | 4.81s | 640×640 / 16fps / h264 | 0.73 MB | no | 640×640, 305 KB | 0.636 (11.9 dB) |
| `char_nemotron_thinking.mp4` | `mido-ai/clips/nemotron-thinking.mp4` | 5.17s | 768×768 / 24fps / h264 | 2.93 MB | no | 720×720, 169 KB | 0.684 (12.1 dB) |
| `char_openrouter_thinking.mp4` | `mido-ai/clips/openrouter-thinking.mp4` | 5.17s | 768×768 / 24fps / h264 | 0.84 MB | no | 720×720, 158 KB | 0.693 (11.8 dB) |
| `char_gemini_searching.mp4` | `mido-ai/clips/gemini-searching.mp4` | 4.81s | 640×640 / 16fps / h264 | 1.11 MB | no | 640×640, 342 KB | 0.626 (11.7 dB) |
| `char_groq_searching.mp4` | `mido-ai/clips/groq-searching.mp4` | 4.81s | 640×640 / 16fps / h264 | 0.83 MB | no | 640×640, 350 KB | 0.630 (11.7 dB) |
| `char_nemotron_searching.mp4` | `mido-ai/clips/nemotron-searching.mp4` | 4.81s | 640×640 / 16fps / h264 | 1.14 MB | no | 640×640, 354 KB | 0.631 (12.0 dB) |
| `char_openrouter_searching.mp4` | `mido-ai/clips/openrouter-searching.mp4` | 4.81s | 640×640 / 16fps / h264 | 1.05 MB | no | 640×640, 332 KB | 0.644 (11.5 dB) |
| `char_gemini_explaining.mp4` | `mido-ai/clips/gemini-explaining-temp.mp4` | 5.04s | 960×960 / 24fps / h264 | 1.52 MB | no | 720×720, 386 KB | 0.982 (35.7 dB) |
| `char_groq_explaining.mp4` | `mido-ai/clips/groq-explaining-temp.mp4` | 5.04s | 960×960 / 24fps / h264 | 1.03 MB | no | 720×720, 397 KB | 0.984 (36.4 dB) |
| `char_nemotron_explaining.mp4` | `mido-ai/clips/nemotron-explaining-temp.mp4` | 5.04s | 960×960 / 24fps / h264 | 1.56 MB | no | 720×720, 384 KB | 0.984 (35.7 dB) |
| `char_openrouter_explaining.mp4` | `mido-ai/clips/openrouter-explaining-temp.mp4` | 5.04s | 960×960 / 24fps / h264 | 1.46 MB | no | 720×720, 372 KB | 0.983 (35.9 dB) |

Totals: sources **39.21 MB**, app copies **6.61 MB**.

## Where idle and working really come from

I read `~/workspace/ts-spaces/mido-ai/index.html` rather than guessing. The preview builds video URLs as `assets/<engine>-<clip>.webm` for idle and working, with one exception: Nemotron idle is not a video at all. It's `assets/nemotron-idle.png` (480×480, RGBA, 166,177 bytes) warped live on a WebGL canvas — the head stays rigid above the chin, the motion fades out through the neck, and spring-driven random tilts, nods, and pauses mean it never repeats. The three video idles and all four working clips share the same base motion per state, recoloured per engine (identical framing boxes, near-identical metrics).

Working is the PC clip: laptop, headphones, grey desk filling the bottom from edge to edge. The preview deliberately shows it with `object-fit: cover`, anchored to the bottom and stretched to the full stage width, while idle sits smaller (scale 0.92, bottom-anchored). The Android player should copy that distinction, or the desk will float with stage colour visible around it.

## Groq's thinking clip: the download is his own, `clips/` is not

`mido-ai/clips/groq-thinking.mp4` is the recoloured one. It's 768×768, 24fps, 124 frames, 991,394 bytes — the same shape as the Gemini/OpenRouter/Nemotron thinking clips — and its frames match that shared animation (neutral start, hand rises to the chin, ends still thinking). Groq's own orange clip is the recorded download, `browser_downloads/sess-3856696564/browser-download-20261218T172257.317544723Z-1-tmpzx3fo_v1.mp4`: 640×640, 16fps, 77 frames, 728,624 bytes, different hash (md5 `4c1934c8…` vs `4982afd9…`), and visibly different acting — he taps a finger to his cheek and ends with the hand back down. That's the one in the set as `char_groq_thinking.mp4`. The trade-off is real: his own clip is 16fps and 640px while the others are 24fps/768px, so his thinking will look slightly less smooth. That was Mido's call to keep his own, and it's noted here rather than silently swapped.

## Loop verdicts (Mido's rule: the clip loops while the state lasts)

- **Working — clean loop.** SSIM 0.980–0.985. Same pose, desk, and framing at both ends; typing just continues.
- **Explaining — clean loop.** SSIM 0.982–0.984. He returns to the exact neutral pose, hands down. The watermark is the problem with this state, not the loop.
- **Laughing — clean loop.** SSIM 0.971–0.983. Neutral at both ends, fist comes up mid-laugh and goes back down. If laughing should feel like a burst rather than a loop, playing it once and returning to idle would also work, since it starts and ends neutral.
- **Idle (Gemini/Groq/OpenRouter) — small visible snap.** SSIM 0.817–0.825. Framing and body don't move (bounding box identical to three decimals), but the head tilt and eyes don't quite return to the starting position, so there's a subtle jump every 5 seconds. The preview already loops these and Mido has seen them, so this is a known quantity, not a surprise.
- **Thinking, 768px set (Gemini/OpenRouter/Nemotron) — obvious jump.** SSIM 0.666–0.693. The clip starts neutral with no hand visible and ends with the hand on the chin, mid-thought. Looping makes the hand vanish and the whole gesture restart. If thinking lasts a while (waiting on a slow model), this will be the most noticeable loop in the app. Options: trim to a hand-on-chin sub-loop, ping-pong (forward/reverse) it, or play once and hold/freeze near the end. I didn't do any of these — they're editing decisions for Mido.
- **Groq thinking (his own) — obvious jump, different reason.** SSIM 0.636. The pose does come back to neutral, but the character drifts during the clip: his bounding box moves from x 0.136–0.903 to 0.067–0.825 of the width, and the face ends flatter-mouthed than it started. The loop will snap him sideways and restore the smile.
- **Searching (all four) — obvious jump.** SSIM 0.626–0.644, the worst in the set. Same drift problem: the character shifts left and shrinks slightly over the clip (box 0.131–0.903 → 0.078–0.836), with bigger-looking eyes at the end, even though the shading-eyes gesture itself completes. At 16fps the motion is also choppier than the other states.

## Framing and quality notes

- Everything is 1:1 and bottom-anchored, which is good news: one player rectangle works for all states. But the character's size inside the square differs. Idle/working are 480px and the idle character is a bit larger in frame (box x 0.102–0.904) than the white-background states (about 0.135–0.904), and working is a different composition entirely (desk, character on the left). Expect a small scale pop on state switches even after backgrounds are fixed; per-state scale factors in the player would smooth it.
- Resolution and frame rate are mixed: idle/working 480px/24fps, laughing and 768-thinking 768px/24fps, explaining 960px/24fps, searching and Groq-thinking 640px/16fps. On a half-screen stage the 480px clips are the softest, and they're the ones on screen most.
- Explaining is temporary by name and by watermark. The "OpenArt" text sits across the eyes and mouth, so it can't be cropped or covered even if that were allowed — this state needs a clean regeneration or a licensed export before release.

## How the app copies were made

`raw/char_<engine>_<state>.mp4`, H.264 High profile, CRF 27, yuv420p, faststart, no audio track (there wasn't any to strip). I capped the size at 720×720 without upscaling, so 480 and 640 sources kept their native size, and I kept native frame rates — including the 16fps clips, since inventing frames wouldn't make them smoother, just bigger. Alpha clips were composited on their engine stage colour as described above; every other clip's pixels, framing, and watermark are as they came. I verified the outputs with ffprobe (all H.264, no audio, frame counts preserved — the WebM conversions keep all 120 frames) and eyeballed encoded frames of working and explaining.

## Missing

- **Nemotron idle (video)** — doesn't exist. The preview animates `nemotron-idle.png` procedurally; I copied that PNG to `version2-assets/char_nemotron_idle.png` so the Android side can port the same canvas warp (best match to what Mido approved, and it never visibly loops), or someone can render a loop from it later. I did not fake a static or Ken-Burns MP4.
- **Listening** — doesn't exist for any engine.
- **Confusion / doesn't-understand** — doesn't exist for any engine.

No placeholders were made for any of these.
