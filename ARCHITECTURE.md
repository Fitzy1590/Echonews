# EchoNews ARCHITECTURE (v4)

Native Android: Kotlin 2.2.20, Compose, Media3 1.8.0, OkHttp, Jsoup. minSdk 26, targetSdk 36.

## 1. Data flow
```
RSS / Atom / Google News search / OPML import
      │ OkHttp, https only, 5 MiB cap
      ▼
FeedAggregator ─► FeedItem ─► PublisherResolver (Google News items only)
                                   │ publisher URL, or null
                                   ▼
                             ArticleExtractor ── NeedsFullWeb ─► WebView, or skip in queue
                                   │ clean HTML + text
                     ┌─────────────┴─────────────┐
                     ▼                           ▼
              ArticleReader              ArticleSanitizer ─► TextChunker
                                                 │ chunks ≤ 3000 chars
                                                 ▼
                       TTSEngine: System TTS │ Sherpa-ONNX │ VoiceStudio
                                                 │ PCM at the engine's own rate
                                                 ▼
                       SpeechDsp: 48 kHz ► shelf ► FIR ► de-esser ► limiter
                                                 │ float WAV in cache
                                                 ▼
                       PlaylistController ► ExoPlayer ► MediaSessionService
                             └ JumpHistory          └ lock screen, headset
```

## 2. Modules
Target root: `app/src/main/java/com/fitzy/echonews/`. Tests stay in `src/test/`.

| Target path | Role | Android-free |
|---|---|---|
| `engine/news/FeedAggregator.kt` | fetch, parse, dedupe | yes |
| `engine/news/CanonicalUrlResolver.kt` | canonical URL | yes |
| `engine/news/ArticleExtractor.kt` | readable content or fallback reason | yes |
| `engine/news/OpmlParser.kt` | OPML read and write | yes |
| `engine/text/` | sanitizer, chunker | yes |
| `engine/queue/StoryQueue.kt` | queue rules | yes |
| `engine/audio/dsp/` | filters, WAV read and write | yes |
| `engine/audio/JumpHistory.kt` | undo stack | yes |
| `engine/audio/TTSEngine.kt`, `TtsProviders.kt` | cache, DSP call, engine order, VoiceStudio | yes |
| `engine/audio/SystemTtsProvider.kt` | phone voice | no |
| `engine/audio/PlaylistController.kt` | queue to player | no |
| `components/reader/ArticleReader.kt` | clean view, WebView | no |
| `ui/` | HUD and tokens | no |

The app module compiles every file. A plain JVM module at the root compiles only the Android-free ones, so their tests need no Android SDK.

## 3. Input schemas
**RSS 2.0** (`rss/channel/item`): `title`, `link`, `guid` (falls back to `link`), `pubDate` (RFC 1123), `source` and `source@url`, `description` as text.
**Atom 1.0** (`feed/entry`): `title`, `link[rel=alternate]@href`, `id`, `published` then `updated` (RFC 3339), `summary` then `content`.
**OPML 2.0** (`opml/body/outline`): a feed is an outline with `xmlUrl`; its name is `text`, then `title`. An outline without `xmlUrl` that has children is a folder. Nested folders flatten to the nearest one.
A `DOCTYPE` is rejected in all three, which blocks XML entity attacks.

## 4. Canonical URL rules
1. Host is not `news.google.com`: use the item's link.
2. Otherwise take `source@url` (must be `https`), read up to 3 feeds advertised on that homepage, and match by title: Jaccard 0.85 or more, at least 3 words, " - Source" suffix removed.
3. No match: return null. The story opens in Full Web and is skipped by auto-play.
4. After download, prefer a same-site `<link rel="canonical">` and drop tracking parameters.

Not used: decoding Google's article tokens. It relies on a private, undocumented endpoint.

## 5. Audio pipeline
**DSP runs before playback, not during it.** Each chunk is processed once while it is prepared. This keeps the player simple, lets the filters be unit-tested on a computer, and avoids the Media3 limit below.

| Stage | Setting (starting value) | State kept |
|---|---|---|
| Resample | windowed-sinc to 48 kHz | filter tail |
| Warmth | low shelf, 220 Hz, +1.5 dB | 1 biquad |
| Presence | 255-tap linear-phase FIR, +6.5 dB, corners 0.7 / 1.1 / 3.7 / 4.6 kHz | 254 samples |
| De-esser | band 5–8 kHz, 4:1, 1 ms attack, 60 ms release, 2 ms look-ahead, 8 dB maximum | 96 samples + envelope |
| Limiter | -1 dBFS ceiling, 2 ms look-ahead | 96 samples + envelope |

Computed response: +5.0 dB at 1 kHz, +6.5 dB from 1.5 to 3 kHz, +4.8 dB at 4 kHz, 0 dB from 5 kHz up. The boost ends before the de-esser band starts, so the two do not fight. Worst-case peak gain of the FIR is 10.2 dB.

**Buffer limits.** Blocks of 4096 frames (85 ms); no whole-story buffer. The FIR delays audio by 2.6 ms and the two look-aheads by 4 ms; all of it is trimmed.

