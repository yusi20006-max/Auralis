# Auralis — Catalog API v1 and Infrastructure Decision

**Status:** provider-neutral API v1 contract and local publishing workflow implemented; Catalog API v2 category/collection extension and Explore v2 are merged; production-origin/device verification and hosting operations remain deferred; no provider selected, no production service created, no deployment authorized.  
**Issue:** #14  
**Revision date:** 2026-12-12

## 1. Decision boundary

Issue #14 defines a provider-neutral API contract and compares infrastructure options. It does not authorize account creation, paid-plan activation, domain purchase, production bucket/database creation, migration of real content, or deployment.

The current app remains offline-first. Local import, Library, playback and private downloads must work without the Catalog. No server credential, signing secret or administrative token may be shipped in the Android APK.

**Provisional architecture recommendation:** keep the public Catalog as versioned, cacheable JSON documents and serve audio as immutable HTTPS objects from object storage. Do not introduce a database, authenticated API or always-on application server until a concrete product requirement proves one is needed. This is a design recommendation, not a provider selection.

## 2. Existing implementation facts

Verified implementation history includes PRs #54, #55, #56, #62, #63, #64 and #91. Current main baseline after documentation-only PR #100: `81351545300dbab88cef91951baffb32f17a89cc` (2026-12-12). Earlier Issue #15 implementation baseline after PR #63: `7acce221a50e1766e2f4247b706a3c9d1bdd0435`.

- `CatalogConfig.SOURCE_ID` is `catalog:auralis`.
- `CatalogConfig.catalogUrl` currently points to the repository's raw `docs/catalog.json` sample document.
- The current sample document uses top-level `version`, `sourceId`, `updatedAt`, `podcasts[]` and `episodes[]`.
- Podcast fields currently include `id`, `title`, `description`, `coverUrl`, `isAiGenerated`, `episodeCount` and `category`.
- Episode fields currently include `id`, `podcastId`, `title`, `description`, `audioUrl`, `durationMs`, `publishedAtEpochMs` and `isAiGenerated`.
- Legacy sample JSON remains supported for the repository's built-in sample endpoint. API v1 documents use a separate strict parser that rejects unknown schema versions, wrong source identity, malformed timestamps, duplicate IDs and invalid media metadata.
- CatalogRepository fetches the versioned index and podcast details as separate resources, retains last-known-good in-memory content on failure, uses 12-second connect/read timeouts by default, and supports conditional requests with ETag/Last-Modified and HTTP 304. The cache is currently in-memory, not persisted across process restarts.
- The app's durable remote identity is `(sourceId, remoteId)`; the current Catalog source is `catalog:auralis`. Audio URLs are locations, not identity.
- Current sample audio URLs are external test/demo media. They are not approved production content and must not be treated as production assets.

The v1 contract below is the implementation baseline. The Android client now parses the index and detail resources, passes media size and SHA-256 to the private download store, and validates bytes before promoting a partial file. Server deployment and provider selection remain deferred.

## 3. API contract

### 3.1 Versioning and identity

- API major version is in the path: `/v1/`.
- The JSON document carries `schemaVersion: 1` and a monotonically increasing `catalogRevision`.
- `sourceId` is the immutable value `catalog:auralis`.
- Podcast `id` and episode `id` are stable, opaque strings. IDs are never recycled or reassigned to different content.
- Episode remote identity remains `(sourceId, episode.id)`. Never derive identity from title, audio URL, filename or artwork URL.
- Additive optional fields are allowed within v1. Changing meaning, removing/renaming required fields, or changing identity semantics requires `/v2/`.
- Unknown optional fields must be ignored by clients. Unknown `schemaVersion` or an incompatible major version must fail closed while preserving the last known-good Catalog.

### 3.2 Read-only endpoints

| Method and path | Purpose | Response |
|---|---|---|
| `GET /v1/catalog.json` | Catalog index and podcast summaries | `CatalogIndex` JSON |
| `GET /v1/podcasts/{podcastId}.json` | One podcast and its published episodes | `PodcastDetail` JSON |
| `GET {media.url}` | Stream or download one immutable audio object | Audio bytes; HTTP Range client resume is implemented, but real-origin Range support remains unverified |

The index is the initial required endpoint. Podcast detail is a separate resource to avoid forcing clients to download every episode description as the catalog grows. A small initial catalog may be delivered as a single static JSON file; the logical resource contract remains the same.

No search endpoint, user account, write API, analytics API, payment endpoint or admin API is required for v1. Search can be local over the downloaded index until measured catalog size or UX latency justifies server-side search.

### 3.3 Catalog index example

