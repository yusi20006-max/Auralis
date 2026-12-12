package com.auralis.app.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.auralis.app.R

/**
 * Bundled Vazirmatn v33.003 static fonts.
 * The pinned upstream revision keeps Persian typography available offline.
 * See res/raw/vazirmatn_ofl.txt and res/raw/vazirmatn_authors.txt.
 */
val AuralisFontFamily = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_semibold, FontWeight.SemiBold),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
)
