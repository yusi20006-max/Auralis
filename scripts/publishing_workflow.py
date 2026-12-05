#!/usr/bin/env python3
"""Local-only, fixture-driven Auralis publishing workflow. No network or provider SDKs."""
from __future__ import annotations

import argparse
import base64
import hashlib
import json
import os
import re
import shutil
import sys
import tarfile
import tempfile
from datetime import datetime, timezone
from pathlib import Path, PurePosixPath
from urllib.parse import urlsplit

SOURCE_ID = "catalog:auralis"
DEFAULT_CATALOG_ORIGIN = "https://catalog.example.invalid/v1"
DEFAULT_MEDIA_ORIGIN = "https://media.example.invalid"
MAX_AUDIO_BYTES = 500 * 1024 * 1024
MAX_ARTWORK_BYTES = 10 * 1024 * 1024
MIN_AUDIO_BYTES = 64
AUDIO_TYPES = {
    ".mp3": "audio/mpeg",
    ".m4a": "audio/mp4",
    ".mp4": "audio/mp4",
    ".aac": "audio/aac",
    ".ogg": "audio/ogg",
}
ARTWORK_TYPES = {
    ".png": "image/png",
    ".jpg": "image/jpeg",
    ".jpeg": "image/jpeg",
    ".webp": "image/webp",
}
ID_PATTERN = re.compile(r"^[a-z0-9][a-z0-9-]{0,79}$")


class WorkflowError(Exception):
    """Expected, user-correctable publishing workflow error."""


