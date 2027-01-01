<p align="center">
  <img src="docs/screenshots/overall.png" alt="اورالیس — همراه شنیداری شما؛ نمای کلی صفحه‌های کتابخانه، کاوش، پخش‌کننده، دانلودها و پروفایل" width="100%">
</p>

<h1 align="center">اورالیس (Auralis)</h1>

<p align="center" dir="rtl">
  <strong>پخش‌کنندهٔ پادکست و صدای آفلاین‌محور برای اندروید</strong>
</p>

<p align="center" dir="rtl">
  <a href="https://cafebazaar.ir/app/com.auralis.app">کافه‌بازار</a> ·
  <a href="#مستندات">مستندات</a> ·
  <a href="docs/android-auto.md">Android Auto</a> ·
  <a href="docs/PRIVACY-POLICY.md">حریم خصوصی</a> ·
  <a href="LICENSE">لایسنس</a>
</p>

<p align="center" dir="rtl">
  <strong>فارسی</strong> · <a href="README.en.md">English</a>
</p>

**اورالیس** یک پخش‌کنندهٔ پادکست و صدای آفلاین‌محور برای اندروید است: فیدهای RSS و Atom خود را مشترک شوید، قسمت‌های کاتالوگ را ببینید و پخش کنید و فایل‌های صوتی دستگاه را بدون اینترنت گوش دهید. رابط کاربری فارسی و راست‌به‌چپ است و اعضای کتابخانه، پیشرفت پخش و دانلودها روی خود دستگاه می‌مانند.

<table dir="rtl">
<tr>
  <td width="33%" align="center" valign="top">
    <strong>دریافت از کافه‌بازار</strong>
    <p>نسخهٔ ۰.۵.۰ (کد ۶) — منتشرشده در کافه‌بازار</p>
    <a href="https://cafebazaar.ir/app/com.auralis.app"><strong>رفتن به کافه‌بازار ←</strong></a>
  </td>
  <td width="33%" align="center" valign="top">
    <strong>ویدیوی معرفی</strong>
    <p>نمای کوتاهی از محیط برنامه</p>
    <a href="Auralis_Intro_Minimal_FullHD.mp4"><strong>تماشای ویدیو ←</strong></a>
  </td>
  <td width="33%" align="center" valign="top">
    <strong>ساخت از سورس</strong>
    <p>با Gradle بسازید و تست کنید</p>
    <a href="#build-and-test"><strong>دستورهای ساخت ←</strong></a>
  </td>
</tr>
</table>

## تصاویر محیط برنامه (Screenshots)

<table dir="rtl">
<tr>
  <td width="50%" align="center" valign="top">
    <img src="docs/screenshots/player.png" alt="پخش‌کنندهٔ اورالیس با جلد قسمت، نوار پیشرفت، کنترل پخش، سرعت‌های ۰٫۷۵x تا 2x و پرش ۱۰ ثانیه‌ای" width="100%"><br>
    <sub><b>پخش‌کننده</b> — کنترل پخش، سرعت دلخواه (۰٫۷۵x تا 2x) و پرش ۱۰ ثانیه‌ای</sub>
  </td>
  <td width="50%" align="center" valign="top">
    <img src="docs/screenshots/explore.png" alt="صفحهٔ کاوش اورالیس با دسته‌بندی‌های موضوعی و افزودن فید RSS و Atom" width="100%"><br>
    <sub><b>کاوش</b> — دسته‌بندی‌های موضوعی، افزودن فید RSS/Atom و وارد کردن فایل صوتی</sub>
  </td>
</tr>
<tr>
  <td width="50%" align="center" valign="top">
    <img src="docs/screenshots/library.png" alt="کتابخانهٔ اورالیس با زبانه‌های همه، دانلودشده و محلی" width="100%"><br>
    <sub><b>کتابخانه</b> — محتوای صوتی شما یک‌جا؛ فیلتر همه، دانلودشده و محلی</sub>
  </td>
  <td width="50%" align="center" valign="top">
    <img src="docs/screenshots/downloads.png" alt="صفحهٔ دانلودهای اورالیس با نوار پیشرفت هر قسمت" width="100%"><br>
    <sub><b>دانلودها</b> — دانلود قسمت‌ها برای شنیدن آفلاین</sub>
  </td>
