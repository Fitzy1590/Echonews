# EchoNews SPEC (Gold Standard Suite, v4)

App ID: `com.fitzy.echonews`. Status: **DRAFT until the vote on `VOTING_CARD.html`**. Scope below is Option A.

State of each criterion: **Built**, **Change** and **New** describe the code when this spec was written; current state is in `FEATURE_PROGRESS.md`.
Pure code is unit-tested. Android code changed in Phase 2 has not been compiled, and nothing has run on a phone.
Claims are tagged ESTABLISHED, PLAUSIBLE, UNCERTAIN or UNKNOWN. Evidence is in `ARCHITECTURE.md` §9.

## F1 Feeds: RSS, Atom, Google News (`engine/news/FeedAggregator.kt`)
- **F1-AC1 (Built)** Given a valid RSS 2.0 or Atom 1.0 URL, When the user adds it, Then its items parse to `FeedItem` and appear newest first.
- **F1-AC2 (Built)** Given a topic such as `chip exports`, When the user adds it, Then the app requests `https://news.google.com/rss/search?q=<url-encoded topic>` and parses it like any other feed.
- **F1-AC3 (Change)** Given a malformed response, When parsing, Then the app does not crash, the feed shows an error, and previously loaded items stay visible. Today a failed refresh replaces the list with an empty one.
- **F1-AC4 (Built)** Given the same `guid` in two refreshes, When merging, Then one item remains.
- **F1-AC5 (Built)** Given first launch, Then Top Stories, Tech, World, Finance, Science and Custom are selectable.
- **F1-AC6 (Built, when the server sends ETag or Last-Modified)** Given a feed fetched before, When refreshing, Then `ETag` / `If-Modified-Since` are sent and HTTP 304 keeps the cached items.
- **F1-AC7 (Change)** Given a response with no `Content-Length`, When its body passes 5 MiB, Then the read stops with an error. Today the cap checks only the declared length, so an undeclared one passes.

## F2 Reader and paywall fallback (`components/reader/ArticleReader.kt`, `engine/news/ArticleExtractor.kt`)
- **F2-AC1 (Change)** Given an article page, When opened, Then title, byline and body render as ad-free HTML in Merriweather. The font is not bundled today.
- **F2-AC2 (Change)** Given an article with headings, lists, quotes or short paragraphs, When extracted, Then they are kept in order. Today only `<p>` blocks of 40 or more characters survive, so a line such as "He resigned on Monday." is silently lost from the page and the narration.
- **F2-AC3 (Built)** Given the reader, When the user taps Full Web, Then the original page loads in a WebView, and one tap returns to the clean view.
- **F2-AC4 (Built)** Given Clean Reader, Then JavaScript, file access and content access are off.
- **F2-AC5 (Built)** Given a hard paywall (`isAccessibleForFree:false` and under 800 characters), a script-only page, or under 200 characters of body, When extracting, Then the result is `NeedsFullWeb(reason)`.
- **F2-AC6 (Built)** Given `NeedsFullWeb` for a story the user opened, Then the WebView opens automatically with the reason shown.
- **F2-AC7 (Built)** Given `NeedsFullWeb` for a story reached by auto-play, Then the queue skips it, plays the next story, and leaves an "Open in Full Web" action on it. A paywalled page has no text to narrate, and opening a WebView over a locked screen is not useful.

## F3 Text sanitizer (`engine/text/ArticleSanitizer.kt`)
- **F3-AC1 (Built)** Given cookie prompts, sponsor disclosures, share prompts, author footers or photo captions, When sanitized, Then none reach the speech text.
- **F3-AC2 (Built)** Given `U.S.`, `U.K.`, `E.U.`, `U.N.`, When normalized, Then they become the full names. Bare `US` is left alone because it can be the pronoun.
- **F3-AC3 (Built)** Given `$50M`, `$1.2B`, `$50`, `5%`, `&`, When normalized, Then `50 million dollars`, `1.2 billion dollars`, `50 dollars`, `5 percent`, `and`.
- **F3-AC4 (New)** Given `£50M` or `€1.2bn`, When normalized, Then `50 million pounds` and `1.2 billion euros`.
- **F3-AC5 (Built)** Given a real sentence that resembles boilerplate, When sanitized, Then it is kept.
- **F3-AC6 (Change)** Given a container whose class merely contains `share`, `social`, `promo` or `related`, When it holds most of the article text, Then it is not removed. The current substring selectors have no such guard.
- **F3-AC7 (Built)** Same input gives the same output, with no network or file access.

