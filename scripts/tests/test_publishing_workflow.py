from __future__ import annotations

import json
import shutil
import sys
import tarfile
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))

import publishing_workflow as workflow


class PublishingWorkflowTests(unittest.TestCase):
    def setUp(self) -> None:
        self.temporary = tempfile.TemporaryDirectory()
        self.root = Path(self.temporary.name)
        self.workspace = self.root / "workspace"
        workflow.initialize_workspace(self.workspace, sample=True)

    def tearDown(self) -> None:
        self.temporary.cleanup()

    def approve_sample(self) -> None:
        workflow.approve_draft(self.workspace, "sample-episode-001", "reviewer-one")

    def publish_sample(self) -> int:
        self.approve_sample()
        return workflow.publish_draft(self.workspace, "sample-episode-001")

    def test_draft_validation_checks_file_signatures_and_metadata(self) -> None:
        result = workflow.validate_draft(self.workspace, "sample-episode-001")
        self.assertEqual("audio/mpeg", result["audioMimeType"])
        self.assertEqual("image/png", result["artworkMimeType"])
        self.assertEqual(64, len(result["audioSha256"]))

        manifest_path = self.workspace / "drafts/sample-episode-001/draft.json"
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        manifest["episode"]["audioFile"] = "../outside.mp3"
        manifest_path.write_text(json.dumps(manifest), encoding="utf-8")
        with self.assertRaises(workflow.WorkflowError):
            workflow.validate_draft(self.workspace, "sample-episode-001")

    def test_invalid_audio_signature_is_rejected(self) -> None:
        audio = self.workspace / "drafts/sample-episode-001/sample.mp3"
        audio.write_bytes(b"not an mp3 stream" * 16)
        with self.assertRaises(workflow.WorkflowError):
            workflow.validate_draft(self.workspace, "sample-episode-001")

    def test_approval_gate_rejects_author_and_unapproved_publish(self) -> None:
        with self.assertRaises(workflow.WorkflowError):
            workflow.publish_draft(self.workspace, "sample-episode-001")
        with self.assertRaises(workflow.WorkflowError):
            workflow.approve_draft(self.workspace, "sample-episode-001", "sample-author")

        self.approve_sample()
        revision = workflow.publish_draft(self.workspace, "sample-episode-001")
        self.assertEqual(1, revision)

    def test_publish_generates_v1_contract_and_content_addressed_objects(self) -> None:
        self.publish_sample()
        workflow.validate_published_workspace(self.workspace)

        v1 = self.workspace / "published/v1"
        catalog = workflow.load_json(v1 / "catalog.json")
        self.assertEqual(1, catalog["schemaVersion"])
        self.assertEqual(workflow.SOURCE_ID, catalog["sourceId"])
        self.assertEqual(1, catalog["catalogRevision"])
        self.assertEqual(1, catalog["podcasts"][0]["episodeCount"])
        self.assertTrue(catalog["podcasts"][0]["detailUrl"].startswith("https://"))

        detail = workflow.load_json(v1 / "podcasts/sample-podcast.json")
        media = detail["episodes"][0]["media"]
        self.assertEqual("audio/mpeg", media["mimeType"])
        self.assertTrue(media["url"].startswith("https://media.example.invalid/objects/"))
        object_name = Path(workflow.urlsplit(media["url"]).path).name
        self.assertTrue((self.workspace / "published/objects" / object_name).is_file())

    def test_second_podcast_publish_keeps_all_detail_revisions_consistent(self) -> None:
        self.publish_sample()
        second_dir = self.workspace / "drafts" / "second-episode-001"
        second_dir.mkdir(parents=True)
        shutil.copy2(
            self.workspace / "drafts/sample-episode-001/sample.mp3",
            second_dir / "second.mp3",
        )
        manifest = {
            "schemaVersion": 1,
            "sourceId": workflow.SOURCE_ID,
            "status": "draft",
            "createdBy": "writer-two",
            "podcast": {
                "id": "second-podcast",
                "title": "Second Sample Podcast",
                "description": "A second local fixture.",
                "category": "demo",
                "isAiGenerated": False,
            },
            "episode": {
                "id": "second-episode-001",
                "podcastId": "second-podcast",
                "title": "Second Episode",
                "description": "Second fixture episode.",
                "publishedAt": "2026-12-05T13:00:00Z",
                "durationMs": 1200,
                "isAiGenerated": False,
                "audioFile": "second.mp3",
            },
        }
        workflow.atomic_write_json(second_dir / "draft.json", manifest)
        workflow.approve_draft(self.workspace, "second-episode-001", "reviewer-two")
        self.assertEqual(2, workflow.publish_draft(self.workspace, "second-episode-001"))

        workflow.validate_published_workspace(self.workspace)
        v1 = self.workspace / "published/v1"
        self.assertEqual(2, workflow.load_json(v1 / "podcasts/sample-podcast.json")["catalogRevision"])
        self.assertEqual(2, workflow.load_json(v1 / "podcasts/second-podcast.json")["catalogRevision"])

    def test_unpublish_removes_public_metadata_but_retains_immutable_media(self) -> None:
        self.publish_sample()
        v1 = self.workspace / "published/v1"
        detail = workflow.load_json(v1 / "podcasts/sample-podcast.json")
        media_name = Path(workflow.urlsplit(detail["episodes"][0]["media"]["url"]).path).name
        media_object = self.workspace / "published/objects" / media_name

        revision = workflow.unpublish_episode(
            self.workspace,
            "sample-episode-001",
            "Owner requested removal of the sample episode",
        )

        self.assertEqual(2, revision)
        self.assertTrue(media_object.is_file())
        catalog = workflow.load_json(v1 / "catalog.json")
        self.assertEqual(1, len(catalog["podcasts"]))
        self.assertEqual(0, catalog["podcasts"][0]["episodeCount"])
        detail = workflow.load_json(v1 / "podcasts/sample-podcast.json")
        self.assertEqual([], detail["episodes"])
        workflow.validate_published_workspace(self.workspace)
        self.assertEqual("unpublished", workflow.load_json(
            self.workspace / "drafts/sample-episode-001/draft.json"
        )["status"])

    def test_rollback_restores_previous_content_as_a_new_monotonic_revision(self) -> None:
        self.publish_sample()
        workflow.unpublish_episode(self.workspace, "sample-episode-001", "Rollback test")
        revision = workflow.rollback_revision(self.workspace, 1, "Restore approved sample revision")

        self.assertEqual(3, revision)
        workflow.validate_published_workspace(self.workspace)
        catalog = workflow.load_json(self.workspace / "published/v1/catalog.json")
        self.assertEqual(3, catalog["catalogRevision"])
        self.assertEqual(1, catalog["podcasts"][0]["episodeCount"])

    def test_backup_restore_round_trip_verifies_published_media(self) -> None:
        self.publish_sample()
        archive = self.root / "sample-backup.tar.gz"
        restored = self.root / "restored"
        workflow.backup_workspace(self.workspace, archive)
        workflow.restore_workspace(archive, restored)

        workflow.validate_published_workspace(restored)
        self.assertEqual(
            workflow.load_json(self.workspace / "published/v1/catalog.json"),
            workflow.load_json(restored / "published/v1/catalog.json"),
        )

    def test_restore_rejects_path_traversal_archive(self) -> None:
        archive = self.root / "unsafe.tar.gz"
        with tarfile.open(archive, "w:gz") as output:
            info = tarfile.TarInfo("../outside.txt")
            payload = b"unsafe"
            info.size = len(payload)
            import io
            output.addfile(info, io.BytesIO(payload))

        with self.assertRaises(workflow.WorkflowError):
            workflow.restore_workspace(archive, self.root / "unsafe-restore")

    def test_backup_refuses_to_overwrite_existing_archive(self) -> None:
        archive = self.root / "existing.tar.gz"
        archive.write_bytes(b"keep")
        with self.assertRaises(workflow.WorkflowError):
            workflow.backup_workspace(self.workspace, archive)
        self.assertEqual(b"keep", archive.read_bytes())


if __name__ == "__main__":
    unittest.main()
