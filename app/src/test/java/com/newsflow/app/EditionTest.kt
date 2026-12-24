package com.newsflow.app

import androidx.room.Room
import com.newsflow.app.data.local.NewsFlowDatabase
import com.newsflow.app.data.remote.articleLinks
import com.newsflow.app.data.remote.normalizeUrl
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class EditionTest {
    @Test fun emptyAtStartAndEditionsStaySeparate() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), NewsFlowDatabase::class.java).build()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val path = chain.request().url.encodedPath
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(
                "<rss><channel><item><title>T</title><link>https://news.example$path/1</link></item></channel></rss>"
                    .toResponseBody()).build()
        }.build()
        RssFeedRepository(db, client).ensureSources()
        assertTrue(db.sources().observeAll().first().isEmpty())
        val repo = RoomCustomSourceRepository(db, client)
        assertTrue(repo.save(null, "News", "news.example/bengali", "", "bn") is SaveResult.Saved)
        assertTrue(repo.save(null, "News", "news.example/english", "", "en") is SaveResult.Saved)
        assertEquals(SaveResult.Failed(SourceError.DUPLICATE), repo.save(null, "News", "news.example/english", "", "en"))
        assertEquals(2, db.sources().observeAll().first().size)
        db.close()
    }
    @Test fun editionPageKeepsItsOwnLinks() = assertEquals(
        listOf("https://e.com/bengali/articles/12345"),
        articleLinks("<a href='/news/99999'>a</a><a href='/bengali/articles/12345'>b</a>", normalizeUrl("e.com/bengali")!!))
}