```json
{
  "schemaVersion": 1,
  "sourceId": "catalog:auralis",
  "catalogRevision": 12,
  "generatedAt": "2026-11-02T08:00:00Z",
  "podcasts": [
    {
      "id": "ai-philosophy",
      "title": "فلسفه با هوش مصنوعی",
      "description": "گفت‌وگوهایی درباره معنا، اخلاق و آگاهی.",
      "artworkUrl": null,
      "category": "فلسفه",
      "isAiGenerated": true,
      "episodeCount": 2,
      "detailUrl": "https://catalog.example.invalid/v1/podcasts/ai-philosophy.json"
    }
  ]
}
```

### 3.4 Podcast detail example

```json
{
  "schemaVersion": 1,
  "sourceId": "catalog:auralis",
  "catalogRevision": 12,
  "podcast": {
    "id": "ai-philosophy",
    "title": "فلسفه با هوش مصنوعی",
    "description": "گفت‌وگوهایی درباره معنا، اخلاق و آگاهی.",
    "artworkUrl": null,
    "category": "فلسفه",
    "isAiGenerated": true
  },
  "episodes": [
    {
      "id": "ep-philo-1",
      "podcastId": "ai-philosophy",
      "title": "آیا ماشین می‌تواند بفهمد؟",
      "description": "اپیزود نمونه.",
      "publishedAt": "2026-11-01T10:00:00Z",
      "durationMs": 1800000,
      "isAiGenerated": true,
      "media": {
        "url": "https://media.example.invalid/audio/ep-philo-1/sha256-<digest>.mp3",
        "mimeType": "audio/mpeg",
        "sizeBytes": 14400000,
        "sha256": "<64-character-lowercase-hex-digest>"
      }
    }
  ]
}
```

The `.invalid` hostnames and digest above are placeholders, not real service URLs or deployed endpoints.

### 3.5 Field rules

| Field | Rule |
|---|---|
| `schemaVersion` | Required positive integer; v1 value is 1. |
| `sourceId` | Required; must equal `catalog:auralis`. |
| `catalogRevision` | Required non-negative integer; strictly increases on each published catalog change. |
| `generatedAt` | Required RFC 3339 UTC timestamp. |
| Podcast `id` | Required, non-empty, stable and unique within the source. |
| Podcast `title` | Required, non-empty plain text. |
| `artworkUrl` | Optional nullable HTTPS URL; invalid or absent artwork uses a client placeholder. |
| Episode `id` | Required, non-empty and unique within the source. |
| `podcastId` | Required and must reference a podcast in the index/detail relationship. |
| `publishedAt` | Required RFC 3339 UTC timestamp for published episodes. |
| `durationMs` | Required positive integer when known; never infer it from a URL or filename. |
| `media.url` | Required HTTPS URL to an immutable media object. |
| `media.mimeType` | Required supported audio MIME type, e.g. `audio/mpeg` or `audio/mp4`. |
| `media.sizeBytes` | Required positive integer for complete downloadable media. |
| `media.sha256` | Required lowercase SHA-256 hex digest for integrity verification. |

The index's `episodeCount` is a convenience summary and must equal the number of published episodes returned by the detail resource. It is not the source of truth for playback or download state.

#### Legacy Catalog readability and integrity

`docs/catalog.json` predates `schemaVersion` and remains on the legacy compatibility path. `CatalogJsonParser` reports that path as `schemaVersion = 0` so callers can distinguish it from API v1 (`1`) and v2 (`2`).

- A top-level `version`, when present, must be the integer `1`. Any other value fails closed.
- Legacy documents without a version marker remain readable so older published JSON does not stop working.
- Legacy episodes may carry flat `mimeType`, `sizeBytes`, `sha256` fields. The group is optional, but a partial claim is rejected for the whole document rather than treated as absent.
- When integrity fields are present, `durationMs` must also be positive, the MIME type must be supported, `sizeBytes` must be a positive integer and `sha256` must be lowercase SHA-256 hex.
- A nested `media` object requires `schemaVersion: 1` or `2`; the legacy parser does not silently drop it.
- The shipped sample has no integrity metadata. It is compatibility content, not production content, and its downloads cannot be verified against a digest. New Catalogs must use v1 or v2 and pass integrity verification before a download is promoted.

Compute the integrity fields for a local media file with standard tools:

```sh
sha256sum episode.mp3
stat -c %s episode.mp3
file --mime-type -b episode.mp3
ffprobe -v error -show_entries format=duration -of default=nw=1:nk=1 episode.mp3
```

