package com.newsflow.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.newsflow.app.data.local.CategoryEntity
import com.newsflow.app.data.local.NewsFlowDatabase
import com.newsflow.app.data.repository.*
import com.newsflow.app.domain.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CustomSourceTest {
    @Test fun readsJsonLdArticleWithoutAFeed() {
        val html = "<html lang='bn'><script type='application/ld+json'>{\"@type\":\"NewsArticle\",\"headline\":\"H\"}</script></html>"
        val fetcher = com.newsflow.app.data.remote.SiteFetcher(OkHttpClient())
        assertEquals("H", fetcher.article(html, "https://e.com/1", "P")?.title)
        assertNull(fetcher.article("<html></html>", "https://e.com/2", "P"))
    }
    @Test fun addSyncDeduplicateAndDelete() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NewsFlowDatabase::class.java).build()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url
            val body = when {
                url.host == "plain.example" -> "<html></html>"
                url.encodedPath == "/feed.atom" ->
                    "<feed><entry><title>A</title><link href='https://news.example/1'/></entry></feed>"
                else -> "<html><head><link rel='alternate' type='application/atom+xml' href='/feed.atom'></head></html>"
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody()).build()
        }.build()
        db.articles().insertCategories(Category.entries.map { CategoryEntity(it.name) })
        val custom = RoomCustomSourceRepository(db, client)
        val feeds = RssFeedRepository(db, client)
        val saved = custom.save(null, "News", "news.example", "") as SaveResult.Saved
        assertEquals(SaveResult.Failed(SourceError.DUPLICATE), custom.save(null, "Again", "news.example", ""))
        assertEquals(SaveResult.Failed(SourceError.NO_FEED), custom.save(null, "Plain", "plain.example", ""))
        assertEquals(SaveResult.Failed(SourceError.INVALID_URL), custom.save(null, "Bad", "not a url", ""))
        assertTrue(feeds.sync().isEmpty())
        feeds.refresh(saved.id, true)
        assertEquals(1, db.articles().observeAll().first().size)
        custom.delete(saved.id)
        assertTrue(db.articles().observeAll().first().isEmpty())
        assertTrue(db.sources().observeAll().first().isEmpty())
        db.close()
    }
}
