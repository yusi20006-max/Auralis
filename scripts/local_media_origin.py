#!/usr/bin/env python3
"""Loopback-only HTTP media origin for Auralis Range, Resume and seek testing.

Uses only the Python standard library. It never contacts an external service.
"""
from __future__ import annotations

import argparse
import hashlib
import mimetypes
import re
import shutil
import threading
import time
from email.utils import formatdate, parsedate_to_datetime
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import unquote, urlsplit

ROOT = Path(__file__).resolve().parents[1]
DEFAULT_DIRECTORY = Path(".local-media-origin")
FIXTURE = ROOT / "scripts" / "fixtures" / "range-resume-test.mp3"
RANGE_PATTERN = re.compile(r"^bytes=(\\d*)-(\\d*)$")


class LocalMediaOriginServer(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True

    def __init__(
        self,
        address: tuple[str, int],
        directory: Path,
        throttle_bytes_per_second: int = 0,
        interrupt_first_response_after_bytes: int = 0,
    ) -> None:
        self.root = directory.resolve()
        self.throttle_bytes_per_second = max(0, throttle_bytes_per_second)
        self.interrupt_first_response_after_bytes = max(0, interrupt_first_response_after_bytes)
        self.request_counts: dict[str, int] = {}
        self.request_counts_lock = threading.Lock()
        super().__init__(address, RangeRequestHandler)


class RangeRequestHandler(BaseHTTPRequestHandler):
    server: LocalMediaOriginServer
    protocol_version = "HTTP/1.1"
    server_version = "AuralisLocalMediaOrigin/1.0"

    def do_GET(self) -> None:
        self._serve(send_body=True)

    def do_HEAD(self) -> None:
        # HEAD describes the complete representation; Range is defined for GET.
        self._serve(send_body=False)

    def _serve(self, send_body: bool) -> None:
        raw_path = unquote(urlsplit(self.path).path)
        relative = raw_path.lstrip("/")
        if not relative:
            self.send_error(404, "Not found")
            return

        try:
            candidate = (self.server.root / relative).resolve(strict=True)
            candidate.relative_to(self.server.root)
        except (OSError, ValueError):
            self.send_error(404, "Not found")
            return
        if not candidate.is_file():
            self.send_error(404, "Not found")
            return

        size = candidate.stat().st_size
        etag = '"' + hashlib.sha256(candidate.read_bytes()).hexdigest() + '"'
        modified = formatdate(candidate.stat().st_mtime, usegmt=True)
        content_type = mimetypes.guess_type(candidate.name)[0] or "application/octet-stream"
        count = self._increment_request_count(relative)

        start, end = 0, max(0, size - 1)
        status = 200
        range_header = self.headers.get("Range")
        if send_body and range_header:
            if self._if_range_matches(self.headers.get("If-Range"), etag, candidate.stat().st_mtime):
                parsed = self._parse_range(range_header, size)
                if parsed is None:
                    self._range_not_satisfiable(size, etag, modified)
                    return
                start, end = parsed
                status = 206

        length = max(0, end - start + 1) if size else 0
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("ETag", etag)
        self.send_header("Last-Modified", modified)
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(length))
        if status == 206:
            self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
        self.send_header("Connection", "close")
        self.end_headers()
        self.close_connection = True

        if not send_body or length == 0:
            return

        interrupt_after = self.server.interrupt_first_response_after_bytes
        should_interrupt = status == 200 and count == 1 and interrupt_after > 0
        bytes_to_send = min(length, interrupt_after) if should_interrupt else length
        sent = 0
        try:
            with candidate.open("rb") as media:
                media.seek(start)
                while sent < bytes_to_send:
                    chunk_size = min(64 * 1024, bytes_to_send - sent)
                    chunk = media.read(chunk_size)
                    if not chunk:
                        break
                    self.wfile.write(chunk)
                    self.wfile.flush()
                    sent += len(chunk)
                    rate = self.server.throttle_bytes_per_second
                    if rate > 0:
                        time.sleep(len(chunk) / rate)
        except (BrokenPipeError, ConnectionResetError, OSError):
            return
        # Returning with fewer bytes than Content-Length intentionally simulates
        # a dropped origin connection. The next GET can resume with Range/If-Range.

    def _increment_request_count(self, relative: str) -> int:
        with self.server.request_counts_lock:
            count = self.server.request_counts.get(relative, 0) + 1
            self.server.request_counts[relative] = count
            return count

    @staticmethod
    def _if_range_matches(value: str | None, etag: str, modified_epoch: float) -> bool:
        if not value:
            return True
        if value == etag:
            return True
        if value.startswith("W/"):
            return False
        try:
            date = parsedate_to_datetime(value)
            return date.timestamp() >= int(modified_epoch)
        except (TypeError, ValueError, OverflowError):
            return False

    @staticmethod
    def _parse_range(value: str, size: int) -> tuple[int, int] | None:
        if size <= 0 or "," in value:
            return None
        match = RANGE_PATTERN.fullmatch(value.strip())
        if not match:
            return None
        first, last = match.groups()
        if not first and not last:
            return None
        if not first:
            suffix = int(last)
            if suffix <= 0:
                return None
            return max(0, size - suffix), size - 1
        start = int(first)
        end = int(last) if last else size - 1
        if start >= size or end < start:
            return None
        return start, min(end, size - 1)

    def _range_not_satisfiable(self, size: int, etag: str, modified: str) -> None:
        self.send_response(416, "Range Not Satisfiable")
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Range", f"bytes */{size}")
        self.send_header("Content-Length", "0")
        self.send_header("ETag", etag)
        self.send_header("Last-Modified", modified)
        self.send_header("Connection", "close")
        self.end_headers()
        self.close_connection = True

    def log_message(self, format_string: str, *args: object) -> None:
        print(f"[media-origin] {self.address_string()} {format_string % args}", flush=True)


