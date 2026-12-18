package com.auralis.app

import android.content.Context
import android.text.TextUtils
import android.view.View
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class AppLocaleManagerTest {
    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    @Before
    fun clearSavedLanguage() {
        context.getSharedPreferences("auralis_app_preferences", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @After
    fun restoreSystemLanguage() {
        AppLocaleManager.setLanguage(context, "system")
    }

    @Test
    fun systemLanguageIsTheDefaultSelection() {
        assertEquals("system", AppLocaleManager.selectedLanguage(context))
    }

    @Test
    fun selectedEnglishLocaleIsAppliedToWrappedContext() {
        AppLocaleManager.setLanguage(context, "en")

        val localized = AppLocaleManager.wrap(context)

        assertEquals("en", AppLocaleManager.selectedLanguage(context))
        assertEquals("en", localized.resources.configuration.locales[0].language)
        assertEquals(
            View.LAYOUT_DIRECTION_LTR,
            TextUtils.getLayoutDirectionFromLocale(localized.resources.configuration.locales[0]),
        )
    }

    @Test
    fun selectedPersianLocaleIsAppliedToWrappedContext() {
        AppLocaleManager.setLanguage(context, "fa")

        val localized = AppLocaleManager.wrap(context)

        assertEquals("fa", localized.resources.configuration.locales[0].language)
        assertEquals(
            View.LAYOUT_DIRECTION_RTL,
            TextUtils.getLayoutDirectionFromLocale(localized.resources.configuration.locales[0]),
        )
    }
}
