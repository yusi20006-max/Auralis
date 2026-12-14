# Auralis release-readiness snapshot — 2026-12-14

**Purpose:** Current, SHA-bound snapshot following the temporary Spotify test-catalog cleanup and the latest owner-reported physical test pass. This document supersedes older status snapshots where their main SHA or test evidence is stale; historical evidence remains in [RELEASE-READINESS-0.2.2.md](RELEASE-READINESS-0.2.2.md), [ROADMAP.md](ROADMAP.md), and [STAGE-STATUS.md](STAGE-STATUS.md).

## 1. Repository and CI baseline

| Item | Verified state |
|---|---|
| Repository | `yusi20006-max/Auralis` |
| Current `main` SHA | `fa0f75f1115afe485e78fa5fc273d719e6484baa` |
| Latest main CI | [Run #958](https://github.com/yusi20006-max/Auralis/actions/runs/49266168498) |
| CI result | **SUCCESS** |
| Unit Tests job | **SUCCESS** |
| Build APKs job | **SUCCESS** |
| Debug APK artifact | `auralis-debug-apk`, artifact ID `16741035608` |
| Release APK artifact | `auralis-release-apk`, artifact ID `16740287165` |
| Room schema artifact | `auralis-room-schemas`, artifact ID `16740517838` |
| Unit test report | `auralis-unit-test-reports`, artifact ID `16741295311` |
| Dependency license inventory | `auralis-release-dependency-license-inventory`, artifact ID `16741320101` |

Run #958 is a push-triggered Android CI run on the exact current main SHA. Both jobs completed successfully. Artifact presence is verified through the run's artifact listing; this snapshot does not claim that the APK signing certificate or APK SHA-256 from Run #958 has been independently inspected.

## 2. Application and catalog identity

| Item | Current value |
|---|---|
| Application ID | `com.auralis.app` |
| Debug application ID | `com.auralis.app.debug` |
| versionName | `0.2.2` |
| versionCode | `4` |
| minSdk | `26` |
| compileSdk / targetSdk | `36 / 36` |
| Room schema | `4` |
| Room migrations | `1→2`, `2→3`, `3→4` |

The PR #174 catalog cleanup is merged. Current `docs/catalog.json` contains:
- **2 podcasts:** `mashallah-khan` and `fahrenheit-451`.
- **11 episodes:** six Maashallah Khan episodes and five Fahrenheit 451 episodes.
- The temporary `spotify-fahrenheit-451` test podcast and its single staging episode are absent.
- The approved podcast entries, episode identities and audio URLs were preserved by PR #174.

The current catalog is still a static JSON file served from the repository's raw GitHub URL. It is not a production API, managed publishing backend, or production CDN. No production hosting or paid infrastructure is authorized.

## 3. Latest owner-reported physical validation

The owner installed the PR #172 Debug APK from CI Run #955 and reported the following checks as passing:

| Scenario | Result |
|---|---|
| App opens and home screen renders | **PASS** |
| Podcast list and Fahrenheit 451 episodes display | **PASS** |
| Episode title and description are correct | **PASS** |
| Playback works | **PASS** |
| Background playback works | **PASS** |
| Mini Player artwork | **PASS** |
| Now Playing artwork | **PASS** |
| System media-controls artwork | **PASS** |
| Full-screen queue opens | **PASS** |
| Selecting any queue item immediately plays that item | **PASS** |
| Queue continues from the selected item | **PASS** |
| Queue reorder and item removal | **PASS** |

The tested PR #172 Debug APK SHA-256 recorded for this test is:

`0cab485a531c2c9c0899e22e97b51b4e7cfd6cca5675f3ce88ff0dadb13760f1`

These are owner-reported physical results for that exact Debug APK. They do not prove the same behavior on every Android device, and they do not complete the separate Foreground Download Worker or SAF/M4B validation gates below.

## 4. Remaining validation gates

### Issue #119 — Download Worker / Foreground Service

Issue [#119](https://github.com/yusi20006-max/Auralis/issues/119) remains **OPEN**. Its implementation changes are merged, and CI is green, but the Android 12+ physical Foreground Service / Download Worker smoke test is still pending. Do not mark the issue fully accepted from CI alone.

### Issue #120 — SAF import and M4B

Issue [#120](https://github.com/yusi20006-max/Auralis/issues/120) is **CLOSED** for implementation. Physical validation remains pending for:
- Import through Android Storage Access Framework from local and cloud document providers.
- Import and playback of a real M4B audiobook file.

The issue's closure is not evidence that these device/provider scenarios were physically tested.

### Android Auto

Android Auto Issues #38 and #44 remain deferred to v0.3.0 by owner decision. Desktop Head Unit (DHU), vehicle, voice-command and car playback tests are **NOT RUN**.

## 5. Signing and distribution boundary

The current Gradle release signing configuration uses `keystore.properties` when present and falls back to the Debug signing configuration when it is absent. No owner-provided production keystore is configured.

Therefore:
- A CI artifact named `auralis-release-apk` is not automatically a production-signed APK.
- The Run #958 Release APK has been built and uploaded, but its exact certificate fingerprint has not been independently inspected in this snapshot.
- Production signing, public distribution, Play Store submission, production hosting and spending remain **NOT CONFIGURED / NOT AUTHORIZED**.
- Do not create or commit keystore files or signing secrets as part of this documentation audit.

The only Git tag currently listed is `v0.1.0`, which is a pre-release. No v0.2.2 or v0.3.0 tag or GitHub Release has been created.

## 6. Version decision still required

The application metadata remains `0.2.2 / versionCode 4`, while recent PR titles use a `[0.3.0]` work label and Android Auto has been deferred to v0.3.0. These labels do not change the actual APK metadata.

Before creating a new release tag:
1. Decide whether the next artifact is an internal v0.2.2 candidate or a v0.3.0 candidate.
2. Update `versionName` and increment `versionCode` in a dedicated, tested change if the selected release version requires it.
3. Rebuild on the exact candidate SHA and inspect the resulting APK manifest, SHA-256 and signing certificate.
4. Keep production release blocked until production signing and the required physical acceptance gates are resolved or explicitly scoped out.

## 7. Current decision

**CI/build status: PASS.**  
**Latest owner-reported player/queue physical checks: PASS on the PR #172 Debug APK.**  
**Production release readiness: NOT ACCEPTED.**

The next product validation is the Issue #119 Foreground Service / Download Worker smoke test, followed by the SAF/cloud-provider and real-M4B checks from Issue #120. The next release-planning decision is to settle the intended version number. No tag, release, production signing, hosting, or public distribution action is performed by this snapshot.
