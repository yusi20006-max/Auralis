# Auralis Admin and Public Notifications Architecture

**Status:** approved product direction; implementation and production infrastructure are not yet deployed.  
**Decision date:** 2027-01-01  
**Tracking:** [#249 Auralis Admin](https://github.com/yusi20006-max/Auralis/issues/249), [#248 client notifications](https://github.com/yusi20006-max/Auralis/issues/248), [#14 hosted Catalog](https://github.com/yusi20006-max/Auralis/issues/14), [#24 Catalog identity](https://github.com/yusi20006-max/Auralis/issues/24).

## 1. Product decisions

- Auralis Admin is a **separate Android application**, not an admin mode hidden inside the public Auralis player.
- Admin owns content-management workflows and a separate **Public Notifications** area.
- Publishing a podcast to the public Catalog does **not** automatically send a notification.
- The owner creates each notification campaign, chooses its cover, title, body and destination, previews it, and explicitly approves publication.
- The first production notification transport is intended to be real push delivery, so eligible installations can be notified while the player is not open. A local Android notification alone cannot meet that requirement.
- The public Auralis app receives campaigns, displays Android notifications where permission allows, and retains the same campaigns in an in-app notifications inbox.
- Notification campaigns are independent of Catalog publishing. A campaign may refer to a podcast, but its artwork and copy are independently editable.
- No provider, paid service, production backend, domain, bucket or production deployment is authorized by this design document.

## 2. System boundaries

```text
Auralis Admin (separate Android app)
  | authenticated management requests
  v
Management API / backend
  |-- Content ingestion and validation
  |-- Draft/review/publish workflow
  |-- Public notification campaigns
  |-- Admin authentication and authorization
  |-- Audit log
  |-- Installation token registry
  |-- Push provider adapter
  |
  | approved Catalog publication
  v
GitHub repository / GitHub Pages (public read-only Catalog JSON)

ContentCast / other valid media hosts
  |-- audio files remain at their source host
  |-- RSS 2.0 / Atom feeds are ingested and validated
  v
Management API / ingestion pipeline

Management API / push provider
  |-- Push campaign delivery
  v
Auralis Android client
  |-- Android system notification
  |-- In-app notifications inbox
  |-- validated deep link to Catalog collection/content
```

GitHub Pages is a public read-only delivery surface for static Catalog documents. It is not the management API, authentication system, campaign database or push transport.

## 3. Auralis Admin responsibilities

### 3.1 Content and Feed management

- Create and edit collection/podcast and episode metadata.
- Import RSS 2.0 and Atom feeds from any valid, reachable host; ContentCast is one supported source, not an allowlist.
- Reuse the existing feed parsing and URL-safety rules where technically applicable. Do not copy the parser into a second implementation without a documented reason.
- Validate stable publisher-assigned podcast and episode IDs, media metadata, artwork URLs, timestamps and relationships.
- Preview imported content before publishing.
- Publish/unpublish Catalog metadata as a separate owner-approved operation.
- Keep audio files on ContentCast or their other source hosts. The Catalog stores metadata and media URLs, not audio bytes.

The public app's user-managed RSS subscriptions are distinct from Admin ingestion into the public Auralis Catalog. A personal subscription must never silently become public Catalog content.

### 3.2 Public Notifications workspace

Each campaign supports:

- Campaign type: new collection/podcast or general announcement.
- Optional reference to a Catalog collection or destination.
- Independently editable cover image, title and body text.
- Preview of the Android notification and in-app inbox card.
- Draft, review-ready, approved, scheduled (optional future capability), sending, sent, partially failed, cancelled and expired states.
- Explicit owner approval before sending.
- Unique campaign ID and idempotent send operation.
- Send summary and provider result counts; do not claim device delivery from provider acceptance alone.
- Cancel/expire controls and an audit trail.

Suggested first version workflow:

`Draft → Preview → Owner approval → Sending → Sent / Partially failed`

Do not include scheduling in the first implementation unless it is needed for the initial release.

## 4. Campaign data contract

The backend owns the canonical campaign record. Suggested logical fields:

| Field | Purpose |
|---|---|
| `campaignId` | Immutable unique ID used for deduplication |
| `type` | `new_collection` or `announcement` |
| `title` | Short notification title |
| `body` | Short user-facing copy |
| `artworkUrl` | HTTPS cover URL, independently editable |
| `destination` | Validated in-app route / collection reference |
| `status` | Lifecycle state |
| `createdAt`, `approvedAt`, `publishedAt` | Audit timestamps |
| `expiresAt` | Optional campaign expiry |
| `catalogCollectionId` | Optional stable Catalog collection reference |
| `revision` | Monotonic campaign revision |

The Admin preview must use the same rendering constraints as the client. The client treats Push payloads as untrusted and uses the campaign ID to fetch canonical campaign metadata when needed. Keep Push payloads small; do not embed image bytes or audio.

## 5. Client delivery and inbox behavior

- The client registers and refreshes its installation token through an authenticated/abuse-protected installation endpoint. Tokens are installation-scoped, not user identity.
- Token rotation is supported. Invalid/unregistered tokens are removed or disabled after provider feedback.
- The client handles foreground, background and process-killed delivery paths.
- A received campaign is deduplicated by `campaignId`; provider retries must not create repeated inbox entries.
- The in-app inbox synchronizes active campaigns so an installation that was offline or missed a Push can catch up on next successful sync.
- Campaign cancellation and expiry are reflected during inbox synchronization.
- Tapping a notification opens only a validated internal destination. Never trust arbitrary URLs or route parameters from the Push payload.
- Android notification permission denial does not disable the in-app inbox. Report push eligibility separately from inbox availability.
- A notification is not considered delivered to a device merely because the backend accepted a send request.

### Artwork and network use

- Use HTTPS artwork URLs, bounded timeouts and a strict maximum image size.
- Cache campaign artwork by stable URL/revision or content hash.
- Reuse cached artwork; avoid repeated downloads.
- Use a neutral placeholder if artwork is unavailable. Artwork failure must not suppress the title/body notification.
- Never download audio to render a notification.

## 6. Backend and security requirements

- Admin authentication and role authorization are enforced server-side.
- Owner approval is a server-enforced state transition; a client-side button is not an authorization boundary.
- No GitHub token, service credential, signing key or Push provider secret may be embedded in either Android APK.
- GitHub Catalog writes are performed by a backend/publishing worker using a narrowly scoped credential, never directly from the Admin APK.
- Store only the minimum installation data needed for delivery; protect tokens at rest and restrict access.
- Validate and rate-limit all Admin and installation endpoints.
- Audit campaign creation, edits, approval, send attempts, cancellation and operator identity.
- Enforce idempotency on campaign send requests and bounded retry/backoff for transient provider errors.
- Separate provider acceptance, delivery receipts (if available), invalid-token responses and client inbox synchronization in reporting.
- Deep-link destinations and artwork URLs are validated; all inbound payloads are untrusted.

## 7. Push provider selection

Provider selection is deliberately open. Compare candidates against:

- Real delivery reachability and reliability for Auralis users in the target market.
- Android client integration requirements and compatibility with the existing distribution channel.
- Regional network restrictions and practical access from user devices and backend.
- Cost at expected installation and campaign volumes.
- Privacy, token handling, retention and data location.
- Delivery receipts, invalid-token feedback, retry behavior and operational support.
- Ability to replace the provider behind a stable adapter.

Do not assume a provider works in the target market based only on documentation. Test end-to-end on physical devices and relevant networks before selection. No provider account or paid plan is created by this design.

## 8. Catalog and Feed compatibility

- Reuse Catalog API v1/v2 and stable collection/episode identity. Do not introduce a parallel Catalog.
- API v2 uses `artworkUrl` for collection artwork. Legacy fields such as `coverUrl` remain compatibility inputs only where the legacy parser already supports them.
- ContentCast is a valid source host, not the only permitted host.
- RSS 2.0 and Atom ingestion for public Catalog publication is an Admin/backend workflow. It is not the same feature as a user subscribing to a feed in the player.
- Catalog publication and notification publication are independent transactions. A podcast may be public without an announcement; an announcement must reference only content that is already published and available to the client.
- Preserve the offline-first boundary: local Library, downloads and playback must not depend on Management API or Push availability.

## 9. Phased delivery

1. **Contract and threat-model review:** confirm Catalog compatibility, Admin API, campaign lifecycle, installation registration and security boundaries.
2. **Provider feasibility spike:** compare delivery options for the target market; no paid activation before owner approval.
3. **Admin/backend prototype:** secure admin access, draft campaigns, preview, owner approval and test-only delivery.
4. **Public client integration:** token lifecycle, Push handling, inbox synchronization, artwork cache and deep links.
5. **End-to-end validation:** test multiple physical devices, offline/missed Push, permission denial, token rotation, retries, cancellation and deduplication.
6. **Production gate:** present provider, operating cost, privacy and operational plan for explicit owner approval before deployment or public sending.

## 10. Non-goals for the first implementation

- Automatically sending a campaign whenever a podcast or episode is added.
- Building Admin UI inside the public player.
- Shipping any management or provider secret in an APK.
- Hosting audio files in the GitHub Catalog repository.
- Replacing the existing Catalog API or duplicating the Feed parser without evidence.
- Paid infrastructure, production deployment or public Push campaigns before explicit approval.
