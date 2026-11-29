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
| F7 Publisher resolver (RSS title match) | F7-AC1..4 | DONE but FAILED on device (0/4); demoted to fallback |
| F7 WebView resolver (follow Google redirect, read DOM) | F7-AC5 | DONE (compiled, helpers unit-tested); NOT yet verified on device |
| F2 Extractor + paywall/script fallback (pure part) | F2-AC1,3,5 | DONE (synthetic HTML; thresholds unvalidated) |
| F3 Sanitizer (DOM + line + speech) | F3-AC1..7 | DONE (rule corpus is small; grow with real articles) |

## Phase 2b — Android app (compiles; lint clean; NOT run on a device/emulator)
`./gradlew check --offline` passes (JVM tests + Android lint + `:app:assembleDebug` builds).
| Feature | Spec | Status |
|---|---|---|
| F1 Aggregator, categories, custom feeds | F1-AC1..5 | DONE (compiled; conditional GET not done) |
| F2 Reader: Clean (JS off) / Full Web toggle, fallback | F2-AC1..5 | DONE, unverified on device (no lead image) |
| F4 TTS: System TTS provider -> WAV chunks | F4-AC1,2,4 | DONE, unverified on device |
| F4 Sherpa-ONNX / OpenAI providers, cloud notice | F4-AC3,5 | NOT STARTED |
| F5 Queue, auto-advance, pre-synthesis (lookahead 2) | F5-AC1,2,3,9 | DONE (logic unit-tested; gapless < 10 ms UNMEASURED; cache cap not done) |
| F5 Notification/lock screen, speed 1.0–2.5x, sleep timer, headset | F5-AC4..8 | DONE, unverified on device |
| F6 HUD UI (tokens, 44dp targets, bento) | F6-AC1,2(partial),3 | DONE; fonts not bundled; contrast test not written |

## Phase 3 — Distribution
| Item | Status |
|---|---|
| GitHub release `v0.1.0-alpha` (pre-release, no APK) | DONE (published by user) |
| In-app updater (check GitHub Releases, download, system installer) | DONE; unit-tested incl. real API response; NOT run on a device |
| Signed APK `EchoNews-0.2.0-alpha.apk` (versionCode 2) | BUILT and signature-verified; delivered to user; signing key exists only in the build container (not yet handed over) |
| `v0.2.0-alpha` release with APK attached | NOT DONE (no release/asset tool; user must publish) |
| Signing key custody | OPEN: user decides: allow handover, or create their own key via `scripts/release.sh` |

## Device findings
| Date | Build | Finding | Action |
|---|---|---|---|
| 2026-11-29 | 0.2.0 | Play Story: "Publisher article not found in its feed" on 4/4 stories (RSS title match) | Added WebView resolver (0.2.1) |
| 2026-11-29 | 0.2.1 | Play Story appears to do nothing; banner "Could not open the publisher page"; no progress feedback; sequential 25 s timeouts | 0.2.2: sized+resumed WebView, 15 s timeout, reasons in the error text, "Preparing audio" status, Diagnostics (Updates > Diagnostics, default OFF, redacted export) |
