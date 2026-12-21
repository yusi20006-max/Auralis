# Auralis Catalog API v2

Status: client contract implemented and integrated into `main` as of 2026-12-11. Follow-up correctness and UI coverage fixes are tracked in the Issue #85 review branch until merged. This document does not select or deploy a hosting provider.

## Purpose

Catalog API v2 adds stable, first-class topic categories and many-to-many collection relationships while retaining the existing Podcast/Collection and Episode identities.

- The product UI calls a `CatalogPodcast` a **مجموعه**.
- A collection may reference multiple categories through stable `categoryIds`.
- Category IDs are publisher-assigned identifiers. Clients must not derive them from display titles.
- Episode IDs and the source-aware remote identity `(sourceId, remoteId)` remain unchanged.
- Browsing categories or collections creates no Room row and no Library membership.

## Compatibility

| Input document | Parser | Category behavior |
|---|---|---|
| Legacy unversioned JSON | Legacy parser | Existing single `category` string is retained. The client exposes a display-only legacy category adapter and reports `schemaVersion = 0`. Optional flat integrity fields must be complete and valid when present. |
| API v1 (`schemaVersion: 1`) | `CatalogApiV1Parser` | Existing single `category` field remains unchanged. |
| API v2 (`schemaVersion: 2`) | `CatalogApiV2Parser` | Explicit `categories[]` and stable `categoryIds[]` are required. |

The v1 parser and its field semantics are not changed by v2. An unsupported or malformed versioned document fails closed and cannot replace last-known-good data.

## Shared envelope

Both v2 index and detail resources include:

- `schemaVersion`: integer, exactly `2`.
- `sourceId`: exactly `catalog:auralis`.
- `catalogRevision`: non-negative integer, monotonic within a source.
- `generatedAt`: RFC 3339 timestamp.

Index and detail resources must have the same `catalogRevision`. The client rejects revision rollback and mismatched detail revisions.

## Index resource

The index contains the category directory and lightweight collection metadata. It does not contain episode media objects.

```json
{
  "schemaVersion": 2,
  "sourceId": "catalog:auralis",
  "catalogRevision": 7,
  "generatedAt": "2026-12-11T00:00:00Z",
  "categories": [
    {
      "id": "literature",
      "title": "ادبیات و داستان",
      "description": "رمان، داستان و ادبیات کلاسیک",
      "artworkUrl": null,
      "sortOrder": 10
    },
    {
      "id": "history",
      "title": "تاریخی",
      "description": "تاریخ ایران و جهان",
      "artworkUrl": null,
      "sortOrder": 20
    }
  ],
  "podcasts": [
    {
      "id": "shahnameh",
      "title": "شاهنامه فردوسی",
      "description": "روایت صوتی شاهنامه",
      "artworkUrl": null,
      "categoryIds": ["literature", "history"],
      "episodeCount": 2,
      "sortOrder": 10,
      "detailUrl": "https://catalog.example.invalid/podcasts/shahnameh.json"
    }
  ]
}
```

Rules:
- Category `id` and `title` are required and non-empty; IDs must be unique.
- Podcast `id`, `title`, `categoryIds` and HTTPS `detailUrl` are required.
- Every category ID referenced by a podcast must exist in the index.
- `categoryIds` must be non-empty and unique for each collection.
- `episodeCount` is a convenience count; when positive it must match the detail response. Zero means the count is not declared.
- `sortOrder` is optional and defaults to source-array order.
- Artwork and description are optional. Invalid optional artwork is treated as absent.
- The example host is reserved and is not a real service.

## Collection detail resource

Each collection has a separate detail resource. The `podcast` object repeats its stable identity and category relationships; `episodes` contains independently playable/downloadable items.

```json
{
  "schemaVersion": 2,
  "sourceId": "catalog:auralis",
  "catalogRevision": 7,
  "generatedAt": "2026-12-11T00:00:00Z",
  "podcast": {
    "id": "shahnameh",
    "title": "شاهنامه فردوسی",
    "description": "روایت صوتی شاهنامه",
    "artworkUrl": null,
    "categoryIds": ["literature", "history"],
    "episodeCount": 2
  },
  "episodes": [
    {
      "id": "shahnameh-001",
      "podcastId": "shahnameh",
      "title": "آغاز داستان",
      "description": "قسمت نخست",
      "episodeNumber": 1,
      "sortOrder": 10,
      "publishedAt": "2026-12-11T00:00:00Z",
      "durationMs": 1500000,
      "media": {
        "url": "https://media.example.invalid/audio/shahnameh-001.mp3",
        "mimeType": "audio/mpeg",
        "sizeBytes": 123456,
        "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
      }
    }
  ]
}
```

Rules:
- The detail `podcast.id` must match the requested collection.
- Detail `categoryIds` must match the index relationship.
- Episode `id` values must be unique within the Catalog source; `podcastId` must match the parent collection.
- `publishedAt` is RFC 3339; `durationMs` and `media.sizeBytes` must be positive.
- `media.url` must be HTTPS, or loopback HTTP for local tests only.
- Supported MIME types are `audio/mpeg`, `audio/mp4`, `audio/aac`, and `audio/ogg`.
- `media.sha256` is 64 lowercase hexadecimal characters.
- `episodeNumber` is optional. `sortOrder` defaults to the episode's source-array position.
- Optional editorial fields are `summary` (publisher-reviewed short summary), `sourceName` (human-readable publisher/source label), and `language` (BCP-47 language tag). They are independent of the long `description`; absent fields remain null for older catalogs.
- The client orders episodes by `sortOrder`, then `episodeNumber` where present.

## Client behavior and offline boundary

- Category and collection lists are in-memory Catalog metadata, not Room entities.
- Play does not create Library membership. Add to Library remains an explicit action.
- Download queue state comes from the existing Download Manager.
- Removing Library membership does not delete a downloaded file.
- A failed refresh retains last-known-good Catalog content. Local imports, Library, downloads and offline playback remain independent of Catalog network availability.
- No credentials, admin tokens or publishing secrets are present in the Android app.
- This contract does not authorize hosting, production deployment, paid services or a management UI.
