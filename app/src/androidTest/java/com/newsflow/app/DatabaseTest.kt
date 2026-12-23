package com.newsflow.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.newsflow.app.data.local.*
import com.newsflow.app.data.repository.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: NewsFlowDatabase

    private fun open() = Room.databaseBuilder(context, NewsFlowDatabase::class.java, "test.db").build()
    @Before fun setUp() {
        context.deleteDatabase("test.db")
        db = open()
        runBlocking { RoomArticleRepository(db).seedSamples() }
    }
    @After fun tearDown() { db.close(); context.deleteDatabase("test.db") }

    @Test fun insertAndRetrieveWithoutDuplicates() = runBlocking {
        RoomArticleRepository(db).seedSamples()
        val list = RoomArticleRepository(db).articles.first()
        assertEquals(SampleNewsRepository.articles.map { it.id }, list.map { it.id })
    }
    @Test fun bookmarkToggles() = runBlocking {
        val repo = RoomBookmarkRepository(db.bookmarks())
        repo.toggle("s0"); assertEquals(setOf("s0"), repo.ids.first())
        repo.toggle("s0"); assertTrue(repo.ids.first().isEmpty())
    }
    @Test fun followingToggles() = runBlocking {
        val repo = RoomFollowingRepository(db.following())
        repo.toggle("a"); assertEquals(setOf("a"), repo.ids.first())
        repo.toggle("a"); assertTrue(repo.ids.first().isEmpty())
    }
    @Test fun historyIsNewestFirstAndUnique() = runBlocking {
        val dao = db.history()
        dao.record(ReadingHistoryEntity("s0", 1))
        dao.record(ReadingHistoryEntity("s1", 2))
        dao.record(ReadingHistoryEntity("s0", 3))
        assertEquals(listOf("s0", "s1"), dao.observeIds().first())
    }
    @Test fun dataSurvivesReopen() = runBlocking {
        db.bookmarks().toggle("s0", 1)
        db.preferences().put(UserPreferenceEntity("language", "bn"))
        db.close(); db = open()
        assertEquals(listOf("s0"), db.bookmarks().observeIds().first())
        assertEquals("bn", db.preferences().observeAll().first().single().value)
    }
}
