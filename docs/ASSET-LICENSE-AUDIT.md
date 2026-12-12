# Asset and license audit
# ممیزی مالکیت محتوا و مجوزها

Audit date / تاریخ ممیزی: 2026-12-12  
Scope: repository license, owner-created media and brand assets, typography, Catalog content, and Android dependencies. This is a project ownership record, not a legal opinion or independent verification of authorship.

## Owner declaration / اعلام مالکیت

The project owner has expressly confirmed that the Auralis audio files, icons, covers, and other creative assets produced for the project are created by the owner and legally owned by the owner. The current Catalog audio and the committed official launcher PNG are not to be deleted or replaced as part of this documentation work.

مالک پروژه صراحتاً اعلام کرده است که فایل‌های صوتی، آیکون‌ها، کاورها و سایر آثار خلاقانه‌ای که برای Auralis تولید کرده، ساخته خود او و از نظر حقوقی متعلق به او هستند. فایل‌های صوتی فعلی کاتالوگ و تصویر رسمی لانچر که در مخزن ثبت شده‌اند، در این اصلاح مستندات نباید حذف یا جایگزین شوند.

This is an owner declaration recorded in the repository. It is not represented as an independent forensic or legal audit of authorship.

این مورد ثبت اعلام مالک است و نباید به‌عنوان بررسی مستقل قضایی یا کارشناسیِ پدیدآورندگی تعبیر شود.

## Findings / یافته‌ها

| Asset / component | Current evidence / شواهد فعلی | Status / وضعیت | Notes / توضیحات |
|---|---|---|---|
| Software source and software documentation | Root `LICENSE` | **PROPRIETARY SOFTWARE** | The software remains All Rights Reserved. Its license scope is separated from owner-created creative media by `COPYRIGHT.md`. |
| Content ownership policy | Root `COPYRIGHT.md` | **OWNER POLICY RECORDED** | Bilingual Persian and English policy. Attribution alone does not grant permission; prior written permission is required for use outside the owner's authorization. |
| Official launcher PNG | `scripts/icon-assets/brand-icon.png`; owner confirms it is the final official icon and confirms ownership of project-created icons | **OWNER-DECLARED; CANONICAL ASSET PRESENT** | Do not delete or replace. The installer prefers this committed local PNG. The dormant CDN fallback remains in the script if the local asset is absent; this documentation change does not modify installer behavior. |
| In-repository vector launcher mark | `app/src/main/res/drawable/ic_launcher_foreground.xml`; owner confirms project icons are owner-created | **OWNER-DECLARED** | No vector artwork was changed in this update. |
| Current Catalog audio | `docs/catalog.json`: six “ماشاءالله خان” episodes, each marked `isAiGenerated: false`, with Google Drive download URLs; owner confirms these are final owner-created files | **OWNER-DECLARED; KEEP AS-IS** | Do not delete, replace, rewrite, or change the URLs as part of this policy update. Public availability in the Catalog does not grant third parties permission to reuse the recordings. |
| Current remote cover art | Current Catalog podcast has `coverUrl: null` | **NO REMOTE COVER IN CURRENT JSON** | Any future owner-created cover is covered by `COPYRIGHT.md`. Audit third-party artwork separately if introduced. |
| Legacy built-in sample audio | At main SHA `4b27cd9b548275c3df56f9dff02213a5cb2a39fd`, `CatalogRepository.kt` contains no `SAMPLE_EPISODES` fallback or SoundHelix / ExoPlayer sample-media URLs. PR #98 removed legacy sample Catalog data from the production initial state; explicit fixtures are under `app/src/test`. | **NOT PRESENT IN CURRENT MAIN** | The previous audit entry describing a production fallback was stale and is corrected here. Test fixtures are not runtime seed content. |
| Vazirmatn typography | `AuralisFont.kt` requests the Vazirmatn family through Compose's downloadable Google Fonts provider (`com.google.android.gms.fonts`); the repository tree contains no bundled TTF/OTF font binary. The code defines Normal, Medium, SemiBold and Bold weights and relies on system sans fallback when the provider is unavailable. The upstream Vazirmatn project identifies OFL-1.1. | **BUNDLED; VERSION PINNED TO v33.003** | Source tag: `https://github.com/rastikerdar/vazirmatn/tree/v33.003`. Upstream copyright: 2015 The Vazirmatn Project Authors. License: SIL Open Font License 1.1. Font files are unmodified upstream binaries. The app no longer requests the font from Google Fonts. |
| AndroidX, Kotlin, Compose, Media3, Room, Coil and other Release runtime dependencies | PR #105 CI run `48925066903`, head SHA `e17e64bbf4059cba3b326ff977f771cb7da043ed`; generated artifact `auralis-release-dependency-license-inventory` (artifact ID `16595771012`, SHA-256 `94b19acfac15c4464e7898c15ec39cc74ded7ad5b541a117345b8b29bf1f591f`). The report covers the resolved `releaseRuntimeClasspath`. | **INVENTORY GENERATED; METADATA REVIEWED, NOT LEGAL APPROVAL** | The JSON report lists 134 unique module/version coordinates. All 134 have license names and license-text URLs. The names normalize to Apache License 2.0 / SPDX `Apache-2.0` (four equivalent metadata spellings). No dependency has missing license-name or license-text-URL metadata. Nine records lack a project/module URL: eight `androidx.media3:media3-*` modules at 1.8.0 and `com.google.guava:listenablefuture:9999.0-empty-to-avoid-conflict-with-guava`. The report ZIP also contains six embedded AndroidX `LICENSE.txt` copies and one OkHttp public-suffix `NOTICE`. The report has zero imported modules. This is evidence from the CI-resolved graph, not an independent legal review of each license text, binary, notice obligation, or runtime-delivered font. |

