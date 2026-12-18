package com.auralis.app.ui.format

import android.icu.text.SimpleDateFormat
import android.icu.util.ULocale
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object LocalizedDateFormatter {
    private const val MIN_SUPPORTED_EPOCH_MILLIS = -62_135_596_800_000L
    private const val MAX_SUPPORTED_EPOCH_MILLIS = 253_402_300_799_999L

    fun formatDate(
        epochMillis: Long?,
        locale: Locale,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String? {
        if (epochMillis == null || epochMillis !in MIN_SUPPORTED_EPOCH_MILLIS..MAX_SUPPORTED_EPOCH_MILLIS) {
            return null
        }
        if (locale.language == "fa") return PersianDateFormatter.formatDate(epochMillis, timeZone)
        return runCatching {
            val formatter = SimpleDateFormat("MMM d, yyyy", ULocale.forLocale(locale)).apply {
                this.timeZone = android.icu.util.TimeZone.getTimeZone(timeZone.id)
            }
            formatter.format(Date(epochMillis))
        }.getOrNull()
    }
}
