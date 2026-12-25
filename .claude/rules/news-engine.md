---
paths:
  - "src/engine/news/**"
  - "src/components/reader/**"
  - "app/src/main/java/com/fitzy/echonews/engine/news/**"
  - "app/src/main/java/com/fitzy/echonews/components/reader/**"
---
# News Engine Rules (SPEC F1, F2, F7, F8)

- Parse XML with a namespace-aware parser, never regex. Reject `DOCTYPE` in RSS, Atom and OPML.
- Field maps are in ARCHITECTURE.md §3; do not invent fields.
- `https` only; 10 s connect, 20 s read; stop reading at 5 MiB even when `Content-Length` is missing.
- Dedupe on `guid`, then `link`. A failed refresh keeps the items already shown.
- Google News links never redirect to the publisher (F1-AC6 fixture). Use `PublisherResolver`; do not decode Google tokens.
- Extraction keeps headings, lists, quotes and short paragraphs in order. Never drop article text by length alone.
- Paywall, script-only or under 200 characters: return `NeedsFullWeb`. Never pass raw markup to TTS.
- OPML import is all-or-nothing on a parse error, and reports added, skipped and invalid counts.
- Every parser bug gets a failing test first. Feed bug fixtures are recorded responses, not invented XML.
