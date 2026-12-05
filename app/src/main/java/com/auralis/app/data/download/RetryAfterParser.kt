package com.auralis.app.data.download

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Parses the HTTP Retry-After delta-seconds or HTTP-date form into an epoch deadline. */
internal object RetryAfterParser {
    fun parseEpochMillis(value: String?, nowMillis: Long = System.currentTimeMillis()): Long? {
        val header = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val seconds = header.toLongOrNull()
        if (seconds != null) {
            if (seconds < 0L) return null
            val deltaMillis = if (seconds > Long.MAX_VALUE / 1_000L) {
                Long.MAX_VALUE
            } else {
                seconds * 1_000L
            }
            return if (Long.MAX_VALUE - nowMillis < deltaMillis) Long.MAX_VALUE else nowMillis + deltaMillis
        }

        return runCatching {
            val formatter = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("GMT")
                isLenient = false
            }
            formatter.parse(header)?.time
        }.getOrNull()
    }
}
