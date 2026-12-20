package com.auralis.app.ui.format

import java.util.Locale

/** Formats trusted positive byte counts for the Persian download UI. */
object EpisodeFileSizeFormatter {
    fun format(sizeBytes: Long?): String {
        if (sizeBytes == null || sizeBytes <= 0L) return "نامشخص"

        val units = listOf("بایت", "کیلوبایت", "مگابایت", "گیگابایت", "ترابایت")
        var value = sizeBytes.toDouble()
        var unitIndex = 0
        while (value >= 1024.0 && unitIndex < units.lastIndex) {
            value /= 1024.0
            unitIndex++
        }

        val number = if (unitIndex == 0) {
            sizeBytes.toString()
        } else {
            String.format(Locale.ROOT, "%.1f", value)
        }
        return PersianDateFormatter.run { (number + " " + units[unitIndex]).toPersianDigits() }
    }
}
