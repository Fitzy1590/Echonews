# FEATURE_PROGRESS

A feature is DONE only after `./gradlew check --offline` passes. "Unverified" means it has never run on a phone.

## Phase 1, v4 brief (this round)
| Item | Status |
|---|---|
| Audit of the existing app | DONE, findings below |
| `SPEC.md`, `ARCHITECTURE.md` | DONE, draft until the vote |
| Rules: news-engine, text-sanitizer, media-queue, audio-dsp (new), ui-hud (paths) | DONE |
| `CLAUDE.md` under 500 tokens | DONE (1,325 characters) |
| `.claude/settings.json` | DONE: Stop hook works from any folder, `**/*.env*` denied |
| `VOTING_CARD.html`, `.claude/VOTING_CARD.md` | DONE, checked at 360, 390 and 1200 px |
| **User vote on v4** | **WAITING** |

No application code changed. Baseline on 2026-12-25: 34 engine tests pass in a JVM-only copy. The full `./gradlew check --offline` could not run in the cloud session, because the Android build plugin is hosted on `dl.google.com`, which its network policy blocks.

**Stop hook differs from the brief on purpose.** `./gradlew check --offline 2>&1 | head -50 || exit 2` returned 0 on a failing build when tested, because the pipeline reports `head`'s result. The version in settings returns 2 and sends the output to stderr, which is what Claude Code reads.

## Audit findings (fix in Phase 2 step 2, failing test first)
| Finding | Where | Spec |
|---|---|---|
| Paragraphs under 40 characters, headings and lists are dropped from page and narration | `ArticleExtractor.kt` | F2-AC2 |
| Size cap ignores responses with no declared length | `Http.kt` | F1-AC7 |
| A failed refresh replaces the story list with an empty one | `AppRoot.kt` | F1-AC3 |
| A failed System TTS start is remembered until restart | `TTSProvider.kt` | F4-AC5 |
| Substring selectors (`share`, `related`) can remove article containers | `ArticleSanitizer.kt` | F3-AC6 |
| Progress bar cannot be dragged and shows chunks, not time | `PlayerBar.kt` | F10-AC1 |
| No cache size cap; playback position not restored | `PlaylistController.kt`, `QueueStore.kt` | F5-AC1, AC3 |
| A lint report is committed by accident | `app/stdout` | remove in step 1 |

These come from reading the code; each still needs its failing test.

## Built so far (v3, Option A voted earlier)
| Feature | Status |
|---|---|
| F1 feeds, categories, custom feeds | DONE; conditional GET missing |
| F7 publisher resolver | DONE on synthetic data; hit rate UNKNOWN |
| F2 reader, Full Web, paywall fallback | DONE, unverified |
| F3 sanitizer | DONE; small rule corpus |
| F4 System TTS | DONE, unverified |
| F5 queue, auto-play, pre-synthesis, lock screen, speed, sleep, headset | DONE, unverified; story gap unmeasured |
| F6 HUD | DONE, unverified; fonts not bundled |

## Phase 2 (starts after the vote; order in `ARCHITECTURE.md` §10)
| Step | Status |
|---|---|
| 1 Move to `com.fitzy.echonews` | NOT STARTED |
| 2 Audit fixes | NOT STARTED |
| 3 OPML (F8) | NOT STARTED |
| 4 Timeline, Undo Jump, position restore (F10, F5-AC1) | NOT STARTED |
| 5 DSP and float output (F9) | NOT STARTED |
| 6 VoiceStudio, Sherpa-ONNX (F4) | NOT STARTED |
| 7 Fonts, contrast test, diagnostics export | NOT STARTED |
| 8 Phone measurements | NOT STARTED |
