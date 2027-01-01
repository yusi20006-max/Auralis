<p align="center">
  <img src="docs/screenshots/overall.png" alt="Auralis — your listening companion; an overview of the Library, Explore, Player, Downloads and Profile screens" width="100%">
</p>

<h1 align="center">Auralis</h1>

<p align="center">
  <strong>Offline-first Android podcast &amp; audio player</strong>
</p>

<p align="center">
  <a href="https://cafebazaar.ir/app/com.auralis.app">Cafe Bazaar</a> ·
  <a href="#documentation">Docs</a> ·
  <a href="docs/android-auto.md">Android Auto</a> ·
  <a href="docs/PRIVACY-POLICY.md">Privacy</a> ·
  <a href="LICENSE">License</a>
</p>

<p align="center" dir="ltr">
  <a href="README.md">فارسی</a> · <strong>English</strong>
</p>

**Auralis** is an offline-first Android podcast and audio player for subscribed feeds, remote catalog episodes, and local audio. The interface is Persian-first and RTL-aware, and your library, playback position and downloads stay on the device.

<table dir="ltr">
<tr>
  <td width="33%" align="center" valign="top">
    <strong>Get it on Cafe Bazaar</strong>
    <p>Version 0.5.0 (code 6) — published on Cafe Bazaar</p>
    <a href="https://cafebazaar.ir/app/com.auralis.app"><strong>Open Cafe Bazaar →</strong></a>
  </td>
  <td width="33%" align="center" valign="top">
    <strong>Intro video</strong>
    <p>A short tour of the app</p>
    <a href="Auralis_Intro_Minimal_FullHD.mp4"><strong>Watch the video →</strong></a>
  </td>
  <td width="33%" align="center" valign="top">
    <strong>Build from source</strong>
    <p>Build and test with Gradle</p>
    <a href="#build-and-test"><strong>Build commands →</strong></a>
  </td>
</tr>
</table>

## Screenshots

<table dir="ltr">
<tr>
  <td width="50%" align="center" valign="top">
    <img src="docs/screenshots/player.png" alt="Auralis player with episode artwork, progress bar, playback control, 0.75x–2x speeds and 10-second skip" width="100%"><br>
    <sub><b>Player</b> — playback controls, custom speed (0.75x to 2x) and 10-second skips</sub>
  </td>
  <td width="50%" align="center" valign="top">
    <img src="docs/screenshots/explore.png" alt="Auralis Explore screen with topic categories and adding an RSS or Atom feed" width="100%"><br>
    <sub><b>Explore</b> — topic categories, RSS/Atom feed subscriptions and local audio import</sub>
  </td>
</tr>
<tr>
  <td width="50%" align="center" valign="top">
    <img src="docs/screenshots/library.png" alt="Auralis Library with All, Downloaded and Local tabs" width="100%"><br>
    <sub><b>Library</b> — your audio in one place; All, Downloaded and Local filters</sub>
  </td>
  <td width="50%" align="center" valign="top">
    <img src="docs/screenshots/downloads.png" alt="Auralis Downloads screen with a progress bar for each episode" width="100%"><br>
    <sub><b>Downloads</b> — download episodes for offline listening</sub>
  </td>
</tr>
<tr>
  <td width="50%" align="center" valign="top">
    <img src="docs/screenshots/rss.png" alt="Auralis podcast subscriptions screen with RSS/Atom feed entry and OPML import" width="100%"><br>
    <sub><b>Subscriptions</b> — add RSS and Atom feeds, with OPML import</sub>
  </td>
  <td width="50%" align="center" valign="middle">
    <p><a href="Auralis_Intro_Minimal_FullHD.mp4"><strong>▶ Watch the intro video</strong></a></p>
    <sub>A full tour of the app — the video lives at the repository root</sub>
  </td>
</tr>
</table>

<details>
<summary><strong>What can Auralis do?</strong></summary>

Everything Auralis does today, based on the evidence recorded in this repository:

<table dir="ltr">
<tr><td><b>Local media import and offline playback</b></td><td>Implemented; Room-backed Library</td></tr>
<tr><td><b>Playback position persistence</b></td><td>Implemented; regression-tested</td></tr>
<tr><td><b>Background playback and system media controls</b></td><td>Implemented; physical validation is device/build-specific</td></tr>
<tr><td><b>Android Auto media browsing</b></td><td>MediaLibraryService with Library / Downloads / Recent; owner reported a successful USB vehicle smoke test on a Debug build</td></tr>
<tr><td><b>RSS and Atom subscriptions</b></td><td>Implemented</td></tr>
<tr><td><b>Catalog browse and stream</b></td><td>Catalog API v1 client, ETag cache and HTTPS sample streams</td></tr>
<tr><td><b>Play, Add to Library and Download</b></td><td>Separate actions and persistence semantics</td></tr>
<tr><td><b>Private offline downloads</b></td><td>Source-aware storage, retry/cancel, partial cleanup and size/SHA-256 verification</td></tr>
<tr><td><b>Library membership vs downloaded-file ownership</b></td><td>Explicitly separated</td></tr>
<tr><td><b>Cross-layer regression</b></td><td>Robolectric, Room, file-backed test store and local HTTP coverage</td></tr>
</table>

