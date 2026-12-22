# Issue #161 — Voice Boost evaluation prototype

## Status and safety boundary

This change adds an isolated Android `LoudnessEnhancer` wrapper that can be attached to an existing Media3/ExoPlayer audio session ID. It is not connected to `PlaybackService`, the playback pipeline, or the UI. No user-facing switch is exposed and no effect is enabled by default.

The wrapper does not decode, rewrite, normalize, or persist source media. It affects only the live output of the audio session when an explicit caller creates and enables it. The caller must release it when the player/session is replaced or destroyed.

## Prototype parameters

- Android platform effect: `LoudnessEnhancer`.
- Input: an existing positive Android audio session ID, such as the session ID exposed by ExoPlayer.
- Initial target gain: 400 millibels (4 dB).
- Allowed evaluation range: 0–1,000 millibels.
- Fail-safe: invalid session IDs, unavailable platform effect, or missing effect control return no usable instance.
- Lifecycle: caller-owned; disable and release on teardown.

This is a technical starting point, not a validated product setting. Loudness enhancement is not speech isolation or an intelligent speech/music separator. Raising gain can increase background noise, cause clipping downstream, and alter music dynamics.

## Automated coverage

JVM tests cover the configuration default, accepted boundaries, and rejected out-of-range gain values. Android's native audio-effect engine is not exercised by these JVM tests.

## Required evaluation before product integration

On a representative Android device, compare the same rights-cleared speech and mixed speech/music samples with the effect disabled and enabled. Test both speaker and wired/Bluetooth headphones where available.

Record:
1. perceived speech intelligibility and loudness consistency;
2. clipping/distortion and peak behavior;
3. music quality and dynamic-range changes;
4. effect availability/control ownership across audio-session recreation;
5. enable/disable latency and audible artifacts;
6. CPU, memory, and battery impact over repeated playback;
7. interaction with device/vendor audio processing and other effects.

Use at least three gain settings, including 0 millibels as the control. Keep the effect disabled if it damages music, increases noise unacceptably, introduces artifacts, or cannot be reliably released.

## Decision gate

- Do not connect this prototype to normal playback or expose a user control based only on JVM tests.
- Do not change original or downloaded media.
- No physical listening test, clipping measurement, latency measurement, or device resource benchmark is claimed here.
- Product integration requires owner review of real-device evidence.

## Evaluation matrix and evidence record

Status: NOT RUN on physical devices. The isolated prototype and configuration tests do not establish a product quality pass.

For each device and output route, record app SHA, Android version, effect settings, sample ID, gain, volume-matched listening observations, peak/clipping measurements, start/seek latency, battery drain over a fixed duration, and system effects enabled. Repeat the same sample with the effect off, 0 mB, 400 mB and 1000 mB. Keep playback volume comfortable and use identical source material and test duration. Record unavailable routes as NOT RUN, not PASS.

Test session recreation and effect control loss separately. Verify release after each run and compare normal playback after disabling. Include speech, speech with background music and music-only material. Record audible artifacts and whether intelligibility improves after matching loudness.

Decision: defer product integration until physical evidence is reviewed. Do not enable by default. A gain increase alone is not evidence of speech clarity; if results are inconclusive, retain the isolated prototype and document the limitation.
