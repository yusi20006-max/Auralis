package com.auralis.app.data.rss

data class ParsedFeed(
    val title: String,
    val description: String,
    val imageUrl: String?,
    val episodes: List<ParsedFeedEpisode>,
)

data class ParsedFeedEpisode(
    val remoteId: String?,
    val title: String,
    val description: String,
    val audioUrl: String?,
    val durationMs: Long,
    val imageUrl: String?,
    val publishedAt: String?,
)

data class FeedHttpResponse(
    val statusCode: Int,
    val body: String?,
    val etag: String?,
    val lastModified: String?,
)

sealed class FeedException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidUrl : FeedException("نشانی فید باید یک آدرس HTTPS عمومی باشد.")
    class HttpStatus(val status: Int) : FeedException("سرور فید پاسخ HTTP $status برگرداند.")
    class TooLarge : FeedException("حجم فید دریافتی از محدودیت ۲ مگابایت بیشتر است.")
    class InvalidDocument(cause: Throwable? = null) : FeedException("ساختار فایل دریافتی RSS یا Atom معتبر نیست.", cause)
    class NoPlayableEpisodes : FeedException("فید دریافت شد، اما هیچ اپیزود دارای پیوند صوتی معتبر پیدا نشد.")
    class NetworkUnavailable(cause: Throwable? = null) : FeedException("دریافت فید به‌دلیل خطای شبکه ناموفق بود. اتصال را بررسی و دوباره تلاش کنید.", cause)
    class UnsafeDestination : FeedException("نشانی فید یا رسانه به مقصد شبکه‌ای غیرعمومی اشاره می‌کند.")
}
