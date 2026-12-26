package com.auralis.app.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fa")
class FeatureTourHostTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun clearTourState() {
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("auralis_feature_tours", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun nextAndFinishNavigateThroughTheCurrentScreenTour() {
        composeRule.setContent {
            FeatureTourHost(
                screenKey = "test-player",
                steps = listOf(
                    FeatureTourStep("play", "پخش و مکث", "برای شروع شنیدن لمس کن."),
                    FeatureTourStep("speed", "سرعت پخش", "سرعت دلخواه را انتخاب کن."),
                ),
            ) {
                Column {
                    Box(Modifier.size(48.dp).featureTourTarget("play"))
                    Box(Modifier.size(48.dp).featureTourTarget("speed"))
                }
            }
        }

        composeRule.onNodeWithText("بله، راهنما فعال شود").performClick()
        composeRule.onNodeWithText("پخش و مکث").assertExists()
        composeRule.onNodeWithText("بعدی").performClick()
        composeRule.onNodeWithText("سرعت پخش").assertExists()
        composeRule.onNodeWithText("پایان").performClick()
        composeRule.onAllNodesWithText("سرعت پخش").assertCountEquals(0)
    }

    @Test
    fun skipFinishesTheCurrentScreenTour() {
        composeRule.setContent {
            FeatureTourHost(
                screenKey = "test-downloads",
                steps = listOf(FeatureTourStep("downloads", "دانلودها", "دانلودها را مدیریت کن.")),
            ) {
                Box(Modifier.size(48.dp).featureTourTarget("downloads"))
            }
        }

        composeRule.onNodeWithText("فعلاً نه").performClick()
        composeRule.onAllNodesWithText("دانلودها").assertCountEquals(0)
        composeRule.onNodeWithText("رد کردن").assertDoesNotExist()
        composeRule.onAllNodesWithText("دانلودها").assertCountEquals(0)
    }

    @Test
    fun optingInEnablesFirstVisitToursOnOtherScreens() {
        val showSecondScreen = mutableStateOf(false)
        composeRule.setContent {
            if (showSecondScreen.value) {
                FeatureTourHost(
                    screenKey = "second-screen",
                    steps = listOf(FeatureTourStep("second-target", "راهنمای صفحه دوم", "توضیح صفحه دوم")),
                ) {
                    Box(Modifier.size(48.dp).featureTourTarget("second-target"))
                }
            } else {
                FeatureTourHost(
                    screenKey = "first-screen",
                    steps = listOf(FeatureTourStep("first-target", "راهنمای صفحه اول", "توضیح صفحه اول")),
                ) {
                    Box(Modifier.size(48.dp).featureTourTarget("first-target"))
                }
            }
        }

        composeRule.onNodeWithText("بله، راهنما فعال شود").performClick()
        composeRule.onNodeWithText("راهنمای صفحه اول").assertExists()
        composeRule.runOnIdle { showSecondScreen.value = true }
        composeRule.onNodeWithText("راهنمای صفحه دوم").assertExists()
    }
}
