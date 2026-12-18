package com.auralis.app.ui.format

import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PersianDateFormatterTest {
    @Test
    fun formatsGregorianNowAsPersianCalendarDate() {
        val epoch = Instant.parse("2024-03-20T12:00:00Z").toEpochMilli()
        val actual = PersianDateFormatter.formatDate(epoch, TimeZone.getTimeZone("UTC"))

        assertEquals("۱ فروردین ۱۴۰۳", actual)
    }

    @Test
    fun usesTheRequestedTimezoneAtTheDayBoundary() {
        val epoch = Instant.parse("2024-03-20T20:30:00Z").toEpochMilli()

        val utc = PersianDateFormatter.formatDate(epoch, TimeZone.getTimeZone("UTC"))
        val tehran = PersianDateFormatter.formatDate(epoch, TimeZone.getTimeZone("Asia/Tehran"))

        assertEquals("۱ فروردین ۱۴۰۳", utc)
        assertEquals("۲ فروردین ۱۴۰۳", tehran)
    }

    @Test
    fun nullAndOutOfRangeValuesDoNotCrashTheUi() {
        assertNull(PersianDateFormatter.formatDate(null))
        val result = PersianDateFormatter.formatDate(Long.MAX_VALUE)
        assertTrue(result == null || result.isNotBlank())
    }

    @Test
    fun convertsLatinAndArabicIndicDigitsWithoutChangingOtherCharacters() {
        assertEquals("۱۲۳۴۵۶۷۸۹۰", PersianDateFormatter.run { "1234567890".toPersianDigits() })
        assertEquals("۱۲۳", PersianDateFormatter.run { "١٢٣".toPersianDigits() })
        assertEquals("نسخه ۲.۵", PersianDateFormatter.run { "نسخه 2.5".toPersianDigits() })
    }
}
