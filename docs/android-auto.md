# Android Auto (media)

Auralis targets the standard **media** path for Android Auto (not a custom Car App Library UI).

Tracker: [#38](https://github.com/yusi20006-max/Auralis/issues/38)

## Declared in the app

- `res/xml/automotive_app_desc.xml` with `<uses name="media" />`
- Application meta-data `com.google.android.gms.car.application`
- `PlaybackService` intent-filters:
  - `androidx.media3.session.MediaSessionService`
  - `android.media.browse.MediaBrowserService` (compatibility)

## MediaLibraryService

`PlaybackService` extends **MediaLibraryService** and exposes a **MediaLibrarySession**.

### Browse tree

| mediaId | Type | Content |
|---------|------|--------|
| `auralis_root` | browsable | Root |
| `auralis_library` | browsable | «کتابخانه» — `isInLibrary = 1` |
| `auralis_downloads` | browsable | «دانلودها» — rows with a persisted final `localUri` |
| `auralis_recent` | browsable | «اخیراً پخش‌شده» — non-null `lastPlayedAt`, newest first, capped at 50 |
| `episode:{id}` | playable | Episode leaf |

Play resolves `localUri` first, then `audioUrl`. Metadata includes title, artist (`podcastName`), duration, and externally readable artwork when present. Download browsing is backed by the final persisted `localUri`; incomplete `.part` files are not inserted into Room and are not listed. Recent browsing excludes rows without `lastPlayedAt` and orders newest first.

### Artwork access boundary

- HTTPS artwork URLs are passed through as public remote resources.
- App-private artwork is exposed only through `${applicationId}.fileprovider` (`content://`) and only when its authority matches the app's FileProvider.
- The service grants read access to the connected media controller for returned artwork URIs, tracks grants per controller package, and revokes them when the final controller disconnects or the service is destroyed.
- `file://` and arbitrary third-party `content://` artwork URIs are omitted from Auto metadata. Local artwork import must not fall back to `Uri.fromFile`; missing artwork is safer than an unusable or private path.
- The same filtered metadata is used for browsed items and the playable now-playing item.

Browse/play does **not** create Library membership (architecture #24).

### Browse freshness and metadata

- The service observes the episode table and calls `notifyChildrenChanged` for the Library, Downloads and Recent folders when their visible content changes, so connected controllers refresh instead of showing stale lists.
- Episode metadata includes title, artist/album/subtitle (`podcastName`), description when present, duration, `MEDIA_TYPE_PODCAST_EPISODE`, and filtered artwork. The same metadata is used for browse, search and now-playing items.
- Physical Android Auto / DHU validation of freshness and metadata rendering is owner-run: **NOT RUN**.

## Library search (Android Auto browse search)

- `MediaLibrarySession.Callback.onSearch` / `onGetSearchResult` search playable Library members and downloaded copies by title, podcast name and description, with the same visibility boundary as voice search: a removed Library member without a downloaded copy never surfaces.
- Queries are normalized before matching (ZWNJ, Arabic/Persian yeh/kaf and heh variants folded; LIKE wildcards escaped) via `LibrarySearchQuery`, and stored text is folded identically in `EpisodeDao.searchForPlayback`.
- Results are paged like browse children and carry the same filtered artwork metadata; search never creates Library membership.
- Physical Android Auto / DHU validation of browse search is owner-run: **NOT RUN**.

## Voice actions (Gemini / Google Assistant)

- Media3 voice-search requests carry their query in `MediaItem.requestMetadata.searchQuery`.
- `PlaybackService` resolves that request in `onSetMediaItems` and `onAddMediaItems`.
- Non-empty queries search playable Library members and downloaded copies (title, podcast name and description). Exact and prefix title matches are preferred.
- Media3 1.8.0 routes legacy `prepareFromSearch` / `playFromSearch` requests through the overridden `onSetMediaItems` callback; the service resolves the supplied `requestMetadata.searchQuery`.
- Empty queries resume the current playable episode when possible, then fall back to the newest playable recent Library/download episode or the first playable Library episode.
- Search and resumption never surface a removed Library member that has no downloaded copy. Downloaded copies remain searchable and playable offline after membership removal.
- Search does not create Library membership.
- Media3 `onPlaybackResumption` restores the last playable episode and saved position when a controller requests playback without a current item.
- The recently played browse folder remains playback history and can still list a removed member; the Library folder and voice search cannot.
- Room DAO tests cover exact/prefix ranking, podcast-name matching, unplayable-row exclusion, removed-membership filtering, result limits, newest-playable selection and Library-only fallback.

**Validation boundary:** code and DAO unit tests are present; actual Gemini / Google Assistant invocation and playback resumption must still be exercised on a phone + DHU before VC-1 / EP-2 are marked fully passed.

## DHU / developer test checklist (#43)

Code-side support is on `main`. **Physical Auto / DHU validation is owner-run** and must not be inferred from CI.

### Prerequisites

- A physical Android phone with the latest Android Auto app (for Android 10/API 29+, sign in to Google Play and update Android Auto before the first DHU run).
- A Windows, macOS, or Linux development computer with Android SDK Platform-Tools (`adb`) and Android Auto Desktop Head Unit Emulator installed from Android Studio → SDK Manager → SDK Tools.
- Auralis APK built from the exact SHA being tested.
- A USB cable and an unlocked phone screen during connection.

The DHU package is installed under `<ANDROID_SDK>/extras/google/auto/`. Keep its bundled libraries in that directory. On Linux, DHU 2.x requires GLIBC 2.32 or newer and the `libc++1` / `libc++abi1` runtime libraries.

### Start the DHU (ADB tunnel)

1. Install the APK built from the target SHA on the phone.
2. Open Android Auto settings and enable developer mode using the version/header interaction described in Google's [on-device developer options](https://developer.android.com/training/cars/testing#step1).
3. In Android Auto's developer menu, select **Start head unit server**. Confirm its foreground-service notification appears.
4. Connect the unlocked phone to the development computer over USB.
5. From a terminal where `adb` is available, forward the DHU connection port:

   ```sh
   adb devices
   adb forward tcp:5277 tcp:5277
   adb forward --list
   ```

6. Start the DHU from the SDK directory:

   ```sh
   cd "<ANDROID_SDK>/extras/google/auto"
   chmod +x ./desktop-head-unit  # macOS/Linux only
   ./desktop-head-unit           # macOS/Linux
   # Windows: desktop-head-unit.exe
   ```

   DHU 2.x can also use USB accessory mode with `./desktop-head-unit --usb`; ADB tunneling above is the documented fallback.
7. On the phone, accept first-run terms and permissions if prompted. If the DHU does not connect, check that the head unit server is still running, the phone is unlocked, USB debugging is authorized, and port forwarding is active.

### Scenarios

- [ ] Auralis appears in the Auto media apps list (or is selectable as a media source).
- [ ] Root opens; folders کتابخانه / دانلودها / اخیراً پخش‌شده are visible.
- [ ] Opening کتابخانه lists Library episodes when the phone Library is non-empty.
- [ ] Selecting an episode starts playback.
- [ ] Play / pause / seek work from Auto controls.
- [ ] Now-playing shows title (and artwork when URI is readable by Auto).
- [ ] Disconnect/reconnect session does not crash the service.
- [ ] Phone notification / mini-player still control the same playback.

### Result template

```text
SHA:
Phone model / Android:
Android Auto version:
DHU version (if used):
Result: PASS | FAIL | BLOCKED
Notes:
```

### Validation record

- **Target SHA:** `82f661491b4892db891838144134f594aa02602f` (main baseline before this documentation change)
- **Result:** **BLOCKED — physical DHU run not performed**
- **Reason:** This repository task environment has no attached Android phone and no desktop workstation running the DHU. The CI runner verifies unit tests and APK packaging only; it cannot establish that Android Auto discovers the app or that browse/play controls work in a DHU session.
- **Evidence boundary:** No PASS/FAIL claim is made for app discovery, browse, playback, transport controls, artwork, or reconnect behavior. Execute the scenarios above on a real phone + desktop DHU and replace this record with the observed device/software versions and result.

A BLOCKED record is not a substitute for a successful DHU run. Device/vehicle validation remains pending.

## Issue #42 implementation notes

- The three browse folders are backed by Room queries: explicit Library membership, a persisted local URI, and a non-null `lastPlayedAt` timestamp.
- The local URI in a download row is written only after the download store validates and finalizes the completed file. Temporary `.part` files are not represented in the database.
- DAO regression tests cover Library exclusion, downloaded-row filtering, recent ordering, and the recent-result limit.
- URI-policy tests cover HTTPS, the app's FileProvider authority, and rejection of `file://`, HTTP, and unrelated content providers.
- Android Auto/DHU visual verification remains a separate physical-device check; CI cannot prove that the car display actually renders artwork.

## Play Console readiness (#44)

The detailed, evidence-based readiness audit and submission checklist now lives in
[PLAY-CONSOLE-ANDROID-AUTO.md](PLAY-CONSOLE-ANDROID-AUTO.md).

**Current result: NOT READY TO SUBMIT.** The code-side Media declaration and MediaLibraryService path are present, but physical DHU validation remains BLOCKED under Issue #43. The current Google Media quality checklist also requires Gemini and Google Assistant voice-command support; this has not yet been demonstrated for Auralis. Play Console setup, upload-key signing, testing-track upload and any public rollout remain owner-controlled actions requiring explicit approval.

No keystore, paid service, or public production release is implied by this documentation.


## Google Play distribution boundary — Android Auto

- Auralis declares the Android Auto **Media** capability through `com.google.android.gms.car.application` and `automotive_app_desc.xml`.
- Google Play automatically opts an app into Android Auto after a compatible artifact declaring Android Auto support is released to a testing or production track. There is no separate manual Android Auto opt-in step. After the artifact is active, Android Auto appears under **Advanced settings → Form factors**.
- This automatic Android Auto enrollment does not enable Android Automotive OS (AAOS). AAOS has a separate form-factor and distribution process and remains out of scope.
- No Play testing-track upload, production signing, or public release is authorized by this documentation update.
- Current Play target API policy: new apps and updates submitted from 2026-08-31 must target API 36 or higher; the current app configuration uses `targetSdk = 36`. Recheck Google's policy immediately before any submission.

See [PLAY-CONSOLE-ANDROID-AUTO.md](PLAY-CONSOLE-ANDROID-AUTO.md) for the evidence-based readiness audit and owner-controlled checklist.
