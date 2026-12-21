package com.auralis.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class TranscriptParserTest {
    @Test
    fun parsesLrcTimestampsAndNormalizesFractions() {
        val lines = TranscriptParser.parse("[00:01.2]First line\n[02:03,45]Second line")
        assertEquals(listOf(1_200L, 123_450L), lines.map { it.startMs })
        assertEquals(listOf("First line", "Second line"), lines.map { it.text })
    }

    @Test
    fun acceptsPlainTextWithoutInventingTimestamps() {
        val lines = TranscriptParser.parse("متن فارسی\nEnglish line")
        assertEquals(2, lines.size)
        assertNull(lines.first().startMs)
        assertEquals("متن فارسی", lines.first().text)
    }

    @Test
    fun rejectsEmptyTextAndEmptyTimedLines() {
        assertThrows(IllegalArgumentException::class.java) { TranscriptParser.parse("  \n ") }
        assertThrows(IllegalArgumentException::class.java) { TranscriptParser.parse("[00:01.00]") }
    }

    @Test
    fun rejectsMixedInvalidAndNonIncreasingTimestamps() {
        assertThrows(IllegalArgumentException::class.java) {
            TranscriptParser.parse("[00:01.00]one\nplain line")
        }
        assertThrows(IllegalArgumentException::class.java) {
            TranscriptParser.parse("[00:01.00]one\n[00:01.00]two")
        }
        assertThrows(IllegalArgumentException::class.java) {
            TranscriptParser.parse("[00:61.00]invalid")
        }
    }
}