`durationMs` is the reported duration in milliseconds. The local publishing workflow computes audio size and SHA-256 automatically and writes the v1 `media` object; see [PUBLISHING-WORKFLOW.md](PUBLISHING-WORKFLOW.md).

### 3.6 HTTP and cache behavior

- All API and media URLs use HTTPS. HTTP URLs, credentials embedded in URLs and unsupported schemes are rejected.
- Successful JSON responses use `Content-Type: application/json; charset=utf-8`.
- Catalog responses provide a strong `ETag` and `Last-Modified`; clients send `If-None-Match` first and accept `304 Not Modified`.
- Initial cache proposal: `Cache-Control: public, max-age=300, stale-if-error=86400`. Revisit after measuring update frequency and freshness needs.
- JSON should be gzip/Brotli compressed where supported.
- Media objects use stable, content-addressed or revisioned paths. Never overwrite bytes behind an already published URL.
- The Android client verifies declared byte length and SHA-256 before promoting a complete download. HTTP Range/Resume is implemented in the private download store against the strict policy below.
- The client rejects index revision rollback, requires each podcast detail revision to match the current index, verifies episodeCount and rejects episode-ID collisions within the Catalog source.
- Media responses must provide correct Content-Type, Content-Length, ETag, Last-Modified and byte-range support (Accept-Ranges: bytes, 206 Partial Content, valid Content-Range) for seeking and resumable transfer. Client-side download resume is implemented in PR #63 and covered by localhost tests; a production media origin is not selected or verified.

#### HTTP Range and resume decision — 2026-12-05

HTTP byte ranges are required, not optional, for the v1 media origin. They serve two distinct client behaviors: Media3 streaming seeks within a remote episode, while the private downloader resumes an interrupted offline transfer.

The downloader uses this fail-closed policy:

1. A partial file is resumable only when its sidecar metadata matches the requested URL hash, expected byte size and expected SHA-256, and contains a strong ETag.
2. Resume requests send `Range: bytes={offset}-` and `If-Range: {strong-etag}`.
3. A `206 Partial Content` response is accepted only when `Content-Range` begins at the exact local offset, its total matches Catalog metadata, the response ETag matches, and Content-Length matches the returned range length.
4. The existing prefix is re-hashed before appending. The complete file is checked again against the expected byte size and SHA-256 before promotion.
5. A `200 OK` after a Range request means the server ignored the range or the validator changed. The old partial is discarded and the response is downloaded from byte zero.
6. A `416 Range Not Satisfiable`, malformed/mismatched `206`, changed ETag, or failed final integrity check is rejected; the partial and sidecar are removed.
7. Without a strong ETag, an interrupted transfer is not persisted for resume. Cancellation always removes the partial and sidecar.
8. Resume metadata stores only a SHA-256 hash of the URL, expected content identity and ETag. Query strings or signed URL values are not persisted in the sidecar.

This keeps the final artifact immutable and prevents bytes from different media revisions from being combined. A media origin that does not implement correct byte ranges can still serve a fresh full download, but it does not meet the v1 seeking/resume publication contract. The client implementation and localhost regression coverage were merged in PR #63; real-origin Range behavior and physical-device streaming seek remain unverified.
- Redirects are bounded to five hops and must remain on the original scheme, host and effective port. Cross-origin redirects, scheme changes and embedded URL credentials are rejected by both the Catalog HTTP client and private download path. This same-origin policy is implemented; a future multi-host CDN would require an explicit, reviewed host allowlist.
- 429 responses should include Retry-After. The client parses delta-seconds and RFC 1123 HTTP-date values for HTTP download failures and shows a localized wait message. Retry remains an explicit user action; no automatic retry loop is used.
- A malformed or incompatible response must not replace a valid cached Catalog.

### 3.7 Error model

For an API error, return a stable machine-readable code and a safe human-readable message. Do not expose stack traces, storage keys, internal paths, signed credentials or provider error bodies.

| HTTP status | Meaning | Client behavior |
|---|---|---|
| 400 | Invalid request/path | Do not retry automatically. |
| 404 | Unknown podcast/resource | Show unavailable state; retain local media/library. |
| 410 | Resource intentionally withdrawn | Stop offering remote stream; do not silently delete local/downloaded media. |
| 429 | Rate limited | Respect `Retry-After`; keep cached data. |
| 5xx / timeout / offline | Temporary service failure | Keep last-known-good data and local playback; offer retry. |
| 304 | Catalog unchanged | Keep cached representation. |

### 3.8 Removal and publication semantics