## F4 Speech engines (`engine/audio/TTSEngine.kt`)
- **F4-AC1 (Built)** Given System TTS, the default, When Play Story is tapped, Then speech is synthesized to files and playback starts.
- **F4-AC2 (Built, Piper voice amy, not run on a phone)** Given a downloaded Sherpa-ONNX voice, When selected, Then synthesis runs on the phone with no network.
- **F4-AC3 (New)** Given a VoiceStudio address, When selected, Then the app sends `POST /v1/audio/speech` and accepts WAV. Default `http://localhost:3900`.
- **F4-AC4 (New)** Given any VoiceStudio host other than `localhost` or `127.0.0.1`, Then `https` is required, and the user is told once that article text leaves the phone.
- **F4-AC5 (Change)** Given the chosen engine fails, When synthesizing, Then the app tries the next available engine, then marks the story failed and moves on. Today there is one engine, and a failed System TTS start is remembered until the app restarts.
- **F4-AC6 (New)** Time to first audio is measured per engine and recorded in `FEATURE_PROGRESS.md`. No target is set until there is a baseline (UNKNOWN).

Removed from v3: the OpenAI cloud provider. The new brief lists local engines only.

## F5 Queue and background playback (`engine/audio/PlaylistController.kt`)
- **F5-AC1 (Change)** Given a queue, When the app is killed and reopened, Then the queue, the current story and the position return. Position is not restored today.
- **F5-AC2 (Built, unmeasured)** Given story N ends and N+1 is ready, Then playback continues with no input. Target: under 10 ms of silence added by the player, measured on a phone from captured output. PLAUSIBLE until measured.
- **F5-AC3 (Change)** Given story N is playing, Then story N+1 is synthesized and processed in the background. Look-ahead drops from 2 to 1 and the cache is capped at 512 MB, because float audio is large (`ARCHITECTURE.md` §5).
- **F5-AC4 (Built)** Given the screen is locked, Then playback continues, with play, pause, next, previous and seek on the lock screen.
- **F5-AC5 (Change)** Given a speed from 1.0x to 2.5x, Then speed changes, pitch does not, and the value persists. Float output changes how this must be done (`ARCHITECTURE.md` §5).
- **F5-AC6 (Built)** Given a sleep timer (15, 30, 60 minutes or end of story), When it expires, Then playback pauses.
- **F5-AC7 (Built)** Given a Bluetooth or wired headset disconnects, Then playback pauses.
- **F5-AC8 (Built)** Given a call or other audio focus loss, Then playback pauses or resumes under Android focus rules.

## F6 HUD (`ui/`)
- **F6-AC1 (Built)** Every control is at least 44dp, on an 8dp grid.
- **F6-AC2 (Built)** Colours and UI fonts come from the chosen theme (`ui/Palettes.kt`, `ui/Theme.kt`). Warnings and progress stay amber `#F59E0B`, numbers use JetBrains Mono, the reader uses the platform serif.
- **F6-AC3 (Built)** Screen changes are instant, with no transition.
- **F6-AC4 (New)** Text contrast is at least 4.5:1, checked by a unit test. White on Emerald is 2.5:1 and fails, so text on Emerald uses `#04130D` (7.5:1).

- **F6-AC5 (Built, not yet run on a phone)** The user picked themes 1, 2, 3, 9 and 10 on 2026-12-25. Each is selectable from the Theme button and the choice persists. All are dark. A theme changes colours and fonts, not layout.
  - [x] Selected themes: Bento grid, Command list, Daily brief, Pure black, Atlas.
- **F6-AC6 (Built)** Spacing uses 4, 8, 16, 24 and 32dp only.
- **F6-AC8 (Built)** Clear all asks for confirmation.
- **F1-AC8 (Built)** Given no network and a saved copy of a feed or article, Then the saved copy is used.
- **F6-AC7 (Built)** Given a queue of two or more, Then stories can be reordered with a handle of at least 44dp.

## F7 Canonical URL resolver (`engine/news/CanonicalUrlResolver.kt`)
- **F7-AC1 (Built)** Given a Google News item, When opened or queued, Then the resolver finds the publisher's own feed from its homepage, matches the story by title (Jaccard 0.85 or more), and returns the publisher's `https` link.
- **F7-AC2 (Built)** Given no match, an error or a non-`https` source, Then it returns null and the story opens in Full Web on the Google link.
- **F7-AC3 (New)** Given a resolved page with `<link rel="canonical">` on the same site, Then that URL is stored, with `utm_*`, `gclid` and `fbclid` removed.
- **F7-AC4 (New)** The hit rate is measured over at least 50 real stories before release. UNKNOWN today.

Google News links do not redirect to the publisher (ESTABLISHED, recorded 2026-11-28), so "follow the redirect" cannot work. Option (c), chosen on 2026-11-28, stays: match through the publisher's feed, with no decoding of Google's private tokens.

## F8 OPML import and export (`engine/news/OpmlParser.kt`, New)
- **F8-AC1** Given an OPML file from Feedly or Inoreader, When imported, Then each outline with an `xmlUrl` becomes a feed, and folders become categories.
- **F8-AC2** Given feeds already present, When importing, Then duplicates are skipped and the result reads "12 added, 3 already here, 1 invalid".
- **F8-AC3** Given a malformed file, a `DOCTYPE` or a file over 5 MiB, When importing, Then nothing changes and the reason is shown.
- **F8-AC4** Given subscriptions, When Export is tapped, Then an OPML 2.0 file is written through the Android file picker.
- **F8-AC5** Export then import returns the same feeds and folders.
- **F8-AC6** Given an `http://` feed, When importing, Then its `https://` form is stored; if that address does not serve a feed, loading it shows an error.

