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
internal val AuralisFontResources = listOf(
    R.font.vazirmatn_regular to FontWeight.Normal,
    R.font.vazirmatn_medium to FontWeight.Medium,
    R.font.vazirmatn_semibold to FontWeight.SemiBold,
    R.font.vazirmatn_bold to FontWeight.Bold,
)

val AuralisFontFamily = FontFamily(
    *AuralisFontResources.map { (resourceId, weight) -> Font(resourceId, weight) }.toTypedArray(),
)
