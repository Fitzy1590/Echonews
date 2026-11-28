# EchoNews — Root Rules (lean; domain rules live in .claude/rules/)

Hybrid HTML news reader + 1-tap TTS audio player. Native Android (Kotlin, Compose, Media3).
Source of truth: `SPEC.md` (what), `ARCHITECTURE.md` (how), `FEATURE_PROGRESS.md` (status).

## Workflow
1. Read `SPEC.md` + the relevant `.claude/rules/*.md` before editing. Read target files fully before diffing.
2. Phase gate: no application code until the user votes on `VOTING_CARD.html` (Phase 1 -> Phase 2).
3. Minimal delta: <10 changed lines per file edit where possible; no reformatting of untouched code; no unasked abstractions.
4. Proof-first: for any RSS-parse, sanitizer, or playback bug, write a failing test/repro BEFORE the fix.
5. A task is done only when `./gradlew check --offline` passes. Then update `FEATURE_PROGRESS.md`.
6. Filter build output: `./gradlew build 2>&1 | head -50`.

## Model routing
- Plan/spec/architecture/mockups: Opus (`--model opusplan`).
- Code execution (diffs, parsers, services, regex, TTS): Sonnet.
- Sub-agents (grep/glob/read/log parsing): Haiku via `CLAUDE_CODE_SUBAGENT_MODEL=haiku` (set in `.claude/settings.json`).

## Domain rules (path-scoped, auto-loaded)
- `.claude/rules/news-engine.md` — RSS/Atom/Google News ingestion, Readability extraction
- `.claude/rules/text-sanitizer.md` — DOM + regex + speech normalization
- `.claude/rules/media-queue.md` — TTS providers, Media3 service, playlist, pre-synthesis
- `.claude/rules/ui-hud.md` — tokens, touch targets, typography

## Module map (repo-root-relative; mapped via Gradle `srcDir("src")`)
- `src/engine/news/FeedAggregator.kt`
- `src/engine/text/ArticleSanitizer.kt`
- `src/engine/audio/TTSEngine.kt`, `src/engine/audio/PlaylistController.kt`
- `src/components/reader/ArticleReader.kt`, `src/components/ui/`

## Hard prohibitions
- Never read/write: `.env*`, `*.jks`, `*.p12`, secrets, `.github/workflows/**` (denied in settings).
- Never log secrets/cookies/API keys; diagnostic logging is OFF by default and redacts to `[REDACTED]`.
- Never guess feed schemas or API behavior — verify against a fixture or official doc, else mark UNKNOWN in SPEC.md.
- No generic-AI UI: no plain gray boxes, purple-pink gradients, neon blobs, emoji buttons.
