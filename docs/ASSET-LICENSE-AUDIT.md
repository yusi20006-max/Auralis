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
| Vazirmatn typography | `AuralisFont.kt` requests the Vazirmatn family through Compose's downloadable Google Fonts provider (`com.google.android.gms.fonts`); the repository tree contains no bundled TTF/OTF font binary. The code defines Normal, Medium, SemiBold and Bold weights and relies on system sans fallback when the provider is unavailable. The upstream Vazirmatn project identifies OFL-1.1. | **DOWNLOADABLE FONT; EXACT RESOLVED BINARY/VERSION NOT PINNED** | This is not a bundled-font package inventory. The exact font revision delivered by the provider at runtime is not recorded by the app. Preserve the upstream OFL notice and verify the applicable notice/attribution requirements for the exact provider-delivered version before redistribution or bundling. |
| AndroidX, Kotlin, Compose, Media3, Room, Coil and other dependencies | Dependencies declared in `app/build.gradle.kts`; no complete transitive inventory in this audit | **THIRD-PARTY NOTICE INVENTORY INCOMPLETE** | Generate and review the license inventory for the exact release dependency graph. |

## External license references

- Vazirmatn upstream project and OFL-1.1 declaration: https://github.com/rastikerdar/vazirmatn
- SIL Open Font License 1.1 text and guidance: https://openfontlicense.org/

The upstream font license identification does not prove which exact font binary/version the app loads at runtime.

## Catalog hosting distinction

`CatalogConfig.catalogUrl` currently points to the repository's raw GitHub JSON file at `docs/catalog.json`. This is a GitHub-hosted static catalog, not a production backend, managed publishing service, object store, CDN contract, or guarantee of production availability. The audio URLs in the current JSON are separately hosted Google Drive files.

Production Catalog/API, hosting provider, paid infrastructure, and publishing operations remain separate decisions under Issues #14–#16 and require owner approval.

## Current release gate status (2026-12-12)

The owner-created audio and brand assets listed above are recorded as owner-declared, not as third-party assets awaiting a license from another party. The owner has confirmed that the current six Catalog episodes and official launcher PNG are final and must be retained.

The following items remain separate release checks:

1. The production `CatalogRepository` has no legacy sample-audio fallback at the audited main baseline (`4b27cd9`). Explicit fixtures under `app/src/test` are test-only and are not runtime seed content. Keep those fixtures isolated; review any future change that would package or expose third-party test media in production.
2. Exact Vazirmatn runtime/package version and required notices are not verified.
3. Complete third-party dependency license/notice inventory is not yet available.
4. Production signing configuration and owner-provided keystore are not configured.
5. Production Catalog hosting, deployment, backups, and operational costs remain deferred.
6. Android Auto DHU and physical car acceptance remain NOT RUN / DEFERRED.
7. Broad physical Media3 playback/background/system-control validation remains outstanding unless separately confirmed.

A passing CI run does not clear these independent release checks. A CI Release APK without owner-provided signing configuration remains debug-signed.

## Release gate

- Keep the software license and creative-content ownership policy separate.
- Do not delete or replace the owner-confirmed Catalog audio or official launcher icon without explicit owner approval.
- Do not treat attribution as permission to reuse owner-created media.
- Keep third-party materials under their actual respective licenses.
- Keep test-only third-party media isolated from production; verify font notices, dependency notices, signing, hosting, and deferred device acceptance before any public production release.

No Catalog JSON, audio file, cover, icon image, installer script, or application source file was modified as part of this documentation update.
