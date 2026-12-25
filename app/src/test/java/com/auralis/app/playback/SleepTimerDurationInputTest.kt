package com.auralis.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SleepTimerDurationInputTest {
    @Test
    fun parsesAsciiPersianAndArabicIndicDigits() {
        assertEquals(15L, SleepTimerDurationInput.parseMinutes("15"))
        assertEquals(90L, SleepTimerDurationInput.parseMinutes("۹۰"))
        assertEquals(45L, SleepTimerDurationInput.parseMinutes("٤٥"))
    }

    @Test
    fun trimsWhitespaceAndConvertsMinutesToMilliseconds() {
        assertEquals(60L, SleepTimerDurationInput.parseMinutes("  ۶۰  "))
        assertEquals(5_400_000L, SleepTimerDurationInput.toDurationMs("۹۰"))
    }

    @Test
    fun acceptsExactMinimumAndMaximum() {
        assertEquals(1L, SleepTimerDurationInput.parseMinutes("1"))
        assertEquals(1_440L, SleepTimerDurationInput.parseMinutes("۱۴۴۰"))
        assertEquals(86_400_000L, SleepTimerDurationInput.toDurationMs("1440"))
    }

    @Test
    fun rejectsEmptyZeroNegativeDecimalAndNonNumericValues() {
        listOf("", " ", "0", "۰", "-1", "1.5", "abc", "۱۲a").forEach { input ->
            assertNull("Expected rejection for '$input'", SleepTimerDurationInput.parseMinutes(input))
        }
    }

    @Test
    fun rejectsValuesAboveTwentyFourHoursAndNumericOverflow() {
        assertNull(SleepTimerDurationInput.parseMinutes("1441"))
        assertNull(SleepTimerDurationInput.parseMinutes("۹۹۹۹۹۹۹۹۹۹۹۹۹۹۹۹۹۹"))
    }
}
