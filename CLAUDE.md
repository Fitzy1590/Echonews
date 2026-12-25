# EchoNews: Root Rules

Native Android news reader and audio playlist (Kotlin, Compose, Media3). App ID `com.fitzy.echonews`.
Truth: `SPEC.md` (what), `ARCHITECTURE.md` (how), `FEATURE_PROGRESS.md` (status).

## Workflow
1. Read `SPEC.md` and the matching `.claude/rules/*.md`, then the whole target file, before editing.
2. No app code until the user votes on `VOTING_CARD.html`.
3. Under 10 changed lines per file edit where possible. No reformatting, no unasked abstractions.
4. Bugs in feeds, sanitizer or playback: failing test first, then the fix.
5. Done means `./gradlew check --offline 2>&1 | head -50` passes. Then update `FEATURE_PROGRESS.md`.

## Models
Plan with Opus (`--model opusplan`), code with Sonnet, sub-agents on Haiku (set in settings).

## Rules (load by path)
`news-engine`, `text-sanitizer`, `media-queue`, `audio-dsp`, `ui-hud`

## Code location
Now: `src/` and `app/src/main/kotlin/`. After Phase 2 step 1: `app/src/main/java/com/fitzy/echonews/`.

## Never
- Read or write `.env*`, `*.jks`, `*.p12`, secrets or `.github/workflows/**`.
- Log secrets, cookies or keys. Diagnostic logging is off by default and redacts to `[REDACTED]`.
- Guess a feed schema or API. Check a fixture or official docs, or mark it UNKNOWN in `SPEC.md`.
- Ship gray boxes, purple gradients, neon blobs or emoji buttons.
