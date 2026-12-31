# Hosted Catalog — decision preparation (Issue #14, post-0.5.0)

Status: **decision preparation only.** No provider, account, bucket,
database, domain, paid plan or deployment is selected or authorized by this
document. Provider choice and any spending require separate owner approval
at the publication stage. The current Catalog remains the static JSON index
served from this repository; local/offline playback never depends on it.

## Measurement template (fill at decision time)

Record the same fields for every candidate so options stay comparable.
Leave unknown values blank rather than estimating silently.

| Field | Candidate A | Candidate B | Candidate C |
|---|---|---|---|
| Provider / service | | | |
| Region(s) | | | |
| Static index + detail JSON hosting | | | |
| Media file hosting + Range/If-Range support | | | |
| HTTPS + custom domain support | | | |
| ETag / Last-Modified conditional requests | | | |
| Cache invalidation behavior | | | |
| Monthly cost at current catalog size | | | |
| Monthly cost at 10x catalog size / traffic | | | |
| Egress pricing | | | |
| Backup / versioning features | | | |
| Data export / exit path | | | |
| Account ownership + recovery | | | |
| Terms that affect podcast/media content | | | |

## Backup, retention, RPO/RTO worksheet

Decide and record before any production origin exists:

- Source of truth for Catalog JSON and media masters: ______
- Backup copies (count, locations, offline copy): ______
- Retention period for published revisions and deleted content: ______
- RPO (maximum acceptable data loss): ______
- RTO (maximum acceptable restore time): ______
- Restore owner and runbook location: ______
- Restore drill cadence and last drill result: **NOT RUN**
- Rollback rule: monotonic Catalog revision; never republish an older
  revision as new (client rejects non-regressing revisions).

## Production-origin validation checklist — NOT RUN

Run against the exact production origin before the client is pointed at it.
Every item is **NOT RUN** until a production origin exists and is approved.

- [ ] Index/detail JSON served over HTTPS with correct content type
- [ ] ETag/Last-Modified conditional GET returns 304 when unchanged
- [ ] Range request returns 206 with exact Content-Range; If-Range honored
- [ ] Unsatisfiable range returns 416 and client restarts safely
- [ ] Redirects stay same-origin; cross-origin redirect is rejected by client
- [ ] Media byte length and SHA-256 match Catalog metadata
- [ ] Weak-network streaming seek and interrupted download resume verified
- [ ] No secret or credential is embedded in the APK or Catalog JSON
- [ ] Backup restore drill completed within the recorded RTO

## Boundaries that stay in force

- No secret in the APK; Catalog access stays unauthenticated unless a real
  requirement appears.
- Local media import and offline playback must not be blocked or replaced
  by the hosted Catalog.
- Tests must keep running without a public or paid service dependency.
