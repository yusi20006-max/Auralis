package com.auralis.app.ui.format

import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalizedDateFormatterTest {
    @Test
    fun formatsGregorianDateForEnglishAndPersianCalendarForPersian() {
        val epoch = Instant.parse("2024-03-20T12:00:00Z").toEpochMilli()

        assertEquals(
            "Mar 20, 2024",
            LocalizedDateFormatter.formatDate(epoch, Locale.ENGLISH, TimeZone.getTimeZone("UTC")),
        )
        assertEquals(
            "۱ فروردین ۱۴۰۳",
            LocalizedDateFormatter.formatDate(epoch, Locale("fa", "IR"), TimeZone.getTimeZone("UTC")),
        )
    }

    @Test
    fun rejectsMissingAndOutOfRangeTimestamps() {
        assertNull(LocalizedDateFormatter.formatDate(null, Locale.ENGLISH))
        assertNull(LocalizedDateFormatter.formatDate(Long.MAX_VALUE, Locale.ENGLISH))
    }
}
