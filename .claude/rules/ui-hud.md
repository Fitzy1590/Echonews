---
paths:
  - "app/src/main/java/com/fitzy/echonews/ui/**"
  - "app/src/main/java/com/fitzy/echonews/components/reader/**"
---
# HUD UI Rules

The design concept is not chosen yet (SPEC F6-AC5). Do not change theme, fonts or layout until it is.

Current tokens: bg `#0B0E14` (Obsidian), play `#10B981` (Emerald), active queue `#00F2FE` (Cyan), progress `#F59E0B` (Amber).
Fonts: Inter (UI), Merriweather (reader body), JetBrains Mono (metrics: time, speed, queue count).
- Min touch target 44dp; spacing on an 8dp grid; contrast >= 4.5:1. Text on Emerald is `#04130D`, never white (2.5:1).
- Transitions 0 ms (snap). No decorative animation.
- Bento grid: tiles differ by role (player, queue, feed); not uniform gray boxes.
- Banned: plain gray boxes, purple-pink gradients, neon drop-shadow blobs, emoji in buttons.
- All colors come from the token object; no literal hex in composables.