def generate_sample(directory: Path, base_url: str) -> Path:
    directory.mkdir(parents=True, exist_ok=True)
    media_dir = directory / "media"
    podcast_dir = directory / "podcasts"
    media_dir.mkdir(exist_ok=True)
    podcast_dir.mkdir(exist_ok=True)
    if not FIXTURE.is_file():
        raise FileNotFoundError(f"Missing synthetic test fixture: {FIXTURE}")
    media_path = media_dir / FIXTURE.name
    shutil.copyfile(FIXTURE, media_path)
    payload = media_path.read_bytes()
    digest = hashlib.sha256(payload).hexdigest()
    origin = base_url.rstrip("/")
    podcast_id = "range-resume-test"
    podcast = {
        "id": podcast_id,
        "title": "Auralis HTTP Range Test",
        "description": "Synthetic 20-second tone for local streaming, seeking and resume tests.",
        "artworkUrl": None,
        "isAiGenerated": True,
        "episodeCount": 1,
        "category": "تست فنی",
    }
    detail = {
        "schemaVersion": 1,
        "sourceId": "catalog:auralis",
        "catalogRevision": 1,
        "generatedAt": "2026-12-05T00:00:00Z",
        "podcast": podcast,
        "episodes": [{
            "id": "range-resume-episode",
            "podcastId": podcast_id,
            "title": "440 Hz Range and Resume Test",
            "description": "Synthetic test tone. Not production content.",
            "publishedAt": "2026-12-05T00:00:00Z",
            "durationMs": 20036,
            "isAiGenerated": True,
            "media": {
                "url": f"{origin}/media/{media_path.name}",
                "mimeType": "audio/mpeg",
                "sizeBytes": len(payload),
                "sha256": digest,
            },
        }],
    }
    import json
    (podcast_dir / f"{podcast_id}.json").write_text(
        json.dumps(detail, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    index = {
        "schemaVersion": 1,
        "sourceId": "catalog:auralis",
        "catalogRevision": 1,
        "generatedAt": "2026-12-05T00:00:00Z",
        "podcasts": [{
            **podcast,
            "detailUrl": f"{origin}/podcasts/{podcast_id}.json",
        }],
    }
    (directory / "catalog.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    return media_path


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--directory", type=Path, default=DEFAULT_DIRECTORY)
    parser.add_argument("--host", default="127.0.0.1", help="Default is loopback only; use 0.0.0.0 only on a trusted LAN.")
    parser.add_argument("--port", type=int, default=8766)
    parser.add_argument("--generate-sample", action="store_true", help="Create a local Catalog v1 and synthetic MP3 sample.")
    parser.add_argument("--throttle-bytes-per-second", type=int, default=0, help="Optional response throttle for weak-network tests.")
    parser.add_argument("--interrupt-first-response-after-bytes", type=int, default=0, help="Drop the first full GET after N bytes to exercise Range resume.")
    args = parser.parse_args()
    if not 0 <= args.port <= 65535:
        parser.error("--port must be between 0 and 65535")
    if args.throttle_bytes_per_second < 0 or args.interrupt_first_response_after_bytes < 0:
        parser.error("throttle and interrupt byte counts cannot be negative")

    args.directory.mkdir(parents=True, exist_ok=True)
    base_url = f"http://127.0.0.1:{args.port if args.port else 8766}"
    if args.generate_sample:
        media = generate_sample(args.directory, base_url)
        print(f"Generated sample media: {media}")
        print(f"Catalog index: {args.directory / 'catalog.json'}")
        print(f"Podcast detail: {args.directory / 'podcasts/range-resume-test.json'}")

    server = LocalMediaOriginServer(
        (args.host, args.port),
        args.directory,
        args.throttle_bytes_per_second,
        args.interrupt_first_response_after_bytes,
    )
    host, port = server.server_address[:2]
    print(f"Auralis local media origin: http://{host}:{port}/")
    print("No external requests are made. Press Ctrl+C to stop.")
    if host not in {"127.0.0.1", "::1", "localhost"}:
        print("WARNING: server is reachable from the network. Use only a trusted private LAN.")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nStopping local media origin.")
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
