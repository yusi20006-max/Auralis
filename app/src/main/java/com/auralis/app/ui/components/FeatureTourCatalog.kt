package com.auralis.app.ui.components

object FeatureTourCatalog {
    const val LIBRARY = "library"
    const val EXPLORE = "explore"
    const val PROFILE = "profile"
    const val DOWNLOADS = "downloads"
    const val SETTINGS = "settings"
    const val PLAYER = "player"
    const val SUBSCRIPTIONS = "subscriptions"
    const val PODCAST_DETAIL = "podcast_detail"

    val screenKeys = listOf(LIBRARY, EXPLORE, PROFILE, DOWNLOADS, SETTINGS, PLAYER, SUBSCRIPTIONS, PODCAST_DETAIL)

    fun steps(screen: String): List<FeatureTourStep> = when (screen) {
        LIBRARY -> listOf(
            FeatureTourStep("library_continue", "ادامه شنیدن", "از این بخش می‌توانی پخش قسمت‌هایی را که نیمه‌تمام گذاشته‌ای از همان‌جا ادامه بدهی."),
            FeatureTourStep("library_import", "افزودن فایل صوتی", "فایل صوتی یا پوشه‌های موسیقی و کتاب صوتی خودت را به کتابخانه وارد کن."),
            FeatureTourStep("library_filters", "فیلتر کتابخانه", "با این فیلترها فایل‌های محلی و قسمت‌های دانلودشده را جداگانه ببین."),
        )
        EXPLORE -> listOf(
            FeatureTourStep("explore_categories", "کشف محتوا", "از دسته‌بندی‌ها و مجموعه‌ها برای پیدا کردن پادکست‌های تازه استفاده کن."),
            FeatureTourStep("explore_subscriptions", "اشتراک پادکست", "برای افزودن پادکست‌های دلخواهت، بخش اشتراک‌ها را باز کن."),
        )
        PODCAST_DETAIL -> listOf(
            FeatureTourStep("explore_episode_actions", "مدیریت قسمت‌ها", "از گزینه‌های هر قسمت برای پخش، دانلود یا افزودن آن به کتابخانه و صف استفاده کن."),
        )
        PROFILE -> listOf(
            FeatureTourStep("profile_downloads", "مدیریت دانلودها", "وضعیت دانلودها و فضای اشغال‌شده را از این بخش بررسی کن."),
            FeatureTourStep("profile_settings", "تنظیمات برنامه", "ظاهر، پخش، دانلود و پشتیبان‌گیری را از تنظیمات مدیریت کن."),
            FeatureTourStep("profile_about", "درباره و راهنما", "اطلاعات نسخه و دسترسی دوباره به راهنمای امکانات را اینجا پیدا می‌کنی."),
        )
        DOWNLOADS -> listOf(
            FeatureTourStep("downloads_storage", "فضای مصرفی", "حجم فایل‌های کامل و ناقص دانلودشده را اینجا بررسی کن."),
            FeatureTourStep("downloads_filter", "فیلتر دانلودها", "دانلودهای فعال، متوقف، خطادار و تکمیل‌شده را جداگانه ببین."),
            FeatureTourStep("downloads_sort", "مرتب‌سازی", "فهرست را بر اساس جدیدترین، قدیمی‌ترین یا حجیم‌ترین مرتب کن."),
            FeatureTourStep("downloads_task", "کنترل دانلود", "دانلود را متوقف یا ادامه بده، دوباره تلاش کن یا اولویت آن را تغییر بده."),
        )
        SETTINGS -> listOf(
            FeatureTourStep("settings_theme", "ظاهر برنامه", "تم روشن، تیره یا هماهنگ با دستگاه و رنگ پویا را انتخاب کن."),
            FeatureTourStep("settings_speed", "سرعت پخش", "سرعت پیش‌فرض پخش را متناسب با سلیقه‌ات تنظیم کن."),
            FeatureTourStep("settings_download", "تنظیمات دانلود", "هم‌زمانی دانلود، فقط Wi-Fi، ادامه خودکار و فضای آزاد را مدیریت کن."),
            FeatureTourStep("settings_backup", "پشتیبان‌گیری", "از اطلاعات کتابخانه نسخه پشتیبان بگیر یا آن را بازیابی کن."),
            FeatureTourStep("settings_auto_delete", "مدیریت فضای ذخیره‌سازی", "حذف خودکار قسمت‌های شنیده‌شده را با زمان نگهداری دلخواه تنظیم کن."),
        )
        PLAYER -> listOf(
            FeatureTourStep("player_play", "پخش و مکث", "برای شروع یا توقف موقت شنیدن، این دکمه را لمس کن."),
            FeatureTourStep("player_skip", "جابه‌جایی سریع", "با این کنترل‌ها ۱۵ ثانیه به عقب یا جلو برو."),
            FeatureTourStep("player_speed", "سرعت پخش", "سرعت شنیدن را از میان گزینه‌های موجود انتخاب کن."),
            FeatureTourStep("player_silence", "عبور از سکوت", "با فعال‌کردن این گزینه، بخش‌های طولانیِ بی‌صدا رد می‌شوند."),
            FeatureTourStep("player_sleep", "تایمر خواب", "زمان توقف پخش را تعیین کن یا توقف در پایان قسمت را انتخاب کن."),
            FeatureTourStep("player_queue", "صف پخش", "قسمت‌های بعدی را ببین و ترتیب شنیدن آن‌ها را مدیریت کن."),
        )
        SUBSCRIPTIONS -> listOf(
            FeatureTourStep("subscriptions_add", "افزودن پادکست", "نشانی RSS یا Atom پادکست را وارد کن تا به اشتراک‌هایت اضافه شود."),
            FeatureTourStep("subscriptions_opml", "انتقال اشتراک‌ها", "با فایل OPML می‌توانی اشتراک‌ها را وارد یا از برنامه خارج کنی."),
            FeatureTourStep("subscriptions_auto", "دانلود خودکار", "دریافت خودکار قسمت‌های تازه و محدودیت Wi-Fi، شارژر و صف را تنظیم کن."),
        )
        else -> emptyList()
    }
}
