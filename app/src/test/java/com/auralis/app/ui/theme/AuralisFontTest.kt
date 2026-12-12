package com.auralis.app.ui.theme

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Test

class AuralisFontTest {
    @Test
    fun bundledFontResourcesDeclareAllFourExpectedWeights() {
        assertEquals(
            listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold),
            AuralisFontResources.map { it.second },
        )
    }

    @Test
    fun bundledFontResourcesAreFourDistinctAndroidResources() {
        assertEquals(4, AuralisFontResources.map { it.first }.distinct().size)
    }
}
