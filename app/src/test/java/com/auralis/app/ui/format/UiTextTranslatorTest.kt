package com.auralis.app.ui.format

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UiTextTranslatorTest {
    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    @Test
    fun translatesCommonLabelsAndPersianDigitsInEnglish() {
        val english = contextFor(Locale.ENGLISH)

        assertEquals("Settings", UiTextTranslator.translate(english, "تنظیمات"))
        assertEquals("Added: 1403", UiTextTranslator.translate(english, "افزوده‌شده: ۱۴۰۳"))
        assertEquals("Playback queue", UiTextTranslator.translate(english, "صف پخش"))
    }

    @Test
    fun translatesDynamicUiTemplatesWithoutRewritingCatalogContent() {
        val english = contextFor(Locale.ENGLISH)

        assertEquals(
            "Play offline: A user-provided episode title",
            UiTextTranslator.translate(english, "پخش آفلاین A user-provided episode title"),
        )
        assertEquals(
            "کتابخانه صوتی من",
            UiTextTranslator.translate(english, "کتابخانه صوتی من"),
        )
        assertEquals(
            "Play offline: Episode ۱۲۳",
            UiTextTranslator.translate(english, "پخش آفلاین Episode ۱۲۳"),
        )
    }

    @Test
    fun keepsPersianCopyAndDigitsForPersianLocale() {
        val persian = contextFor(Locale("fa", "IR"))

        assertEquals("تنظیمات ۱۲۳", UiTextTranslator.translate(persian, "تنظیمات ۱۲۳"))
    }

    @Test
    fun usesEnglishSingularAndPluralForms() {
        val english = contextFor(Locale.ENGLISH)

        assertEquals(
            "1 episode",
            english.resources.getQuantityString(com.auralis.app.R.plurals.episode_count, 1, 1),
        )
        assertEquals(
            "2 episodes",
            english.resources.getQuantityString(com.auralis.app.R.plurals.episode_count, 2, 2),
        )
    }

    @Test
    fun sourceAndTargetDictionariesStayAligned() {
        val english = contextFor(Locale.ENGLISH)

        assertEquals(
            english.resources.getStringArray(com.auralis.app.R.array.ui_translation_source).size,
            english.resources.getStringArray(com.auralis.app.R.array.ui_translation_target).size,
        )
    }

    private fun contextFor(locale: Locale): Context {
        val configuration = Configuration(context.resources.configuration).apply {
            setLocales(LocaleList(locale))
        }
        return context.createConfigurationContext(configuration)
    }
}
