from __future__ import annotations

import hashlib
import http.client
import tempfile
import threading
import unittest
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))
from local_media_origin import LocalMediaOriginServer, generate_sample


class LocalMediaOriginTests(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.root = Path(self.temporary.name)
        self.payload = bytes((index * 37) % 256 for index in range(4096))
        (self.root / "episode.mp3").write_bytes(self.payload)
        self.server = LocalMediaOriginServer(("127.0.0.1", 0), self.root)
        self.worker = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.worker.start()
        self.host, self.port = self.server.server_address[:2]

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.worker.join(timeout=2)
        self.temporary.cleanup()

    def request(self, method="GET", path="/episode.mp3", headers=None):
        connection = http.client.HTTPConnection(self.host, self.port, timeout=3)
        connection.request(method, path, headers=headers or {})
        response = connection.getresponse()
        body = response.read()
        result = response.status, dict(response.getheaders()), body
        connection.close()
        return result

    def test_full_get_exposes_strong_etag_and_range_support(self):
        status, headers, body = self.request()
        self.assertEqual(200, status)
        self.assertEqual(self.payload, body)
        self.assertEqual("bytes", headers["Accept-Ranges"])
        self.assertEqual(f'"{hashlib.sha256(self.payload).hexdigest()}"', headers["ETag"])
        self.assertEqual(str(len(self.payload)), headers["Content-Length"])
        self.assertEqual("audio/mpeg", headers["Content-Type"])

    def test_head_returns_complete_metadata_without_body(self):
        status, headers, body = self.request("HEAD", headers={"Range": "bytes=10-19"})
        self.assertEqual(200, status)
        self.assertEqual(b"", body)
        self.assertEqual(str(len(self.payload)), headers["Content-Length"])
        self.assertNotIn("Content-Range", headers)

    def test_open_ended_range_returns_exact_206_slice(self):
        status, headers, body = self.request(headers={"Range": "bytes=128-"})
        self.assertEqual(206, status)
        self.assertEqual("bytes 128-4095/4096", headers["Content-Range"])
        self.assertEqual(str(len(self.payload) - 128), headers["Content-Length"])
        self.assertEqual(self.payload[128:], body)

    def test_closed_and_suffix_ranges_are_supported(self):
        status, headers, body = self.request(headers={"Range": "bytes=10-19"})
        self.assertEqual(206, status)
        self.assertEqual("bytes 10-19/4096", headers["Content-Range"])
        self.assertEqual(self.payload[10:20], body)
        status, headers, body = self.request(headers={"Range": "bytes=-32"})
        self.assertEqual(206, status)
        self.assertEqual("bytes 4064-4095/4096", headers["Content-Range"])
        self.assertEqual(self.payload[-32:], body)

    def test_if_range_matching_strong_etag_allows_resume(self):
        etag = f'"{hashlib.sha256(self.payload).hexdigest()}"'
        status, headers, body = self.request(headers={"Range": "bytes=100-199", "If-Range": etag})
        self.assertEqual(206, status)
        self.assertEqual("bytes 100-199/4096", headers["Content-Range"])
        self.assertEqual(self.payload[100:200], body)

    def test_if_range_mismatch_falls_back_to_full_200(self):
        status, headers, body = self.request(headers={"Range": "bytes=100-", "If-Range": '"stale-version"'})
        self.assertEqual(200, status)
        self.assertNotIn("Content-Range", headers)
        self.assertEqual(self.payload, body)

    def test_if_range_http_date_allows_partial_response(self):
        modified = self.request("HEAD")[1]["Last-Modified"]
        status, headers, body = self.request(headers={"Range": "bytes=20-29", "If-Range": modified})
        self.assertEqual(206, status)
        self.assertEqual(self.payload[20:30], body)

    def test_unsatisfiable_and_multiple_ranges_return_416(self):
        for value in ("bytes=4096-", "bytes=0-1,4-5", "bytes=abc-def", "bytes=-0"):
            with self.subTest(range=value):
                status, headers, body = self.request(headers={"Range": value})
                self.assertEqual(416, status)
                self.assertEqual("bytes */4096", headers["Content-Range"])
                self.assertEqual(b"", body)

    def test_missing_file_and_path_traversal_are_not_served(self):
        for path in ("/missing.mp3", "/%2e%2e/secret.txt"):
            with self.subTest(path=path):
                status, _, _ = self.request(path=path)
                self.assertEqual(404, status)

    def test_generate_sample_creates_v1_catalog_and_mp3_media(self):
        import json
        sample_dir = self.root / "sample"
        media = generate_sample(sample_dir, "http://127.0.0.1:8766")
        self.assertTrue(media.is_file())
        self.assertEqual(bytes.fromhex("fffb9064"), media.read_bytes()[:4])
        index = json.loads((sample_dir / "catalog.json").read_text(encoding="utf-8"))
        detail = json.loads((sample_dir / "podcasts/range-resume-test.json").read_text(encoding="utf-8"))
        self.assertEqual(1, index["schemaVersion"])
        self.assertEqual("catalog:auralis", index["sourceId"])
        self.assertEqual(1, detail["catalogRevision"])
        self.assertEqual(media.stat().st_size, detail["episodes"][0]["media"]["sizeBytes"])

    def test_first_response_can_be_interrupted_then_resumed(self):
        self.server.interrupt_first_response_after_bytes = 512
        connection = http.client.HTTPConnection(self.host, self.port, timeout=3)
        connection.request("GET", "/episode.mp3")
        first = connection.getresponse()
        first_etag = first.getheader("ETag")
        try:
            partial = first.read()
        except http.client.IncompleteRead as failure:
            partial = failure.partial
        self.assertEqual(200, first.status)
        self.assertEqual(512, len(partial))
        connection.close()

        status, headers, suffix = self.request(headers={
            "Range": f"bytes={len(partial)}-",
            "If-Range": first_etag,
        })
        self.assertEqual(206, status)
        self.assertEqual(f"bytes {len(partial)}-{len(self.payload)-1}/{len(self.payload)}", headers["Content-Range"])
        self.assertEqual(self.payload, partial + suffix)
        self.assertEqual("bytes=512-", self.server.request_log[1]["range"])
        self.assertEqual(first_etag, self.server.request_log[1]["if_range"])


if __name__ == "__main__":
    unittest.main()
