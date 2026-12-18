package com.auralis.app

import android.content.Context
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
            android.content.res.Configuration.SCREENLAYOUT_LAYOUTDIR_LTR,
            localized.resources.configuration.layoutDirection,
        )
    }

    @Test
    fun selectedPersianLocaleIsAppliedToWrappedContext() {
        AppLocaleManager.setLanguage(context, "fa")

        val localized = AppLocaleManager.wrap(context)

        assertEquals("fa", localized.resources.configuration.locales[0].language)
        assertEquals(
            android.content.res.Configuration.SCREENLAYOUT_LAYOUTDIR_RTL,
            localized.resources.configuration.layoutDirection,
        )
    }
}