- Only published podcasts/episodes appear in the public index/detail responses.
- Unpublishing removes an item from the current public Catalog. A future optional tombstone list may communicate removals to clients that have been offline for a long time.
- Catalog removal never implicitly deletes a Room row, Library membership or private downloaded file.
- Deleting a downloaded file remains an explicit user action under the existing local ownership rules.
- Audio object deletion follows a separate retention/recovery policy; do not immediately hard-delete an object when merely unpublishing it.

## 4. Security, privacy and operational controls

- V1 is a public, read-only Catalog. No authentication is proposed because no private content or per-user entitlement requirement is currently established.
- No secret is required by the Android client. Object storage write credentials and publishing credentials remain server-side/CI-side with least privilege.
- Separate public read access from upload/delete permissions. The mobile app receives no write key, admin token or bucket credential.
- Validate IDs, JSON size, text lengths, MIME type, audio size, checksums and HTTPS host allowlists during publication and client parsing.
- Reject arbitrary URL schemes and unexpected media hosts. Never accept a server-provided local file URI.
- Do not log user listening history or stable user identifiers in the public Catalog service. Keep operational logs minimal and define retention before production.
- Use immutable object keys and verify SHA-256 before accepting a completed download. Range downloads must validate the final complete file before promotion from partial storage.
- Prefer no account system, no personal data collection and no analytics in this phase.

## 5. Backup, retention and recovery proposal

- Git remains the reviewable source of truth for Catalog metadata and schema changes.
- Published audio objects use immutable/versioned keys; never mutate a published object in place.
- Keep at least the last three published Catalog revisions readily recoverable.
- Keep an independent copy of source audio and published metadata outside the primary object bucket before public release.
- Proposed unpublish recovery window: 30 days before permanent deletion, unless rights/privacy removal requires immediate purge.
- Define backup frequency, restore owner, recovery-point objective (RPO) and recovery-time objective (RTO) before production. These are operational decisions, not assumed provider guarantees.
- Test restore and republish in a non-production environment before Issue #16 is considered complete.

## 6. Hosting and cost decision — deferred

The owner has explicitly chosen to complete and test the product before selecting a hosting provider or incurring hosting costs.

- Do not create an account, bucket, database, domain, paid plan, DNS record or production deployment during the current implementation phase.
- Do not establish a monthly budget ceiling or choose a provider now.
- The current raw GitHub JSON and external demo audio URLs remain sample/test content, not a production origin.
- At publication readiness, estimate actual stored audio volume, average bitrate/duration, monthly listening minutes, download-to-stream ratio, geographic egress, backup copies and retention. Compare current provider pricing at that time rather than relying on stale estimates in this document.
- The default architecture remains provider-neutral: public, versioned JSON metadata plus immutable HTTPS audio objects. A database, authenticated API or always-on server is not required unless a measured product requirement justifies it.

## 7. Current implementation status

