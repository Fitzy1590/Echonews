# FEATURE_PROGRESS.md

Rule: a feature moves to DONE only after `./gradlew check --offline` passes.

## Phase 1 — Spec Audit & Architecture
| Item | Status |
|---|---|
| Repo audit (greenfield: README only) | DONE |
| CLAUDE.md (lean) | DONE |
| SPEC.md | DONE (draft, pending vote) |
| ARCHITECTURE.md | DONE (draft, pending vote) |
| .claude/rules/{news-engine,media-queue,text-sanitizer,ui-hud}.md | DONE |
| .claude/settings.json (deny list, subagent model) | DONE |
| .claude/settings.json Stop hook | DONE in Phase 2 (pipefail-safe; blocks with exit 2 on failed check) |
| VOTING_CARD.html + .claude/VOTING_CARD.md | DONE |
| **User vote** | **Option A (full suite) — received** |

Stop-hook note: the supplied command `./gradlew check --offline 2>&1 | head -50 || exit 2` never exits 2, because a pipeline's status is `head`'s, so test failures would not block. Phase 2 will use `bash -c 'set -o pipefail; ./gradlew check --offline 2>&1 | head -50'` with exit code 2 on failure, once `gradlew` exists.

## Phase 2a — JVM engine (proof-first; 25 tests green via `./gradlew check --offline`)
| Feature | Spec | Status |
|---|---|---|
| F1 Feed parser (RSS2/Atom, dedupe, GNews URL) | F1-AC1..4 | DONE (synthetic + 1 real GNews fixture) |
| F1 Aggregator network layer, Room, categories | F1-AC5 | NOT STARTED (needs Android) |
| F1-AC6 Google News link format | ESTABLISHED | DONE: links are not publisher URLs; option (c) chosen |
| F7 Publisher resolver (RSS title match) | F7-AC1..4 | DONE (synthetic fixtures; real hit rate UNKNOWN) |
| F2 Extractor + paywall/script fallback (pure part) | F2-AC1,3,5 | DONE (synthetic HTML; thresholds unvalidated) |
| F3 Sanitizer (DOM + line + speech) | F3-AC1..7 | DONE (rule corpus is small; grow with real articles) |

## Phase 2b — Android app (blocked: no Android SDK in this container)
| Feature | Spec | Status |
|---|---|---|
| F2 Reader (Jsoup extractor + WebView) | F2 | NOT STARTED |
| F4 TTS Engine | F4 | NOT STARTED |
| F5 Playlist / Media3 | F5 | NOT STARTED |
| F6 HUD UI | F6 | NOT STARTED |
