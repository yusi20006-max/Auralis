## Current verification — 2026-12-12: network recovery accepted

- Current `main` baseline before this documentation-only change: `2734108d1c6a0fe1f7cfddc17b7a9b821caebf8f` (PR #112 merge).
- PR #112 CI Run #867: Unit tests and Build APKs **SUCCESS** on head `bdc3dfea306346112e6e1948fe4f7e2564fb0144`.
- Post-merge CI Run #868: Unit tests and Build APKs **SUCCESS** on exact merge SHA `2734108d1c6a0fe1f7cfddc17b7a9b821caebf8f`.
- Run #868 release APK SHA-256: `aa09e4e8cb8b724060a7c876bf588a15c938199388a65b12f972b06625eac20b`; artifact ZIP SHA-256: `bf6057d5be60018404f8cd6eb1f95587689d51049b612ca8c8ae864d09670f55`.
- Owner physical test on Redmi Note 12 / Android 15: automatic recovery after network return **PASS**; Pause prevents automatic restart **PASS**; manual Play resumes **PASS**.
- Network Playback Recovery: **ACCEPTED (PASS)** for the tested build/device/OS. Detailed evidence: [NETWORK-RECOVERY-ACCEPTANCE.md](NETWORK-RECOVERY-ACCEPTANCE.md).
- This does not imply universal Android compatibility or overall production release readiness. Android Auto #38/#44 remain deferred and DHU/vehicle tests **NOT RUN**. Production signing, hosting, paid infrastructure and public release remain **DEFERRED / NOT AUTHORIZED**.

---

## Current version verification — 2026-12-12 (authoritative update after PR #108)

- Latest `main` SHA: `0de8f97bb6f2746bfd831385e0650b48d05a9d4b` (PR #108 squash merge).
- PR #108 exact head SHA `3805de4addb98af4d5656e33bd1e3103fcae3fc5`; Android CI Run #847: **SUCCESS** for Unit tests and Build APKs.
- Post-merge Android CI Run #848 on exact main SHA `0de8f97bb6f2746bfd831385e0650b48d05a9d4b`: **IN PROGRESS** at this update. Post-merge verification is not yet complete.
- PR #108 exposes the in-app Persian open-source notices page at Settings → About. It presents dependency license metadata, the Public Suffix List data notice, and Vazirmatn attribution/status with official online source links.
- Full license texts are not claimed to be bundled offline. The exact Google Fonts-delivered Vazirmatn binary/version remains unpinned.
- PR #107 inspected a CI APK from PR #105, not the final release candidate. It found six AndroidX LICENSE files and an OkHttp NOTICE scoped to Public Suffix List data under MPL-2.0; APK signature was not independently verified.
- Release runtime dependency inventory: 134 unique module/version coordinates with Apache-2.0-equivalent license metadata. Metadata inventory is not independent legal approval.
- PR #108 changed no Catalog JSON, approved audio, artwork, launcher icon, font binary, hosting, signing or production credentials.
- Approved Catalog content remains 2 collections / 11 episodes: `mashallah-khan` (6) and `fahrenheit-451` (5). Audio URLs/content and official launcher icon remain unchanged and protected.
- App metadata remains versionName **0.2.2**, versionCode **4**, Room schema **4**.
- Issue #85 / Explore v2: **CLOSED / OWNER ACCEPTED**.
- Android Auto: **DEFERRED TO NEXT APP VERSION**. Issues #38/#44 remain open. DHU/car tests remain **NOT RUN**.
- Current version is **NOT YET RELEASE-READY**. Remaining items: pin/verify the exact runtime font version and notices; inspect the exact final release-candidate APK and signature; broader owner-run physical playback/network/background verification; review/disposition of Draft PRs #77/#78; production signing setup.
- Production hosting/provider, paid infrastructure, production publishing and public release remain **DEFERRED / NOT AUTHORIZED**. CI Release APKs using debug-keystore fallback are not production-signed.
- The five owner-confirmed Download Manager physical scenarios on Redmi Note 12 / Android 15 remain limited to those scenarios; they do not establish production-origin Range, streaming seek, general background playback or Android Auto acceptance.
- Issue #17 is the central roadmap tracker; Issue #24 remains the architecture contract reference.

# Auralis stage status — evidence based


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
| Latest main SHA | 2618b665bb61f2631c44e13c829b8b8438452f05 |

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
- PRs #75 and #76 were closed as superseded because their functional changes are already present in main. Draft PRs #77 and #78 remain isolated external-audio test branches and are not production Catalog changes.


## PR #93 release-readiness documentation reconciliation

- Merge commit / current main baseline: `04688122df22274457452f8044bfacedbae29e71`.
- Post-merge Android CI Run #48863582369: **SUCCESS** on exact merge SHA `04688122df22274457452f8044bfacedbae29e71`; Unit Tests and Build APKs jobs both completed successfully.
- PR #93 reconciled release documentation only; it did not clear the asset/license blockers, configure production signing or hosting, or complete Android Auto / other outstanding physical-device validation.
