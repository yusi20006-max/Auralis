# Local Media Origin — Range, Resume and Streaming Seek

This test origin is a local-only development tool for Issue #15. It uses Python's standard library, serves files from one directory, and makes no outbound network requests. It does not create hosting, DNS, storage buckets, credentials or paid resources.

## Generate the local Catalog and media fixture

Run from the Auralis repository root:

```sh
python3 scripts/local_media_origin.py --directory .local-media-origin --generate-sample
```

The command creates:
- `.local-media-origin/catalog.json`
- `.local-media-origin/podcasts/range-resume-test.json`
- `.local-media-origin/media/range-resume-test.mp3`

The MP3 is a synthetic 20-second 440 Hz test tone. It is not production content.

## Start the origin

Default binding is loopback only:

```sh
python3 scripts/local_media_origin.py --directory .local-media-origin --host 127.0.0.1 --port 8766
```

Useful test modes:

```sh
# Slow origin for buffering and streaming-seek observations
python3 scripts/local_media_origin.py --directory .local-media-origin --host 127.0.0.1 --port 8766 --throttle-bytes-per-second 16384

# Interrupt the first full GET after 32 KiB; the next request can resume with Range/If-Range
python3 scripts/local_media_origin.py --directory .local-media-origin --host 127.0.0.1 --port 8766 --interrupt-first-response-after-bytes 32768
```

The server prints every request. For a successful resume, expect a second request containing `Range: bytes=<offset>-` and the same strong `If-Range` ETag, followed by a `206` response. A mismatched If-Range returns a complete `200`; an unsatisfiable range returns `416` with `Content-Range: bytes */<size>`.

Do not bind to `0.0.0.0` on public or untrusted networks. If LAN binding is necessary, use a trusted private network and stop the server after testing.

## Run server protocol tests

The Android CI workflow already discovers all `scripts/tests/test_*.py` tests:

```sh
python3 -m unittest discover -s scripts/tests -p 'test_*.py' -v
```

The tests cover full GET, HEAD, open/closed/suffix ranges, exact Content-Range and Content-Length, strong ETag, If-Range match/mismatch, 416, malformed/multiple ranges, traversal rejection and a deliberately interrupted transfer followed by a valid resume.

## Build a debug APK against the local Catalog

The test endpoint override is debug-build-only and accepts loopback HTTP only. Release builds keep the normal HTTPS Catalog URL.

```sh
gradle --no-daemon -PauralisCatalogUrl=http://127.0.0.1:8766/catalog.json :app:assembleDebug
```

Install the generated debug APK, open Explore/Catalog, refresh, open **Auralis HTTP Range Test**, and play the synthetic tone. Use Now Playing to seek to several positions while the origin is running in throttled mode. Watch the origin log for Range requests. This validates Media3 streaming behavior on the actual device; CI cannot substitute for this check.

For download resume, restart the origin with `--interrupt-first-response-after-bytes 32768`, start the episode download, allow the first transfer to fail, then retry. Confirm the server log shows a Range/If-Range request and the app completes the download. Finally enable airplane mode and play the downloaded copy.

## Android cleartext boundary

The debug manifest uses a network security configuration that permits cleartext only for `127.0.0.1` and `localhost`. The main/release configuration keeps cleartext disabled. The Catalog parser likewise permits HTTP media URLs only for loopback hosts; production resources must remain HTTPS.

## Device evidence

Record device model, Android version, Auralis version, APK SHA-256, origin command, request log, steps and outcome. Mark streaming seek, download resume, background behavior and airplane-mode playback separately. Never report a physical-device PASS based only on Python or Robolectric tests.
