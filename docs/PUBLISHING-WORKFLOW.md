# Auralis local publishing workflow (Issue #16)

**Status:** local fixture workflow only. No production host, upload endpoint, account, credentials or paid service is configured.

## Scope and boundary

The CLI exercises the content lifecycle locally:

1. Create a draft with podcast/episode metadata, audio and artwork.
2. Validate IDs, timestamps, MIME/file signatures, file sizes and SHA-256.
3. Approve through a separate reviewer identity; an author cannot approve their own draft.
4. Publish a versioned Catalog API v1 index/detail and immutable content-addressed media objects into a local workspace.
5. Unpublish metadata while retaining immutable media objects.
6. Roll back to a previous metadata snapshot as a new, monotonically increasing Catalog revision.
7. Back up and restore drafts, published metadata, revision snapshots, media objects and the local operation log.

The tool uses only Python's standard library. It does not start a server or make network requests. Its default Catalog and media origins use the reserved `.invalid` domain, so generated URLs are placeholders and are not deployable endpoints.

The synthetic MP3/PNG created by `init --sample` is fixture data for validation and workflow tests only. The audio bytes are not a playable episode and must never be treated as production content.

## Workspace layout

```text
workspace/
  drafts/<episode-id>/
    draft.json
    sample.mp3
    cover.png
  published/
    objects/<sha256>.<extension>
    v1/
      catalog.json
      podcasts/<podcast-id>.json
      revisions/<catalog-revision>/
        catalog.json
        podcasts/<podcast-id>.json
  operations.jsonl
```

- `drafts` stores source metadata and source media.
- `published/objects` stores immutable content-addressed audio/artwork objects.
- `published/v1` is the generated read-only Catalog API v1 output.
- `revisions` retains metadata snapshots for rollback.
- `operations.jsonl` records local lifecycle actions without contacting an external monitoring service.

## Repeatable sample workflow

Run from the repository root:

```sh
WORKSPACE="$(mktemp -d)/auralis-publishing"

python3 scripts/publishing_workflow.py init --workspace "$WORKSPACE" --sample
python3 scripts/publishing_workflow.py validate --workspace "$WORKSPACE" --episode-id sample-episode-001
python3 scripts/publishing_workflow.py approve --workspace "$WORKSPACE" --episode-id sample-episode-001 --reviewer owner-reviewer
python3 scripts/publishing_workflow.py publish --workspace "$WORKSPACE" --episode-id sample-episode-001
python3 scripts/publishing_workflow.py verify --workspace "$WORKSPACE"

python3 scripts/publishing_workflow.py backup --workspace "$WORKSPACE" --output /tmp/auralis-publishing-backup.tar.gz
python3 scripts/publishing_workflow.py unpublish --workspace "$WORKSPACE" --episode-id sample-episode-001 --reason "Exercise local unpublish"
python3 scripts/publishing_workflow.py rollback --workspace "$WORKSPACE" --revision 1 --reason "Restore the approved sample revision"
python3 scripts/publishing_workflow.py verify --workspace "$WORKSPACE"

RESTORED="$(mktemp -d)/auralis-publishing-restored"
python3 scripts/publishing_workflow.py restore --workspace "$RESTORED" --archive /tmp/auralis-publishing-backup.tar.gz
python3 scripts/publishing_workflow.py verify --workspace "$RESTORED"
```

The first publish creates revision 1. Unpublish creates revision 2 and removes the episode from the active index/detail while keeping its media object. Rolling back to revision 1 creates revision 3; revision numbers never move backwards.

## Validation and safety controls

- Stable IDs use lowercase letters, digits and hyphens; absolute paths, traversal and symlink inputs are rejected.
- Audio extensions/MIME types are allowlisted: MP3, M4A/MP4, AAC and OGG. Artwork allowlist: PNG, JPEG and WebP.
- File signatures are checked; extension-only spoofing is rejected.
- Audio is limited to 500 MiB and artwork to 10 MiB.
- Audio size and SHA-256 are computed from bytes; generated Catalog metadata includes both.
- Published object names are content-addressed. Existing objects are reused only if their hash matches; otherwise overwrite is refused.
- Duplicate podcast/episode IDs and unreviewed podcast metadata changes are rejected.
- Publish requires an approved draft and a reviewer different from the declared author.
- Unpublish requires a reason and retains media objects for recovery/retention.
- Rollback restores a snapshot as a new revision and revalidates the Catalog and media hashes.
- Restore rejects absolute paths, traversal, links and unsupported archive member types, then verifies the restored Catalog and objects.
- Backup refuses to overwrite an existing archive.

## Access control and authentication boundary

This is a single-operator local tool. The filesystem workspace is protected by the host operating system's user/file permissions. The workflow enforces a state-transition gate: a draft cannot be published before approval, and the declared author cannot approve their own draft.

The `--reviewer` value is an audit/workflow identity, not cryptographic authentication. This local tool is not a multi-user authorization system and must not be exposed as a service. If private content or remote publishing is introduced later, server-side authentication, authorization, audit logging and least-privilege upload/delete credentials require a separately approved design. The Android app receives no publishing secret or write permission.

## Backup, retention, monitoring and cost

- Local backups include drafts, published objects, Catalog revisions and the operation log.
- Restore is tested into an empty workspace and verifies media SHA-256 values.
- Unpublish removes public metadata but intentionally retains immutable media objects; permanent object deletion is not implemented in this sample workflow.
- The operation log is local evidence, not live monitoring or alerting.
- No cloud storage, network egress, hosting bill, provider account, database, domain or deployment is created.
- Production monitoring, alerts, storage lifecycle/retention rules, RPO/RTO and cost ceilings must be selected only after real content volume and usage are measured and the owner approves the hosting plan.

## Tests and CI

Run locally:

```sh
python3 -m py_compile scripts/publishing_workflow.py
python3 -m unittest discover -s scripts/tests -p 'test_*.py' -v
```

The Android CI Unit tests job runs both the Android unit suite and these Python workflow tests. The tests cover draft validation, signature rejection, reviewer separation, publish, revision consistency across podcasts, unpublish/retention, rollback, backup/restore and archive path traversal.

## Production handoff checklist (deferred)

Before real publication, obtain explicit owner approval and then:

- choose the host/provider and region using current pricing and measured traffic;
- configure public read-only Catalog metadata and immutable HTTPS media objects;
- create separate least-privilege publishing credentials outside the Android app;
- decide whether any private content actually requires authentication;
- set upload size/type limits, object retention and backup schedules;
- configure monitoring, alerting, restore ownership and rollback runbooks;
- replace `.invalid` origins with approved HTTPS endpoints and test HTTP Range/Resume on the real origin.

None of these production actions is performed by this Issue #16 implementation.
