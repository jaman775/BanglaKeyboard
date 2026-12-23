package com.newsflow.app

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.newsflow.app.core.design.*
import com.newsflow.app.core.utils.ContentCleaner
import com.newsflow.app.data.remote.FeedParser
import com.newsflow.app.domain.model.*
import com.newsflow.app.feature.article.ArticleScreen
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContentTest {
    @get:Rule val compose = createComposeRule()
    private val article = Article("1", "বাংলা শিরোনাম", Publisher("p", "Publisher", "bn"), Category.WORLD, "bn", "1 Jan", "বিবরণ")

    @Test fun findsImagesAndSkipsPixels() {
        val xml = "<rss><channel><item><title>T</title><link>https://e.com/1</link><description><![CDATA[" +
            "<img src='https://e.com/p.gif' width='1'><img src='//e.com/a.jpg'>]]></description></item></channel></rss>"
        assertEquals("https://e.com/a.jpg", FeedParser.parse(xml.byteInputStream(), "P").single().imageUrl)
        assertNull(ContentCleaner.firstImage("<p>no image</p>"))
    }
    @Test fun cleansHtml() {
        assertEquals("Tom & Jerry বাংলা", ContentCleaner.clean("<p>Tom &amp;amp; Jerry</p><script>x()</script>\n <b>বাংলা</b>"))
        assertEquals("", ContentCleaner.clean("<p> </p>"))
    }
    private fun awaitImage(url: String?, state: String) {
        compose.setContent { AppTheme(false) { NewsImage(url, "T", Modifier.size(100.dp)) } }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("image-$state").fetchSemanticsNodes().isNotEmpty() }
    }
    @Test fun validImageLoads() {
        val file = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "t.png")
        file.outputStream().use { Bitmap.createBitmap(32, 18, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        awaitImage("file://${file.absolutePath}", "LOADED")
    }
    @Test fun brokenImageFallsBack() = awaitImage("file:///missing.png", "FAILED")
    @Test fun missingImageFallsBack() = awaitImage(null, "FAILED")

    @Test fun rendersBengaliCard() {
        compose.setContent { AppTheme(true) { NewsCard(article, false, {}, {}) } }
        compose.onNodeWithText(article.title).assertIsDisplayed()
    }
    @Test fun rendersReader() {
        compose.setContent { AppTheme(false) { ArticleScreen(article, false, {}) } }
        compose.onNodeWithText(article.title).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(article.description).performScrollTo().assertIsDisplayed()
    }
}
