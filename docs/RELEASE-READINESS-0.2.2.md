# Auralis v0.2.2 — Release readiness audit

**Audit date:** 2026-12-12  
**Repository:** `yusi20006-max/Auralis`  
**Current main:** `2b67646628a930e939d8a33d0b6498d8e5fbc9a9`  
**Application-code baseline:** `2734108d1c6a0fe1f7cfddc17b7a9b821caebf8f`  
**Decision:** Release readiness is **NOT YET ACCEPTED**. No production release is authorized by this audit.

## 1. Version identity

| Item | Verified value |
|---|---|
| Application ID | `com.auralis.app` |
| versionName / versionCode | `0.2.2 / 4` |
| minSdk | `26` |
| compileSdk / targetSdk | `36 / 36` |
| Room schema | `4` |
| Current main | `2b67646628a930e939d8a33d0b6498d8e5fbc9a9` |
| App-code SHA represented by Run #868 | `2734108d1c6a0fe1f7cfddc17b7a9b821caebf8f` |

PR #113 is documentation-only, so the app code in current main remains the code built by Run #868.

## 2. PR and CI evidence

| PR | Change / disposition | Exact evidence |
|---|---|---|
| [#110](https://github.com/yusi20006-max/Auralis/pull/110) | Pinned Vazirmatn v33.003 bundled; merged as `b72522e9113e45f8afb498a98dae694f5b7acebc` | PR-head Run #853: Unit tests + Build APKs **SUCCESS**; post-merge Run #854 **SUCCESS** |
| [#112](https://github.com/yusi20006-max/Auralis/pull/112) | HTTP(S) streaming recovery and Pause-safe cancellation; merged as `2734108d1c6a0fe1f7cfddc17b7a9b821caebf8f` | PR-head Run #867: both jobs **SUCCESS**; post-merge Run #868: both jobs **SUCCESS** |
| [#113](https://github.com/yusi20006-max/Auralis/pull/113) | Documentation-only physical acceptance record; merged as `2b67646628a930e939d8a33d0b6498d8e5fbc9a9` | PR-head Run #869: Unit tests + Build APKs **SUCCESS**; CodeRabbit **SKIPPED**. Post-merge Run #870: all five checks **SUCCESS** |
| [#77](https://github.com/yusi20006-max/Auralis/pull/77) | Closed, not merged; stale test catalog/URL override | Current main already contains the redirect implementation and tests |
| [#78](https://github.com/yusi20006-max/Auralis/pull/78) | Closed, not merged; duplicate test fixture plus timestamp/CI trigger | Actual diff did not include Downloads UI; it was based on stale `feature/external-media-redirects` |

### Draft PR disposition

PR #77 and #78 both targeted the old `feature/external-media-redirects` base, which diverged from current main. Their remaining app-build change switched the default Catalog URL to a branch-hosted test catalog, and their content change added two temporary external-audio episodes. The Google Drive HTTPS host allowlist and no-strong-ETag restart behavior, including unit tests, are already present in current main. Both PRs were therefore closed with explanatory comments and **not merged**. No approved Catalog data or audio was changed.

## 3. Run #868 Release APK inspection

**Workflow:** [Run #868](https://github.com/yusi20006-max/Auralis/actions/runs/48966634360)  
**Run ID:** `48966634360`  
**Head SHA:** `2734108d1c6a0fe1f7cfddc17b7a9b821caebf8f`  
**Artifact:** `auralis-release-apk`, ID `16613790853`

| Inspection | Result |
|---|---|
| Artifact ZIP SHA-256 | `bf6057d5be60018404f8cd6eb1f95587689d51049b612ca8c8ae864d09670f55` |
| Extracted APK SHA-256 | `aa09e4e8cb8b724060a7c876bf588a15c938199388a65b12f972b06625eac20b` |
| ZIP integrity | **PASS** |
| APK ZIP integrity | **PASS** |
| APK entries | 253 |
| Package/version from decoded binary manifest | `com.auralis.app`, `0.2.2`, versionCode `4` |
| Vazirmatn resources | Four TTF files present |
| Font attribution/license | Full OFL-1.1 and AUTHORS text present |
| APK v2 cryptographic verification | **PASS**, manually recomputed v2 content digest and verified RSA signature with OpenSSL |
| Official Android `apksigner` | **NOT RUN**, unavailable in inspection environment |

### Signing result

The APK v2 certificate Subject is `CN=Android Debug, O=Android, C=US`. SHA-256 certificate fingerprint:

`6A:B6:C8:D3:30:E1:BA:89:2C:B8:87:C8:41:19:2B:B2:60:23:86:61:35:B8:06:CB:9A:DA:AD:80:A6:87:4B:28`

The signature is cryptographically valid, but it is a self-signed **Debug** certificate. The Release build configuration falls back to the Debug signing config when `keystore.properties` is absent. **Production signing is not configured.** This APK is not a production-signed release candidate.

### Font and dependency notices

- PR #110 pins upstream Vazirmatn tag `v33.003` and bundles unmodified Regular, Medium, SemiBold and Bold TTFs.
- APK resource table includes `vazirmatn_regular`, `vazirmatn_medium`, `vazirmatn_semibold`, `vazirmatn_bold`, `vazirmatn_ofl` and `vazirmatn_authors`.
- The Run #868 dependency inventory contains **133** dependency records and **0** imported modules. All 133 records have Apache-2.0 license metadata.
- The packaged OkHttp Public Suffix List NOTICE identifies that data as subject to MPL-2.0. This notice is scoped to the Public Suffix List data, not the whole OkHttp module.
- Dependency metadata and packaged notices are evidence for review, not independent legal approval.

## 4. Physical-device evidence and the single-build gap

All results below are owner-reported. CI is not substituted for physical testing.

| Test group | Build identity | Device / OS | Results |
|---|---|---|---|
| Download Manager, Issue #72 | APK version/SHA not recorded | Redmi Note 12 / Android 15 | Five scenarios **PASS**: interrupted transfer preserves partial; force-stop/reopen restores queue; reconnect resumes; completed file plays offline with server off; Library membership requires explicit action |
| General playback | Run #854 Release APK, SHA-256 `9494397ab99faa5a1f8fab8e6bfe8fefd67fce2559a0c019ea5d5498b796c6c8` | Device details not captured in the Issue #17 record | Continuity **PASS**; streaming seek **PASS**; background/screen-off **PASS**; offline downloaded playback **PASS**. Automatic network recovery **FAIL** on this pre-fix build; manual Play **PASS** |
| Network recovery | Run #868 Release APK, SHA-256 `aa09e4e8cb8b724060a7c876bf588a15c938199388a65b12f972b06625eac20b` | Redmi Note 12 / Android 15 | Automatic recovery after network returns **PASS**; Pause prevents automatic restart **PASS**; manual Play resumes **PASS** |

**Conclusion:** There is not yet a single physical APK run that has passed the complete applicable matrix. The Run #854 general playback tests predate the network-recovery fix; the Run #868 physical acceptance covered the three network-recovery assertions, not a full retest of all earlier playback and Download Manager scenarios. The five Issue #72 Download Manager results also lack the exact installed APK SHA.

## 5. Required consolidated physical retest

Use the exact Run #868 APK above. Record the device, Android build, install date and APK SHA in the test report.

### Playback
- [ ] Continuous playback and playback controls.
- [ ] Streaming seek forward and backward.
- [ ] Background playback and screen-off playback.
- [x] Network interruption followed by network restoration, without pressing Pause: **PASS on Run #868**.
- [x] Pause while offline, restore network, verify no automatic start: **PASS on Run #868**.
- [x] Manual Play after the Pause scenario: **PASS on Run #868**.
- [ ] Offline playback of a completed download.

### Download Manager
- [ ] Interrupt a download and verify partial data is preserved.
- [ ] Force-stop/reopen the app and verify queue recovery.
- [ ] Reconnect and verify resume/Range plus final integrity.
- [ ] Complete a download, stop the local origin/server, and play offline.
- [ ] Verify download completion does not add to Library automatically; explicit Add to Library works.

Only the three checked network-recovery assertions are currently accepted on Run #868. The unchecked items are **NOT RUN on that exact APK**; older PASS results remain valid only for their own recorded scope/build.

## 6. Deferred and unauthorized scope

- Android Auto Issues #38 and #44: deferred to the next app version. DHU, vehicle and Android for Cars quality tests: **NOT RUN**.
- Production signing / keystore / signing secrets: **NOT CONFIGURED** and require separate owner approval.
- Production Catalog provider, bucket/domain/database, hosting costs, production deployment and real publishing: **DEFERRED / NOT AUTHORIZED**.
- Public release / Play Store submission: **NOT AUTHORIZED**.

## 7. Release decision

**Auralis 0.2.2 is not yet accepted as release-ready.**

Remaining product gate: run the consolidated physical matrix on the exact Run #868 APK and record all results against its SHA. Remaining distribution gate: production signing configuration and a newly built, inspected, production-signed APK, only after explicit owner approval. Android Auto and production hosting remain outside the current authorized scope.

No production signing, hosting, spending, publishing, or Play Store action was performed as part of this audit.
