# FEATURE_PROGRESS

A feature is DONE only after `./gradlew check --offline` passes. "Unverified" means it has never run on a phone.

## v0.2.0 (2026-12-28)
All five voted features and an in-app updater are built. `check` and `assembleRelease` pass with 75 tests. The offline voice produced audio from the optimised build on an emulator. Nothing has run on a real phone.

| Feature | State |
|---|---|
| Playback starts on the first chunk | built; chunking tested, player wiring not run |
| Drag to reorder | built; queue move tested, gesture not run |
| Diagnostic export (off by default) | built; redaction and log tested |
| Offline voice (Sherpa-ONNX, Piper amy) | built; synthesis seen on emulator, download on a phone not run |
| Fixed signing key, R8 | built |
| Updater from GitHub releases | built; release parsing tested, install not run |

## Vote taken (2026-12-28: all five)
Phase 1 audit done on 2026-12-26.

## Now (2026-12-25)
- Reader and playback fix: Google News stories that miss the publisher RSS now load in a hidden WebView; ads blocked; Clean reader keeps article images. 63 JVM tests and `check` pass. Not run on a phone.
Option A voted. UI theme waits for the user's pick of a design concept (`VOTING_CARD.html`, 10 dark themes).
- [x] Selected themes: Bento grid, Command list, Daily brief, Pure black, Atlas. Built (colours and fonts); compiles, not run on a phone.

**Baseline audit of the current interface (concept 0):** same bordered tile for every item; "Play Story" and "Add to Playlist" text buttons repeat on each story; planned fonts not bundled; 6dp and 12dp spacing off the ramp; 11sp text on custom feed rows; no queue reordering.
**The Android app compiles (2026-12-25, `b4313a2`):** `check --offline` and `assembleDebug` pass, 60 JVM tests, 0 lint errors. Not yet run on a phone.
58 JVM tests pass in a copy of the Android-free sources.

| Module | Spec | Status |
|---|---|---|
| Move to `com.fitzy.echonews` | - | written; compiles, JVM sources tested |
| Audit fixes: short text kept, safe junk strip, size cap, failed refresh | F2-AC2, F3-AC6, F1-AC7, AC3 | tested |
| OPML parse and write | F8-AC1..6 | tested on synthetic files; app import puts all feeds under Custom (folders not shown) |
| Canonical URL, pounds and euros | F7-AC3, F3-AC4 | tested |
| 32-bit float speech processing | F9-AC1..7 | tested with generated signals; not listened to; phone speed unmeasured (AC8) |
| Engine fallback, VoiceStudio | F4-AC3..5 | tested against a stand-in server; no real VoiceStudio tried |
| Undo history, story timeline, audio cache cap | F10, F5-AC3 | logic tested |
| Player wiring: float output, draggable bar, undo pill, position restore, look-ahead 1 | F5, F10 | written, compiles |
| Screens: OPML import/export, clarity and voice settings | F8, F9-AC7 | written, compiles |
| Sherpa-ONNX / Piper voice | F4-AC2 | NOT STARTED: needs the native library and a voice model |
| HTTP disk cache: conditional GET and offline copy | F1-AC6, AC8 | tested against a local server; not run on a phone |
| Long-word chunking, per-entry queue load, faster filters, clear-all prompt, 8dp spacing | F3, F5, F6, F9 | builds; chunking and queue load have new tests |
| Fonts, contrast test, diagnostics export | F6, NF2 | NOT STARTED |
| Design concept and theme | F6 | waiting for the user's pick |
| Review fixes: resolver feed cache expires, safer queue save, web views freed, no retry loop on a bad last part, custom feeds load together, chips announce selection | F7, F5 | builds; only the cache expiry has a new test; not run on a phone |
| AI summary, summary audio, speed in Settings | F12 | engine tested against stand-in replies; builds; no call made with a real key; not run on a phone |
| Phone checks: story gap, time to first audio, float speed control, resolver hit rate | F5-AC2, F4-AC6, F7-AC4 | NOT DONE |

**Stop hook differs from the brief on purpose.** `./gradlew check --offline 2>&1 | head -50 || exit 2` returned 0 on a failing build when tested, because the pipeline reports `head`'s result.
