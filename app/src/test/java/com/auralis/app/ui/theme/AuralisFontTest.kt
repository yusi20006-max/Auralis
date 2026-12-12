package com.auralis.app.ui.theme

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Test

class AuralisFontTest {
    @Test
    fun bundledFontFamilyProvidesAllConfiguredWeights() {
        assertEquals(
            listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold),
            AuralisFontFamily.fonts.map { it.weight },
        )
    }
}
