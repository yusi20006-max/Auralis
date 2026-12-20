package com.auralis.app.ui.format

import org.junit.Assert.assertEquals
import org.junit.Test

class EpisodeFileSizeFormatterTest {

    @Test
    fun formatsBytesAndBinaryUnitsUsingPersianDigits() {
        assertEquals("۵۱۲ بایت", EpisodeFileSizeFormatter.format(512L))
        assertEquals("۱.۰ کیلوبایت", EpisodeFileSizeFormatter.format(1_024L))
        assertEquals("۱.۵ کیلوبایت", EpisodeFileSizeFormatter.format(1_536L))
        assertEquals("۱.۰ مگابایت", EpisodeFileSizeFormatter.format(1_048_576L))
        assertEquals("۱.۰ گیگابایت", EpisodeFileSizeFormatter.format(1_073_741_824L))
    }

    @Test
    fun doesNotInventSizeWhenMetadataIsMissingOrInvalid() {
        assertEquals("نامشخص", EpisodeFileSizeFormatter.format(null))
        assertEquals("نامشخص", EpisodeFileSizeFormatter.format(0L))
        assertEquals("نامشخص", EpisodeFileSizeFormatter.format(-1L))
    }
}
