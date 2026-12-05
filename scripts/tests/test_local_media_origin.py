from __future__ import annotations

import hashlib
import http.client
import tempfile
import threading
import unittest
from pathlib import Path

from http.server import ThreadingHTTPServer

ROOT = Path(__file__).resolve().parents[2]
import sys
sys.path.insert(0, str(ROOT / "scripts"))
from local_media_origin import LocalMediaOriginServer


class LocalMediaOriginTests(unittest.TestCase):
    def setUp(self) -> None:
        self.temporary = tempfile.TemporaryDirectory()
        self.root = Path(self.temporary.name)
        self.payload = bytes((index * 37) % 256 for index in range(4096))
        (self.root / "episode.mp3").write_bytes(self.payload)
        self.server = LocalMediaOriginServer(("127.0.0.1", 0), self.root)
        self.worker = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.worker.start()
        self.host, self.port = self.server.server_address[:2]

    def tearDown(self) -> None:
        self.server.shutdown()
        self.server.server_close()
        self.worker.join(timeout=2)
        self.temporary.cleanup()

    def request(self, method: str = "GET", headers: dict[str, str] | None = None):
        connection = http.client.HTTPConnection(self.host, self.port, timeout=3)
        connection.request(method, "/episode.mp3", headers=headers or {})
        response = connection.getresponse()
        body = response.read()
        result = response.status, dict(response.getheaders()), body
        connection.close()
        return result

    def test_full_get_exposes_strong_etag_and_range_support(self) -> None:
        status, headers, body = self.request()
        self.assertEqual(200, status)
        self.assertEqual(self.payload, body)
        self.assertEqual("bytes", headers["Accept-Ranges"])
        self.assertEqual(f'"{hashlib.sha256(self.payload).hexdigest()}"', headers["ETag"])
        self.assertEqual(str(len(self.payload)), headers["Content-Length"])
        self.assertEqual("audio/mpeg", headers["Content-Type"])

    def test_head_returns_complete_representation_metadata_without_body(self) -> None:
        status, headers, body = self.request("HEAD", {"Range": "bytes=10-19"})
        self.assertEqual(200, status)
        self.assertEqual(b"", body)
        self.assertEqual(str(len(self.payload)), headers["Content-Length"])
        self.assertNotIn("Content-Range", headers)

    def test_open_ended_range_returns_exact_206_slice(self) -> None:
        status, headers, body = self.request(headers={"Range": "bytes=128-"})
        self.assertEqual(206, status)
        self.assertEqual("bytes 128-4095/4096", headers["Content-Range"])
        self.assertEqual(str(len(self.payload) - 128), headers["Content-Length"])
        self.assertEqual(self.payload[128:], body)

    def test_closed_and_suffix_ranges_are_supported(self) -> None:
        status, headers, body = self.request(headers={"Range": "bytes=10-19"})
        self.assertEqual(206, status)
        self.assertEqual("bytes 10-19/4096", headers["Content-Range"])
        self.assertEqual(self.payload[10:20], body)

        status, headers, body = self.request(headers={"Range": "bytes=-32"})
        self.assertEqual(206, status)
        self.assertEqual("bytes 4064-4095/4096", headers["Content-Range"])
        self.assertEqual(self.payload[-32:], body)

    def test_if_range_matching_strong_etag_allows_resume(self) -> None:
        etag = f'"{hashlib.sha256(self.payload).hexdigest()}"'
        status, headers, body = self.request(headers={"Range": "bytes=100-199", "If-Range": etag})
        self.assertEqual(206, status)
        self.assertEqual("bytes 100-199/4096", headers["Content-Range"])
        self.assertEqual(self.payload[100:200], body)

    def test_if_range_mismatch_falls_back_to_full_200(self) -> None:
        status, headers, body = self.request(headers={"Range": "bytes=100-", "If-Range": '"stale-version"'})
        self.assertEqual(200, status)
        self.assertNotIn("Content-Range", headers)
        self.assertEqual(self.payload, body)

    def test_unsatisfiable_and_multiple_ranges_return_416(self) -> None:
        for value in ("bytes=4096-", "bytes=0-1,4-5", "bytes=abc-def", "bytes=-0"):
            with self.subTest(range=value):
                status, headers, body = self.request(headers={"Range": value})
                self.assertEqual(416, status)
                self.assertEqual("bytes */4096", headers["Content-Range"])
                self.assertEqual(b"", body)

    def test_missing_file_and_path_traversal_are_not_served(self) -> None:
        connection = http.client.HTTPConnection(self.host, self.port, timeout=3)
        for path in ("/missing.mp3", "/%2e%2e/secret.txt"):
            with self.subTest(path=path):
                connection.request("GET", path)
                response = connection.getresponse()
                response.read()
                self.assertEqual(404, response.status)
        connection.close()

    def test_first_response_can_be_interrupted_to_exercise_resume(self) -> None:
        self.server.interrupt_first_response_after_bytes = 512
        connection = http.client.HTTPConnection(self.host, self.port, timeout=3)
        connection.request("GET", "/episode.mp3")
        first = connection.getresponse()
        first_etag = first.getheader("ETag")
        partial = first.read()
        self.assertEqual(200, first.status)
        self.assertEqual(512, len(partial))
        connection.close()

        connection = http.client.HTTPConnection(self.host, self.port, timeout=3)
        connection.request("GET", "/episode.mp3", headers={
            "Range": f"bytes={len(partial)}-",
            "If-Range": first_etag,
        })
        resumed = connection.getresponse()
        suffix = resumed.read()
        self.assertEqual(206, resumed.status)
        self.assertEqual(f"bytes=512-" if len(partial) == 512 else f"bytes={len(partial)}-", f"bytes={len(partial)}-")
        self.assertEqual(self.payload, partial + suffix)
        connection.close()


if __name__ == "__main__":
    unittest.main()
