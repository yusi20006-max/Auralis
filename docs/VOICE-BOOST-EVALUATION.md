# Issue #161 — Voice Boost evaluation prototype

## Status and safety boundary

The prototype uses Android's platform `LoudnessEnhancer` on the existing Media3/ExoPlayer audio session. It is connected to the playback service and a clearly labelled experimental Settings switch in **debug builds only** so that real-device evaluation can be performed. Release builds hide the switch and the service rejects Voice Boost commands. The effect is off by default.

The effect changes only live audio output. It does not decode, rewrite, normalize, or persist source media. The service owns the effect and releases it during teardown. The setting is persisted only after the service successfully applies the requested state.

This is an evaluation path, not a product-quality claim. Loudness enhancement is not speech isolation or an intelligent speech/music separator. Raising gain can increase background noise, cause downstream clipping, and alter music dynamics.

## Prototype parameters

- Android platform effect: `LoudnessEnhancer`.
- Input: the active ExoPlayer audio session ID.
- Initial target gain: 400 millibels (4 dB).
- Allowed evaluation range: 0–1,000 millibels.
- Fail-safe: invalid session IDs, unavailable platform effect, or missing effect control return no usable instance.
- Lifecycle: service-owned; disable and release on service teardown.
- Release boundary: hidden from Settings and rejected by the service in non-debug builds.

## Automated coverage

JVM tests cover the configuration default, accepted boundaries, and rejected out-of-range gain values. Playback preference tests cover the disabled-by-default state and persistence. Android's native audio-effect engine, vendor DSP behavior, and actual sound output are not exercised by these JVM tests.

## Required physical evaluation

On a representative Android device, compare the same rights-cleared samples with the effect disabled and enabled. Test the built-in speaker and wired/Bluetooth headphones where available.

Use speech-only, speech with background music, and music-only material. Compare the effect off, 0 mB, 400 mB, and 1000 mB. Match perceived loudness when comparing intelligibility so a simple increase in volume is not mistaken for improved clarity.

Record:

1. perceived speech intelligibility and loudness consistency;
2. clipping, distortion, and peak behavior;
3. music quality and dynamic-range changes;
4. effect availability and control ownership across audio-session recreation;
5. enable/disable latency and audible artifacts;
6. CPU, memory, and battery impact over repeated playback;
7. interaction with device/vendor audio processing and other effects.

Keep the effect disabled if it damages music, increases noise unacceptably, introduces artifacts, or cannot be reliably released.

## Evaluation matrix and evidence record

**Physical-device status: NOT RUN.** No listening test, clipping measurement, latency measurement, or device resource benchmark is claimed.

For each device and output route, record app SHA, Android version, effect state, sample ID, gain, volume-matched listening observations, peak/clipping measurements, start/seek latency, battery drain over a fixed duration, and system effects enabled. Use identical source material and test duration. Record unavailable routes as NOT RUN, not PASS.

Test session recreation and effect control loss separately. Verify release after each run and compare normal playback after disabling. Record audible artifacts and whether intelligibility improves after loudness matching.

## Decision gate

- Keep Voice Boost unavailable in release builds until physical evidence is reviewed and accepted.
- Do not enable by default.
- Do not change original or downloaded media.
- Do not treat a gain increase or a green JVM test as proof of speech clarity.
- If music quality, noise, artifacts, resource use, or device compatibility are unacceptable or inconclusive, retain the debug-only evaluation or remove the feature rather than shipping it.
