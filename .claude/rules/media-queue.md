---
paths:
  - "src/engine/audio/**"
  - "src/engine/queue/**"
  - "app/src/main/java/com/fitzy/echonews/engine/audio/**"
  - "app/src/main/java/com/fitzy/echonews/engine/queue/**"
---
# Media Queue Rules (SPEC F4, F5, F10)

- Playback runs in a `MediaSessionService` (`mediaPlayback`). No player in an Activity.
- One ExoPlayer playlist holds the chunk files of all ready stories, all in one audio format.
- Next, previous, seek and progress act on stories, never on chunks.
- Audio focus on; pause on headset disconnect.
- Speed 1.0x to 2.5x, pitch unchanged. With float output, speed must go through `AudioTrack` (ARCHITECTURE.md §5).
- Look-ahead is 1 story. Cache cap is 512 MB; delete played stories first, never the current or next one.
- Speech engines sit behind `TTSProvider`. On failure try the next engine, then skip the story.
- Plain `http` only to `localhost` or `127.0.0.1`.
- Undo: push on user jumps only, at most 50 entries, an undo never pushes.
- Do not claim a gap under 10 ms without a phone measurement in the same change.
- Playback and queue bugs need a failing test or repro script first.
