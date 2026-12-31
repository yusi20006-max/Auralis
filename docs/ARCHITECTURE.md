# Auralis — Architecture

## Current architecture verification — 2026-12-31

- Current `main` baseline: `c2e01e554c624135fe2993f6fdac2c531f7eae9a`, versionName `0.5.0`, versionCode `6`, Room schema `14`.
- PRs #226 and #237–#241 are merged; post-merge Android CI [Run #52897808791](https://github.com/yusi20006-max/Auralis/actions/runs/52897808791) completed **SUCCESS** on that exact SHA.
- CI success is not physical acceptance: Redmi Note 12 4G acceptance, DHU/vehicle validation and store release remain **NOT RUN / NOT VERIFIED / NOT AUTHORIZED** (Issues #225, #38, #44). Committed Room schema exports stop at `4.json`; exports 5–14 are tracked in Issue #243.
- No production provider, paid hosting or deployment is selected or authorized (Issues #14, #24).

## Current architecture verification — 2026-12-12

- Current verified `main` baseline: `2618b665bb61f2631c44e13c829b8b8438452f05` (PR #101; documentation-only).
- Post-merge Android CI Run #48922136598 / workflow run #827 completed **SUCCESS** on that exact SHA. Unit tests and APK build jobs succeeded.
- The stable architecture contracts below remain in force: internal Episode identity is independent of URLs; remote identity is `(sourceId, remoteId)`; Catalog browsing and Play do not create Library membership; Download and Library membership remain separate; removing membership does not delete the private downloaded file; offline local playback remains independent of Catalog availability.
- Catalog API v1 client behavior and the v2 category/collection extension are implemented. The local publishing workflow remains local-only. No production provider, origin, bucket, database, domain, paid service or deployment is selected or authorized.
- Production-origin Range/Resume, physical-device streaming seek, broad weak-network/background playback and Android Auto acceptance remain unverified. Android Auto is deferred to the next app version; Issues #38/#44 remain open.
- PR #101 changed documentation only. This reconciliation does not change application code, Room schema, Catalog content, audio, artwork, launcher icon, credentials or hosting.

## Product direction

Auralis is an offline-first Android audio player. Local media and the local library remain usable without a hosted Catalog. Remote Catalog functionality is an additional source, not a prerequisite for local playback.

## Android stack

- Kotlin, Jetpack Compose and AndroidX.
- AndroidX Media3 ExoPlayer and MediaSession for playback and system controls.
- Android Storage Access Framework for user-selected local media.
- Room for persistent episode/library metadata.
- Repository boundaries isolate UI/state from Catalog and download operations.

The current Android Gradle configuration sets namespace and application ID to **com.auralis.app**, minSdk 26, compileSdk 36, targetSdk 36, Java/Kotlin JVM target 17, versionName **0.5.0**, and versionCode **6**. Room runtime/compiler are **2.7.2**.

## Episode identity

- Internal identity is the stable Room primary key Episode.id; it is not derived from a URL.
- Remote identity is the composite pair (sourceId, remoteId).
- Catalog uses CatalogConfig.SOURCE_ID = catalog:auralis.
- Local-only and legacy rows retain null source identity where appropriate.
- Equal remote IDs from different sources must remain distinct.
- audioUrl and localUri are locations, not identities.

Room has a unique index on (sourceId, remoteId). Upsert behavior must not replace an existing row and erase download or playback state on a composite-key conflict.

## Room persistence and migrations

- Current Room database version: **14** (verified in `AuralisDatabase.kt`, 2026-12-31).
- Migrations 1→2 through 13→14 are implemented and registered in `AuralisDatabase`.
- Committed exported schemas currently stop at `app/schemas/com.auralis.app.data.db.AuralisDatabase/4.json`; exports for versions 5–14 are not yet committed and must be generated and reviewed before the 0.5.0 release gate closes (Issues #225, #243).
- Migration 1→2 adds nullable sourceId and the unique composite index.
- Migration 2→3 adds non-null isInLibrary with default 1, preserving prior Library visibility of existing rows.
- Migration 3→4 creates persistent download_tasks records and indexes, then backfills only source-aware remote downloads with valid local and remote media locations.
- The current entity schema includes isInLibrary; download-only records can exist without becoming Library members.

The committed schema JSON is source-controlled. CI also exports the schema during the Android build; compare both when schema-related code changes.

## Catalog, Library and Download boundaries

- Browsing Catalog does not create a persistent Room row.
- Play/stream alone does not create permanent Library membership.
- Explicit Add to Library creates membership.
- Download can create a persisted download record without Library membership.
- Removing Library membership is distinct from explicitly deleting the private downloaded file.
- Library lists only explicit members (`isInLibrary = 1`).
- Downloads lists any row with a finalized `localUri`, including removed Library members, so offline playback survives membership removal.
- Recently Played is playback history and stays unfiltered; it can still include removed members.
- Voice search and playback resumption require Library membership or a downloaded copy, so removed stream-only rows disappear without deleting history or files.
- Deleting a downloaded copy preserves explicit Library membership when the episode is a Library member.
- Catalog/network failure must not corrupt Room or prevent local/offline playback.

## Private downloads

- Downloaded media is stored in app-private storage by PrivateDownloadStore.
- Known-source storage identity is source-aware; identical remote IDs from different sources map to distinct files.
- Legacy remoteId-only files are handled conservatively; ambiguous files are not automatically assigned to a source.
- Cancellation and failed/incomplete transfers must clean partial .part files.
- The free-space guard uses the real filesystem probe by default; an injectable probe supports deterministic tests.

## Playback and verification boundary

- Media IDs crossing the MediaSession boundary are canonical `episode:<Episode.id>` values; raw IDs and unknown prefixes are rejected.
- Playback URIs are resolved from the Room row. A controller-supplied URI is accepted only from this app and only for `content`, `file`, `http` or `https`.
- Playback position is owned by `PlaybackService`: checkpointed while playing and flushed on pause, stop, episode change, playback end and service teardown. Finishing playback stores position `0` so the next start begins at the beginning.
- Sleep timers are owned by `PlaybackService` and persisted independently of the Activity. Duration timers use a wall-clock deadline, continue while paused, and pause playback without resuming it; an end-of-episode timer stops on natural queue advance and is canceled by a manual episode change.
- Closing the Activity does not stop these writes while the service remains alive.

The regression suite verifies local URI resolution and persistence boundaries. It does not prove Media3 decoding, background behavior under every Android vendor policy, or physical-device playback. Keep the device checklist in [MVP-TEST-PLAN.md](MVP-TEST-PLAN.md) explicit and owner-run.

## Catalog API v1 and offline boundary

- CatalogConfig.SOURCE_ID is the stable value catalog:auralis; episode remote identity remains the composite pair (sourceId, remoteId).
- CatalogApiV1Parser strictly validates schemaVersion, sourceId, catalogRevision, timestamps, unique podcast/episode IDs, podcast relationships, media MIME type, byte size and SHA-256 metadata. CatalogRepository rejects revision rollback, stale detail revisions, episode-count mismatch and source-wide episode-ID collisions.
- Legacy unversioned Catalogs are reported as `schemaVersion = 0`. A top-level `version` must be `1`; flat legacy integrity fields must be complete and valid or the whole document is rejected. The shipped sample carries no digest and is treated as unverified compatibility content.
- CatalogRepository fetches a lightweight index and separate podcast-detail resources. Opening a detail screen triggers its detail fetch; a failed request preserves the last-known-good content.
- CatalogHttpClient supports conditional GET with ETag and Last-Modified. HTTP 304 reuses the in-memory cached body. The current cache is process-memory only and is not persisted across restarts.
- CatalogConfig.catalogUrl still points to this repository's static sample/test JSON. The sample endpoint is not a production API, managed publishing service, object store or production CDN.
- Catalog HTTP requests and media downloads follow at most five same-origin redirects; cross-origin redirects, scheme changes and URL credentials are rejected.
- PrivateDownloadStore verifies the expected byte length and SHA-256 before promoting a .part file. Failed or cancelled transfers remove partial data and do not become completed downloads.
- Remote Catalog is supplemental. Local imports, Library membership, playback history and private downloaded files remain usable without Catalog connectivity.
- No provider, production account, bucket, database, domain, paid plan or deployment has been selected or created.

Current Catalog implementation status: conditional GET with ETag/Last-Modified, HTTP Range/Resume, Retry-After handling, same-origin redirect enforcement, and Catalog revision consistency are implemented and covered by CI/local HTTP tests. The in-memory Catalog cache is not persisted across process restarts. Production-origin HTTP Range behavior, physical-device streaming seek, and weak-network/background playback/download behavior remain owner-run and unverified. See [Catalog API v1 and hosting decision](CATALOG-API-DECISION.md) and [MVP test plan](MVP-TEST-PLAN.md).

## Security and operational constraints

- Never embed server/admin secrets in the Android application.
- Never commit a real keystore or signing credentials.
- Validate remote URLs and metadata before use.
- Keep local playback available when remote services are unavailable.
- Production hosting, paid services, production signing and public distribution require separate owner approval.


## Catalog API v2 — topic categories and collections

- Catalog API v2 adds stable `CatalogCategory` records and many-to-many `categoryIds` on the existing `CatalogPodcast` collection model.
- The UI labels `CatalogPodcast` as «مجموعه»; no broad model rename is required.
- The v1 parser and legacy unversioned parser remain supported. Legacy single-category strings are adapted to display-only category IDs; publisher-assigned v2 IDs are never derived from titles.
- V2 index and detail resources share `sourceId` and `catalogRevision`; detail category IDs must match the index, and episode count is checked when the index declares a positive count.
- Category/collection browsing is in-memory Catalog metadata only. It does not create Room entities, Library membership or download tasks.
- See [Catalog API v2 contract](CATALOG-API-V2.md). No hosting provider or production endpoint is selected by this change.