**Cache cost.** Mono 48 kHz float is 11.5 MB per minute. The old 200 MB cap would hold 17 minutes, so the cap becomes 512 MB (44 minutes), look-ahead becomes one story, and played stories are deleted first.

**Speed control conflict.** In Media3, float output turns off the player's own audio processing, including its speed control. So float output needs speed handled by Android's `AudioTrack`: `setEnableFloatOutput(true)` with `setEnableAudioTrackPlaybackParams(true)`. Media3 warns that this path is less reliable and device-dependent. If a phone misbehaves at 1.0x to 2.5x, that phone falls back to 16-bit output with Media3's own speed control; the DSP stays float either way.

**Quality limit.** Resampling to 48 kHz adds no detail. A voice generated at 22.05 kHz has nothing above 11 kHz before or after.

**Gapless.** Every item has the same format, so Media3 can keep one `AudioTrack` open across stories. Silence at the start and end of synthesized speech is trimmed separately. This only holds when the next story is ready; if synthesis is late, there is a pause.

## 6. Speech engines
| Engine | Runs | Needs | Main risk |
|---|---|---|---|
| System TTS (default) | on phone | nothing | quality depends on the phone |
| Sherpa-ONNX with a Piper voice | on phone | voice download, native library | speed UNKNOWN until benchmarked; GPL dependency |
| VoiceStudio | on a computer | reachable server | see below |

Order: the user's choice, then System TTS.

**`localhost` on a phone is the phone itself.** VoiceStudio is documented as a desktop app and container, so `http://localhost:3900` reaches it only over USB with `adb reverse tcp:3900 tcp:3900`. For Wi-Fi use, the address is editable and must be `https`. Android blocks plain `http` by default from API 28; the app will allow it for `localhost` and `127.0.0.1` only.

## 7. Playback service
`MediaSessionService` with `foregroundServiceType="mediaPlayback"`, audio focus on, pause on headset disconnect. Next and previous act on stories, not chunks. Queue, story and position are saved to a JSON file; Room is not needed at this size.

Story time is the sum of its chunk durations. `JumpHistory` stores `(storyId, positionInStoryMs)`, at most 50, in memory only.

## 8. Reader security
Clean view: JavaScript, file and content access off, CSP `default-src 'none'; style-src 'unsafe-inline'`, HTML rebuilt from escaped text. Full Web: separate WebView, JavaScript on, `https` navigation only.

## State, storage and contracts
| State | Owner | Stored in |
|---|---|---|
| Queue and entry states | `PlaylistController` (main thread) | `filesDir/queue.json`, written beside then renamed |
| Resume position, speed, theme, custom feeds, voice settings | `PlaylistController`, `AppRoot` | `SharedPreferences` |
| Story audio | `TTSEngine` | `cacheDir/tts`, 512 MB cap |
| Feed and page copies | `Http` | `cacheDir/http`, 20 MB cap, used when offline |

Contracts: `TTSProvider.synthesize(text, out)` throws on failure; `ArticleLoader.load(item)` returns `Loaded.Article` or `Loaded.FullWeb`; `Http.get(url)` is blocking and https only.

## 9. Evidence
| Claim | Tag | Source |
|---|---|---|
| Google News links are not publisher URLs and do not redirect | ESTABLISHED | recorded 2026-11-28, `src/test/resources/feeds/gnews_search_technology.xml` |
| Float output disables Media3 speed control | ESTABLISHED | `DefaultAudioSink.java`, Media3 1.8.0 and 1.11.1 source |
| Platform speed control is less reliable | ESTABLISHED | same file |
| Android TTS engines may output 8-bit, 16-bit or float PCM | ESTABLISHED | developer.android.com, `SynthesisCallback.start` |
| Plain `http` blocked by default from API 28 | ESTABLISHED | developer.android.com, Network security configuration |
| Pocket closed 2025-07-08, export disabled | ESTABLISHED | support.mozilla.org, "Pocket has shut down" |
| Pocket export was CSV | ESTABLISHED | support.mozilla.org, "How to export your Pocket saves" |
| VoiceStudio default address, WAV request | PLAUSIBLE | third-party skill page (tessl.io); check `/openapi.json` on a live server |
| Sherpa-ONNX is Apache 2.0; piper1-gpl is GPL 3 | ESTABLISHED | their licence files |
| Most Piper voices use espeak-ng (GPL) | PLAUSIBLE | Piper maintainer, rhasspy/piper discussion 271 |
| FIR response, peak gain, cache cost | ESTABLISHED | computed for this document |
| Under 10 ms between stories | PLAUSIBLE | follows from §5, unmeasured |

## 10. Phase 2 order
Each step ends with `./gradlew check --offline` passing.
1. Move to `com.fitzy.echonews` and the target folders. No behaviour change.
2. Fix audit findings, failing test first: F1-AC3, F1-AC7, F2-AC2, F3-AC6, F4-AC5.
3. OPML (F8).
4. Story timeline, then Undo Jump (F10), and position restore (F5-AC1).
5. DSP on the computer (F9), then float output and speed on a phone.
6. VoiceStudio, then Sherpa-ONNX (F4).
7. Fonts, contrast test, diagnostics export.
8. Phone measurements: story gap, time to first audio, DSP speed, resolver hit rate.
