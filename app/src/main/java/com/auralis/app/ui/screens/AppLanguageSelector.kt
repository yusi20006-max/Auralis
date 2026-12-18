package com.auralis.app.ui.screens

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.auralis.app.R
import com.auralis.app.ui.components.AuralisText
import com.auralis.app.ui.theme.AuralisColors
import com.auralis.app.ui.theme.AuralisSpacing

@Composable
fun AppLanguageSelector() {
    val selectedTags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    val selectedLanguage = selectedTags.substringBefore('-').ifBlank { "system" }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = AuralisSpacing.X2),
        verticalArrangement = Arrangement.spacedBy(AuralisSpacing.X1),
    ) {
        AuralisText(
            text = stringResource(R.string.language_title),
            color = AuralisColors.TextPrimary,
        )
        LanguageChoice(
            label = stringResource(R.string.language_system),
            selected = selectedLanguage == "system",
        ) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
        }
        LanguageChoice(
            label = stringResource(R.string.language_persian),
            selected = selectedLanguage == "fa",
        ) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("fa"))
        }
        LanguageChoice(
            label = stringResource(R.string.language_english),
            selected = selectedLanguage == "en",
        ) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
        }
        AuralisText(
            text = stringResource(R.string.language_hint),
            color = AuralisColors.TextSecondary,
        )
    }
}

@Composable
private fun LanguageChoice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        AuralisText(text = label, color = AuralisColors.TextPrimary)
    }
}
