# Hosting / CDN (publication stage)

Auralis is offline-first. Local imports, Library membership, playback history, completed downloads and local playback must remain usable without network access or a hosted Catalog. Online Catalog browsing and remote streaming/downloads are supplemental.

## Current development setup

- The Android client uses the versioned Catalog API v1 contract documented in [CATALOG-API-DECISION.md](CATALOG-API-DECISION.md).
- The current Catalog URL points to repository sample/test JSON. It is not a production API, managed publishing service, object store or CDN.
- Development and CI use fixtures, fake repositories and localhost HTTP servers. The local publishing CLI writes generated output to a workspace and makes no network requests.
- Catalog API v1 uses a read-only JSON index and separate podcast-detail resources. Audio is referenced by immutable HTTPS media URLs.
- The client supports conditional Catalog requests (ETag/Last-Modified), HTTP Range/Resume, Retry-After handling, bounded same-origin redirects, and media size/SHA-256 verification. These client capabilities do not prove that a future production origin is configured correctly.

## Future hosting shape

When product functionality and owner-run device validation are complete, evaluate a provider-neutral setup:

1. Publish versioned, public, read-only Catalog JSON documents.
2. Store audio as immutable/versioned objects and serve them over HTTPS.
3. Ensure the media origin supports correct byte ranges for streaming seek and resumable downloads, including valid 206 Partial Content and Content-Range behavior.
4. Keep publishing/write credentials outside the Android APK, with least-privilege access separated from public read access.
5. Verify cache headers, compression, redirects, integrity metadata, backup and restore behavior on the selected origin before real publication.

The current contract does not require a database, authenticated API or always-on application server unless a demonstrated product requirement justifies one.

## Explicitly deferred decisions

No provider, region, monthly spending ceiling, paid account, bucket, database, domain, DNS record, production endpoint, deployment or content migration is selected or authorized in this development phase. Do not create or activate paid infrastructure.

At publication readiness, measure actual source-audio volume, published storage growth, average bitrate/duration, listening minutes, download-to-stream ratio, geographic traffic, backup copies and retention. Compare current provider pricing and network performance using those measurements, then obtain explicit owner approval before creating or paying for infrastructure.

Backup frequency, restore owner, RPO/RTO, monitoring, alerting and permanent-deletion rules also remain publication-stage operational decisions. The current local publishing workflow is not a cloud backup or multi-user authorization system.

## Local media storage privacy

Downloaded media remains in app-private storage through `PrivateDownloadStore`; do not move it to public Downloads or Music as part of hosting integration.

| Location | Visibility |
|---|---|
| `context.filesDir/auralis_private/` | App-private; not normally visible in file managers |
| Public Downloads / Music | User-visible; not the app's private download store |

Optional at-rest encryption is a separate product/security decision and is not implied by selecting a hosting provider.

## References

- [Catalog API v1 and infrastructure decision](CATALOG-API-DECISION.md)
- [Hosted Catalog decision preparation](HOSTED-CATALOG-DECISION-PREP.md) — measurement template, backup/RPO/RTO worksheet and production-origin validation checklist (NOT RUN); no provider selected
- [Local publishing workflow](PUBLISHING-WORKFLOW.md)
- [Architecture](ARCHITECTURE.md)
- [MVP test plan](MVP-TEST-PLAN.md)
