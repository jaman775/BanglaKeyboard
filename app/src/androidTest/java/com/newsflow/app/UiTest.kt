package com.newsflow.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private fun text(id: Int) = compose.activity.getString(id)
    private fun tap(id: Int) = compose.onNode(hasText(text(id)) and hasClickAction()).performClick()

    @Test fun tabsAndSearchNavigate() {
        tap(R.string.discover)
        compose.onNodeWithText(text(R.string.publishers)).assertExists()
        tap(R.string.settings)
        compose.onNodeWithText(text(R.string.theme)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.search)).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("zzzz")
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text(R.string.no_results)).fetchSemanticsNodes().isNotEmpty() }
    }
}
