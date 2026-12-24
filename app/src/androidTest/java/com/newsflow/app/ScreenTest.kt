package com.newsflow.app

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.newsflow.app.core.design.*
import com.newsflow.app.domain.model.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreenTest {
    @get:Rule val compose = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val article = Article("1", "Headline", Publisher("p", "Publisher", "en"), Category.WORLD, "en", "")

    @Test fun bookmarkAndFollowButtonsReport() {
        var saved = 0
        var followed = 0
        compose.setContent {
            AppTheme(false) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    PublisherCard(article.publisher, false) { followed++ }
                    NewsCard(article, false, {}, { saved++ })
                }
            }
        }
        compose.onNodeWithText(context.getString(R.string.follow)).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.save)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, saved); assertEquals(1, followed) }
    }
    @Test fun emptyAndErrorStates() {
        compose.setContent { AppTheme(true) { ErrorState("Offline") {} } }
        compose.onNodeWithText("Offline").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.retry)).assertHasClickAction()
    }
}
