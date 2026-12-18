package com.auralis.app.ui.format

import android.icu.text.SimpleDateFormat
import android.icu.util.ULocale
import java.util.TimeZone
import java.util.Date

/**
 * Formats persisted epoch timestamps for the Persian UI.
 *
 * Storage and sorting must continue to use the original epoch-millisecond values.
 * The device timezone is intentionally used so the displayed civil date matches
 * the user's current local day.
 */
object PersianDateFormatter {
    private val persianLocale = ULocale("fa_IR@calendar=persian")

    fun formatDate(
        epochMillis: Long?,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String? {
        if (epochMillis == null) return null
        return runCatching {
            val formatter = SimpleDateFormat("d MMMM yyyy", persianLocale).apply {
                this.timeZone = android.icu.util.TimeZone.getTimeZone(timeZone.id)
            }
            formatter.format(Date(epochMillis)).toPersianDigits()
        }.getOrNull()
    }

    fun String.toPersianDigits(): String = buildString(length) {
        this@toPersianDigits.forEach { character ->
            append(
                when (character) {
                    in '0'..'9' -> ('۰'.code + character.code - '0'.code).toChar()
                    in '٠'..'٩' -> ('۰'.code + character.code - '٠'.code).toChar()
                    else -> character
                },
            )
        }
    }

    fun Long.toPersianDigits(): String = toString().toPersianDigits()
    fun Int.toPersianDigits(): String = toString().toPersianDigits()
}
