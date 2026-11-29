# EchoNews — ARCHITECTURE.md

Platform: native Android (Kotlin, Jetpack Compose, Media3, Room, OkHttp, Jsoup). Single Gradle `app` module; brief's repo-root paths are mapped with `srcDir("src")` in Phase 2.

## 1. Data flow

```
 Feed URL / Google News query
        │  OkHttp (conditional GET: ETag / If-Modified-Since)
        ▼
 FeedAggregator ──parse RSS2/Atom──► FeedItem ──► Room (feed_item, dedupe on guid|link)
        │
   user opens item
        ▼
 ArticleFetcher (OkHttp) ──HTML──► Extractor (Jsoup + Readability heuristics) ──► Article{title,byline,leadImage,contentHtml,contentText}
        │                                   │
        ▼                                   ▼
 ArticleReader (Clean HTML in WebView,   ArticleSanitizer (DOM strip → regex strip → speech normalize)
   JS off | Full Web WebView toggle)              │ speechText
                                                  ▼
                                   TTSEngine (TTSProvider: System | SherpaOnnx | OpenAI)
                                                  │ chunked audio files → cache dir
                                                  ▼
                                   PlaylistController ──MediaItems──► ExoPlayer (Media3) in MediaSessionService
                                                  │                          │
                                     pre-synthesize N+1 (bounded)      notification / lock screen / BT
```

## 2. Components & boundaries

| Component | Path | Responsibility | Depends on |
|---|---|---|---|
| FeedAggregator | `src/engine/news/FeedAggregator.kt` | fetch, parse, dedupe, categories | OkHttp, Room |
| ArticleReader | `src/components/reader/ArticleReader.kt` | Clean/Full toggle, extraction call | Jsoup, WebView |
| ArticleSanitizer | `src/engine/text/ArticleSanitizer.kt` | pure text transform | none (pure Kotlin) |
| TTSEngine | `src/engine/audio/TTSEngine.kt` | provider interface, chunking, cache | providers |
| PlaylistController | `src/engine/audio/PlaylistController.kt` | queue persistence, pre-synthesis, player glue | Media3, Room, TTSEngine |
| HUD UI | `src/components/ui/` | tokens + composables | Compose |

Boundary rule: `ArticleSanitizer` and the feed parser are pure and JVM-unit-testable (no Android types).

## 3. Schemas (Room)

- `feed(id, title, url, kind[RSS|ATOM|GNEWS_QUERY], category, query?, etag?, lastModified?, lastFetchedAt?)`
- `feed_item(id, feedId, guid, link, title, sourceName, sourceUrl, summary, publishedAt, fetchedAt)` — unique(feedId, guid ?: link)
- `queue_entry(id, itemId, position, state[QUEUED|SYNTH|READY|PLAYED], audioPaths[], durationMs?)`
- `playback_state(queueIndex, positionMs, speed, sleepTimerEndsAt?, provider)`

RSS field map: `title`←`<title>`; `link`←`<link>` (Atom: `link[@rel=alternate]/@href`); `guid`←`<guid>`/`<id>`; `publishedAt`←`<pubDate>`(RFC 822)/`<updated>`(RFC 3339); `sourceName`←`<source>` or channel title; `summary`←`<description>` stripped to text.

## 4. Sanitization pipeline (deterministic, ordered)

1. **DOM strip** (Jsoup, before text extraction): remove `figcaption`, `aside`, `form`, `nav`, `[class*=cookie|consent|gdpr|share|social|sponsor|promo|newsletter|related]`, `[aria-label*=cookie]`.
2. **Line-level regex strip** (anchored, whole-line): consent ("We use cookies…", "Accept all"), disclosure ("Sponsored", "Paid content", "Advertisement", "This article contains affiliate links"), share/follow ("Share on …", "Follow us on …", "Subscribe to …"), caption credits ("Photo:", "(Getty Images)", "(AP Photo/…)"), author footer ("… is a reporter at …", "Contact … at …@…").
3. **Speech normalization** (ordered; longest-match first): acronym map (`U.S.`→United States, `U.K.`, `E.U.`, `U.N.`), currency (`$<n>[KMBT]`→"<n> thousand|million|billion|trillion dollars", `$<n>`→"<n> dollars"), `%`→" percent", `&`→" and ", collapse whitespace.
4. Rules are data (`sanitizer_rules` list), each with a name + golden test; every new rule requires a failing fixture first.

Ambiguity: bare `US` (country vs pronoun) is NOT expanded in v1 — **PLAUSIBLE** risk of mispronunciation vs. false expansion; revisit with corpus evidence.

## 5. Audio pipeline

