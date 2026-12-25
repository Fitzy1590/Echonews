# FEATURE_PROGRESS

A feature is DONE only after `./gradlew check --offline` passes. "Unverified" means it has never run on a phone.

## Now (2026-12-25)
Option A voted. UI theme waits for the user's pick of a design concept (`VOTING_CARD.html`, 10 dark themes).
- [x] Selected themes: Bento grid, Command list, Daily brief, Pure black, Atlas. Built (colours and fonts); not compiled or run on a phone here.

**Baseline audit of the current interface (concept 0):** same bordered tile for every item; "Play Story" and "Add to Playlist" text buttons repeat on each story; planned fonts not bundled; 6dp and 12dp spacing off the ramp; 11sp text on custom feed rows; no queue reordering.
**The Android app has not been compiled since these changes:** the cloud session cannot reach `dl.google.com`.
58 JVM tests pass in a copy of the Android-free sources.

| Module | Spec | Status |
|---|---|---|
| Move to `com.fitzy.echonews` | - | written; JVM sources tested, Android sources not compiled |
| Audit fixes: short text kept, safe junk strip, size cap, failed refresh | F2-AC2, F3-AC6, F1-AC7, AC3 | tested |
| OPML parse and write | F8-AC1..6 | tested on synthetic files; app import puts all feeds under Custom (folders not shown) |
| Canonical URL, pounds and euros | F7-AC3, F3-AC4 | tested |
| 32-bit float speech processing | F9-AC1..7 | tested with generated signals; not listened to; phone speed unmeasured (AC8) |
| Engine fallback, VoiceStudio | F4-AC3..5 | tested against a stand-in server; no real VoiceStudio tried |
| Undo history, story timeline, audio cache cap | F10, F5-AC3 | logic tested |
| Player wiring: float output, draggable bar, undo pill, position restore, look-ahead 1 | F5, F10 | written, not compiled |
| Screens: OPML import/export, clarity and voice settings | F8, F9-AC7 | written, not compiled |
| Sherpa-ONNX / Piper voice | F4-AC2 | NOT STARTED: needs the native library and a voice model |
| Conditional GET | F1-AC6 | NOT STARTED |
| Fonts, contrast test, diagnostics export | F6, NF2 | NOT STARTED |
| Design concept and theme | F6 | waiting for the user's pick |
| Phone checks: story gap, time to first audio, float speed control, resolver hit rate | F5-AC2, F4-AC6, F7-AC4 | NOT DONE |

**Stop hook differs from the brief on purpose.** `./gradlew check --offline 2>&1 | head -50 || exit 2` returned 0 on a failing build when tested, because the pipeline reports `head`'s result.
