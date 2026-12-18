package com.auralis.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.fetchSemanticsNode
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

        val textHeight = composeRule.onNodeWithText("متن با اندازه بزرگ")
            .fetchSemanticsNode().boundsInRoot.height
        assertTrue("Text should scale with the system font scale", textHeight >= 30.dp.value)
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

        val bounds = composeRule.onNodeWithContentDescription("پخش اپیزود")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Icon button width must be at least 48dp", bounds.width >= 48f)
        assertTrue("Icon button height must be at least 48dp", bounds.height >= 48f)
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

        val bounds = composeRule.onNodeWithText("عنوان اپیزود برای اندازه متن بزرگ")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Large text title should remain fully laid out", bounds.height >= 30f)
    }
}