- `interface TTSProvider { suspend fun synthesize(text: String, chunk: Int): File }`; text is split on sentence boundaries into ≤ N-char chunks (N set per provider in Phase 2 after measurement).
- **System TTS**: `TextToSpeech.synthesizeToFile` → files. Cannot stream directly to ExoPlayer; hence file chunks.
- **Sherpa-ONNX**: local model files, PCM → WAV/OGG chunk files. Model size/latency **UNKNOWN** until benchmarked on a target device.
- **OpenAI Audio API**: HTTPS, user key in EncryptedSharedPreferences, never logged.
- `PlaylistController` maps each story's chunk files to consecutive `MediaItem`s in one ExoPlayer playlist. Gapless is a Media3 playlist property; the **< 10 ms** target is **UNCERTAIN** and gated by an instrumented measurement.
- Pre-synthesis: WorkManager/coroutine in the service scope synthesizes item N+1 once item N starts; max lookahead 2; LRU cache cap (default 200 MB, user-adjustable).
- Service: `MediaSessionService` + `foregroundServiceType="mediaPlayback"`; `setHandleAudioBecomingNoisy(true)` for headset disconnect; audio focus via `AudioAttributes(CONTENT_TYPE_SPEECH)` with `handleAudioFocus=true`; speed via `PlaybackParameters(speed)`; sleep timer as service-scoped job.

## 6. Reader security

Clean Reader WebView: `javaScriptEnabled=false`, no file access, content loaded via `loadDataWithBaseURL` with a CSP `default-src 'none'; img-src https:; style-src 'unsafe-inline'`. Full Web mode: separate WebView instance, JS on, navigation limited to https.

## 7. Known risks (carry into Phase 2)

| Risk | Tag | Mitigation |
|---|---|---|
| Google News `link` is NOT the publisher URL (verified 2026-11-28) | ESTABLISHED | DECIDED (option c): discovery only; resolve via publisher RSS title match (§9) |
| Readability on arbitrary sites yields junk/paywall stubs | PLAUSIBLE | <200 char fallback to Full Web; per-domain fixtures |
| Copyright/ToS of extract+TTS of publisher text | UNKNOWN | Personal-use only, no server caching; user decision |
| Gapless < 10 ms across chunk files | UNCERTAIN | Instrumented gap measurement; adjust chunking |
| Background execution limits during pre-synthesis | PLAUSIBLE | Run inside the foreground media service |

## 8. Diagnostics (default OFF)

`DiagnosticLog` is a no-op unless the Settings toggle is on. When on: timestamped events to a bounded ring file. "Export Diagnostic Package" compiles device/app metadata + sanitized state + log into one `.txt`; redaction filter maps tokens, API keys, `SWID`, `ESPN_S2`, cookies, passwords → `[REDACTED]`.

## 9. Publisher resolution (decision 2026-11-28, option c)

`PublisherResolver` (`src/engine/news/PublisherResolver.kt`): GNews item -> `sourceUrl` homepage -> `<link rel=alternate>` feeds (<=3, https) -> parse with `FeedParser` -> `matchByTitle` -> publisher `link`. Per-session cache keyed by homepage (empty results are not cached). No Google token decoding.
`ArticleExtractor` (`src/engine/news/ArticleExtractor.kt`): Jsoup paragraph extractor -> `Ok(title, byline, cleanHtml, text)` or `NeedsFullWeb(PAYWALL|TOO_SHORT|SCRIPT_REQUIRED)`. Clean HTML is rebuilt from escaped text only (no scripts/attributes). PlaylistController consumes `NeedsFullWeb`/null as "skip with Full Web action" (F5-AC9).
Update 2026-11-29: RSS matching failed on a real device (0/4). `ArticleLoader` now tries `WebViewResolver` first (off-screen WebView follows Google's redirect, returns publisher URL + DOM via `evaluateJavascript`), then `PublisherResolver`, then Full Web. An explicit Play Story on a NEEDS_WEB entry re-queues it.
Unvalidated: both modules are tested on synthetic HTML only (publisher hosts are not in this environment's network allowlist).

## 10. Android build (Phase 2b) — deviations from the plan above
- Gradle: root = JVM engine (`engine/news`, `engine/text`, `engine/queue`); `:app` compiles `engine/audio` + `components/*` via `srcDirs("../src/...")`. Kotlin 2.2.20, AGP 8.13.2, compileSdk 36, Compose BOM 2025.10.01, Media3 1.8.0, OkHttp 5.1.0 (newer stable versions exist; pinned to a known-compatible set).
- Persistence: JSON file (`QueueStore`) instead of Room (no KSP); queue + speed only. Playback position is not restored.
- The ExoPlayer is owned by the `PlaylistController` app singleton; `PlaybackService` wraps it in a `MediaSession` (`StoryPlayer` maps next/previous to stories).
- Not implemented: Sherpa-ONNX and OpenAI providers (F4-AC3), audio cache size cap (F5-AC3; only orphan cleanup), conditional GET (ETag), bundled Inter/Merriweather/JetBrains Mono fonts, lead image in Clean Reader, instrumented tests.
- Progress bar = (part + fraction)/parts of the current story, not true story time.
