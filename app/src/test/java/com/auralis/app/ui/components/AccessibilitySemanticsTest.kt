package com.auralis.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.app.ui.theme.AuralisTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fa")
class AccessibilitySemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun textRespectsLargeSystemFontScale() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
                AuralisTheme {
                    AuralisText(text = "متن با اندازه بزرگ", fontSize = 16.sp)
                }
            }
        }

        val textBounds = composeRule.onNodeWithText("متن با اندازه بزرگ")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Large text should occupy at least 30dp vertically", textBounds.height >= 30f)
    }

    @Test
    fun iconButtonExposesItsTalkBackLabelAndMinimumTouchTarget() {
        composeRule.setContent {
            AuralisTheme {
                Column {
                    AuralisIconButton(contentDescription = "پخش اپیزود", onClick = {}) {
                        AuralisText("▶")
                    }
                }
            }
        }

        val buttonBounds = composeRule.onNodeWithContentDescription("پخش اپیزود")
            .fetchSemanticsNode().boundsInRoot
        val minimumTouchTargetPx = with(composeRule.density) { 48.dp.toPx() }
        assertTrue("Icon button should be at least 48dp wide", buttonBounds.width >= minimumTouchTargetPx)
        assertTrue("Icon button should be at least 48dp high", buttonBounds.height >= minimumTouchTargetPx)
    }

    @Test
    fun miniPlayerExpandsForLargeTextInsteadOfClippingItsFixedHeight() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
                AuralisTheme {
                    AuralisMiniPlayer(
                        title = "عنوان اپیزود برای اندازه متن بزرگ",
                        state = MiniPlayerUiState.PLAYING,
                        showPauseAction = true,
                        onPlayPause = {},
                    )
                }
            }
        }

        val titleBounds = composeRule.onNodeWithText("عنوان اپیزود برای اندازه متن بزرگ")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Large mini-player title should occupy at least 30dp vertically", titleBounds.height >= 30f)
    }
}