def utc_now() -> str:
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def parse_timestamp(value: str) -> str:
    if not isinstance(value, str) or not value.strip():
        raise WorkflowError("publishedAt must be a non-empty RFC 3339 timestamp")
    try:
        parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError as exc:
        raise WorkflowError("publishedAt must be a valid RFC 3339 timestamp") from exc
    if parsed.tzinfo is None:
        raise WorkflowError("publishedAt must include a timezone")
    return parsed.astimezone(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def require_id(value: object, label: str) -> str:
    if not isinstance(value, str) or not ID_PATTERN.fullmatch(value):
        raise WorkflowError(f"{label} must use lowercase letters, digits and hyphens")
    return value


def safe_child(root: Path, relative: object) -> Path:
    if not isinstance(relative, str) or not relative.strip() or "\\" in relative:
        raise WorkflowError("File paths must be non-empty relative paths")
    pure = PurePosixPath(relative)
    if pure.is_absolute() or any(part in ("", ".", "..") for part in pure.parts):
        raise WorkflowError("Path traversal and absolute paths are not allowed")
    root_resolved = root.resolve()
    candidate = root.joinpath(*pure.parts)
    current = root
    for part in pure.parts:
        current = current / part
        if current.is_symlink():
            raise WorkflowError("Symbolic links are not allowed in publishing inputs")
    resolved = candidate.resolve(strict=False)
    if resolved != root_resolved and root_resolved not in resolved.parents:
        raise WorkflowError("File path escapes the workspace")
    return candidate


def load_json(path: Path) -> dict:
    try:
        value = json.loads(path.read_text(encoding="utf-8"))
    except FileNotFoundError as exc:
        raise WorkflowError(f"Required file is missing: {path}") from exc
    except (OSError, json.JSONDecodeError) as exc:
        raise WorkflowError(f"Cannot read JSON file: {path}") from exc
    if not isinstance(value, dict):
        raise WorkflowError(f"JSON document must be an object: {path}")
    return value


def atomic_write_json(path: Path, value: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = path.with_name(path.name + ".tmp")
    payload = json.dumps(value, ensure_ascii=False, indent=2, sort_keys=True) + "\n"
    temporary.write_text(payload, encoding="utf-8")
    os.replace(temporary, path)


def sha256_file(path: Path) -> tuple[str, int]:
    digest = hashlib.sha256()
    size = 0
    with path.open("rb") as stream:
        while True:
            chunk = stream.read(1024 * 1024)
            if not chunk:
                break
            size += len(chunk)
            digest.update(chunk)
    return digest.hexdigest(), size


def validate_origin(value: str, label: str) -> str:
    parsed = urlsplit(value)
    if parsed.scheme != "https" or not parsed.hostname or parsed.username or parsed.password:
        raise WorkflowError(f"{label} must be an HTTPS origin without embedded credentials")
    if parsed.query or parsed.fragment:
        raise WorkflowError(f"{label} must not include a query or fragment")
    return value.rstrip("/")


def validate_file_signature(path: Path, mime_type: str) -> None:
    with path.open("rb") as stream:
        header = stream.read(32)
    valid = False
    if mime_type == "audio/mpeg":
        valid = header.startswith(b"ID3") or (
            len(header) >= 2 and header[0] == 0xFF and (header[1] & 0xE0) == 0xE0
        )
    elif mime_type == "audio/mp4":
        valid = len(header) >= 8 and header[4:8] == b"ftyp"
    elif mime_type == "audio/aac":
        valid = len(header) >= 2 and header[0] == 0xFF and header[1] in (0xF1, 0xF9)
    elif mime_type == "audio/ogg":
        valid = header.startswith(b"OggS")
    elif mime_type == "image/png":
        valid = header.startswith(b"\x89PNG\r\n\x1a\n")
    elif mime_type == "image/jpeg":
        valid = header.startswith(b"\xff\xd8\xff")
    elif mime_type == "image/webp":
        valid = len(header) >= 12 and header[:4] == b"RIFF" and header[8:12] == b"WEBP"
    if not valid:
        raise WorkflowError(f"File signature does not match declared type: {path.name}")


def append_operation(workspace: Path, action: str, **fields: object) -> None:
    record = {"at": utc_now(), "action": action, **fields}
    path = workspace / "operations.jsonl"
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("a", encoding="utf-8") as stream:
        stream.write(json.dumps(record, ensure_ascii=False, sort_keys=True) + "\n")


def initialize_workspace(workspace: Path, sample: bool = False) -> None:
    workspace.mkdir(parents=True, exist_ok=True)
    for directory in ("drafts", "published/v1/podcasts", "published/v1/revisions", "published/objects"):
        (workspace / directory).mkdir(parents=True, exist_ok=True)
    if sample:
        draft_dir = workspace / "drafts" / "sample-episode-001"
        if draft_dir.exists():
            raise WorkflowError("Sample draft already exists; refusing to overwrite it")
        draft_dir.mkdir(parents=True)
        # Synthetic fixture bytes exercise hashing and publication only; they are not playable audio.
        audio = b"ID3\x04\x00\x00\x00\x00\x00\x00" + b"\xff\xfb\x90\x64" + bytes(range(256)) * 2
        (draft_dir / "sample.mp3").write_bytes(audio)
        png = base64.b64decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/g2kAAAAASUVORK5CYII="
        )
        (draft_dir / "cover.png").write_bytes(png)
        manifest = {
            "schemaVersion": 1,
            "sourceId": SOURCE_ID,
            "status": "draft",
            "createdBy": "sample-author",
            "podcast": {
                "id": "sample-podcast",
                "title": "Auralis Sample Podcast",
                "description": "Fixture metadata for testing the local publishing workflow.",
                "category": "demo",
                "isAiGenerated": True,
            },
            "episode": {
                "id": "sample-episode-001",
                "podcastId": "sample-podcast",
                "title": "A Sample Episode",
                "description": "Synthetic sample data; not production content.",
                "publishedAt": "2026-12-05T12:00:00Z",
                "durationMs": 1000,
                "isAiGenerated": True,
                "audioFile": "sample.mp3",
                "artworkFile": "cover.png",
            },
        }
        atomic_write_json(draft_dir / "draft.json", manifest)
    append_operation(workspace, "workspace_initialized", sample=sample)


def load_draft(workspace: Path, episode_id: str) -> tuple[Path, dict]:
    episode_id = require_id(episode_id, "episodeId")
    draft_dir = workspace / "drafts" / episode_id
    manifest = load_json(draft_dir / "draft.json")
    if manifest.get("schemaVersion") != 1 or manifest.get("sourceId") != SOURCE_ID:
        raise WorkflowError("Draft schemaVersion or sourceId is invalid")
    episode = manifest.get("episode")
    if not isinstance(episode, dict) or episode.get("id") != episode_id:
        raise WorkflowError("Draft episode identity does not match its directory")
    return draft_dir, manifest


def validate_draft(workspace: Path, episode_id: str) -> dict:
    draft_dir, manifest = load_draft(workspace, episode_id)
    podcast = manifest.get("podcast")
    episode = manifest.get("episode")
    if not isinstance(podcast, dict) or not isinstance(episode, dict):
        raise WorkflowError("Draft must contain podcast and episode objects")

    podcast_id = require_id(podcast.get("id"), "podcast.id")
    if episode.get("podcastId") != podcast_id:
        raise WorkflowError("episode.podcastId must match podcast.id")
    require_id(episode.get("id"), "episode.id")
    for label, value in (
        ("podcast.title", podcast.get("title")),
        ("episode.title", episode.get("title")),
    ):
        if not isinstance(value, str) or not value.strip() or len(value) > 240:
            raise WorkflowError(f"{label} must contain 1-240 characters")
    for label, value in (
        ("podcast.description", podcast.get("description", "")),
        ("episode.description", episode.get("description", "")),
    ):
        if not isinstance(value, str) or len(value) > 5000:
            raise WorkflowError(f"{label} must be text of at most 5000 characters")
    if not isinstance(podcast.get("isAiGenerated"), bool) or not isinstance(episode.get("isAiGenerated"), bool):
        raise WorkflowError("isAiGenerated must be a boolean")
    if not isinstance(podcast.get("category"), str) or not podcast["category"].strip():
        raise WorkflowError("podcast.category must be non-empty text")
    duration = episode.get("durationMs")
    if not isinstance(duration, int) or isinstance(duration, bool) or duration <= 0:
        raise WorkflowError("episode.durationMs must be a positive integer")
    published_at = parse_timestamp(episode.get("publishedAt"))

    audio_path = safe_child(draft_dir, episode.get("audioFile"))
    if not audio_path.is_file():
        raise WorkflowError("Audio file does not exist")
    audio_type = AUDIO_TYPES.get(audio_path.suffix.lower())
    if audio_type is None:
        raise WorkflowError("Audio extension is not supported")
    validate_file_signature(audio_path, audio_type)
    audio_size = audio_path.stat().st_size
    if audio_size <= MIN_AUDIO_BYTES or audio_size > MAX_AUDIO_BYTES:
        raise WorkflowError("Audio file size is outside the permitted range")
    audio_sha, audio_size = sha256_file(audio_path)

    artwork_path = None
    artwork_type = None
    artwork_sha = None
    artwork_size = None
    artwork_file = episode.get("artworkFile")
    if artwork_file:
        artwork_path = safe_child(draft_dir, artwork_file)
        if not artwork_path.is_file():
            raise WorkflowError("Artwork file does not exist")
        artwork_type = ARTWORK_TYPES.get(artwork_path.suffix.lower())
        if artwork_type is None:
            raise WorkflowError("Artwork extension is not supported")
        validate_file_signature(artwork_path, artwork_type)
        artwork_size = artwork_path.stat().st_size
        if artwork_size <= 0 or artwork_size > MAX_ARTWORK_BYTES:
            raise WorkflowError("Artwork file size is outside the permitted range")
        artwork_sha, artwork_size = sha256_file(artwork_path)

    return {
        "draftDir": draft_dir,
        "manifest": manifest,
        "podcast": podcast,
        "episode": episode,
        "podcastId": podcast_id,
        "publishedAt": published_at,
        "audioPath": audio_path,
        "audioMimeType": audio_type,
        "audioSizeBytes": audio_size,
        "audioSha256": audio_sha,
        "artworkPath": artwork_path,
        "artworkMimeType": artwork_type,
        "artworkSizeBytes": artwork_size,
        "artworkSha256": artwork_sha,
    }


def approve_draft(workspace: Path, episode_id: str, reviewer: str) -> None:
    if not reviewer.strip():
        raise WorkflowError("Reviewer identity is required")
    validated = validate_draft(workspace, episode_id)
    manifest = validated["manifest"]
    if manifest.get("status") not in ("draft", "unpublished"):
        raise WorkflowError("Only a draft or unpublished episode can be approved again")
    author = str(manifest.get("createdBy", "")).strip()
    if author and author == reviewer.strip():
        raise WorkflowError("The draft author cannot approve their own episode")
    manifest["status"] = "approved"
    manifest["reviewedBy"] = reviewer.strip()
    manifest["reviewedAt"] = utc_now()
    atomic_write_json(validated["draftDir"] / "draft.json", manifest)
    append_operation(workspace, "draft_approved", episodeId=episode_id, reviewer=reviewer.strip())


def immutable_copy(source: Path, destination: Path, expected_sha: str) -> None:
    destination.parent.mkdir(parents=True, exist_ok=True)
    if destination.exists():
        existing_sha, _ = sha256_file(destination)
        if existing_sha != expected_sha:
            raise WorkflowError(f"Refusing to overwrite immutable object: {destination.name}")
        return
    with tempfile.NamedTemporaryFile(dir=destination.parent, prefix=".upload-", delete=False) as temporary:
        temporary_path = Path(temporary.name)
        with source.open("rb") as input_stream:
            shutil.copyfileobj(input_stream, temporary)
    actual_sha, _ = sha256_file(temporary_path)
    if actual_sha != expected_sha:
        temporary_path.unlink(missing_ok=True)
        raise WorkflowError("Media changed while it was being copied")
    try:
        os.link(temporary_path, destination)
    except FileExistsError:
        existing_sha, _ = sha256_file(destination)
        if existing_sha != expected_sha:
            raise WorkflowError(f"Refusing to overwrite immutable object: {destination.name}")
    finally:
        temporary_path.unlink(missing_ok=True)


def current_catalog(v1: Path) -> dict:
    path = v1 / "catalog.json"
    if not path.exists():
        return {
            "schemaVersion": 1,
            "sourceId": SOURCE_ID,
            "catalogRevision": 0,
            "generatedAt": utc_now(),
            "podcasts": [],
        }
    catalog = load_json(path)
    if catalog.get("schemaVersion") != 1 or catalog.get("sourceId") != SOURCE_ID:
        raise WorkflowError("Published Catalog envelope is invalid")
    if not isinstance(catalog.get("catalogRevision"), int) or not isinstance(catalog.get("podcasts"), list):
        raise WorkflowError("Published Catalog revision or podcast list is invalid")
    return catalog


def publish_draft(
    workspace: Path,
    episode_id: str,
    catalog_origin: str = DEFAULT_CATALOG_ORIGIN,
    media_origin: str = DEFAULT_MEDIA_ORIGIN,
) -> int:
    catalog_origin = validate_origin(catalog_origin, "catalog origin")
    media_origin = validate_origin(media_origin, "media origin")
    validated = validate_draft(workspace, episode_id)
    manifest = validated["manifest"]
    if manifest.get("status") != "approved":
        raise WorkflowError("Publishing requires an approved draft")
    reviewer = str(manifest.get("reviewedBy", "")).strip()
    author = str(manifest.get("createdBy", "")).strip()
    if not reviewer or (author and reviewer == author):
        raise WorkflowError("A separate reviewer approval is required")

    v1 = workspace / "published" / "v1"
    podcasts_dir = v1 / "podcasts"
    objects_dir = workspace / "published" / "objects"
    catalog = current_catalog(v1)
    if (v1 / "catalog.json").exists():
        validate_published_workspace(workspace)
    podcast_id = validated["podcastId"]
    episode_id = validated["episode"]["id"]
    index_rows = catalog["podcasts"]
    if any(row.get("id") == episode_id for row in index_rows):
        raise WorkflowError("Episode ID collides with a published podcast ID")

    for row in index_rows:
        existing_path = podcasts_dir / (str(row.get("id")) + ".json")
        if existing_path.exists():
            existing_detail = load_json(existing_path)
            if any(item.get("id") == episode_id for item in existing_detail.get("episodes", [])):
                raise WorkflowError("Episode ID is already used in this Catalog source")

    detail_path = podcasts_dir / (podcast_id + ".json")
    if detail_path.exists():
        detail = load_json(detail_path)
        if detail.get("sourceId") != SOURCE_ID or detail.get("podcast", {}).get("id") != podcast_id:
            raise WorkflowError("Existing podcast detail identity is invalid")
        episodes = detail.get("episodes")
        if not isinstance(episodes, list):
            raise WorkflowError("Existing podcast detail episodes must be a list")
        if any(item.get("id") == episode_id for item in episodes):
            raise WorkflowError("Episode ID is already published; overwrite is not allowed")
        old_podcast = detail.get("podcast", {})
        for key in ("title", "description", "category", "isAiGenerated"):
            if old_podcast.get(key) != validated["podcast"].get(key):
                raise WorkflowError("Podcast metadata changes require a separate reviewed workflow")
    else:
        detail = {
            "schemaVersion": 1,
            "sourceId": SOURCE_ID,
            "catalogRevision": 0,
            "podcast": {},
            "episodes": [],
        }
        episodes = detail["episodes"]

    audio_name = validated["audioSha256"] + validated["audioPath"].suffix.lower()
    immutable_copy(validated["audioPath"], objects_dir / audio_name, validated["audioSha256"])
    media_url = media_origin + "/objects/" + audio_name

    artwork_url = detail.get("podcast", {}).get("artworkUrl")
    if validated["artworkPath"] is not None:
        artwork_name = validated["artworkSha256"] + validated["artworkPath"].suffix.lower()
        immutable_copy(validated["artworkPath"], objects_dir / artwork_name, validated["artworkSha256"])
        artwork_url = media_origin + "/objects/" + artwork_name

    podcast_doc = {
        "id": podcast_id,
        "title": validated["podcast"]["title"].strip(),
        "description": validated["podcast"].get("description", ""),
        "artworkUrl": artwork_url,
        "category": validated["podcast"]["category"].strip(),
        "isAiGenerated": validated["podcast"]["isAiGenerated"],
    }
    episode_doc = {
        "id": episode_id,
        "podcastId": podcast_id,
        "title": validated["episode"]["title"].strip(),
        "description": validated["episode"].get("description", ""),
        "publishedAt": validated["publishedAt"],
        "durationMs": validated["episode"]["durationMs"],
        "isAiGenerated": validated["episode"]["isAiGenerated"],
        "media": {
            "url": media_url,
            "mimeType": validated["audioMimeType"],
            "sizeBytes": validated["audioSizeBytes"],
            "sha256": validated["audioSha256"],
        },
    }
    episodes.append(episode_doc)
    revision = catalog["catalogRevision"] + 1
    for row in index_rows:
        other_id = row.get("id")
        if other_id != podcast_id:
            other_path = podcasts_dir / (str(other_id) + ".json")
            other_detail = load_json(other_path)
            other_detail["catalogRevision"] = revision
            atomic_write_json(other_path, other_detail)
    detail.update({
        "schemaVersion": 1,
        "sourceId": SOURCE_ID,
        "catalogRevision": revision,
        "podcast": podcast_doc,
        "episodes": episodes,
    })
    atomic_write_json(detail_path, detail)

    detail_url = catalog_origin + "/podcasts/" + podcast_id + ".json"
    summary = {
        **podcast_doc,
        "episodeCount": len(episodes),
        "detailUrl": detail_url,
    }
    existing_index = next((row for row in index_rows if row.get("id") == podcast_id), None)
    if existing_index is None:
        index_rows.append(summary)
    else:
        index_rows[index_rows.index(existing_index)] = summary

    catalog.update({
        "schemaVersion": 1,
        "sourceId": SOURCE_ID,
        "catalogRevision": revision,
        "generatedAt": utc_now(),
        "podcasts": index_rows,
    })
    atomic_write_json(v1 / "catalog.json", catalog)
    snapshot_revision(v1, revision, catalog)
    manifest["status"] = "published"
    manifest["publishedRevision"] = revision
    atomic_write_json(validated["draftDir"] / "draft.json", manifest)
    append_operation(workspace, "episode_published", episodeId=episode_id, podcastId=podcast_id, revision=revision)
    return revision


def snapshot_revision(v1: Path, revision: int, catalog: dict) -> None:
    snapshot = v1 / "revisions" / str(revision)
    if snapshot.exists():
        raise WorkflowError(f"Revision snapshot already exists: {revision}")
    (snapshot / "podcasts").mkdir(parents=True, exist_ok=False)
    atomic_write_json(snapshot / "catalog.json", catalog)
    for row in catalog.get("podcasts", []):
        podcast_id = require_id(row.get("id"), "published podcast id")
        source = v1 / "podcasts" / (podcast_id + ".json")
        if source.exists():
            shutil.copy2(source, snapshot / "podcasts" / source.name)


def unpublish_episode(workspace: Path, episode_id: str, reason: str) -> int:
    episode_id = require_id(episode_id, "episodeId")
    if not reason.strip():
        raise WorkflowError("An unpublish reason is required")
    validate_published_workspace(workspace)
    v1 = workspace / "published" / "v1"
    catalog = current_catalog(v1)
    rows = catalog["podcasts"]
    match = None
    detail = None
    detail_path = None
    for row in rows:
        candidate_path = v1 / "podcasts" / (row["id"] + ".json")
        candidate = load_json(candidate_path)
        if any(item.get("id") == episode_id for item in candidate.get("episodes", [])):
            match, detail, detail_path = row, candidate, candidate_path
            break
    if match is None or detail is None or detail_path is None:
        raise WorkflowError("Episode is not currently published")

    podcast_id = match["id"]
    episodes = [item for item in detail["episodes"] if item.get("id") != episode_id]
    revision = catalog["catalogRevision"] + 1
    if episodes:
        detail["episodes"] = episodes
        detail["catalogRevision"] = revision
        atomic_write_json(detail_path, detail)
        match["episodeCount"] = len(episodes)
    else:
        rows.remove(match)
        detail_path.unlink(missing_ok=True)

    for row in rows:
        other_path = v1 / "podcasts" / (row["id"] + ".json")
        other_detail = load_json(other_path)
        other_detail["catalogRevision"] = revision
        atomic_write_json(other_path, other_detail)

    catalog.update({"catalogRevision": revision, "generatedAt": utc_now(), "podcasts": rows})
    atomic_write_json(v1 / "catalog.json", catalog)
    snapshot_revision(v1, revision, catalog)

    draft_path = workspace / "drafts" / episode_id / "draft.json"
    if draft_path.exists():
        draft = load_json(draft_path)
        draft["status"] = "unpublished"
        draft["unpublishedRevision"] = revision
        atomic_write_json(draft_path, draft)
    append_operation(workspace, "episode_unpublished", episodeId=episode_id, podcastId=podcast_id, reason=reason.strip(), revision=revision)
    return revision


def rollback_revision(workspace: Path, target_revision: int, reason: str) -> int:
    if target_revision <= 0 or not reason.strip():
        raise WorkflowError("A positive target revision and rollback reason are required")
    v1 = workspace / "published" / "v1"
    current = current_catalog(v1)
    validate_published_workspace(workspace)
    snapshot = v1 / "revisions" / str(target_revision)
    previous = load_json(snapshot / "catalog.json")
    if previous.get("schemaVersion") != 1 or previous.get("sourceId") != SOURCE_ID:
        raise WorkflowError("Rollback snapshot is invalid")
    new_revision = current["catalogRevision"] + 1
    restored_catalog = dict(previous)
    restored_catalog["catalogRevision"] = new_revision
    restored_catalog["generatedAt"] = utc_now()
    target_ids = {row["id"] for row in restored_catalog.get("podcasts", [])}
    podcasts_dir = v1 / "podcasts"
    for active in podcasts_dir.glob("*.json"):
        if active.stem not in target_ids:
            active.unlink()
    for podcast_id in target_ids:
        detail = load_json(snapshot / "podcasts" / (podcast_id + ".json"))
        detail["catalogRevision"] = new_revision
        atomic_write_json(podcasts_dir / (podcast_id + ".json"), detail)
    for row in restored_catalog.get("podcasts", []):
        row["episodeCount"] = len(load_json(podcasts_dir / (row["id"] + ".json"))["episodes"])
    atomic_write_json(v1 / "catalog.json", restored_catalog)
    snapshot_revision(v1, new_revision, restored_catalog)
    validate_published_workspace(workspace)
    published_episode_ids = {
        episode["id"]
        for row in restored_catalog.get("podcasts", [])
        for episode in load_json(podcasts_dir / (row["id"] + ".json")).get("episodes", [])
    }
    for draft_file in (workspace / "drafts").glob("*/draft.json"):
        draft = load_json(draft_file)
        episode_id = draft.get("episode", {}).get("id")
        if episode_id in published_episode_ids:
            draft["status"] = "published"
            draft["publishedRevision"] = new_revision
        elif draft.get("status") == "published":
            draft["status"] = "unpublished"
            draft["unpublishedRevision"] = new_revision
        atomic_write_json(draft_file, draft)
    append_operation(workspace, "catalog_rolled_back", targetRevision=target_revision, revision=new_revision, reason=reason.strip())
    return new_revision


def validate_published_workspace(workspace: Path) -> None:
    v1 = workspace / "published" / "v1"
    catalog = load_json(v1 / "catalog.json")
    if catalog.get("schemaVersion") != 1 or catalog.get("sourceId") != SOURCE_ID:
        raise WorkflowError("Published Catalog schema or source identity is invalid")
    revision = catalog.get("catalogRevision")
    rows = catalog.get("podcasts")
    if not isinstance(revision, int) or revision < 1 or not isinstance(rows, list):
        raise WorkflowError("Published Catalog revision or podcast list is invalid")
    parse_timestamp(catalog.get("generatedAt"))
    ids = set()
    all_episode_ids = set()
    for row in rows:
        if not isinstance(row, dict):
            raise WorkflowError("Catalog podcast entries must be objects")
        podcast_id = require_id(row.get("id"), "podcast.id")
        if podcast_id in ids:
            raise WorkflowError("Published Catalog contains duplicate podcast IDs")
        ids.add(podcast_id)
        detail_url = urlsplit(row.get("detailUrl", ""))
        if detail_url.scheme != "https" or not detail_url.hostname or detail_url.username or detail_url.password:
            raise WorkflowError("Podcast detailUrl must be HTTPS without credentials")
        if not detail_url.path.endswith("/podcasts/" + podcast_id + ".json"):
            raise WorkflowError("Podcast detailUrl does not match its stable ID")
        detail = load_json(v1 / "podcasts" / (podcast_id + ".json"))
        podcast_doc = detail.get("podcast")
        if detail.get("catalogRevision") != revision or detail.get("sourceId") != SOURCE_ID:
            raise WorkflowError("Podcast detail revision or source identity is inconsistent")
        if detail.get("schemaVersion") != 1 or not isinstance(podcast_doc, dict) or podcast_doc.get("id") != podcast_id:
            raise WorkflowError("Podcast detail identity or schema is inconsistent")
        episodes = detail.get("episodes")
        if not isinstance(episodes, list) or len(episodes) != row.get("episodeCount"):
            raise WorkflowError("Catalog episodeCount does not match podcast detail")

        artwork_url = podcast_doc.get("artworkUrl")
        if artwork_url:
            artwork_uri = urlsplit(artwork_url)
            if artwork_uri.scheme != "https" or not artwork_uri.hostname or artwork_uri.username or artwork_uri.password:
                raise WorkflowError("Artwork URL must be HTTPS without credentials")
            artwork_name = Path(artwork_uri.path).name
            artwork_path = workspace / "published" / "objects" / artwork_name
            artwork_type = ARTWORK_TYPES.get(Path(artwork_name).suffix.lower())
            if not artwork_path.is_file() or artwork_type is None:
                raise WorkflowError("Published artwork object is missing or unsupported")
            artwork_sha, _ = sha256_file(artwork_path)
            if not artwork_name.startswith(artwork_sha):
                raise WorkflowError("Published artwork object failed its content-address check")
            validate_file_signature(artwork_path, artwork_type)

        for episode in episodes:
            if not isinstance(episode, dict):
                raise WorkflowError("Podcast episodes must be objects")
            episode_id = require_id(episode.get("id"), "episode.id")
            if episode_id in all_episode_ids or episode.get("podcastId") != podcast_id:
                raise WorkflowError("Episode identity collision or podcastId mismatch")
            all_episode_ids.add(episode_id)
            parse_timestamp(episode.get("publishedAt"))
            duration = episode.get("durationMs")
            if not isinstance(duration, int) or isinstance(duration, bool) or duration <= 0:
                raise WorkflowError("Published episode duration is invalid")
            media = episode.get("media")
            if not isinstance(media, dict):
                raise WorkflowError("Published episode media must be an object")
            media_url = urlsplit(media.get("url", ""))
            if media_url.scheme != "https" or not media_url.hostname or media_url.username or media_url.password:
                raise WorkflowError("Published media URL must be HTTPS without credentials")
            mime_type = media.get("mimeType")
            if mime_type not in set(AUDIO_TYPES.values()):
                raise WorkflowError("Published media MIME type is unsupported")
            expected_sha = media.get("sha256")
            expected_size = media.get("sizeBytes")
            if not isinstance(expected_sha, str) or not re.fullmatch(r"[0-9a-f]{64}", expected_sha):
                raise WorkflowError("Published media SHA-256 is invalid")
            if not isinstance(expected_size, int) or expected_size <= MIN_AUDIO_BYTES:
                raise WorkflowError("Published media size is invalid")
            media_name = Path(media_url.path).name
            if not media_name or media_name in (".", "..") or not media_name.startswith(expected_sha):
                raise WorkflowError("Published media URL is invalid")
            media_path = workspace / "published" / "objects" / media_name
            if not media_path.is_file() or AUDIO_TYPES.get(Path(media_name).suffix.lower()) != mime_type:
                raise WorkflowError("Published media object is missing or has the wrong extension")
            validate_file_signature(media_path, mime_type)
            digest, size = sha256_file(media_path)
            if digest != expected_sha or size != expected_size:
                raise WorkflowError("Published media object failed integrity verification")


def backup_workspace(workspace: Path, output: Path) -> None:
    if output.exists():
        raise WorkflowError("Backup output already exists; refusing to overwrite it")
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="auralis-backup-") as temporary_dir:
        manifest_path = Path(temporary_dir) / "backup-manifest.json"
        atomic_write_json(manifest_path, {
            "schemaVersion": 1,
            "sourceId": SOURCE_ID,
            "createdAt": utc_now(),
            "contents": ["drafts", "published", "operations.jsonl"],
        })
        with tarfile.open(output, "w:gz") as archive:
            for name in ("drafts", "published", "operations.jsonl"):
                item = workspace / name
                if item.exists():
                    archive.add(item, arcname=name, recursive=True, filter=lambda info: None if info.issym() or info.islnk() else info)
            archive.add(manifest_path, arcname="backup-manifest.json")
    append_operation(workspace, "backup_created", path=str(output))


