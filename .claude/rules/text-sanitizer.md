---
paths:
  - "src/engine/text/**"
---
# Text Sanitizer Rules

- `ArticleSanitizer` is pure Kotlin: no Android imports, no I/O, deterministic (SPEC F3-AC7).
- Pipeline order is fixed: DOM strip -> line-level regex strip -> speech normalization (ARCHITECTURE.md §4).
- Regexes: anchored, whole-line for boilerplate; no unbounded `.*` backtracking (guard with length caps).
- Each rule is named data + one golden test pair (input/expected) in `src/test/resources/sanitizer/`.
- Add a failing golden case BEFORE changing any rule. Add a negative case (legit sentence retained) with every strip rule (F3-AC6).
- Do not expand bare `US` in v1. Expand dotted acronyms only.
- Currency: `$50M`->"50 million dollars"; `$50`->"50 dollars"; `%`->" percent"; `&`->" and ".
- Never log article text in production builds.
