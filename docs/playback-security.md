# Playback session security (v0.2.2)

This note records the threat model and the enforced boundary for the Media3
`PlaybackService` (Issue #115). It applies to the app's own playback controller,
the media notification, lock screen controls and future Android Auto integration.

## Threat model

- **Untrusted controller command injection.** A third-party app that obtains the session token
  must not be able to play, pause, seek, replace the queue or inject a `MediaItem`.
- **Arbitrary URI injection.** A controller must not be able to point the player at a URL, file or
  content provider that the app does not own or resolve itself.
- **Media ID confusion.** Raw Room IDs, empty IDs, unknown prefixes and forged IDs must never be
  treated as playable episodes.
- **Notification regression.** Hardening must not break the system media notification, lock screen,
  Bluetooth/media buttons or normal in-app playback.

Media3 only distributes the session token to trusted callers (System UI, notification, Bluetooth
and Android Auto). The app still fails closed at the session boundary instead of relying on that
single guarantee.

## Enforced policy

Implemented in `PlaybackAccessPolicy`:

1. **Connection allowlist.** `MediaSession.Callback.onConnect` accepts:
   - the app's own package;
   - system-trusted controllers (`ControllerInfo.isTrusted()`);
   - the Media3 media-notification controller.
   Everything else is rejected with `ConnectionResult.reject()`. No package names are guessed.
2. **Canonical media IDs.** The only playable media ID is `episode:<Room episode id>`. The app's UI,
   browse tree and service all encode/decode through `PlaybackAccessPolicy`. Raw and unknown IDs
   resolve to nothing.
3. **App-owned URIs.** Playback URIs are rebuilt from the Room episode row. A URI explicitly
   supplied by the app's own controller is kept only for `content`, `file`, `http` or `https`
   schemes; external controllers never get to supply a URI. Unknown schemes are rejected.
4. **Search and resumption.** Voice search and playback resumption resolve only known episode rows
   with an allowed URI; malformed rows return an empty result instead of a broken player state.

## Verification

- `PlaybackAccessPolicyTest` covers allowed/rejected controllers and canonical ID round-trips;
  `PlaybackAccessPolicyUriTest` covers accepted/rejected URI schemes.
- `MediaSession.Callback.onConnect` is exercised through the policy; the production wiring uses the
  Media3 1.8.0 `ControllerInfo` flags directly.
- Notification and normal playback remain covered by the existing service/UI tests and by the
  accepted app/system/notification controller paths above.
- Android Auto remains deferred and is not claimed as validated by this change.