Implemented in the Android client and covered by CI:
- Retry-After delta-seconds and RFC 1123 HTTP-date parsing, preserved HTTP status/deadline, localized wait messaging, and a localhost HTTP 503 integration test (PR #62).
- Strict parsing of Catalog API v1 index and podcast detail documents.
- Monotonic index revision, matching detail revision, index/detail episode-count consistency and source-wide episode-ID uniqueness.
- Stable sourceId and remote episode identity mapping.
- Separate detail-resource loading from the catalog index.
- ETag and Last-Modified conditional GET, including reuse of cached bodies after HTTP 304.
- Bounded same-origin redirect handling for Catalog and media requests; cross-origin redirects and embedded URL credentials are rejected.
- Last-known-good in-memory catalog/detail content retained after request or parse failures.
- Media metadata validation for MIME type, positive byte size and SHA-256 syntax.
- Legacy Catalog version-marker and optional flat integrity metadata validation; incomplete or invalid claims fail closed instead of being treated as unverified data.
- Download size and SHA-256 verification before a partial file is promoted; failed integrity checks remove the partial and preserve a previously valid file.
- Strong-ETag HTTP Range/If-Range resume, exact 206 Content-Range checks, 200 restart, 416 rejection, sidecar cleanup and final SHA-256 verification (PR #63).
- Offline local-playback preservation and local HTTP tests for interrupted transfer, valid resume, server ignoring Range, invalid Content-Range and 416.
- Local-only publishing CLI with approval gate, Catalog v1 generation, unpublish, monotonic rollback, backup/restore and content-addressed media integrity checks (PR #64); 10 Python standard-library tests run in CI.

Not yet complete or not verified:
- Persistent Catalog cache across process restarts.
- Production-origin HTTP Range behavior and physical-device streaming seek/background network behavior remain unverified. A loopback-only Media Origin and debug-only Catalog override are available for owner-run device validation (see `LOCAL-MEDIA-ORIGIN.md`).
- Server-side cache headers, compression, immutable object publication and production media hosting.
- Physical-device weak-network/background playback and download validation.

## 8. Local publishing workflow — Issue #16

A local-only Python standard-library CLI, merged in PR #64, is the implementation/test tool for the draft-to-publication lifecycle. It writes files to a workspace and makes no network requests.

- Draft metadata and source media live under `drafts/<episode-id>/`.
- Validation checks stable IDs, RFC 3339 timestamps, supported audio/artwork extensions and file signatures, size limits, and SHA-256.
- Approval requires a separate reviewer identity; the declared author cannot approve their own draft. Publish is blocked until the draft is approved.
- Publish emits Catalog API v1 index/detail JSON and immutable content-addressed objects under the local `published/` directory.
- Default origins are `https://catalog.example.invalid` and `https://media.example.invalid`. These are reserved placeholders and are not real endpoints.
- Unpublish removes an episode from active index/detail metadata but retains its immutable object for recovery/retention.
- Rollback restores a prior metadata snapshot as a new monotonically increasing Catalog revision.
- Backup includes drafts, published metadata, revision snapshots, media objects and the local operation log. Restore rejects path traversal/links and verifies restored media hashes.
- The operation log is local evidence only. Monitoring, alerts, cloud retention and cost controls are production-stage decisions.
- The tool is single-operator and relies on OS filesystem permissions. The reviewer field is an auditable workflow gate, not secure multi-user authentication. Any future private/remote publishing requires separately approved server-side auth and least-privilege credentials.
- The sample MP3/PNG generated by `init --sample` is synthetic test data, not playable/production content.

See [PUBLISHING-WORKFLOW.md](PUBLISHING-WORKFLOW.md). No admin UI, provider, server, account, domain, bucket, database, paid plan or production deployment is created by this workflow.

## 9. Publication-stage decisions

Only after the product's feature set and device testing are complete:
1. Measure actual audio size, storage growth, streaming and download traffic.
2. Compare providers and regions against current public pricing and target-audience network performance.
3. Choose whether a custom domain, CDN, object storage or additional API/database is genuinely needed.
4. Agree on backup, retention, restore ownership, alerting and rollback.
5. Obtain explicit owner approval before creating accounts, activating paid services or deploying production content.

Until then, no provider or production infrastructure is selected or authorized.


## 10. Status reconciliation — 2026-12-11

- PR #91 was squash-merged to main as `3f719e12802d8c92247888b73f889367144f3c43`. Its corrective scope was Explore v2 category-ID comparison, Podcast Detail loading/failure state handling, and fixture-backed Compose regression tests.
- PR #91 CI Run #801 succeeded on head SHA `17274f13e6858ce1e421fbe381f910537b4ad333`: 241/241 unit tests passed, including the targeted Explore and Podcast Detail tests. This is PR-head evidence, not a claim that a separate post-merge main workflow ran.
- Issue #85 / Explore v2 is **CLOSED / OWNER ACCEPTED** after the owner confirmed physical acceptance of categories, collections, episodes, playback and download flows. This does not imply production-origin Range, broad background/network, or Android Auto validation.
- Issue #14's provider-neutral API direction and app-side contract implementation remain established. Provider, region, budget, paid account, bucket, database, domain, production deployment and real-content migration remain explicitly deferred.
- Issue #15 client implementation and Issue #16 local publishing workflow do not imply production-origin verification. Production HTTP Range behavior, physical-device streaming seek, weak-network/background behavior and persistent Catalog caching remain unverified or deferred as described above.
- This document records implementation evidence and decision boundaries; it does not authorize provisioning, spending or deployment.

## 11. Status reconciliation — 2026-12-12

- PR #100 (`docs: sync roadmap and stage status after PR #98`) was merged as `81351545300dbab88cef91951baffb32f17a89cc`. It changed only `docs/ROADMAP.md` and `docs/STAGE-STATUS.md`; no application code, Catalog JSON, audio, artwork or launcher icon changed.
- The current product baseline remains API v1 client contract + API v2 category/collection extension + local-only publishing workflow. API v2 details are maintained separately in `CATALOG-API-V2.md`; this does not change the provider-neutral hosting boundary.
- Issue #14's implementation/design deliverables are established. Provider, region, budget, production origin, storage bucket, domain, database, backup/retention operations and deployment remain publication-stage decisions and are not authorized now.
- Issue #15 is closed for implementation. Its remaining owner-run evidence (including production-origin Range and physical-device streaming/network/background checks) must remain distinct from CI/local-server PASS results.
- No production provider, paid resource, account, endpoint, content migration or deployment has been created or approved.