</tr>
<tr>
  <td width="50%" align="center" valign="top">
    <img src="docs/screenshots/rss.png" alt="صفحهٔ اشتراک‌های پادکست اورالیس با افزودن فید RSS و Atom و ورود OPML" width="100%"><br>
    <sub><b>اشتراک پادکست</b> — افزودن فید RSS و Atom، به‌همراه ورود OPML</sub>
  </td>
  <td width="50%" align="center" valign="middle">
    <p><a href="Auralis_Intro_Minimal_FullHD.mp4"><strong>▶ تماشای ویدیوی معرفی</strong></a></p>
    <sub>نمای کامل محیط برنامه — فایل ویدیو در ریشهٔ مخزن</sub>
  </td>
</tr>
</table>

<details>
<summary><strong>اورالیس چه قابلیت‌هایی دارد؟</strong></summary>

همهٔ آنچه امروز در اورالیس کار می‌کند، بر پایهٔ شواهد ثبت‌شده در همین مخزن:

<table dir="rtl">
<tr><td><b>ورود رسانهٔ محلی و پخش آفلاین</b></td><td>پیاده‌سازی‌شده؛ کتابخانهٔ مبتنی بر Room</td></tr>
<tr><td><b>ذخیرهٔ موقعیت پخش</b></td><td>پیاده‌سازی‌شده؛ تست رگرسیون دارد</td></tr>
<tr><td><b>پخش پس‌زمینه و کنترل‌های رسانهٔ سیستم</b></td><td>پیاده‌سازی‌شده؛ اعتبارسنجی فیزیکی وابسته به دستگاه و بیلد است</td></tr>
<tr><td><b>مرور رسانهٔ Android Auto</b></td><td>مبتنی بر <code>MediaLibraryService</code> با کتابخانه، دانلودها و اخیر؛ گزارش موفق تست دود USB در خودرو توسط مالک روی یک بیلد Debug</td></tr>
<tr><td><b>اشتراک RSS و Atom</b></td><td>پیاده‌سازی‌شده</td></tr>
<tr><td><b>مرور و پخش جریانی کاتالوگ</b></td><td>کلاینت Catalog API v1، کش ETag و پخش HTTPS نمونه‌ها</td></tr>
<tr><td><b>پخش، افزودن به کتابخانه و دانلود</b></td><td>کنش‌های جداگانه با معنای ذخیره‌سازی مستقل</td></tr>
<tr><td><b>دانلود خصوصی آفلاین</b></td><td>ذخیره‌سازی آگاه از منبع، تلاش مجدد و لغو، پاک‌سازی دانلودهای نیمه‌کاره و بررسی اندازه و SHA-256</td></tr>
<tr><td><b>عضویت در کتابخانه در برابر مالکیت فایل دانلودشده</b></td><td>به‌طور صریح از هم جدا شده‌اند</td></tr>
<tr><td><b>رگرسیون میان‌لایه‌ای</b></td><td>پوشش Robolectric، Room، فروشگاه آزمون مبتنی بر فایل و HTTP محلی</td></tr>
</table>

تست دود Android Auto گزارشی از مالک روی یک بیلد Debug است؛ تست با Desktop Head Unit (DHU) انجام نشده است. از این نتیجه نمی‌توان تأیید همهٔ قابلیت‌های Android Auto یا همهٔ دستگاه‌ها را برداشت.

</details>

## وضعیت فعلی نسخه

