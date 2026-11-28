---
paths:
  - "src/engine/news/**"
  - "src/components/reader/**"
---
# News Engine Rules

- Parse with a streaming/namespace-aware XML parser; never regex XML.
- Support RSS 2.0 + Atom 1.0. Field map is in ARCHITECTURE.md §3; do not invent fields.
- Conditional GET (ETag / If-Modified-Since); respect HTTP 304; timeouts 10s connect / 20s read.
- Dedupe on `guid`, falling back to `link`. Never crash on malformed feeds; surface an error state.
- Google News queries: build `https://news.google.com/rss/search?q=` + URL-encoded query. Its `link` format is UNVERIFIED (SPEC F1-AC6): capture a fixture before coding link resolution.
- Extraction: Jsoup-based; <200 chars body => fall back to Full Web. Clean Reader WebView has JS disabled.
- Proof-first: every parser bug gets a failing fixture in `src/test/resources/feeds/` before the fix.
- Fixtures are recorded real responses; never hand-fabricate feed XML for a bug repro.
