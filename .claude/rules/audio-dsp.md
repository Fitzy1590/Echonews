---
paths:
  - "src/engine/audio/dsp/**"
  - "app/src/main/java/com/fitzy/echonews/engine/audio/dsp/**"
  - "app/src/main/cpp/**"
---
# Audio DSP Rules (SPEC F9)

- Runs once per chunk before playback. Never on the audio thread, never as a Media3 `AudioProcessor`.
- Mono 48 kHz float from the resampler to the file. Convert to float first, never back to 16-bit between stages.
- Fixed order: resample, low shelf, presence FIR, de-esser, limiter. Settings are in ARCHITECTURE.md §5.
- Blocks of 4096 frames. Allocate buffers once; no allocation per block, no whole-story buffer.
- Carry filter state across chunks of one story; reset between stories. Trim filter delay.
- The limiter is always last and always on while DSP is on: the FIR can raise peaks by 10 dB.
- The presence boost must be back to 0 dB by 5 kHz, where the de-esser starts.
- Pure Kotlin first. Use C++ and JNI only if the F9-AC8 speed test fails, and keep the Kotlin version as the test reference.
- Test with generated signals (sweep, burst, full-scale, split buffer), with tolerances from SPEC F9.
- Do not describe the result as "studio-grade" or "zero sibilance"; report measured dB.
