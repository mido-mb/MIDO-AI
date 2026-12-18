# MIDO AI version 2 — prepared specification (2026-12-18)

Status: specification plus prepared assets, NOT implemented app code. Mido's standing division of
labor is that a specialized coding tool writes the code and Nano checks it, so this file is the
exact brief for that tool. Base: `origin/main` at 06814e6 (local worktree `version2/`, branch
`version2-local`). Nothing was pushed, PR #2 was not merged, no Actions build was triggered.

## What main actually has (verified in code, 2026-12-18)

- Bubble navigation and character swipe ARE on main (AI Studio's version):
  `EngineSwitcherStrip` with a clamped glass bubble in ChatComponents.kt, horizontal drag on the
  character in CharacterStage.kt, RTL-aware neighbour selection with `getOrNull` (no wraparound)
  in ChatScreen.kt. Untested on a phone.
- PR #2 (3d554b1) does NOT contain the bubble, the swipe, the hello screen or an Actions computer
  runner. Copilot's third task never pushed those. PR #2's unique value is: layered eye/mouth/hand
  drawables (superseded by real video clips), grouped settings with temperature UI, ApiTemperature,
  stable signing that fails if the secret is missing, `VERSION_CODE` from the run number, and
  update verification. Main already has SHA-256 and signing-certificate verification in
  UpdateManager.kt, plus Nemotron, onboarding, the hello overlay and the credit line.
- A merge of PR #2 today conflicts in 14 files (git merge-tree): build.yml, MainActivity,
  SecurePreferences, ChatModels, UpdateManager, ChatViewModel, CharacterStage, ChatComponents,
  ChatScreen, SettingsScreen, UpdateScreen (add/add), char_nemotron_idle.png (binary), the
  Robolectric test and version.json. Resolving it in PR #2's favour would delete the bubble, the
  swipe, onboarding improvements and the hello screen. Recommendation: do not merge PR #2.
  Cherry-pick ideas instead — temperature UI, run-number versionCode, fail-if-secret-missing
  signing — onto main, and close PR #2 with a note.
- Main's `versionCode` is still hardcoded 1 and the workflow generates a temporary keystore when
  `DEBUG_KEYSTORE_BASE64` is absent. Version 2 must bump versionCode (ideally from the run number)
  or the in-app update will never trigger, and Mido still has to create the secret or the update
  may refuse to install over version 1.
- The stage today is static PNGs (`char_<engine>_<expression>.png`) swapped with AnimatedContent,
  plus breathing scale (1.008/1.015), tap bounce and a launch rotation. Mido's rule is a fixed
  body with no bobbing or breathing zoom, so those transforms must go when video lands.
- Group rectangles exist as a Row of four, but inside a square `aspectRatio(1f)` box centred on the
  stage, so they are four narrow columns in the middle rather than four rectangles using the stage
  width. Fix that while touching the stage. Non-speakers also get `alpha = 0.72f` and the speaker a
  1.06 focus scale; keep the dimming if it reads well, drop the scale (fixed body).
- Stage height is correctly stable: ChatScreen remembers the full height while the IME is closed
  and uses `stageSizeRatio` (default 0.50) of that, so the keyboard does not shrink it.

## Character video integration

Assets are prepared in `version2-assets/raw/` as `char_<engine>_<state>.mp4` (H.264, silent,
watermark on explaining left exactly as Mido approved). They belong in `app/src/main/res/raw/`.
See `version2-assets/CLIPS.md` for the inventory, loop verdicts and framing notes.

States (Mido's rules, 2026-12-18, replacing any earlier mapping). Every state is wired to the
thing that actually triggers it. Every state except laughing loops its clip for as long as the
state lasts; when it ends she returns to normal. Missing clips (listening, confusion, still being
made) fall back to normal — never a blank stage or a still image.

| State | Trigger | Loop |
|---|---|---|
| Normal | resting, nothing happening | yes |
| Listening | Mido typing in the composer, or recording/dictating voice | yes |
| Thinking | message sent, until the first tokens arrive | yes |
| Explaining | the reply is streaming (temporary watermarked clip) | yes |
| Searching | the engine is actually looking something up or running a computer task | yes |
| Working (PC) | a task is running on the computer | yes |
| Confusion | request error, rejected key, quota exhausted — honest Arabic note beside it | yes |
| Laughing | the reply is genuinely playful; also the tap reaction | NO — one shot, then normal |

Group chat: whichever engine holds the turn thinks and then explains, and the other three go into
listening for as long as that one is speaking. When the turn passes, the states pass with it.
While Mido types, all four listen. Between sequences all four are normal. This replaces the earlier
"other three stay normal" rule.

Typing detection must be debounced: enter listening on the first keystroke, stay there, and ease
back to normal only after about 2.5-3 seconds without a keystroke (or when the composer empties or
the message sends). It must not flicker per keystroke, fight the keyboard, or change stage height —
ChatScreen already pins the stage height against the IME, so keep that.

Transitions: brief crossfade (around 180-250ms) between clips, and never restart a clip that is
already playing when the resolved state hasn't changed. That means resolving state per engine first
and keying the player on (engine, state), not on recompositions, token counts or round-info text.
Laughing plays once from the start and hands back to normal on completion, even if the playful
flag is still set.

### Which triggers the code can already detect (verified on main)

Already there: `composerText` changes through `onComposerTextChanged` (the typing source, but the
debounced `isTyping` flow is new); `isVoiceListening` from VoiceInputManager — that's dictation,
and there is NO separate voice-message recording in the code (no MediaRecorder anywhere), so
"recording a voice message" currently means dictation unless recording gets built; `isStreaming`
plus `hasReceivedFirstToken`, which give thinking then explaining exactly; `activeSpeakingEngine`,
which already tracks whose turn it is in group chat; `isTapHappy` for the tap reaction.

New signals needed from the chat layer:
1. Debounced typing state, as above.
2. Per-engine state instead of one `baseExpression`. `currentExpression()` returns a single
   expression and CharacterStage gives it to the speaker and IDLE to the rest. Version 2 needs
   `Map<AiEngine, CharacterState>` (or a resolver function per engine) so listeners, a confused
   engine and a speaker can coexist.
3. Per-engine errors. `_lastErrorType` is only set on the solo path; group turns insert an error
   message and set nothing, so a failed engine can't show confusion today. Track
   `Map<AiEngine, ChatErrorType>` with a timestamp, cleared on that engine's next successful turn
   or when Mido sends again. Confusion should also time out back to normal after a while rather
   than looping forever beside an old error.
4. Searching and working have no trigger at all yet, because the Actions computer and any lookup
   tool aren't in the app. `isSlowWaiting` exists but only on the solo path (the group sequence
   never starts the slow-waiting job), and slow waiting is not searching — don't fake it. Until the
   computer lands, searching/working stay wired to a task-state flow that nothing emits yet, or
   working covers file/PDF analysis, which the send path can detect from the attachment. Ask Mido
   which he wants; don't silently pick.
5. Playful-reply detection. Cheapest honest route that doesn't burn quota: ask the engine in the
   system prompt to end a genuinely playful reply with a hidden marker the app strips before
   display and storage, with a conservative local fallback (laughter words or laughing emoji in
   the reply). No extra classification call. Cap it so the same reply can't retrigger the laugh on
   recomposition or when the chat reopens — only a reply that just finished streaming counts.

Implementation notes:

- Use TextureView plus MediaPlayer, or Media3 if the dependency resolves cleanly under AGP 9.1.1.
  VideoView flashes black on source changes, which would show at every state switch, and it can't
  crossfade. Two players per rectangle (front/back) is the simple way to crossfade without a hole;
  that's eight decoders in group chat on a realme C71, so measure it and drop to a single player
  with a poster frame if the phone struggles.
- Pause and release when the stage leaves composition or the app backgrounds. Respect reduce-motion
  and the character-animation setting by showing normal.
- Remove breathing scale, tap bounce scale, focus scale and launch rotation. The body stays fixed
  and anchored to the bottom edge; all movement is inside the clips.
- Blink and talk-frame image swapping disappear with video. Don't layer them over clips.
- Clip backgrounds and framing differ between sources (see CLIPS.md). The stage colour behind a
  clip must not fight the clip's own background, and every clip must be bottom-anchored with the
  same character scale, or she will jump in size between states.

## Group chat: engines reply to each other (Mido, 2026-12-18)

What main does today, verified: `launchGroupChatSequence` runs two rounds of four engines
sequentially. Each turn reloads the full history, and both clients label other engines' messages
`[Gemini]: …` while the engine's own past messages stay model/assistant. So they already see each
other, including in round 1, where Groq sees Gemini's answer. What's missing: the system prompt
never tells an engine which engine it is, the user's messages carry no name, round 1 isn't
independent, there's no way to ask for another round, history grows without bound, and a missing
key produces a skip note in every round.

Required changes, sized for free quotas (Nemotron is roughly 50 requests a day):

1. Identity and labels. The group system prompt names the engine itself ("أنت Groq…"), lists the
   other three, and explains the transcript labels. Clients label the user `[ميدو]` and keep the
   existing `[Engine]` labels for colleagues. Instruct each engine to address colleagues by name,
   agree, disagree, correct or build on a specific point, and never repeat what was already said
   or speak for another engine.
2. Flow. Round 1: every engine answers from the same snapshot ending at Mido's message, so the
   four answers are genuinely independent. Round 2: each engine gets the full transcript including
   round 1 and the round-2 replies before it, and must respond to at least one colleague by name.
   Then it stops on its own. That's 8 calls per message, the same as today, and 2 Nemotron calls.
3. «كملو النقاش» button in GroupChatControlPanel, next to the summary button, enabled when a group
   exchange exists and nothing is streaming. One press runs exactly one more discussion round
   (4 calls) over the current transcript and stops. No automatic loop, ever. The round info line
   shows which round and whose turn it is.
4. Stop must cancel in-flight calls. It already should: `stopStreaming` cancels the job and both
   clients call `call.cancel()` in `awaitClose`. Verify on a real phone rather than assuming.
5. Failures. Track failed or keyless engines within a sequence, skip them in later rounds of that
   sequence, and write one short honest Arabic note per engine instead of one per round. The rest
   carry on. Don't auto-substitute another engine in group chat — a substitute would be speaking
   under the wrong name — which keeps the quota-failover-with-consent rule intact for solo chat.
6. Bounded transcript. Build the prompt history from a budget, not the whole conversation: always
   include Mido's latest message and the current exchange, then earlier messages newest-first up to
   roughly 12,000 characters, capping any single stored message at about 1,500 characters in the
   prompt (the database keeps the full text), with a short note when older turns were dropped.
   Only the latest attachment travels; older images don't get re-encoded into every call.
7. Character side. `activeSpeakingEngine` already tracks the turn. That engine thinks before its
   first token and explains while tokens arrive; the other three listen for as long as it speaks,
   and the states pass with the turn. While Mido types all four listen. See the state table above.

## Standing specs that must survive

Half-screen stage that doesn't shrink for the keyboard, body fixed to the bottom edge, four
rectangles in group chat, Nemotron fourth, bubble never leaving the bar, swipe where finger,
character and bubble move the same way with no wraparound, hello screen with tap-to-skip, keys
encrypted in the Keystore and never in code or logs, onboarding with free-key links and one key
enough to start, the credit line «تمت صناعة هذا التطبيق من طرف محمد مباركي (ميدو)», and no design
change or disabled function to make the build pass.

## Exact next steps

1. Listening and confusion clips land from the browser windows; recolour and add them with the same
   naming. Version 2 doesn't have to wait for them, because the fallbacks above are honest.
2. Mido decides whether working also covers file analysis until the computer lands, and ideally installs version 1 so the
   bubble, swipe and stage get one real-phone check before video is layered on top.
3. Send this brief plus the assets to the specialized coding tool on a branch off main. Nano checks
   the diff against the specs above before anything merges.
4. Mido creates `DEBUG_KEYSTORE_BASE64`, the versionCode fix lands, then one merge to main triggers
   the Actions build and the update appears inside the version he already has.

## Parallel tasks: each engine has its own activity (Mido, 2026-12-18)

Foundation, honestly: there is NO computer-task code anywhere. Main and PR #2 both contain only
`.github/workflows/build.yml`; no Actions runner, no GitHub token storage, no workflow_dispatch
task, no Manus code. The earlier record that PR #2 carries a runner is wrong — Copilot's third task
never pushed. So this feature splits in two, and the app must never present the second half as
working before it runs.

### Buildable now: per-engine activity and task assignment

Today one `streamJob` and one `_isStreaming` boolean govern everything, and `sendMessage` returns
immediately while streaming — so nobody can do anything while one engine answers. That single job
is the thing to replace.

- `EngineActivity` per engine: sealed state (Idle, Listening is derived not stored, ChatTurn,
  AssignedTask, ComputerTask later, Failed) with a short Arabic label of what it's doing, started
  time, conversation id and its own Job. Expose `StateFlow<Map<AiEngine, EngineActivity>>`.
- An assigned task in version 2 is a real engine request that runs in the background of the chat:
  research a question, write or review code, analyse an attached file. It streams into its own
  message placeholder, so the result lands in the chat labelled with the engine that did it even if
  Mido has moved on. File analysis is Gemini-only today, so the UI must say so rather than letting
  him assign a PDF to Groq and fail.
- Aiming a task: reuse what exists. The group panel already has «اسأل <engine>» buttons and
  `sendMessage(targetedEngine = …)`; extend that into a task target picker in the composer (long
  press or a small chip row in the approved design), defaulting to the current chat. Busy engines
  show as busy there and can't take a second task until they finish or get stopped.
- Seeing who's busy: the rectangles themselves are the indicator, plus one short line under each
  character or in the group panel («Groq: يراجع الكود…») and a per-engine stop button that cancels
  only that engine's Job. The existing stop-all stays for the discussion sequence.
- Composer stays usable while tasks run. Sending a normal message goes to an idle engine or queues
  honestly with a note; it must not silently drop, which is what `if (_isStreaming.value) return`
  does today.
- Persistence: a task that dies with the process must not leave a forever-streaming message. On
  launch, mark stale streaming placeholders as interrupted with an Arabic note and a retry.

Conflict resolution, discussion versus own task — resolve state per engine with this priority,
highest first: (1) failed/confusion for that engine, briefly; (2) its own assigned or computer
task, which always wins over discussion listening; (3) its discussion turn (thinking/explaining);
(4) listening, whether to Mido typing or to a colleague speaking; (5) laughing one-shot only when
the engine is otherwise idle; (6) normal. An engine busy on its own task also sits out discussion
rounds entirely, with one honest note in the transcript («Groq مشغول بمهمتو، ما شاركش في هذي
الجولة»), because making it answer twice at once would double-spend his quota and produce two
replies under one name. Typing doesn't drag a busy engine into listening either.

Quota reality: parallel engines don't create quota, they spend it faster. Four simultaneous tasks
plus a discussion round can use Nemotron's roughly 50 daily requests in an afternoon, and
OpenRouter's free limits cover both OpenRouter and Nemotron since they share the key. Show the
per-engine daily counter honestly (today there's one combined estimated token counter), warn
before a task that would obviously exhaust Nemotron, and keep failover consent-based.

### Depends on the runner existing: real computer tasks

GitHub Actions as the computer needs, in order: a task workflow in his repository that accepts a
dispatched task and commits or uploads results, a fine-grained token he creates himself and pastes
into encrypted storage (never in code, never in chat), dispatch plus polling from the app, result
fetch, and cancellation through the API. Runs take minutes to start and can't stream, so the PC
clip loops while the app polls and the result arrives as a message when the run finishes, including
after he leaves and comes back. That's a substantial feature on its own and it has not been started;
version 2 should ship the per-engine activity model with computer tasks absent or clearly marked
not-yet, rather than a button that pretends.

## Big settings list (Mido reminded us, 2026-12-18)

Main today: stage size (30/40/50/60, default 50, real), three key cards with masked keys, paste,
show/hide, model id field, test connection and remove (real; OpenRouter's card notes Nemotron uses
the same key, but there's no Nemotron card and no ~50/day note), combined daily token counter,
updates with current version and check-now (real), clear-all with confirmation, credit line last.
PR #2 adds exactly three things: a temperature slider, dialect chips, and animation/reduce-motion
switches that its ChatScreen actually consumes. Port those three; don't merge the branch.

The useful discovery: `temperature` and `languageDialect` are already stored AND already consumed
on main (both clients, and the system prompt) — they only lack UI. `characterAnimationEnabled` and
`reduceMotionSetting` are stored but consumed nowhere on main, so their switches would be dead
unless the video stage reads them. `exportConversationsAsText()` exists in the repository with no
caller at all.

Version 2 settings, grouped, every control wired or left out:

1. Engines: four cards. Gemini, Groq and OpenRouter as today; Nemotron gets its own card with no key
   field, its model id, a test button that uses the OpenRouter key, and the honest ~50 requests a
   day note. Per-engine daily request counter replaces the combined one. Model fields keep the
   free-text id but add a reset-to-default, since a typo there silently breaks an engine.
2. Character and stage: stage size as today, clips on/off and reduce motion wired into the video
   stage (off means normal clip or still, decided once and labelled truthfully). No auto-shrink
   setting — Mido overruled that.
3. Group chat and tasks: default discussion rounds (1 answer round only, or answer plus one
   discussion round as the default; cap the automatic part at 2 discussion rounds so a setting
   can't eat Nemotron's day), and a toggle for whether busy engines sit out discussions is NOT
   offered — that's a correctness rule, not a preference. Computer mode appears only when the
   runner exists; until then no token field, because collecting a GitHub token for a feature that
   doesn't run is worse than not showing it.
4. Chat and memory: memory screen entry (the screen exists, settings just doesn't link it),
   temperature slider, dialect chips, voice input language note (Arabic is hardcoded in
   VoiceInputManager; offer ar/ar-SA/ar-EG only if the choice is actually passed through), export
   chats through the existing repository function plus a share/save intent, clear conversations
   separately from clear keys — today one button destroys both, which he'll regret.
5. Appearance and app: the theme is dark-only with one navy palette and no light scheme, so a dark
   mode toggle would be a lie; leave it out and say the app is dark by design. Engine colours are
   the characters' hoodies, not a preference. Language of the interface is Arabic; the dialect
   setting above is the real control. Updates: current version, check now, and the baked-in
   `UPDATE_JSON_URL` shown filled and read-only, with the honest line that Android always asks him
   to tap Install.
6. Last line, unchanged and last: «تمت صناعة هذا التطبيق من طرف محمد مباركي (ميدو)».

Left out on purpose, with reasons: dark/light toggle (no light palette), computer token and
computer switches (no runner), auto-shrink stage (overruled), per-engine colour pickers (clips are
already coloured), silent-update toggle (Android doesn't allow it).
