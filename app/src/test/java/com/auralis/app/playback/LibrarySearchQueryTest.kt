package com.auralis.app.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySearchQueryTest {

    @Test
    fun `trims and collapses whitespace`() {
        assertEquals("کتاب صوتی", LibrarySearchQuery.normalize("  کتاب   صوتی  "))
    }

    @Test
    fun `zwnj becomes space`() {
        assertEquals("می خواهم", LibrarySearchQuery.normalize("می‌خواهم"))
    }

    @Test
    fun `arabic yeh and kaf fold to persian`() {
        assertEquals("یکی کتاب", LibrarySearchQuery.normalize("يكي كتاب"))
    }

    @Test
    fun `heh with yeh above folds to heh`() {
        assertEquals("خانه", LibrarySearchQuery.normalize("خان\u06C0"))
    }

    @Test
    fun `like wildcards are escaped`() {
        assertEquals("100\\% \\_ \\\\", LibrarySearchQuery.forDao("100% _ \\"))
    }

    @Test
    fun `blank query stays blank`() {
        assertEquals("", LibrarySearchQuery.forDao("   "))
    }
}
