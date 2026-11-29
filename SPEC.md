# EchoNews — SPEC.md (Spec-Kit format)

Status legend: DRAFT until user votes on `VOTING_CARD.html`. Scope below = Option A. Option B = F1 + F2 + UI only.
Items marked **UNKNOWN** are unverified and must be resolved by a fixture/test before implementation.

## F1 — Feed Aggregator (`src/engine/news/FeedAggregator.kt`)
- **F1-AC1** Given a valid RSS 2.0 or Atom URL, When the user adds it to a category, Then items parse to `FeedItem{id,title,link,publishedAt,sourceName,summary,guid}` and persist.
- **F1-AC2** Given a Google News query `q`, When added, Then the app requests `https://news.google.com/rss/search?q=<urlencoded q>` and parses items identically to F1-AC1.
- **F1-AC3** Given a malformed or non-XML response, When parsing, Then no crash; the feed shows an error state and prior cached items remain.
- **F1-AC4** Given duplicate `guid`/`link` across refreshes, When merging, Then exactly one row exists per item.
- **F1-AC5** Given built-in categories (Top Stories, Tech, World, Finance, Science, Custom), When the app first launches, Then each is selectable; Custom accepts user feeds.
- **F1-AC6 (ESTABLISHED 2026-11-28)** Google News item `link` values are `https://news.google.com/rss/articles/CBM…` URLs, not publisher URLs; a plain HTTP GET returns a ~590 KB Google News app page, not a redirect, and neither the feed nor that page contains the publisher URL (the feed gives only `<source url>` = publisher homepage). Decision (user, option c): Google News is for discovery only; see F7. Recorded fixture: `src/test/resources/feeds/gnews_search_technology.xml`.

## F2 — Reader (`src/components/reader/ArticleReader.kt`)
- **F2-AC1** Given an article URL, When opened, Then Clean Reader renders extracted title, byline, lead image, and body as ad-free HTML in Merriweather.
- **F2-AC2** Given Clean Reader, When the user taps "Full Web", Then the original page loads in a WebView with one tap; tapping again returns to Clean Reader without re-fetching.
- **F2-AC3** Given extraction yields < 200 characters of body, When rendering, Then the app falls back to Full Web mode and disables "Play Story" with an explanatory label.
- **F2-AC5** Given a page behind a hard paywall (JSON-LD `isAccessibleForFree:false` with a teaser < 800 chars), a script-only page (`noscript` asks to enable JavaScript), or < 200 chars of body, When extracting, Then the result is `NeedsFullWeb(reason)` and no raw markup is ever passed to TTS.
- **F2-AC4** Given Clean Reader HTML, When rendered, Then JavaScript is disabled in the reader WebView and remote scripts never execute.

## F3 — Sanitizer (`src/engine/text/ArticleSanitizer.kt`)
- **F3-AC1** Given extracted article text containing a cookie/consent prompt, When sanitized for TTS, Then the prompt text is absent from output.
- **F3-AC2** Given sponsored-content disclosures, share prompts ("Share on X", "Follow us"), author footers, or photo captions (`figcaption`, "Photo: ...", "(Getty Images)"), When sanitized, Then each is removed.
- **F3-AC3** Given "U.S." / "U.K." / "E.U.", When normalized, Then output is "United States" / "United Kingdom" / "European Union".
- **F3-AC4** Given "$50M", "$1.2B", "$50", When normalized, Then "50 million dollars", "1.2 billion dollars", "50 dollars".
- **F3-AC5** Given "5%", When normalized, Then "5 percent". Given "&", Then "and".
- **F3-AC6** Given real article prose containing a legitimate sentence that resembles boilerplate, When sanitized, Then it is retained (false-positive guard; golden corpus enforces).
- **F3-AC7** Sanitization is pure and deterministic: same input -> same output; no network, no I/O.

## F4 — TTS (`src/engine/audio/TTSEngine.kt`)
- **F4-AC1** Given a sanitized article, When "Play Story" is tapped, Then synthesis starts and audible playback begins; time-to-first-audio is measured and logged (target set in Phase 2 after baseline; **UNKNOWN** today).
- **F4-AC2** Given provider = System TTS (default), When synthesizing, Then output is written to cached audio files in chunks and enqueued to Media3.
- **F4-AC3** Given provider = Sherpa-ONNX (local) or OpenAI Audio API (cloud), When selected in Settings, Then the same `TTSProvider` interface is used; cloud requires a user-supplied API key stored in encrypted storage and never logged.
- **F4-AC4** Given a provider failure, When synthesizing, Then the user sees a non-blocking error and the queue advances to the next item.
- **F4-AC5** Given cloud provider, When the article is sent, Then the user has been informed once that article text leaves the device.