## Dependency inventory evidence / شواهد فهرست وابستگی‌ها

The report was generated by Gradle License Report 3.1.6 for `releaseRuntimeClasspath`, with HTML, JSON and CSV renderers. It was generated during the PR #105 CI build and uploaded as a GitHub Actions artifact with 30-day retention.

- Workflow run: https://github.com/yusi20006-max/Auralis/actions/runs/48925066903
- Artifact name: `auralis-release-dependency-license-inventory`
- Artifact ID: `16595771012`
- Artifact SHA-256: `94b19acfac15c4464e7898c15ec39cc74ded7ad5b541a117345b8b29bf1f591f`
- Reported dependency records: 134; unique module/version coordinates: 134.
- License metadata: 134/134 records have a license name and license-text URL; all identify Apache License 2.0 under equivalent metadata labels.
- Missing project/module URLs: 9 (eight Media3 1.8.0 modules and Guava `listenablefuture`).
- Embedded notices in the ZIP: six AndroidX `LICENSE.txt` files and one OkHttp `NOTICE`.
- Imported modules: 0.

The artifact is a point-in-time inventory of the resolved release runtime graph at PR #105 head SHA. It does not prove that every license text is reproduced in the APK, that all notice obligations have been fulfilled in the distributed application, or that the downloadable Vazirmatn font revision is pinned. Keep the generated artifact as audit evidence and regenerate it when the release dependency graph changes. Do not infer legal approval solely from a detected license label or URL.

## Release APK notice inspection / بررسی اعلان‌های APK نسخهٔ Release

The CI Release APK artifact from PR #105 was downloaded and inspected as a ZIP/APK. Artifact: `auralis-release-apk` (workflow run `48925066903`, artifact ID `16595501259`, artifact ZIP SHA-256 `4de1fe198d0afc05e14a346b122215a512c880416ccd2f24eeebb76d155bb0df`). The contained `app-release.apk` SHA-256 is `7a1e6d55245421b34cfa40ea15dc0f9119cfab6d299b88de4f3417278fea1fd1`.

The inspected APK contains six Apache License 2.0 text files under `META-INF/androidx/**/LICENSE.txt` (annotation, collection, collection-ktx, lifecycle-common, lifecycle-common-java8, and room-common) and `okhttp3/internal/publicsuffix/NOTICE`. The OkHttp notice states that `publicsuffixes.gz` is compiled from the Public Suffix List and identifies Mozilla Public License 2.0 as applying to that data. This is a component/data notice and should not be misreported as changing the reported license of the whole OkHttp module. It is an important reason to retain and review bundled NOTICE material separately from dependency-level license labels.

No TTF/OTF font file was found in the inspected APK. The application source still requests Vazirmatn dynamically through Google Fonts; the exact delivered font revision is not captured in this APK artifact. This inspection confirms the listed license/notice files are packaged in this specific CI APK. User-accessible notice presentation was subsequently added by PR #108 at Settings → About; that screen is a summary with online source links, not a claim that full license texts are bundled offline or that all legal obligations are satisfied. The APK signature was not independently verified in this inspection environment.

APK evidence is tied to the PR #105 build and is not a substitute for inspecting the final release candidate. Repeat this inspection against the exact APK intended for distribution after dependency, font, and signing decisions are finalized.

## External license references

- Vazirmatn upstream project and OFL-1.1 declaration: https://github.com/rastikerdar/vazirmatn
- SIL Open Font License 1.1 text and guidance: https://openfontlicense.org/
- Apache License 2.0: https://www.apache.org/licenses/LICENSE-2.0

