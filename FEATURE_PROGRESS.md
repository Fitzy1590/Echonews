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
| .claude/settings.json Stop hook | DEFERRED to Phase 2 (no gradlew yet; see note) |
| VOTING_CARD.html + .claude/VOTING_CARD.md | DONE |
| **User vote** | **PENDING** |

Stop-hook note: the supplied command `./gradlew check --offline 2>&1 | head -50 || exit 2` never exits 2, because a pipeline's status is `head`'s, so test failures would not block. Phase 2 will use `bash -c 'set -o pipefail; ./gradlew check --offline 2>&1 | head -50'` with exit code 2 on failure, once `gradlew` exists.

## Phase 2+ (blocked on vote)
| Feature | Spec | Status |
|---|---|---|
| F1 Feed Aggregator | SPEC F1 | NOT STARTED |
| F2 Reader | SPEC F2 | NOT STARTED |
| F3 Sanitizer | SPEC F3 | NOT STARTED |
| F4 TTS Engine | SPEC F4 | NOT STARTED (Option A only) |
| F5 Playlist / Media3 | SPEC F5 | NOT STARTED (Option A only) |
| F6 HUD UI | SPEC F6 | NOT STARTED |
