package com.auralis.app.ui.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fa")
class OpenSourceLicensesScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun screenListsAuditedRuntimeLicensesAndBundledFontNotice() {
        composeRule.setContent {
            OpenSourceLicensesScreen(onBack = {})
        }

        composeRule.onNodeWithText("مجوزهای متن‌باز").assertExists()
        composeRule.onNodeWithText("Apache License 2.0").assertExists()
        composeRule.onNodeWithText("Mozilla Public License 2.0 (MPL-2.0)").assertExists()
        composeRule.onNodeWithText("SIL Open Font License 1.1 (OFL-1.1)").assertExists()
        composeRule.onNodeWithText(
            "متن کامل مجوز OFL-1.1 و اطلاعات نویسندگان Vazirmatn به‌صورت آفلاین داخل APK موجود است.",
            substring = true,
        ).assertExists()
    }
}
