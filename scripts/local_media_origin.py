#!/usr/bin/env python3
"""Loopback-only HTTP media origin for Auralis Range, Resume and seek testing."""
from __future__ import annotations

import argparse
import hashlib
import json
import mimetypes
import threading
import time
from email.utils import formatdate, parsedate_to_datetime
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import re
from urllib.parse import unquote, urlsplit

DEFAULT_DIRECTORY = Path(".local-media-origin")
RANGE_PATTERN = re.compile(r"^bytes=(\d*)-(\d*)$")


class LocalMediaOriginServer(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True

    def __init__(self, address, directory, throttle_bytes_per_second=0, interrupt_first_response_after_bytes=0):
        self.root = Path(directory).resolve()
        self.throttle_bytes_per_second = max(0, throttle_bytes_per_second)
        self.interrupt_first_response_after_bytes = max(0, interrupt_first_response_after_bytes)
        self.request_counts = {}
        self.request_counts_lock = threading.Lock()
        self.request_log = []
        super().__init__(address, RangeRequestHandler)


class RangeRequestHandler(BaseHTTPRequestHandler):
    server: LocalMediaOriginServer
    protocol_version = "HTTP/1.1"
    server_version = "AuralisLocalMediaOrigin/1.0"

    def do_GET(self):
        self._serve(True)

    def do_HEAD(self):
        self._serve(False)

    def _serve(self, send_body):
        relative = unquote(urlsplit(self.path).path).lstrip("/")
        if not relative:
            self.send_error(404, "Not found")
            return
        try:
            target = (self.server.root / relative).resolve(strict=True)
            target.relative_to(self.server.root)
        except (OSError, ValueError):
            self.send_error(404, "Not found")
            return
        if not target.is_file():
            self.send_error(404, "Not found")
            return

        stat = target.stat()
        digest = hashlib.sha256()
        with target.open("rb") as source:
            for chunk in iter(lambda: source.read(1024 * 1024), b""):
                digest.update(chunk)
        etag = '"' + digest.hexdigest() + '"'
        modified = formatdate(stat.st_mtime, usegmt=True)
        content_type = mimetypes.guess_type(target.name)[0] or "application/octet-stream"
        count = self._increment(relative)

        size = stat.st_size
        start, end, status = 0, max(0, size - 1), 200
        range_header = self.headers.get("Range")
        if send_body and range_header and self._if_range_matches(self.headers.get("If-Range"), etag, stat.st_mtime):
            parsed = self._parse_range(range_header, size)
            if parsed is None:
                self._send_416(size, etag, modified)
                return
            start, end = parsed
            status = 206

        with self.server.request_counts_lock:
            self.server.request_log.append({
                "method": "GET" if send_body else "HEAD",
                "path": relative,
                "range": range_header,
                "if_range": self.headers.get("If-Range"),
                "status": status,
            })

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

        interrupt = self.server.interrupt_first_response_after_bytes
        should_interrupt = status == 200 and count == 1 and interrupt > 0
        bytes_to_send = min(length, interrupt) if should_interrupt else length
        sent = 0
        try:
            with target.open("rb") as media:
                media.seek(start)
                while sent < bytes_to_send:
                    chunk = media.read(min(64 * 1024, bytes_to_send - sent))
                    if not chunk:
                        break
                    self.wfile.write(chunk)
                    self.wfile.flush()
                    sent += len(chunk)
                    rate = self.server.throttle_bytes_per_second
                    if rate:
                        time.sleep(len(chunk) / rate)
        except (BrokenPipeError, ConnectionResetError, OSError):
            return
        # If interrupted, returning before Content-Length bytes intentionally
        # simulates a dropped connection. A retry can send Range + If-Range.

    def _increment(self, path):
        with self.server.request_counts_lock:
            count = self.server.request_counts.get(path, 0) + 1
            self.server.request_counts[path] = count
            return count

    @staticmethod
    def _if_range_matches(value, etag, modified_epoch):
        if not value:
            return True
        if value == etag:
            return True
        if value.startswith("W/"):
            return False
        try:
            return parsedate_to_datetime(value).timestamp() >= int(modified_epoch)
        except (TypeError, ValueError, OverflowError):
            return False

    @staticmethod
    def _parse_range(value, size):
        if size <= 0 or "," in value:
            return None
        match = RANGE_PATTERN.fullmatch(value.strip())
        if not match:
            return None
        first, last = match.groups()
        if not first and not last:
            return None
        try:
            if not first:
                suffix = int(last)
                return (max(0, size - suffix), size - 1) if suffix > 0 else None
            start = int(first)
            end = int(last) if last else size - 1
        except ValueError:
            return None
        if start >= size or end < start:
            return None
        return start, min(end, size - 1)

    def _send_416(self, size, etag, modified):
        self.send_response(416, "Range Not Satisfiable")
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Range", f"bytes */{size}")
        self.send_header("Content-Length", "0")
        self.send_header("ETag", etag)
        self.send_header("Last-Modified", modified)
        self.send_header("Connection", "close")
        self.end_headers()
        self.close_connection = True

    def log_message(self, format_string, *args):
        print(f"[media-origin] {self.address_string()} {format_string % args}", flush=True)


def generate_silent_mp3(frame_count=768):
    """Create a deterministic ~20-second MPEG-1 Layer III silent stream."""
    if frame_count < 100:
        raise ValueError("frame_count must be at least 100")
    # MPEG-1 Layer III, 128 kbps, 44.1 kHz, stereo: 4-byte header,
    # 32-byte side information and 381-byte main-data area per frame.
    frame = bytes.fromhex("fffb9064") + bytes(32) + bytes(381)
    return frame * frame_count


def generate_sample(directory, base_url):
    directory = Path(directory)
    media_dir = directory / "media"
    podcast_dir = directory / "podcasts"
    media_dir.mkdir(parents=True, exist_ok=True)
    podcast_dir.mkdir(parents=True, exist_ok=True)
    media_path = media_dir / "range-resume-test.mp3"
    if not media_path.exists():
        media_path.write_bytes(generate_silent_mp3())
    payload = media_path.read_bytes()
    origin = base_url.rstrip("/")
    podcast_id = "range-resume-test"
    podcast = {
        "id": podcast_id,
        "title": "Auralis HTTP Range Test",
        "description": "Synthetic 20-second silent MP3 for local streaming, seeking and resume tests.",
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
            "title": "MP3 Range and Resume Test",
            "description": "Synthetic silent test media. Not production content.",
            "publishedAt": "2026-12-05T00:00:00Z",
            "durationMs": 20016,
            "isAiGenerated": True,
            "media": {
                "url": f"{origin}/media/{media_path.name}",
                "mimeType": "audio/mpeg",
                "sizeBytes": len(payload),
                "sha256": hashlib.sha256(payload).hexdigest(),
            },
        }],
    }
    (podcast_dir / f"{podcast_id}.json").write_text(
        json.dumps(detail, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    index = {
        "schemaVersion": 1,
        "sourceId": "catalog:auralis",
        "catalogRevision": 1,
        "generatedAt": "2026-12-05T00:00:00Z",
        "podcasts": [{**podcast, "detailUrl": f"{origin}/podcasts/{podcast_id}.json"}],
    }
    (directory / "catalog.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    return media_path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--directory", type=Path, default=DEFAULT_DIRECTORY)
    parser.add_argument("--host", default="127.0.0.1", help="Loopback only by default; use 0.0.0.0 only on a trusted LAN.")
    parser.add_argument("--port", type=int, default=8766)
    parser.add_argument("--generate-sample", action="store_true")
    parser.add_argument("--throttle-bytes-per-second", type=int, default=0)
    parser.add_argument("--interrupt-first-response-after-bytes", type=int, default=0)
    args = parser.parse_args()
    if not 1 <= args.port <= 65535:
        parser.error("--port must be between 1 and 65535")
    if args.throttle_bytes_per_second < 0 or args.interrupt_first_response_after_bytes < 0:
        parser.error("throttle and interrupt byte counts cannot be negative")

    args.directory.mkdir(parents=True, exist_ok=True)
    base_url = f"http://127.0.0.1:{args.port}"
    if args.generate_sample:
        media = generate_sample(args.directory, base_url)
        print(f"Generated synthetic media: {media}")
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