- **نسخه:** ۰.۵.۰ (کد ۶) — منتشرشده در کافه‌بازار در ۱۱ دی ۱۴۰۵ / ۱ ژانویه ۲۰۲۷
- **وضعیت مخزن:** شاخهٔ `main` روی کامیت `5de8f3a8` است و آخرین اجرای Android CI پس از مرج ([اجرای `53093107321`](https://github.com/yusi20006-max/Auralis/actions/runs/53093107321)) روی همین کامیت **SUCCESS** بوده است.
- **شناسهٔ برنامه:** `com.auralis.app` (دیباگ: `com.auralis.app.debug`)
- **حداقل اندروید:** API 26؛ compile/target SDK: 36/36
- **Room schema:** نسخهٔ 14
- **امضای انتشار:** keystore از نوع PKCS12 در اختیار مالک؛ گواهی امضای production با keystore اصلی مالک تطبیق داده شده است.
- **تحویل کافه‌بازار:** فایل `app-release.aab` امضاشده به‌همراه `app-release.bin` متناظر که در ورک‌فلوی Android CI ساخته می‌شوند.
- **تست فیزیکی:** پذیرش مالک روی Xiaomi Redmi Note 12 4G برای اورالیس ۰.۵.۰ — نصب، اجرا و کارکرد کلی **PASS** (۱ ژانویه ۲۰۲۷؛ Release APK تست‌شده با SHA-256 `d95c582d592bb429d993c63362daae7ce69e3f4a95fa503943b98a4fd2c372c7` از بیلد CI [`52932819624`](https://github.com/yusi20006-max/Auralis/actions/runs/52932819624) روی کامیت `7cbe5cc2`). این نتیجه همهٔ ردیف‌های ماتریس دقیق یا سناریوهای ارتقا و مهاجرت را به‌صورت جداگانه تأیید نمی‌کند.
- **بیلد منتشرشده در کافه‌بازار:** بیلد CI `53093107321` روی کامیت `5de8f3a8`. تنها تفاوت آن با بیلد تست‌شده یک کامیت مستندات ([#246](https://github.com/yusi20006-max/Auralis/pull/246)) است که `README.md`، `docs/RELEASE.md`، `docs/STAGE-STATUS.md` و `docs/catalog.json` را به‌روز می‌کند (از جمله علامت‌گذاری هر ۱۳ مورد کاتالوگ به‌عنوان AI-generated)؛ کد برنامه تغییری نکرده است.
- **کاتالوگ:** شاخص کاتالوگ فعلی یک فایل JSON ایستا است که از نشانی raw گیت‌هاب همین مخزن سرو می‌شود؛ نه یک API تولیدی است، نه سامانهٔ انتشار مدیریت‌شده و نه CDN مدیریت‌شده. نشانی دانلود نمونه‌های صوتی فعلی Google Drive است و هیچ میزبانی پرداختی برای production پیکربندی نشده است.

<a id="build-and-test"></a>
## ساخت و تست (Gradle)

دستورها را از ریشهٔ مخزن اجرا کنید:

```bash
./gradlew testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease   # requires the dedicated release signing configuration
```

CI پیش از اسمبل، `scripts/install-brand-icons.sh` را هم اجرا می‌کند. جزئیات بیشتر در [ممیزی دارایی‌ها و لایسنس](docs/ASSET-LICENSE-AUDIT.md) آمده است.

## مستندات

- [عکس فوری آمادگی انتشار — ۲۰۲۶-۱۲-۱۶](docs/RELEASE-READINESS-2026-12-16.md)
- [سیاست حریم خصوصی](docs/PRIVACY-POLICY.md)
- [انتشار، امضا، نصب و بازگردانی](docs/RELEASE.md)
- [Android Auto](docs/android-auto.md)
- [معماری](docs/ARCHITECTURE.md)
- [Catalog API v1 و تصمیم میزبانی](docs/CATALOG-API-DECISION.md)
- [نقشهٔ راه](docs/ROADMAP.md)
- [وضعیت مراحل و شواهد](docs/STAGE-STATUS.md)
- [برنامهٔ تست MVP و رگرسیون](docs/MVP-TEST-PLAN.md)
- [ممیزی دارایی‌ها و لایسنس](docs/ASSET-LICENSE-AUDIT.md)

## حریم خصوصی

اورالیس به حساب کاربری نیازی ندارد. کد فعلی برنامه و وابستگی‌های اجرایی اعلام‌شده شامل هیچ SDK تبلیغاتی یا تحلیلی نیستند. سوابق کتابخانه، اشتراک‌ها، وضعیت پخش و رسانه‌های دانلودشده روی خود دستگاه ذخیره می‌شوند. درخواست‌های شبکه فقط به میزبان کاتالوگ، میزبان‌های فید و پادکست انتخاب‌شده توسط کاربر و میزبان‌های رسانه‌ای که صدای درخواستی را ارائه می‌دهند فرستاده می‌شوند. دامنه و جزئیات سرویس‌های شخص ثالث در [سیاست حریم خصوصی](docs/PRIVACY-POLICY.md) آمده است.

## لایسنس

این مخزن برای کد و دارایی‌های متعلق به پروژه **All Rights Reserved** اعلام می‌کند؛ [LICENSE](LICENSE) را ببینید. این اعلام جایگزین مجوزها یا اجازه‌های لازم برای وابستگی‌های شخص ثالث، فونت‌ها، تصویرهای جلد بیرونی، صدای نمونه یا سایر محتوای خارجی نمی‌شود. حقوق تأییدنشده به‌طور صریح در [ممیزی دارایی‌ها و لایسنس](docs/ASSET-LICENSE-AUDIT.md) و [COPYRIGHT.md](COPYRIGHT.md) پیگیری می‌شوند.
