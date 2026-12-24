package com.newsflow.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import com.newsflow.app.core.design.*
import com.newsflow.app.data.local.*
import com.newsflow.app.data.remote.FeedParser
import com.newsflow.app.data.repository.*
import com.newsflow.app.domain.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FeedTest {
    @get:Rule val compose = createComposeRule()
    private val rss = "<rss><channel><item><title>T</title><link>https://e.com/1</link></item>" +
        "<item><title>T</title><link>https://e.com/1</link></item><item><title>No link</title></item></channel></rss>"
    private fun parse(xml: String) = FeedParser.parse(xml.byteInputStream(), "P")

    @Test fun parsesRssWithMissingFieldsAndDeduplicates() {
        val item = parse(rss).single()
        assertEquals("", item.description)
        assertNull(item.imageUrl)
        assertEquals(0L, item.publishedAt)
    }
    @Test fun parsesAtom() {
        val item = parse("<feed><entry><title>A</title><link href='https://e.com/a'/>" +
            "<updated>2026-01-01T00:00:00Z</updated></entry></feed>").single()
        assertEquals("https://e.com/a", item.url)
        assertEquals(1767225600000L, item.publishedAt)
    }
    @Test(expected = Exception::class) fun rejectsInvalidXml() { parse("<rss><channel>") }

    @Test fun storesOnceKeepsBookmarkAndSurvivesFailure() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = Room.inMemoryDatabaseBuilder(context, NewsFlowDatabase::class.java).build()
        var offline = false
        // Answers locally, so the test never touches the network.
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            if (offline) throw java.io.IOException("offline")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(rss.toResponseBody("application/xml".toMediaType())).build()
        }.build()
        val repo = RssFeedRepository(db, client)
        repo.ensureSources()
        db.sources().insert(listOf("bbc").map { com.newsflow.app.data.local.NewsSourceEntity(it, it, "en", "https://$it.example/feed") })
        assertTrue(repo.refresh("bbc", true).isEmpty())
        val id = db.articles().observeAll().first().single().id
        db.bookmarks().toggle(id, 1)
        repo.refresh("bbc", true)
        assertEquals(1, db.articles().observeAll().first().size)
        assertEquals(listOf(id), db.bookmarks().observeIds().first())
        offline = true
        assertEquals(setOf("bbc"), repo.refresh("bbc", true))
        db.close()
    }

    @Test fun showsArticle() {
        val a = Article("1", "Headline", Publisher("p", "Publisher", "en"), Category.WORLD, "en", "1 Jan")
        compose.setContent { AppTheme(false) { NewsCard(a, false, {}, {}) } }
        compose.onNodeWithText("Headline").assertIsDisplayed()
        compose.onNodeWithText("Publisher").assertIsDisplayed()
    }
}