The bundled font files are the unmodified upstream v33.003 binaries. The complete upstream OFL-1.1 text and AUTHORS attribution are packaged in the APK as Android raw resources. The app uses four static weights matching its existing Compose typography configuration.

## Catalog hosting distinction

`CatalogConfig.catalogUrl` currently points to the repository's raw GitHub JSON file at `docs/catalog.json`. This is a GitHub-hosted static catalog, not a production backend, managed publishing service, object store, CDN contract, or guarantee of production availability. The audio URLs in the current JSON are separately hosted Google Drive files.

Production Catalog/API, hosting provider, paid infrastructure, and publishing operations remain separate decisions under Issues #14–#16 and require owner approval.

## Current release gate status (2026-12-12)

The owner-created audio and brand assets listed above are recorded as owner-declared, not as third-party assets awaiting a license from another party. The owner has confirmed that the current six Catalog episodes and official launcher PNG are final and must be retained.

The following items remain separate release checks:

1. The production `CatalogRepository` has no legacy sample-audio fallback at the audited main baseline (`4b27cd9`). Explicit fixtures under `app/src/test` are test-only and are not runtime seed content. Keep those fixtures isolated; review any future change that would package or expose third-party test media in production.
2. Exact Vazirmatn runtime/package version and required notices are not verified.
3. The Release runtime dependency inventory has been generated and reviewed at the metadata level (134/134 records declare Apache-2.0-equivalent license metadata). The inspected CI APK packages six AndroidX Apache-2.0 LICENSE files and an OkHttp Public Suffix List NOTICE referencing MPL-2.0; user-accessible notice presentation and final release-candidate compliance remain unverified. Regenerate the inventory and reinspect the APK when dependencies change.
4. Production signing configuration and owner-provided keystore are not configured.
5. Production Catalog hosting, deployment, backups, and operational costs remain deferred.
6. Android Auto DHU and physical car acceptance remain NOT RUN / DEFERRED.
7. Broad physical Media3 playback/background/system-control validation remains outstanding unless separately confirmed.

A passing CI run does not clear these independent release checks. A CI Release APK without owner-provided signing configuration remains debug-signed.

## Current release gate status (2026-12-12, after PR #108)

The owner-created audio and brand assets listed above are recorded as owner-declared, not as third-party assets awaiting a license from another party. The owner has confirmed that the current six Catalog episodes and official launcher PNG are final and must be retained.

1. The production `CatalogRepository` has no legacy sample-audio fallback at the audited main baseline. Explicit fixtures under `app/src/test` are test-only and are not runtime seed content.
2. Exact Vazirmatn runtime/package version remains **NOT VERIFIED / NOT PINNED**. The app still uses the downloadable Google Fonts provider; no font binary was bundled or changed.
3. The Release runtime dependency inventory records 134/134 coordinates with Apache-2.0-equivalent license metadata. PR #107 inspected a PR #105 CI APK and found six AndroidX Apache-2.0 LICENSE files plus an OkHttp NOTICE identifying MPL-2.0 for Public Suffix List data.
4. **User-accessible notice presentation is now implemented:** PR #108 added a Persian Open Source Licenses page reachable from Settings → About. It summarizes the dependency metadata, the scoped Public Suffix List notice and Vazirmatn OFL-1.1 attribution/status. Official source/license links open online; full license texts are not claimed to be bundled offline.
5. The inspected APK was built from PR #105, not the final release candidate. Final-candidate APK contents and signature remain **NOT VERIFIED**; signature inspection was unavailable during the prior audit.
6. Production signing configuration and owner-provided keystore are not configured.
7. Production Catalog hosting, deployment, backups and operational costs remain deferred.
8. Android Auto DHU and physical-car acceptance remain **NOT RUN / DEFERRED**.
9. Broad physical Media3 playback/background/system-control validation remains outstanding unless separately confirmed.

PR #108 head CI passed on exact SHA `3805de4addb98af4d5656e33bd1e3103fcae3fc5` (Run #847). Post-merge main CI Run #848 on merge commit `0de8f97bb6f2746bfd831385e0650b48d05a9d4b` was still in progress when this status was prepared; do not mark it successful until completed.

A passing CI run does not clear these independent release checks. A CI Release APK without owner-provided signing configuration remains debug-signed.

## Release gate

- Keep the software license and creative-content ownership policy separate.
- Do not delete or replace the owner-confirmed Catalog audio or official launcher icon without explicit owner approval.
- Do not treat attribution as permission to reuse owner-created media.
- Keep third-party materials under their actual respective licenses.
- Keep test-only third-party media isolated from production; verify font notices, dependency notices, signing, hosting, and deferred device acceptance before any public production release.

No Catalog JSON, audio file, cover, icon image, installer script, or application source file was modified as part of this documentation update.