def restore_workspace(archive_path: Path, workspace: Path) -> None:
    if workspace.exists() and any(workspace.iterdir()):
        raise WorkflowError("Restore target must be an empty directory")
    workspace.mkdir(parents=True, exist_ok=True)
    allowed_roots = {"drafts", "published", "operations.jsonl", "backup-manifest.json"}
    with tempfile.TemporaryDirectory(prefix="auralis-restore-") as temporary_dir:
        temporary_root = Path(temporary_dir)
        try:
            with tarfile.open(archive_path, "r:gz") as archive:
                members = archive.getmembers()
                for member in members:
                    pure = PurePosixPath(member.name)
                    if pure.is_absolute() or any(part in ("..", "") for part in pure.parts):
                        raise WorkflowError("Backup contains an unsafe path")
                    if not pure.parts or pure.parts[0] not in allowed_roots:
                        raise WorkflowError("Backup contains an unexpected path")
                    if member.issym() or member.islnk() or not (member.isfile() or member.isdir()):
                        raise WorkflowError("Backup contains an unsupported file type")
                    destination = temporary_root.joinpath(*pure.parts)
                    if member.isdir():
                        destination.mkdir(parents=True, exist_ok=True)
                    else:
                        destination.parent.mkdir(parents=True, exist_ok=True)
                        source = archive.extractfile(member)
                        if source is None:
                            raise WorkflowError("Backup file cannot be read")
                        with source, destination.open("xb") as target:
                            shutil.copyfileobj(source, target)
            backup_manifest = load_json(temporary_root / "backup-manifest.json")
            if backup_manifest.get("schemaVersion") != 1 or backup_manifest.get("sourceId") != SOURCE_ID:
                raise WorkflowError("Backup manifest is invalid")
            for name in ("drafts", "published", "operations.jsonl"):
                source = temporary_root / name
                if source.exists():
                    destination = workspace / name
                    if source.is_dir():
                        shutil.move(str(source), str(destination))
                    else:
                        shutil.move(str(source), str(destination))
        except (tarfile.TarError, OSError) as exc:
            raise WorkflowError("Backup archive could not be safely restored") from exc
    if (workspace / "published" / "v1" / "catalog.json").exists():
        validate_published_workspace(workspace)
    append_operation(workspace, "backup_restored", archive=str(archive_path))


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="Local-only Auralis podcast publishing workflow")
    sub = parser.add_subparsers(dest="command", required=True)

    init = sub.add_parser("init", help="Create a local workspace")
    init.add_argument("--workspace", type=Path, required=True)
    init.add_argument("--sample", action="store_true", help="Create a synthetic sample draft")

    for name in ("validate", "approve", "publish", "unpublish"):
        command = sub.add_parser(name)
        command.add_argument("--workspace", type=Path, required=True)
        command.add_argument("--episode-id", required=True)
        if name == "approve":
            command.add_argument("--reviewer", required=True)
        if name == "publish":
            command.add_argument("--catalog-origin", default=DEFAULT_CATALOG_ORIGIN)
            command.add_argument("--media-origin", default=DEFAULT_MEDIA_ORIGIN)
        if name == "unpublish":
            command.add_argument("--reason", required=True)

    rollback = sub.add_parser("rollback", help="Restore a previous metadata revision as a new revision")
    rollback.add_argument("--workspace", type=Path, required=True)
    rollback.add_argument("--revision", type=int, required=True)
    rollback.add_argument("--reason", required=True)

    verify = sub.add_parser("verify", help="Validate the current published Catalog and media objects")
    verify.add_argument("--workspace", type=Path, required=True)

    backup = sub.add_parser("backup", help="Create a local metadata and media backup")
    backup.add_argument("--workspace", type=Path, required=True)
    backup.add_argument("--output", type=Path, required=True)

    restore = sub.add_parser("restore", help="Restore a backup into an empty local workspace")
    restore.add_argument("--workspace", type=Path, required=True)
    restore.add_argument("--archive", type=Path, required=True)
    return parser


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    workspace = getattr(args, "workspace", None)
    try:
        if args.command == "init":
            initialize_workspace(args.workspace, sample=args.sample)
            print("Local publishing workspace initialized.")
        elif args.command == "validate":
            result = validate_draft(workspace, args.episode_id)
            print(json.dumps({
                "valid": True,
                "episodeId": args.episode_id,
                "audioSizeBytes": result["audioSizeBytes"],
                "audioSha256": result["audioSha256"],
                "artworkSizeBytes": result["artworkSizeBytes"],
                "status": result["manifest"].get("status"),
            }, ensure_ascii=False, indent=2))
        elif args.command == "approve":
            approve_draft(workspace, args.episode_id, args.reviewer)
            print("Draft approved.")
        elif args.command == "publish":
            revision = publish_draft(workspace, args.episode_id, args.catalog_origin, args.media_origin)
            print(f"Published locally as Catalog revision {revision}.")
        elif args.command == "unpublish":
            revision = unpublish_episode(workspace, args.episode_id, args.reason)
            print(f"Unpublished locally; media objects retained. Catalog revision {revision}.")
        elif args.command == "rollback":
            revision = rollback_revision(workspace, args.revision, args.reason)
            print(f"Rolled back content into new Catalog revision {revision}.")
        elif args.command == "verify":
            validate_published_workspace(workspace)
            print("Published Catalog and media objects are valid.")
        elif args.command == "backup":
            backup_workspace(workspace, args.output)
            print(f"Backup created: {args.output}")
        elif args.command == "restore":
            restore_workspace(args.archive, workspace)
            print("Backup restored and verified.")
        return 0
    except WorkflowError as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    raise SystemExit(main())