The Android Auto smoke test is an owner-reported result for a Debug build. Desktop Head Unit (DHU) testing has not been run. Do not infer that every Android Auto feature or every device has been validated.

</details>

## Current release status

- **Version:** 0.5.0 (versionCode 6) — published on Cafe Bazaar on 2027-01-01 (11 Dey 1405)
- **Repository state:** `main` is at commit `5de8f3a8`, and the latest post-merge Android CI run ([run `53093107321`](https://github.com/yusi20006-max/Auralis/actions/runs/53093107321)) was **SUCCESS** on that exact SHA.
- **Application ID:** `com.auralis.app` (debug: `com.auralis.app.debug`)
- **Minimum Android:** API 26; compile/target SDK: 36/36
- **Room schema:** version 14
- **Release signing:** owner-provided PKCS12 keystore; the production signing certificate is verified against the owner's original keystore.
- **Cafe Bazaar delivery artifacts:** signed `app-release.aab` plus the matching `app-release.bin`, generated by the Android CI workflow.
- **Physical testing:** owner-reported acceptance on Xiaomi Redmi Note 12 4G for Auralis 0.5.0 — install, launch and overall functionality **PASS** (2027-01-01; tested Release APK SHA-256 `d95c582d592bb429d993c63362daae7ce69e3f4a95fa503943b98a4fd2c372c7` from CI run [`52932819624`](https://github.com/yusi20006-max/Auralis/actions/runs/52932819624) at commit `7cbe5cc2`). This does not claim every detailed matrix row or upgrade/migration scenario was separately tested.
- **Build published on Cafe Bazaar:** CI run `53093107321` at commit `5de8f3a8`. Its only difference from the tested build is one documentation commit ([#246](https://github.com/yusi20006-max/Auralis/pull/246)) that updates `README.md`, `docs/RELEASE.md`, `docs/STAGE-STATUS.md` and `docs/catalog.json` (including marking all 13 catalog items as AI-generated); no application code changed.
- **Catalog:** the current Catalog index is a static JSON file served from this repository's raw GitHub URL. It is not a production API, managed publishing backend, or managed CDN. Current sample audio entries use Google Drive download URLs, and no paid production hosting is configured.

<a id="build-and-test"></a>
## Build and test

Run from the repository root:

```bash
./gradlew testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease   # requires the dedicated release signing configuration
```

CI also runs `scripts/install-brand-icons.sh` before assembly. See [Asset and license audit](docs/ASSET-LICENSE-AUDIT.md).

## Documentation

- [Current release-readiness snapshot — 2026-12-16](docs/RELEASE-READINESS-2026-12-16.md)
- [Privacy policy](docs/PRIVACY-POLICY.md)
- [Release, signing, install and rollback](docs/RELEASE.md)
- [Android Auto](docs/android-auto.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Catalog API v1 and hosting decision](docs/CATALOG-API-DECISION.md)
- [Roadmap](docs/ROADMAP.md)
- [Stage status and evidence](docs/STAGE-STATUS.md)
- [MVP and regression test plan](docs/MVP-TEST-PLAN.md)
- [Asset and license audit](docs/ASSET-LICENSE-AUDIT.md)

## Privacy

Auralis does not require an account. The current app source and declared runtime dependencies do not include an advertising or analytics SDK. Library records, subscriptions, playback state and downloaded media are stored locally on the device. Network requests are made to the Catalog host, podcast/feed hosts selected by the user, and media hosts serving requested audio. See the [Privacy Policy](docs/PRIVACY-POLICY.md) for scope and third-party service details.

## License

The repository declares **All Rights Reserved** for project-owned code and assets; see [LICENSE](LICENSE). This declaration does not replace the licenses or permissions required for third-party dependencies, fonts, remote artwork, sample audio or other external content. Unverified rights are tracked explicitly in the [asset audit](docs/ASSET-LICENSE-AUDIT.md) and [COPYRIGHT.md](COPYRIGHT.md).
