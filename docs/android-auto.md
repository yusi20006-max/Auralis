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
| `auralis_downloads` | browsable | «دانلودها» — `localUri IS NOT NULL` |
| `auralis_recent` | browsable | «اخیراً پخش‌شده» — by `lastPlayedAt` |
| `episode:{id}` | playable | Episode leaf |

Play resolves `localUri` first, then `audioUrl`. Metadata includes title, artist (`podcastName`), duration, and `artworkUri` when present.

Browse/play does **not** create Library membership (architecture #24).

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

## Play Console readiness (#44)

Pre-submit checklist (no production publish without explicit owner approval):

- [x] Media category declared via `automotive_app_desc`
- [x] MediaLibraryService browse + play path in code
- [ ] DHU/device checklist passed on a physical test setup
- [ ] No driver-distraction custom car UI (we use standard media only)
- [ ] Privacy / data safety forms reflect offline-first + optional network catalog
- [ ] Known limitation documented: full online Catalog browse inside Auto is not in v1 tree
- [ ] Owner approval before any Play track that advertises Android Auto

No keystore, paid service, or public production release is implied by this document.

## Official testing references

- [Test using the Desktop Head Unit (Android Developers)](https://developer.android.com/training/cars/testing/dhu)
- [Android for Cars testing overview](https://developer.android.com/training/cars/testing)
