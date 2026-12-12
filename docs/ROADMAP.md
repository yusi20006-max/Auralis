## Current status — 2026-12-12: network recovery physically accepted

- Current `main` baseline before this documentation-only change: `2734108d1c6a0fe1f7cfddc17b7a9b821caebf8f` (PR #112 merge).
- PR #112 implements HTTP(S) streaming recovery after a validated network returns and cancels pending recovery when the user pauses.
- PR-head CI Run #867 on `bdc3dfea306346112e6e1948fe4f7e2564fb0144`: Unit tests and Build APKs **SUCCESS**.
- Post-merge CI Run #868 on the exact merge SHA above: Unit tests and Build APKs **SUCCESS**.
- Owner-reported physical validation of the Run #868 release APK on Redmi Note 12 / Android 15:
  - Automatic playback recovery after internet returns, without Pause: **PASS**.
  - No automatic playback after Pause while offline and subsequent network restoration: **PASS**.
  - Manual Play after that Pause scenario resumes playback: **PASS**.
- Decision: **Network Playback Recovery ACCEPTED (PASS)** for the tested build/device/OS. This is physical-device acceptance, not a claim of universal device compatibility.
- Detailed evidence: [Network playback recovery acceptance](NETWORK-RECOVERY-ACCEPTANCE.md).
- This acceptance does not change overall release readiness. Android Auto #38/#44 remain deferred; DHU/vehicle tests remain **NOT RUN**. Production signing, hosting, paid infrastructure and public release remain **DEFERRED / NOT AUTHORIZED**.

---

## Current version status — 2026-12-12 (authoritative update after PR #108)

- Current `main` baseline: `0de8f97bb6f2746bfd831385e0650b48d05a9d4b`, squash-merge commit for PR #108.
- PR #108 adds a Persian in-app Open Source Licenses page reachable from Settings → About. Its exact PR head `3805de4addb98af4d5656e33bd1e3103fcae3fc5` passed Android CI Run #847: Unit tests and Build APKs both **SUCCESS**.
- Post-merge Android CI Run #848 on the exact merge commit `0de8f97bb6f2746bfd831385e0650b48d05a9d4b` is **IN PROGRESS** at the time of this update. Do not mark post-merge CI green until both jobs finish successfully.
- PR #107 records inspection of the PR #105 CI Release APK: six AndroidX Apache-2.0 LICENSE files and an OkHttp NOTICE for Public Suffix List data under MPL-2.0. This inspection was not the final release candidate and did not verify APK signature.
- PR #105/#106/#107 generated and documented a Release runtime dependency inventory of 134 unique module/version coordinates. All 134 records have Apache-2.0-equivalent license metadata; this is metadata evidence, not independent legal approval.
- The in-app notice page summarizes Apache-2.0 dependency metadata, the narrowly scoped MPL-2.0 Public Suffix List data notice, and Vazirmatn OFL-1.1 attribution/status. Full license/source texts are linked online; they are not claimed to be bundled offline.
- Exact Google Fonts-delivered Vazirmatn binary/version remains **NOT PINNED**. No font binary was bundled or changed.
- No Catalog entries, approved audio, artwork, launcher icon, hosting, production settings, signing keys or secrets changed in PR #108.
- Existing approved Catalog remains unchanged: 2 collections and 11 episodes: `mashallah-khan` (6) and `fahrenheit-451` (5). Owner-approved audio and official launcher icon remain protected.
- Android Auto remains **MOVED TO THE NEXT APP VERSION** by owner decision. Issues #38 and #44 remain open; DHU/car tests remain **NOT RUN**.
- Current version remains app version **0.2.2**, versionCode **4**, Room schema **4**. Explore v2 / Issue #85 remains owner-accepted and closed.
- Current-version release readiness is **NOT YET COMPLETE**. Outstanding items: exact runtime font version/notice verification; inspect the exact final release-candidate APK and its signature; owner-run physical playback/network/background validation beyond confirmed Download Manager scenarios; disposition of isolated Draft PRs #77/#78; production signing configuration.
- Hosting/provider selection, paid infrastructure, production publishing and public release remain **DEFERRED / NOT AUTHORIZED**.
- Issue #17 remains the central roadmap tracker; Issue #24 remains the architecture contract reference. Deferred work and unrun physical tests must not be reported as completed.

# Auralis Roadmap




## Previous verified status — superseded by the 2026-12-12 PR #101 update above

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
