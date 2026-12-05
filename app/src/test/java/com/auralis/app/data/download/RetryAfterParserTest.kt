package com.auralis.app.data.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RetryAfterParserTest {
    @Test
    fun parsesDeltaSecondsIntoEpochDeadline() {
        assertEquals(125_000L, RetryAfterParser.parseEpochMillis("120", nowMillis = 5_000L))
    }

    @Test
    fun parsesHttpDateIntoEpochDeadline() {
        assertEquals(
            784_111_777_000L,
            RetryAfterParser.parseEpochMillis(
                "Sun, 06 Nov 1994 08:49:37 GMT",
                nowMillis = 0L,
            ),
        )
    }

    @Test
    fun rejectsMissingMalformedAndNegativeValues() {
        assertNull(RetryAfterParser.parseEpochMillis(null, nowMillis = 10L))
        assertNull(RetryAfterParser.parseEpochMillis("not-a-date", nowMillis = 10L))
        assertNull(RetryAfterParser.parseEpochMillis("-5", nowMillis = 10L))
    }

    @Test
    fun saturatesOverflowingDeltaSeconds() {
        assertEquals(
            Long.MAX_VALUE,
            RetryAfterParser.parseEpochMillis(Long.MAX_VALUE.toString(), nowMillis = 1L),
        )
    }
}
