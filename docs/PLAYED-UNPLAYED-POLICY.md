# Played / Unplayed policy

Auralis stores the user's Played state independently from Library membership, private downloads, and playback position.

- Automatic completion is recorded when playback reaches 90% of a known episode duration.
- A genuine Media3 end-of-item event also records completion, including streams with unknown duration.
- Seeking to or beyond the 90% threshold is treated as completion at the next persisted playback checkpoint. Seeking to the end therefore completes the episode.
- A nullable `manualPlayedOverride` stores an explicit user decision: `true` means Played and `false` means Unplayed. A non-null manual value always takes precedence over automatic completion, including later playback completion events.
- The manual value survives process restart and does not alter playback position, Library membership, or downloaded files.
