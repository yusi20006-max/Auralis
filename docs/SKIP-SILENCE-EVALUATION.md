# Issue #160 — Skip Silence prototype evaluation

## Status

This change is an isolated, offline PCM analysis prototype. It is not connected to ExoPlayer, does not seek or alter playback, has no user-facing control, and is not enabled in the application. The original audio and downloaded files are never modified.

## Baseline detector

- Input: decoded, normalized, interleaved Float PCM.
- Window: 20 ms by default.
- Signal measure: per-window RMS across all channels.
- Initial threshold: -45 dBFS.
- Minimum candidate duration: 500 ms.
- Edge padding: 120 ms on both sides.
- Non-finite samples are treated as non-silence (fail-safe).
- Output: candidate time ranges only.

These are starting parameters for controlled evaluation, not product defaults or validated settings. An RMS-only detector can classify quiet speech, low-level music, room tone and intentional pauses incorrectly. It must not be treated as a production-quality speech/music classifier.

## Automated coverage

Synthetic JVM tests cover:
- a long quiet interval with edge padding;
- pauses shorter than the minimum duration;
- sustained audible signal;
- interleaved stereo PCM;
- non-finite sample fail-safe behavior;
- malformed interleaved frame input.

Synthetic tests prove deterministic behavior for generated signals only. They do not establish real-world detection quality.

## Required evaluation before product integration

Use owner-approved, rights-cleared samples representing:
1. spoken podcast with natural pauses and quiet speech;
2. music-only and speech-over-music;
3. low-volume speech and background/room noise;
4. intentional dramatic pauses and breaths;
5. mixed speech/music transitions.

For each sample, record false skips, missed silence, retained speech/music, and timing error against manually annotated ground truth. Compare at least three thresholds and minimum-duration settings. Run repeated playback-length analysis on a representative Android device and record wall time, CPU utilization, memory, and battery impact against the same sample played without analysis.

## Decision gate

- Keep the feature unavailable to users and default-off unless real-sample quality and device resource measurements pass owner review.
- Do not change the source media.
- Do not integrate the detector into the Media3 playback path based only on synthetic tests.
- If quiet speech, music, meaningful pauses, CPU or battery results are unacceptable, defer the product feature.
- No physical-device CPU/battery benchmark or real-audio corpus evaluation is claimed by this prototype.
