package com.auralis.app.ui.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.auralis.app.data.catalog.CatalogHttpClient
import com.auralis.app.data.catalog.CatalogRepository
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExploreScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun exploreNavigatesCategoriesCollectionsAndEpisodesWithoutNetwork() {
        val repository = CatalogRepository(
            CatalogHttpClient { error("Network must not be required for seeded content") },
        )

        composeRule.setContent {
            ExploreScreen(
                onImportClick = {},
                catalogRepository = repository,
            )
        }

        composeRule.onNodeWithText("دسته‌بندی‌های موضوعی").assertExists()
        composeRule.onNodeWithContentDescription("دسته‌بندی فلسفه")
            .assertExists()
            .performClick()

        composeRule.onNodeWithText("مجموعه‌ها").assertExists()
        composeRule.onNodeWithText("فلسفه با هوش مصنوعی")
            .assertExists()
            .performClick()

        composeRule.onNodeWithText("اپیزودها").assertExists()
        composeRule.onNodeWithText("آیا ماشین می‌تواند بفهمد؟").assertExists()

        composeRule.onNodeWithText("بازگشت").performClick()
        composeRule.onNodeWithText("مجموعه‌ها").assertExists()
        composeRule.onNodeWithText("‹ دسته‌بندی‌ها").performClick()
        composeRule.onNodeWithText("دسته‌بندی‌های موضوعی").assertExists()
    }

    @Test
    fun localImportEntryRemainsAvailableOnExploreRoot() {
        val repository = CatalogRepository(
            CatalogHttpClient { error("Network unavailable") },
        )
        composeRule.setContent {
            ExploreScreen(onImportClick = {}, catalogRepository = repository)
        }
        composeRule.onNodeWithTag("explore-list").performScrollToNode(hasText("وارد کردن فایل صوتی"))
        composeRule.onNodeWithText("وارد کردن فایل صوتی").assertExists()
        composeRule.onNodeWithText("از حافظه دستگاه").assertExists()
    }
}
