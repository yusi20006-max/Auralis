## Current status — 2027-01-01: Auralis 0.5.0 physical acceptance recorded

- Main: `7cbe5cc22daa04480de35c7b19c3af14447b827d`; versionName `0.5.0`, versionCode `6`, Room schema `14`.
- Android CI [Run #52932819624](https://github.com/yusi20006-max/Auralis/actions/runs/52932819624): **SUCCESS** on the exact main SHA.
- Owner-reported physical acceptance on Xiaomi Redmi Note 12 4G (2027-01-01), using Release APK SHA-256 `d95c582d592bb429d993c63362daae7ce69e3f4a95fa503943b98a4fd2c372c7`: install **PASS**, launch **PASS**, overall functionality **PASS**.
- This is an overall owner acceptance report, not evidence that every row in Issue #225's detailed matrix was individually executed. Upgrade/data-migration acceptance is not separately claimed.
- Cafe Bazaar upload/server validation and public release remain **NOT RUN / NOT AUTHORIZED**. Owner confirmed both podcasts and all 11 episodes were produced with NotebookLM; all 13 catalog AI flags are set to `true`. Remaining: complete listing assets/text/support and rights declarations, publish/verify privacy-policy URL, and obtain explicit upload approval.
- Android Auto DHU/vehicle tests remain deferred under #38/#44.

---

## Current status — 2026-12-31: 0.5.0 merged baseline (Issue #242 reconciliation)

- Current `main`: `c2e01e554c624135fe2993f6fdac2c531f7eae9a` (2026-12-31).
- App metadata: `com.auralis.app`, versionName `0.5.0`, versionCode `6`, minSdk `26`, compileSdk/targetSdk `36/36`, Room schema `14` (migrations 1→2 … 13→14; committed schema exports stop at `4.json`, exports 5–14 tracked in Issue #243).
- PRs #226 and #237–#241 are **merged** into `main` (merge commits `c2e01e5`, `50d04cc`, `d751b17`, `3b585d4`, `7d75b65`, `411c097`); no open PR remains for this set.
- Post-merge Android CI [Run #52897808791](https://github.com/yusi20006-max/Auralis/actions/runs/52897808791) completed **SUCCESS** on the exact `main` SHA above. CI success is build/test evidence only; it is not physical acceptance or store readiness.
- Open issues: #243 (Room schema exports 5–14), #242 (this documentation reconciliation), #225 (0.5.0 release gate), #44/#38 (Android Auto), #24 (online catalog architecture), #17 (roadmap tracker), #14 (hosted catalog, post-0.5.0).
- Physical acceptance of 0.5.0 on the owner's Redmi Note 12 4G, DHU/vehicle validation, final AI-content label confirmation, Cafe Bazaar upload and public release remain owner-run / owner-decided: **NOT RUN / NOT VERIFIED / NOT AUTHORIZED**. Production hosting/provider and paid infrastructure remain **DEFERRED / NOT AUTHORIZED** without separate owner approval. No GitHub Release or tag has been created for 0.5.0.

---

## Current verification — 2026-12-12: v0.2.2 release-readiness audit (PRs #110–#113)

- Current `main` SHA: `2b67646628a930e939d8a33d0b6498d8e5fbc9a9` (PR #113, docs-only); current app-code SHA: `2734108d1c6a0fe1f7cfddc17b7a9b821caebf8f` (PR #112).
- Build metadata: `com.auralis.app`; versionName `0.2.2`; versionCode `4`; minSdk `26`; compileSdk/targetSdk `36/36`; Room schema `4`.
- PR #110: Vazirmatn v33.003 bundled (four static weights) with OFL-1.1 and AUTHORS. PR-head Run #853 and post-merge Run #854 passed.
- PR #112: network recovery and Pause-safe behavior implemented. PR-head Run #867 and post-merge Run #868 passed. Owner physical acceptance on Run #868: automatic recovery after network return **PASS**; Pause prevents auto-start **PASS**; manual Play resumes **PASS**.
- PR #113: documentation-only evidence update. PR-head Run #869: Unit tests and Build APKs **SUCCESS**; CodeRabbit **SKIPPED**. Post-merge Run #870 on exact main SHA: five checks **SUCCESS**.
- PR #77 and #78: **CLOSED / NOT MERGED** as superseded. Their Google Drive redirect/no-ETag implementation and tests are already in current main; their remaining catalog fixture/build URL override was not merged.
- Run #868 Release APK SHA-256: `aa09e4e8cb8b724060a7c876bf588a15c938199388a65b12f972b06625eac20b`; artifact ZIP SHA-256: `bf6057d5be60018404f8cd6eb1f95587689d51049b612ca8c8ae864d09670f55`. ZIP/APK integrity **PASS**.
- APK manifest package/version verified: `com.auralis.app`, `0.2.2`, versionCode `4`. APK v2 signature digest and RSA verification using OpenSSL **PASS**; certificate Subject `CN=Android Debug, O=Android, C=US`. This is not production signing. `apksigner` **NOT RUN** (tool unavailable).
- APK includes four Vazirmatn TTF resources and OFL-1.1/AUTHORS payload. Run #868 dependency inventory: 133/133 dependencies have Apache-2.0 metadata; OkHttp Public Suffix List NOTICE specifies MPL-2.0 for that data. Metadata is not legal approval.
- Physical results do not yet form one-build acceptance: Run #854 playback continuity/seek/background/offline playback **PASS**; Run #868 network recovery/Pause/manual Play **PASS**; Issue #72's five Download Manager scenarios **PASS** but with no recorded APK SHA. Retest the full applicable matrix on Run #868.
- Release readiness: **NOT YET ACCEPTED**. Production signing is not configured. Android Auto #38/#44 remain deferred; DHU/vehicle tests **NOT RUN**. Hosting, paid infrastructure and public release remain **DEFERRED / NOT AUTHORIZED**.
- Full audit and exact retest matrix: [RELEASE-READINESS-0.2.2.md](RELEASE-READINESS-0.2.2.md).

---

# Auralis stage status — phase history and implementation evidence


Historical status snapshot (2026-12-11) against main SHA `04688122df22274457452f8044bfacedbae29e71` (PR #93 release-readiness documentation reconciliation merge; post-merge Android CI Run #48863582369 **SUCCESS** on this exact SHA). Historical PR #64 implementation baseline: `89ad7f0b55fe96afc4976301c5f0edde0f0dbe0a`.

## Current build metadata

| Item | Verified value |
|---|---|
| Application ID | com.auralis.app |
| versionName | 0.2.2 |
| versionCode | 4 |
| minSdk | 26 |
| compileSdk / targetSdk | 36 / 36 |
| Room schema | 4 |
| Room runtime/compiler | 2.7.2 |
| Room migrations | 1→2, 2→3, 3→4 |
| Latest main SHA | `2b67646628a930e939d8a33d0b6498d8e5fbc9a9` (PR #113 docs-only); app-code SHA `2734108d1c6a0fe1f7cfddc17b7a9b821caebf8f` |

## Phase status

| Issue | Area | Status / evidence |
|---|---|---|
| #26 | Preserve offline files | **MERGED** — PR #32 |
| #27 | Source-aware download concurrency | **MERGED** — PR #33 |
| #28 | Legacy Catalog parser and HTTP tests | **MERGED** — PR #34 |
| #29 | Catalog UI and explicit Library membership | **MERGED** — PR #35; Room schema v3 |
| #30 | Integrated Catalog/Library/Download/Playback regression | **MERGED** — PR #30 |
| #31 | Documentation and release readiness | **MERGED** — PR #36 |
| #14 | Provider-neutral Catalog API v1 contract | **IMPLEMENTATION BASELINE ESTABLISHED**; provider/hosting decision deferred |
| #15 | Catalog v1 client, streaming and offline download | **IMPLEMENTATION COMPLETE; SELECTED OWNER DEVICE TESTS CONFIRMED** — PRs #54, #55, #56, #58, #59, #62 and #63 merged |
| #16 | Publishing workflow and content operations | **COMPLETE (LOCAL ONLY)** — PR #64 merged; 10 Python tests in CI; no production infrastructure |
| #85 | Explore v2 categories, collections and episodes | **CLOSED / OWNER ACCEPTED** — PR #91 merged; owner confirmed physical acceptance of categories, collections, episodes, playback and download flows. |

## Issue #15 merge and CI evidence

- PR #54: https://github.com/yusi20006-max/Auralis/pull/54
  - Implements strict Catalog API v1 index/detail parsing and localhost detail fetching.
  - Merge commit: `5555c06b69ac8d12f71756ffd527990b6ba7136b`.
  - PR CI Run #407: Unit Tests + Build APKs **SUCCESS** on head SHA `2dd192904d48f6958e15236b371af87ec8f49389`.
  - Post-merge main CI Run #408: Unit Tests + Build APKs **SUCCESS** on merge SHA `5555c06b69ac8d12f71756ffd527990b6ba7136b`.

- PR #55: https://github.com/yusi20006-max/Auralis/pull/55
  - Verifies expected media size and SHA-256 before promoting a partial download; failed integrity checks preserve a previously valid local file.
  - Merge commit: `dd60ebc004b3b2c0c2760c4b11db69251a8c004d`.
  - PR CI Run #419: Unit Tests + Build APKs **SUCCESS** on head SHA `f0499148b54fd26d5acf94bcf7e4aad323a840ea`.
  - Post-merge main CI Run #420: Unit Tests + Build APKs **SUCCESS** on merge SHA `dd60ebc004b3b2c0c2760c4b11db69251a8c004d`.

- PR #56: https://github.com/yusi20006-max/Auralis/pull/56
  - Adds ETag/Last-Modified conditional requests and cached-body reuse after HTTP 304 for index and detail resources.
  - Merge commit: `3292e6434501c6b3bee916b987e83158bec41599`.
  - PR CI Run #425: Unit Tests + Build APKs **SUCCESS** on head SHA `18f89fef4f632b1728d48638e309716da29fe1a3`.
  - Post-merge main CI Run #426: Unit Tests + Build APKs **SUCCESS** on merge SHA `3292e6434501c6b3bee916b987e83158bec41599`.

- PR #58: https://github.com/yusi20006-max/Auralis/pull/58
  - Enforces bounded same-origin redirects for Catalog and media requests; rejects cross-origin redirects, scheme changes and URL credentials.
  - Merge commit: `6aeb9eb04d08f30c5278f0526d13059a42812cc8`.
  - PR CI Run #440: Unit Tests + Build APKs **SUCCESS**.
  - Post-merge main CI Run #441: Unit Tests + Build APKs **SUCCESS** on merge SHA `6aeb9eb04d08f30c5278f0526d13059a42812cc8`.

- PR #59: https://github.com/yusi20006-max/Auralis/pull/59
  - Enforces non-regressing Catalog index revisions, matching detail revisions, episodeCount consistency and source-wide episode-ID uniqueness.
  - Merge commit: `4dba40f5311692fe05528f9f8b10a612e0c2092f`.
  - PR CI Run #445: Unit Tests + Build APKs **SUCCESS** on head SHA `4faa5fc05dfbde016cb2e499c7080ee48f769719`.
  - Post-merge main CI Run #446: Unit Tests + Build APKs **SUCCESS** on merge SHA `4dba40f5311692fe05528f9f8b10a612e0c2092f`.

- PR #60: https://github.com/yusi20006-max/Auralis/pull/60
  - Updates the Catalog API decision, architecture, roadmap and stage evidence after redirect and revision hardening.
  - PR CI Run #449: Unit Tests + Build APKs **SUCCESS** on head SHA `c1097b1e2a444ac9c09af8cd3d2b0c9c646097ad`.
  - Merge commit: `8b1fac7d0d366e76447af6e85dcf1e452b5c0db1`.
  - Post-merge main CI Run #450: Unit Tests + Build APKs **SUCCESS** on merge SHA `8b1fac7d0d366e76447af6e85dcf1e452b5c0db1`.

- PR #62: https://github.com/yusi20006-max/Auralis/pull/62
  - Parses Retry-After delta-seconds and RFC 1123 HTTP-date values, preserves HTTP status/deadline, and surfaces a localized wait message.
  - Adds parser tests and a localhost HTTP 503 integration test that verifies failed responses do not leave partial or completed files.
  - Merge commit: `31f2b2d6b608a454400399e4bbe09b043c459359`.
  - PR CI Run #462: Unit Tests + Build APKs **SUCCESS** on head SHA `b1f4473f3e1048edfb1c4f693ba24339c0e9cc24`.
  - Post-merge main CI Run #463: Unit Tests + Build APKs **SUCCESS** on merge SHA `31f2b2d6b608a454400399e4bbe09b043c459359`.

- PR #63: https://github.com/yusi20006-max/Auralis/pull/63
  - Implements safe HTTP Range/Resume using strong ETag + If-Range, exact 206 Content-Range validation, safe restart on 200, rejection of 416/mismatched ranges, whole-file SHA-256 verification and sidecar cleanup.
  - Adds localhost tests for interrupted resume, server ignoring Range, invalid Content-Range and 416, plus offline local-playback regression and exact-delete metadata cleanup.
  - Merge commit: `7acce221a50e1766e2f4247b706a3c9d1bdd0435`.
  - PR CI Run #483: Unit Tests + Build APKs **SUCCESS** on head SHA `51fe6f31cbe260f06da842cff388bfe80b97a451`.
  - Post-merge main CI Run #484: Unit Tests + Build APKs **SUCCESS** on merge SHA `7acce221a50e1766e2f4247b706a3c9d1bdd0435`.

- PR #64: https://github.com/yusi20006-max/Auralis/pull/64
  - Adds a local-only Python CLI for draft, validation, separate reviewer approval, Catalog v1 publish, unpublish, monotonic rollback, backup/restore and media integrity verification.
  - Adds MIME/signature and file-size checks, SHA-256 content-addressed immutable objects, safe archive restore and local operation logging.
  - Adds 10 Python standard-library tests and runs them in the Android CI Unit tests job.
  - Merge commit: `89ad7f0b55fe96afc4976301c5f0edde0f0dbe0a`.
  - PR CI Run #497: Android Unit Tests + Python workflow tests + Build APKs **SUCCESS** on head SHA `e03561c14a168ac26126d3a7c4b97123f5090e8b`.
  - Post-merge main CI Run #498: Android Unit Tests + Python workflow tests + Build APKs **SUCCESS** on merge SHA `89ad7f0b55fe96afc4976301c5f0edde0f0dbe0a`.

## Offline-first and hosting boundary

- Local import, Library membership, playback history and private downloaded files remain independent of Catalog/network availability.
- Browsing Catalog does not create persistent Room rows; Play alone does not create Library membership.
- Removing Library membership does not delete a private downloaded file.
- Development and CI use fixtures and localhost HTTP servers.
- No production provider, account, bucket, database, domain, paid plan, production deployment or publishing credential has been created or authorized.
- Provider selection and cost modeling are deferred until the product is complete, device-tested and ready for publication.

## Remaining work in Issue #15

- Optional persistent Catalog cache across process restarts if product requirements justify it.
- Owner confirmed five Download Manager physical scenarios on Redmi Note 12 / Android 15 (Issue #72).
- Remaining device validation not covered by that confirmation includes production-origin HTTP Range behavior, streaming seek, broader weak-network/background playback behavior and Android Auto. Do not infer these from CI.

## Issue #16 local publishing workflow — COMPLETE

- PR #64 is merged and Issue #16 is closed. The local CLI and 10 workflow tests are part of main; no remote endpoint, provider account, bucket, database, domain, paid plan or production credential is used.
- The local tool generates provider-neutral Catalog API v1 metadata and content-addressed media objects with reserved `.invalid` HTTPS origins.
- Draft approval requires a separate reviewer identity; publish is blocked before approval. This is a local workflow gate, not production authentication.
- Unpublish removes active metadata but retains immutable objects; rollback creates a new monotonic revision; backup/restore verifies content hashes and rejects unsafe archive paths.
- See [Local publishing workflow](PUBLISHING-WORKFLOW.md).

## Device and release verification boundary

- Android Auto DHU and physical-car validation: **NOT RUN**.
- Selected physical Download Manager scenarios: **OWNER-CONFIRMED** on Redmi Note 12 / Android 15 (Issue #72).
- Broad physical-device playback/background-policy matrix beyond the confirmed scenarios: **NOT RUN / NOT VERIFIED**.
- Production keystore and production-signed APK: **NOT CONFIGURED / NOT VERIFIED**.
- Production Catalog/CDN/object storage: **NOT CONFIGURED**.
- External sample artwork/audio rights: see [Asset and license audit](ASSET-LICENSE-AUDIT.md); unresolved rights remain explicit.
- CI/Robolectric results do not establish physical-device codec, network-loss or vendor background-policy behavior.

## Release constraints

- CI Release APKs use the debug-keystore fallback unless owner signing configuration is supplied; these artifacts are not production-signed.
- No production signing secrets or keystore are created or committed by these implementation phases.
- Public distribution and Play Store publication remain out of scope until separately approved.


## Explore v2 corrective merge evidence

- PR #91: https://github.com/yusi20006-max/Auralis/pull/91
  - Corrects category ID comparison, Podcast Detail loading/failure states, and tests Explore using the real v2 fixture.
  - PR head SHA: `17274f13e6858ce1e421fbe381f910537b4ad333`.
  - PR CI Run #801: **SUCCESS** on that exact head SHA; Unit Tests 241/241 passed, including 8/8 Podcast Detail tests and 3/3 Explore tests.
  - Squash merge commit on main: `3f719e12802d8c92247888b73f889367144f3c43`.
  - Issue #85 was subsequently closed after owner acceptance. The owner confirmed physical acceptance of categories, collections, episodes, playback and download flows; this does not imply Android Auto or unrelated background-policy validation.

## Documentation baseline reconciliation

- PR #92 merge commit (historical baseline before PR #93): `355933e423f913a9f6bd8c2b9b4b30032dfcb22d`.
- Post-merge main CI Run #48858620155: **SUCCESS** on that exact SHA. It ran Android unit tests, loopback Catalog validation, local publishing tests, Debug/Release APK builds and the Room schema artifact; manual-only loopback APK steps were skipped.
- PRs #75 and #76 were closed as superseded because their functional changes are already present in main. PRs #77 and #78 were subsequently reviewed and closed without merge as stale external-audio test fixtures; they are not production Catalog changes.


## PR #93 release-readiness documentation reconciliation

- Merge commit / current main baseline: `04688122df22274457452f8044bfacedbae29e71`.
- Post-merge Android CI Run #48863582369: **SUCCESS** on exact merge SHA `04688122df22274457452f8044bfacedbae29e71`; Unit Tests and Build APKs jobs both completed successfully.
- PR #93 reconciled release documentation only; it did not clear the asset/license blockers, configure production signing or hosting, or complete Android Auto / other outstanding physical-device validation.
