---
paths:
  - "src/engine/audio/**"
---
# Media Queue Rules

- Playback runs in a `MediaSessionService` (`foregroundServiceType=mediaPlayback`); UI binds via `MediaController`. No player instance in an Activity.
- One ExoPlayer playlist of chunk-file `MediaItem`s per story; gapless relies on playlist transitions, not manual `prepare()` per item.
- `setHandleAudioBecomingNoisy(true)`; `AudioAttributes` = `USAGE_MEDIA` + `CONTENT_TYPE_SPEECH`, `handleAudioFocus=true`.
- Speed range 1.0x–2.5x via `PlaybackParameters`; persist in `playback_state`.
- Pre-synthesis: max lookahead 2 stories; cache size-capped (LRU); cancel on queue edit.
- Provider calls behind `TTSProvider`; cloud key from encrypted storage, never in logs/exports (`[REDACTED]`).
- Queue persists in Room; restore position on process death.
- Do not claim gap < 10 ms without an instrumented measurement committed with the change.
- Proof-first: playback/queue bugs need a failing test or reproduction script before the fix.
