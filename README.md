# Auralis

**Auralis** is an offline-first Android audio player for AI-generated podcasts and local audio.

## Current development baseline

- App version: **0.2.2** (versionCode **4**)
- Application ID: **com.auralis.app**
- Minimum Android: API 26; compile/target SDK: 36/36
- Room schema: version **4**
- CI Debug and Release APKs are internal development/QA artifacts. Without owner-provided signing configuration, the Release variant falls back to the debug signing configuration and is **not production-signed**.
- Catalog refresh currently reads a static sample/test JSON file from this repository's raw GitHub URL; this is not a production API/backend or managed hosting service.

## Implemented capabilities

| Area | Evidence-based status |
|---|---|
| Local media import and offline playback | Implemented; Room-backed Library |
| Playback position persistence | Implemented; regression-tested |
| Media3 background playback and system controls | Implemented in code; physical-device validation remains owner-run |
| Android Auto media | Manifest + MediaLibraryService browse (Library / Downloads / Recent); DHU/car validation owner-run — see [docs/android-auto.md](docs/android-auto.md) |
| Catalog browse and stream | Catalog API v1 index/detail client, ETag cache and HTTPS sample streams; production hosting deferred |
| Play, Add to Library and Download | Separate actions and persistence semantics |
| Private offline downloads | Source-aware storage, retry/cancel, partial cleanup and size/SHA-256 verification |
| Library membership vs downloaded-file ownership | Explicitly separated |
| Cross-layer regression | Robolectric + Room + file-backed test store + local HTTP coverage |
| Local HTTP Range origin | Python standard-library origin with ETag, If-Range, 206/416, throttling and interrupted-transfer simulation; see [Local Media Origin](docs/LOCAL-MEDIA-ORIGIN.md) |
| CI APKs and Room schema artifact | Built by Android CI |

## Build and test

Run from the repository root: bootstrap the Gradle wrapper, then execute ./gradlew testDebugUnitTest, ./gradlew :app:assembleDebug and ./gradlew :app:assembleRelease.

CI also runs scripts/install-brand-icons.sh before assembling APKs. That script may use a remote icon fallback; see [Asset and license audit](docs/ASSET-LICENSE-AUDIT.md).

## Documentation

- [Latest release-readiness snapshot — 2026-12-14](docs/RELEASE-READINESS-2026-12-14.md)

- [Architecture](docs/ARCHITECTURE.md)
- [Catalog API v1 and hosting decision](docs/CATALOG-API-DECISION.md)
- [Roadmap](docs/ROADMAP.md)
- [Stage status and evidence](docs/STAGE-STATUS.md)
- [MVP and regression test plan](docs/MVP-TEST-PLAN.md)
- [Release, signing, install and rollback](docs/RELEASE.md)
- [Android Auto](docs/android-auto.md)
- [Asset and license audit](docs/ASSET-LICENSE-AUDIT.md)

## License

The repository declares **All Rights Reserved** for project-owned code and assets; see [LICENSE](LICENSE). This declaration does not replace the licenses or permissions required for third-party dependencies, fonts, remote artwork, sample audio or other external content. Unverified rights are tracked explicitly in the asset audit.
