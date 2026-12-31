## Current status — 2026-12-31: 0.5.0 merged baseline (Issue #242 reconciliation)

- Current `main`: `c2e01e554c624135fe2993f6fdac2c531f7eae9a` (2026-12-31).
- App metadata: `com.auralis.app`, versionName `0.5.0`, versionCode `6`, minSdk `26`, compileSdk/targetSdk `36/36`, Room schema `14` (migrations 1→2 … 13→14; committed schema exports stop at `4.json`, exports 5–14 tracked in Issue #243).
- PRs #226 and #237–#241 are **merged** into `main` (merge commits `c2e01e5`, `50d04cc`, `d751b17`, `3b585d4`, `7d75b65`, `411c097`); no open PR remains for this set.
- Post-merge Android CI [Run #52897808791](https://github.com/yusi20006-max/Auralis/actions/runs/52897808791) completed **SUCCESS** on the exact `main` SHA above. CI success is build/test evidence only; it is not physical acceptance or store readiness.
- Open issues: #243 (Room schema exports 5–14), #242 (this documentation reconciliation), #225 (0.5.0 release gate), #44/#38 (Android Auto), #24 (online catalog architecture), #17 (roadmap tracker), #14 (hosted catalog, post-0.5.0).
- Physical acceptance of 0.5.0 on the owner's Redmi Note 12 4G, DHU/vehicle validation, final AI-content label confirmation, Cafe Bazaar upload and public release remain owner-run / owner-decided: **NOT RUN / NOT VERIFIED / NOT AUTHORIZED**. Production hosting/provider and paid infrastructure remain **DEFERRED / NOT AUTHORIZED** without separate owner approval. No GitHub Release or tag has been created for 0.5.0.

---

## Current status — 2026-12-12: v0.2.2 release-readiness audit (PRs #110–#113)

- Current `main`: `2b67646628a930e939d8a33d0b6498d8e5fbc9a9` (PR #113, documentation-only).
- Current application-code baseline: `2734108d1c6a0fe1f7cfddc17b7a9b821caebf8f` (PR #112). PR #113 changed documentation only.
- App metadata: `com.auralis.app`, versionName `0.2.2`, versionCode `4`, minSdk `26`, compileSdk/targetSdk `36/36`, Room schema `4`.
- PR #110 bundled pinned, unmodified Vazirmatn v33.003 (Regular, Medium, SemiBold, Bold) and packaged OFL-1.1 plus AUTHORS. PR-head Run #853 and post-merge Run #854 passed.
- PR #112 implemented streaming network recovery and Pause-safe cancellation. PR-head Run #867 and post-merge Run #868 passed; owner physically accepted three recovery assertions on the Run #868 APK.
- PR #113 recorded that physical acceptance. PR-head Run #869 passed Unit tests and Build APKs; CodeRabbit was skipped. Post-merge Run #870 passed all five checks.
- PRs #77 and #78 were reviewed against current `main` and closed without merge as superseded test-fixture branches. Their old base carried PR #76 redirect changes that are already implemented and tested in current `main`; the PR-specific changes were temporary catalog fixtures and a test Catalog URL override.
- Run #868 Release APK: SHA-256 `aa09e4e8cb8b724060a7c876bf588a15c938199388a65b12f972b06625eac20b`; artifact ZIP SHA-256 `bf6057d5be60018404f8cd6eb1f95587689d51049b612ca8c8ae864d09670f55`. ZIP/APK integrity checks passed.
- Run #868 APK manifest was decoded and confirms package `com.auralis.app`, versionName `0.2.2`, versionCode `4`. APK v2 signature digest and RSA signature were independently checked with a local parser and OpenSSL: **PASS**. Certificate is self-signed Debug (`CN=Android Debug, O=Android, C=US`), not a production certificate. The official `apksigner` utility was unavailable and was **NOT RUN**.
- Run #868 APK contains four TTF font resources and the full OFL-1.1/AUTHORS text. The same run's dependency inventory has 133 entries; all 133 carry Apache-2.0 metadata. The OkHttp Public Suffix List NOTICE identifies that data as MPL-2.0. This is metadata/packaging evidence, not independent legal approval.
- Physical evidence is split across builds: playback continuity, streaming seek, background playback and offline playback were owner-reported PASS on Run #854; network recovery and Pause behavior were owner-reported PASS on Run #868. The five Download Manager scenarios in Issue #72 are owner-reported PASS on Redmi Note 12 / Android 15, but the installed APK SHA/version was not recorded. **No single APK currently has the complete physical acceptance matrix.**
- Current v0.2.2 release readiness: **NOT YET ACCEPTED**. The next product-validation gate is to repeat the relevant playback and Download Manager matrix on the exact Run #868 APK and record results against its SHA. Production signing is not configured.
- Android Auto #38/#44 remain deferred to the next app version; DHU/vehicle tests are **NOT RUN**. Production hosting/provider, paid infrastructure, public publishing and Play Store release remain **DEFERRED / NOT AUTHORIZED** and require separate owner approval.
- Detailed evidence and the consolidated retest matrix: [Release readiness audit — v0.2.2](RELEASE-READINESS-0.2.2.md).

---

# Auralis Roadmap




## Historical roadmap snapshot — superseded by the current audit above

## Current baseline

- App version **0.2.2**, versionCode **4**.
- Room schema version **4**; migrations 1→2, 2→3 and 3→4 are implemented.
- Current main baseline after PR #93 release-readiness documentation merge: `04688122df22274457452f8044bfacedbae29e71` (2026-12-11). Post-merge Android CI Run #48863582369: Unit Tests + Build APKs **SUCCESS** on this exact SHA. Historical PR #64 implementation baseline: `89ad7f0b55fe96afc4976301c5f0edde0f0dbe0a`.
- PR-head CI for PR #56, Run #425: Unit Tests and Build APKs **SUCCESS** on head SHA `18f89fef4f632b1728d48638e309716da29fe1a3`.
- Post-merge Android CI Run #426: Unit Tests + Build APKs **SUCCESS** on merge SHA `3292e6434501c6b3bee916b987e83158bec41599`.
- PR #58 head CI Run #440: Unit Tests + Build APKs **SUCCESS**; post-merge main CI Run #441: **SUCCESS** on merge SHA `6aeb9eb04d08f30c5278f0526d13059a42812cc8`.
- PR #59 head CI Run #445: Unit Tests + Build APKs **SUCCESS** on head SHA `4faa5fc05dfbde016cb2e499c7080ee48f769719`; post-merge main CI Run #446: Unit Tests + Build APKs **SUCCESS** on merge SHA `4dba40f5311692fe05528f9f8b10a612e0c2092f`.
- PR #60 documentation update: PR CI Run #449 and post-merge main CI Run #450 both **SUCCESS**; merge SHA `8b1fac7d0d366e76447af6e85dcf1e452b5c0db1`.
- CI Release APKs use the debug-keystore fallback unless owner signing configuration is supplied; they are not production-signed.
- Selected Download Manager physical scenarios were owner-confirmed on Redmi Note 12 / Android 15 (Issue #72). Broader physical playback/background-policy checks and Android Auto DHU/car validation remain separately unverified; Android Auto is deferred by owner decision.

## Completed implementation phases

1. **#26 — Offline file ownership:** merged in PR #32. Library membership removal is separate from explicit downloaded-file deletion.
2. **#27 — Source-aware download concurrency:** merged in PR #33. State, progress, errors, cancellation and mutexes use source identity.
3. **#28 — Catalog parser and HTTP behavior:** merged in PR #34. Legacy parser and repository tests cover valid/invalid JSON, local HTTP responses and failure behavior.
4. **#29 — Catalog UI and explicit Library action:** merged in PR #35. Play, Add to Library and Download have independent semantics; Room schema v3 records membership; schema v4 adds persistent download task records and indexes.
5. **#30 — Integrated Catalog/Library/Download/Playback regression:** merged in PR #30. Cross-layer tests cover browse/Play/Add/reopen, download failure/retry/delete, cancellation, partial transfer cleanup, low-storage guard, source collision and local import.
6. **#31 — Documentation, versioning and release readiness:** merged in PR #36. Release signing and device-test limitations remain explicit.

## Current phase

7. **#14 — Provider-neutral Catalog API v1 contract: CLIENT CONTRACT AND LOCAL PUBLISHING BASELINE ESTABLISHED; production decisions deferred.**
   - Versioned JSON index and podcast-detail resources.
   - Stable source/episode identity and immutable HTTPS media metadata.
   - ETag/Last-Modified conditional cache behavior.
   - Hosting provider, account, domain, bucket, database, paid plan and deployment remain deferred until product completion and publication readiness.
   - PR #37 established the owner-approved provider-neutral direction; PRs #54–#64 implemented the client and local publishing workflow. No production provider or spending decision is approved.
   - Remaining work for #14 is publication-stage operational decision-making: provider/region/cost, production-origin validation, backup/retention, RPO/RTO and restore ownership. Do not provision infrastructure now.
   - See [Catalog API v1 and hosting decision](CATALOG-API-DECISION.md).

8. **#15 — Hosted Catalog client, streaming and offline download: IMPLEMENTATION COMPLETE; OWNER DEVICE VALIDATION PENDING.**
   - PR #54 merged: strict API v1 index/detail parsing and local HTTP detail fetching.
   - PR #55 merged: expected byte length and SHA-256 validation before download promotion; failed/cancelled partial files are removed.
   - PR #56 merged: ETag/Last-Modified conditional GET and cached-body reuse after HTTP 304.
   - PR #62 merged: Retry-After delta-seconds and HTTP-date parsing, actionable download wait state, and localhost HTTP 503 coverage. PR CI Run #462 and post-merge Run #463 passed.
   - PR #63 merged: strong-ETag Range/If-Range resume, exact Content-Range validation, safe restart on 200, fail-closed 416 handling, whole-file SHA-256 validation, metadata cleanup and offline/network regression tests. PR CI Run #483 and post-merge Run #484 passed on merge SHA `7acce221a50e1766e2f4247b706a3c9d1bdd0435`.
   - Remaining: optional persistent Catalog cache across process restarts and owner-run physical-device/network/background verification. Production-origin Range behavior and physical-device streaming seek have not been verified. Same-origin redirect enforcement and Catalog revision consistency are implemented.
   - All implementation and tests must remain independent of a paid or production hosting service.

9. **#16 — Publishing workflow and content operations: COMPLETE (LOCAL ONLY).**
   - PR #64 merged: local-only CLI supports draft, validate, separate review approval, publish/unpublish, monotonic rollback, backup/restore and media integrity checks.
   - Ten Python standard-library tests run alongside Android unit tests in CI; PR and post-merge CI passed.
   - No network server, provider, production credential, upload destination, paid resource or real publication was created.

10. **#85 — Explore v2: COMPLETE; CLOSED AFTER OWNER ACCEPTANCE.**
   - PRs #87 and #90 delivered Explore v2; corrective PR #91 was squash-merged on 2026-12-11.
   - PR #91 head CI Run #801 passed on exact head SHA `17274f13e6858ce1e421fbe381f910537b4ad333`; its unit suite reported 241/241 passing, including Explore and Podcast Detail regressions.
   - Main after merge: `3f719e12802d8c92247888b73f889367144f3c43`. Issue #85 was subsequently closed after owner-confirmed physical acceptance of categories, collections, episodes, playback and download flows. The main baseline after PR #93 is `04688122df22274457452f8044bfacedbae29e71`; post-merge Android CI Run #48863582369 passed on this exact SHA. This does not imply Android Auto validation.

## Product and hosting boundary

- Local imports, Library, playback history and downloaded files must remain usable without network or Catalog availability.
- Online Catalog is an additional source; it must not create implicit Library membership or delete local files when content is unpublished.
- Development and CI use fixtures, fake repositories and localhost HTTP servers.
- No hosting provider, account, storage bucket, database, domain, paid service, production deployment or publishing credential is authorized in the current phase.
- Hosting cost estimates and provider comparisons will be refreshed only when real content volume and usage are known, immediately before publication planning.

## Project completion vs production release

Completing #15 and #16 means the product workflow is implemented and tested against local/mock infrastructure. It does **not** imply production signing, public release, Play Store publication, production hosting or approval of paid infrastructure. Those require separate owner decisions.

## Execution rules

- Follow: Inspect → Implement → Test → Commit → Push → PR → CI → Review → Merge → Final Verify.
- Re-check main SHA, issue scope, PRs and CI before changes.
- A PASS applies only to the exact SHA tested.
- Merge only after all required PR checks are green.
- Do not infer physical-device results from CI or Robolectric.
- Do not create, expose or commit keystores/secrets.
- Do not enable paid services or publish publicly without explicit approval.


## Post-PR #93 main verification

- PR #93 release-readiness documentation reconciliation was merged on 2026-12-11; merge commit / current main baseline: `04688122df22274457452f8044bfacedbae29e71`.
- Post-merge Android CI Run #48863582369: **SUCCESS** on exact merge SHA `04688122df22274457452f8044bfacedbae29e71`; Unit Tests and Build APKs jobs both completed successfully.
- This update records the verified main baseline only. It does not change application code, release-signing state, asset/license findings, production hosting status or outstanding physical-device validation.