## F5 — Playlist & Media3 (`src/engine/audio/PlaylistController.kt`)
- **F5-AC1** Given any article, When "Add to Playlist" is tapped, Then it is appended to a persistent queue that survives process death.
- **F5-AC2** Given story N finishes, When story N+1 is already synthesized, Then playback advances automatically with no user input; gap is measured (target < 10 ms; **UNCERTAIN** — validated by instrumented test, not assumed).
- **F5-AC3** Given story N is playing, When elapsed >= 1 item remains, Then story N+1 is pre-synthesized into cache in the background (bounded: max 1–2 items ahead, cache size-capped).
- **F5-AC4** Given the app is backgrounded or the screen is locked, When playing, Then playback continues and a media notification/lock-screen control exposes play/pause/next/previous/seek.
- **F5-AC5** Given speed control, When set between 1.0x and 2.5x, Then playback speed changes without pitch shift and the value persists.
- **F5-AC6** Given a sleep timer (preset durations + end-of-story), When it expires, Then playback stops and the queue position is saved.
- **F5-AC7** Given Bluetooth/wired headset disconnect, When it happens during playback, Then playback pauses (does not blast on speaker).
- **F5-AC9** Given the next queued story is `NeedsFullWeb` or unresolvable, When advancing, Then it is skipped with an "Open in Full Web" action, playback continues to the next story, and nothing is spoken from raw markup.
- **F5-AC8** Given an incoming call or other audio focus loss, When focus is lost, Then playback pauses and resumes per focus rules.

## F7 — Publisher resolution & fallback (user decision: option c, 2026-11-28)
- **F7-AC1** Given a Google News item with `sourceUrl` (https), When it is opened or queued, Then the resolver discovers the publisher's RSS/Atom feeds from the homepage `<link rel="alternate">` (max 3, https only), matches the story by normalized title (token Jaccard >= 0.85, >= 3 tokens, " - Source" suffix stripped), and returns the publisher's own https link; Clean Reader and TTS then run on that URL.
- **F7-AC2** Given no match, a fetch error, a malformed feed, or a non-https source, Then the resolver returns null without throwing and the item opens in Full Web on the Google link.
- **F7-AC3** Given a resolved publisher URL whose extraction returns `NeedsFullWeb` (F2-AC5), Then only that item falls back to Full Web.
- **F7-AC5 (device evidence 2026-11-29)** RSS title matching (F7-AC1) resolved 0 of 4 Top Stories items on a real phone (ESPN, Yahoo Sports, Washington Post, AL.com). Therefore Google links are resolved first by an off-screen WebView that follows Google's own redirect and returns the final publisher URL plus rendered HTML (`isPublisherUrl`: not a Google/gstatic host); RSS matching is the fallback; Full Web is the last resort. Timeout 25 s.
- **F7-AC4** Given items from direct publisher RSS feeds, Then no resolution step runs.
- **Known limits (UNKNOWN until measured on real publishers):** hit rate (publisher has no discoverable feed, or the feed no longer holds the story); whether Google's Full Web page forwards a WebView to the publisher (**UNCERTAIN**, untested).

## F6 — HUD UI (`src/components/ui/`)
- **F6-AC1** Given any interactive element, Then touch target >= 44dp; spacing on an 8dp grid.
- **F6-AC2** Given theme tokens, Then: background `#0B0E14`, play `#10B981`, active queue `#00F2FE`, progress `#F59E0B`; UI font Inter, reader font Merriweather, metrics JetBrains Mono.
- **F6-AC3** Given screen transitions, Then no animation delay (0 ms snap).
- **F6-AC4** Given text/background pairs, Then contrast >= 4.5:1 (verified in test).

## Non-functional
- **NF1** Offline-first: cached feeds and cached audio playable without network.
- **NF2** Diagnostic logging OFF by default; one-tap "Export Diagnostic Package" (.txt) with secrets redacted as `[REDACTED]`.
- **NF3** Privacy: no analytics, no third-party SDKs without a spec entry.
- **NF4 (legal, UNKNOWN)** Fetching/extracting/synthesizing publisher content for personal use has copyright/ToS implications; no redistribution or server-side caching of article text. Requires user decision before any public release.

## Out of scope (v1)
iOS, accounts/sync, podcasts, offline publisher-login paywalls.
