---
paths:
  - "src/engine/text/**"
  - "app/src/main/java/com/fitzy/echonews/engine/text/**"
---
# Text Sanitizer Rules (SPEC F3)

- Pure Kotlin: no Android imports, no I/O, same input gives same output.
- Fixed order: DOM strip, line strip, speech normalization.
- Boilerplate patterns match a whole line and have length caps; no unbounded `.*` in the middle.
- DOM selectors must not remove a container that holds most of the article text (F3-AC6).
- Every strip rule needs two tests: one line it removes, one real sentence it keeps.
- Write the failing test before changing a rule.
- Expand dotted acronyms only. Never expand bare `US`.
- Currency: `$50M` to "50 million dollars"; same pattern for pounds and euros. `%` to "percent", `&` to "and".
- Never log article text in release builds.
