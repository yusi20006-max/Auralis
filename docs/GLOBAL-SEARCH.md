# Global Search Contract

## Scope

The global Search destination searches these sources:

1. **Catalog**: podcast metadata from the current Catalog index and episode metadata present in the Catalog repository. Catalog episode results are keyed by the stable Catalog source ID and episode ID.
2. **Library**: playable episodes explicitly retained in the Library, plus local files that remain available on the device.
3. **Downloads**: persisted download-task metadata, including queued, active, paused, interrupted and failed tasks. Completed tasks are included only while the corresponding local download still exists.

RSS feed content is deliberately excluded from this release and remains part of the v0.4.0 RSS search scope. Transcript text and audio contents are not indexed.

## Matching and normalization

- Input is debounced for 300 ms.
- Matching is case-insensitive and searches title, podcast name, and description where those fields are available.
- Arabic keyboard variants are normalized to Persian Yeh and Kaf; Tatweel, common Arabic diacritics, and ZWNJ are normalized before matching.
- Empty or whitespace-only queries return no results and do not issue a database query.
- The existing MediaSession searchForPlayback contract remains unchanged. The in-app search uses a separate Room query so the RSS exclusion and Persian normalization do not alter Android Auto / voice search behavior.

## Result identity and filtering

- Remote episode results are deduplicated by the composite sourceId + remoteId identity. A match found in more than one source is rendered once and shows each matching source label.
- Local-only episodes are keyed by their stable local episode ID.
- A remote episode is eligible from the Library only when it is still a Library member or has a local copy. A removed, non-downloaded remote row is not surfaced.
- RSS source IDs (rss:) are excluded from both Room results and download-task results.
- Completed download-task metadata is hidden when its private media file no longer exists.
- Download metadata without a playable episode or Catalog episode remains visible as a status/source result, but is not offered as a playback action.

## Navigation and actions

- Selecting a Catalog podcast opens its existing Catalog detail screen.
- Selecting a Catalog episode resolves it through the existing LibraryRepository playback path and opens the player.
- Selecting a playable Library/local/downloaded episode opens the player.
- Results identify their source with Persian labels: Catalog, Library/local file, and Downloads.

## States and failure behavior

- The initial state prompts the user to search.
- A query with no matches shows an explicit empty state.
- The clear action resets the query and results.
- Database/search exceptions show a retry-oriented error message; cancellation from a newer query is propagated and does not become a user-visible error.
