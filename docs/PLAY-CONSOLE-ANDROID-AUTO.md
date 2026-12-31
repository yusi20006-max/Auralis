# Android Auto — Play Console readiness audit

**Issue:** [#44](https://github.com/yusi20006-max/Auralis/issues/44)  
**Scope:** Android Auto media category only. This document does not claim Android Automotive OS (AAOS) support.  
**Audit date:** 2026-12-11; refreshed 2026-12-31  
**Audited baseline:** `feature/combined-download-external-test` at `548e008ab364ebf88805522c27546bf3428afee1` (derived from `main` at `a1f113ebe8a19190fce708dcfab20690fb1f19c7`)

## Decision

**Status: NOT READY TO SUBMIT.**

The repository contains the Android Auto media declaration and a Media3 `MediaLibraryService` browse/play implementation. However, the physical DHU run recorded under Issue #43 is **BLOCKED**, and several current Media quality criteria still need implementation evidence or timed/device validation. This is a readiness audit and checklist, not permission to publish.

No Android Auto-compatible artifact has been uploaded to a Play testing or production track as part of this Issue. No production signing key has been created or used, and no public release has been made. Android Auto enrollment is automatic after a compatible artifact declaring support is released to a testing or production track; it is not a manual form-factor opt-in.

## Verified implementation evidence

| Requirement | Evidence in repository | Status |
|---|---|---|
| Android Auto media capability declaration | `app/src/main/AndroidManifest.xml` declares `com.google.android.gms.car.application` and references `@xml/automotive_app_desc`; XML declares `<uses name="media" />` | **PASS — code** |
| Google Play target API level | `app/build.gradle.kts` sets `targetSdk = 36`; Google's requirement for new apps and updates from 2026-08-31 is API 36 or higher | **PASS — code (recheck before submission)** |
| Standard media architecture | `PlaybackService` extends Media3 `MediaLibraryService` and exposes `MediaLibrarySession` | **PASS — code** |
| Browse and playback path | Root, Library, Downloads and Recently Played are exposed through MediaLibrary callbacks; episode resolution prefers local URI before remote audio URL | **PASS — code** |
| Library search | `onSearch`/`onGetSearchResult` search playable Library members and downloaded copies with Persian query normalization; removed members without a downloaded copy never surface | **PASS — code + unit tests; DHU validation NOT RUN** |
| Browse freshness | Episode-table changes trigger `notifyChildrenChanged` for Library/Downloads/Recent so controllers refresh stale lists | **PASS — code + unit tests; DHU validation NOT RUN** |
| Episode metadata | Title, artist/album/subtitle, description, duration, podcast-episode media type and filtered artwork on browse/search/now-playing items | **PASS — code; visual DHU review pending** |
| Artwork access boundary | Private artwork uses the app FileProvider authority; controller receives temporary read grant. PR #48 corrected app-package validation and added a regression test | **PASS — code + unit test** |
| Playback resumption | PR #50 implements Media3 `onPlaybackResumption`, restoring the current playable item or falling back to playable recents / Library while preserving position | **PARTIAL — code + DAO tests; physical relaunch/resume still needs DHU validation** |
| No custom car UI | Auralis uses the standard Android Auto media surface, not a custom Car App Library template UI | **PASS — architecture** |
| Physical discovery, browse, playback, controls, artwork and reconnect | Issue #43 documents the DHU procedure, but its result explicitly says no phone + desktop DHU were available | **BLOCKED — device validation** |

These code results do not prove that Android Auto discovers the app or renders it correctly on a head unit.

## Applicable Google Play car-quality review

Auralis is an audio/podcast player and must be reviewed as a **Media** app, not as Video, Navigation, Messaging or a templated Car App Library application.

The following are relevant Media checks from Google's current car-quality guidance. A check marked pending must not be represented as passed merely because CI builds the APK.

| Google criterion | Auralis audit / required evidence | Status |
|---|---|---|
| PC-1 — Permitted category | Keep the in-car experience limited to media browsing and playback using the platform media UI | **PASS — architecture** |
| EP-1 — Expected performance | Final Play listing must accurately describe the available car features and limitations | **PENDING — listing not prepared** |
| EP-2 — Restore state | Media3 `onPlaybackResumption` restores the current playable item where available, otherwise the newest playable recent item or first playable Library item, with the saved position. DAO tests verify that unplayable newer rows are skipped and Library fallback respects membership | **PARTIAL — code + unit tests; relaunch/head-unit behavior still needs DHU validation** |
| SA-1 — Screen animation | No custom animated car surface is implemented; recheck if any car-specific UI is added | **PASS — current architecture** |
| AD-1 / NA-1 — Ads | No in-car advertising or notification advertising may be introduced | **PENDING — final product/configuration audit** |
| IU-1 — Image usage | In-car imagery is limited to permitted content context such as static episode artwork and system navigation icons | **PENDING — visual DHU review** |
| ST-1 — Scrolling text | Verify metadata and labels do not create automatically scrolling text in the car UI | **PENDING — DHU review** |
| VC-1 — Voice commands | Media3 `onSetMediaItems` handles legacy `prepareFromSearch` / `playFromSearch` interoperability and resolves `requestMetadata.searchQuery` against playable episode titles, podcast names and descriptions. Empty queries resume the current playable item or fall back to the newest playable recent item / first playable Library item. Room DAO tests cover exact/prefix ranking, podcast-name matching, unplayable-row exclusion and result limits | **PARTIAL — code + unit tests; Gemini/Assistant end-to-end invocation still requires DHU validation** |
| DR-1 — Button response | App-specific actions must respond within two seconds; measure on a representative device/head-unit session | **PENDING — timed test** |
| DR-2 — Launch time | App must launch within ten seconds | **PENDING — timed test** |
| DR-3 — Content load | Media content must load within ten seconds | **PENDING — timed test** |
| VD-1 / VD-2 / VD-3 — Contrast and media icons | Verify car-facing icons/colours and required white icon sets against Android Auto media guidance | **PENDING — asset and visual audit** |
| GB-1 — Disabled controls | Any intentionally disabled in-car control must not perform an action | **PENDING — DHU interaction test; N/A if no disabled custom controls exist** |
| MA-1 — Media autoplay | Playback must not start automatically at startup or without user-initiated media selection | **PENDING — behavior test** |
| VI-1 — Phone interaction safety | If a user must interact with the phone during an Auto flow, show the required safe-to-look-at-phone instruction | **PENDING — flow audit; N/A only if no such flow exists** |

### Voice-command gate

The current Google quality guidance routes car voice actions through the media playback search callback. Media3 1.8.0 provides the legacy `prepareFromSearch` / `playFromSearch` interoperability through `onSetMediaItems`; Auralis resolves the supplied `MediaItem.requestMetadata.searchQuery` there. Non-empty queries match playable episode title, podcast name or description, with exact and prefix title matches ranked first. Empty queries resume the current playable episode where possible, then fall back to the newest playable recent episode or the first playable Library episode. The search path does not create Library membership.

Auralis also implements Media3 `onPlaybackResumption` so a play/resume request without a current item can restore the last playable episode and saved position, with a playable recent / Library fallback. DAO tests cover exact/prefix ranking, podcast-name matching, unplayable-row exclusion, result limits, newest-playable selection and Library-only fallback.

The remaining evidence is an end-to-end Gemini / Google Assistant invocation and playback-resumption test on a real phone + DHU session. Do not mark `VC-1` or `EP-2` fully passed until those interactions are observed.

## Play Console preparation checklist

These are owner-operated console steps. Repository changes cannot complete or verify them.

- [ ] Confirm the Play developer account and app listing are available to the owner.
- [ ] Review the current **Media** car-quality checklist and its change notes immediately before submission.
- [ ] Prepare an accurate store description for Android Auto, including the supported Library / Downloads / Recently Played browse paths and the v1 limitation that the full online Catalog is not exposed in the car browse tree.
- [ ] Review the app's privacy policy and Play Console Data safety declarations against the actual offline-first behavior and optional network Catalog. Do not assume the declarations are complete.
- [ ] Confirm the final app bundle/APK is signed with the owner-approved upload key. CI's current Release APK may use the debug-signing fallback and is **not a production upload artifact**.
- [ ] After the owner explicitly approves a compatible artifact and it is released to any testing or production track, verify that Google Play automatically opts the app into Android Auto and that Android Auto appears under **Advanced settings → Form factors**. There is no separate manual Android Auto opt-in step.
- [ ] Upload a compatible Android Auto App Bundle or APK to a testing track as required by Play Console.
- [ ] Provide reviewer instructions or access details only if the app actually requires them; do not create dummy credentials.
- [ ] Review the additional car app quality review outcome and resolve any rejection before widening distribution.
- [ ] Obtain explicit owner approval before any testing-track submission that changes distribution, and separate explicit approval before open testing or production rollout.

The automatic enrollment described above is for **Android Auto**. Android Automotive OS (AAOS) has a separate form-factor and distribution process; do not opt in to AAOS or claim AAOS support as part of this Issue.

## Evidence still required before “ready to submit”

1. Complete a physical Android Auto DHU session using the checklist in [android-auto.md](android-auto.md), and record phone model, Android version, Android Auto version, DHU version, tested SHA and observed results. Issue #43 is currently BLOCKED, not PASS.
2. Resolve and test the Gemini and Google Assistant voice-command requirement (`VC-1`).
3. Complete the timed launch/content/button-response checks and visual checks for metadata, artwork, contrast, icons and disabled controls.
4. Verify no autoplay without user selection and verify safe phone-interaction messaging if any phone-only step is reachable during Auto use.
5. Confirm final Play listing, privacy/Data safety declarations and owner-controlled signing/distribution prerequisites.

## Explicit non-goals and safety boundaries

- No Play Store publication or rollout.
- No Play Console form-factor mutation or track upload by this task.
- No creation, retrieval, rotation or commit of signing keys or secrets.
- No paid hosting, subscriptions or other cost-incurring services.
- No claim of DHU, vehicle, or AAOS validation without direct evidence.

## Official references

- [Car app quality guidelines — filter to Media](https://developer.android.com/develop/adaptive-apps/quality-guidelines/car-app-quality)
- [Distribute to cars — Play Console form factors and testing tracks](https://developer.android.com/training/cars/distribute)
- [Google Play target API level requirements](https://developer.android.com/google/play/requirements/target-sdk)
- [Extend your media app to Android for Cars — MediaLibraryService and Android Auto declaration](https://developer.android.com/media/implement/surfaces/cars)
- [Support voice actions for media apps](https://developer.android.com/training/cars/media/voice-actions)
- [Media3 MediaSession.Callback — legacy playFromSearch interoperability and playback resumption](https://developer.android.com/reference/androidx/media3/session/MediaSession.Callback)
- [Test using the Desktop Head Unit](https://developer.android.com/training/cars/testing/dhu)