Pocket is not a source. It shut down on 2025-07-08, its export was CSV rather than OPML, and export is now disabled (ESTABLISHED).

## F9 32-bit float audio DSP (`engine/audio/dsp/`, New)
Order: resample to 48 kHz, warmth shelf, presence FIR, de-esser, limiter. It runs once per chunk, before playback.
- **F9-AC1** Given any engine's output, When processed, Then the result is mono 48 kHz `ENCODING_PCM_FLOAT`, and every stage works in float.
- **F9-AC2** Given a sine sweep, When the presence filter runs, Then gain is +6.5 dB ±0.5 dB from 1.3 to 3.4 kHz, at least +4 dB at 1 kHz and 4 kHz, and within ±0.2 dB of zero above 5 kHz.
- **F9-AC3** Given the same sweep, When the low shelf runs, Then 120 to 250 Hz is never cut, and gain stays between 0 and +1.5 dB.
- **F9-AC4** Given a burst at 5 to 8 kHz above threshold, When the de-esser runs, Then that band falls by up to 8 dB while content below 4 kHz changes by less than 0.5 dB.
- **F9-AC5** Given full-scale input, When the chain ends, Then no sample exceeds -1 dBFS. The presence filter can raise peaks by about 10 dB, so a limiter is required.
- **F9-AC6** Given two adjacent chunks, Then the next chunk starts with the filters warmed by the previous one. Chunks join at sentence ends.
- **F9-AC7** Given DSP is switched off, Then the unprocessed voice plays, for A/B comparison.
- **F9-AC8** Processing is faster than real time by at least 10x on the test phone. If Kotlin misses this, and only then, the filters move to C++ through JNI.

"Zero sibilance" is not a criterion: removing every "s" sound makes speech lisp. F9-AC4 is the measurable version. The gain figures are starting values, to be confirmed by listening.

## F10 Timeline and Undo Jump (`engine/audio/JumpHistory.kt`, New)
- **F10-AC1** Given a playing story, When the user drags the progress bar, Then playback moves to that point in the whole story, not the current chunk. The bar cannot be dragged today, so this comes first.
- **F10-AC2** Given a drag, a skip or a tap on a queue item, When it happens, Then the earlier story and position go on a history stack holding at most 50 entries, dropping the oldest.
- **F10-AC3** Given a jump, Then an "Undo jump" pill showing the return time appears for 8 seconds. One tap returns there.
- **F10-AC4** Given several jumps, When Undo is tapped repeatedly, Then each tap goes one step further back. An undo does not add an entry.
- **F10-AC5** Given the earlier story was removed, When Undo is tapped, Then that entry is skipped.
- **F10-AC6** Automatic moves to the next story are not jumps.

## F12 AI summaries (`engine/summary/`, Built, not run on a phone)
- **F12-AC1** Given a story in the list or reader, When the user taps AI Summary, Then main points, key facts and takeaways are shown. It needs the user's own Claude API key, saved in Settings.
- **F12-AC2** Given a paywalled or unreadable page, no key, a refusal or a cut-off answer, Then the reason is shown and no partial summary.
- **F12-AC3** Given a summary, When Play summary is tapped, Then it is queued as its own story and read by the chosen speech engine.
- **F12-AC4** Given Settings, When a speed is chosen, Then playback of summaries and stories uses it (one shared value with the player bar).
- **F12-AC5** The key is kept in app-private storage, never backed up, never logged. Model: Opus (default), Sonnet or Haiku.

## Non-functional
- **NF1** Cached audio plays without a network.
- **NF2 (New)** Diagnostic logging is off by default. One tap exports a `.txt` with secrets shown as `[REDACTED]`.
- **NF3** No analytics and no third-party SDK without an entry here.
- **NF4 (UNKNOWN)** Extracting and narrating publisher text may conflict with copyright or site terms. Personal use only until the owner decides on release.
- **NF5** Piper voices commonly depend on espeak-ng, which is GPL. Fine for personal use; needs a licence decision before any closed-source release.

## Out of scope
iOS, accounts, sync, podcasts, publisher logins, cloud TTS.

The one paid online service is the Claude API, used only when the user adds a key and taps AI Summary (F12). It is called over plain HTTPS, with no SDK.

## F11 Updates and diagnostics
- **F11-AC1** Given a newer release on GitHub with an APK, When the app opens (at most once a day) or the user taps Check for updates, Then it offers to download it, verifies the digest and package name, and opens Android's installer.
- **F11-AC2** Given diagnostics off (the default), Then no log line is built. When on, lines are kept in memory with secrets redacted, and Export Diagnostic Package writes one text file.
