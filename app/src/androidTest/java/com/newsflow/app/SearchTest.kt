package com.newsflow.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import com.newsflow.app.core.utils.searchText
import com.newsflow.app.data.local.*
import com.newsflow.app.data.repository.RoomSearchRepository
import com.newsflow.app.domain.model.*
import java.time.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NewsFlowDatabase::class.java).build()
    private val repo = RoomSearchRepository(db)
    private val now = System.currentTimeMillis()

    private fun row(id: String, title: String, source: String, category: Category, lang: String, time: Long) =
        NewsArticleEntity(id, source, category.name, title, lang, "https://e.com/$id", time, "",
            searchText = searchText(title, "", source, category))

    @Before fun setUp() = runBlocking {
        db.sources().insert(listOf(NewsSourceEntity("a", "Alpha", "en"), NewsSourceEntity("b", "Beta", "bn")))
        db.articles().insertCategories(Category.entries.map { CategoryEntity(it.name) })
        db.articles().insert(listOf(
            row("1", "Election Results", "a", Category.POLITICS, "en", now),
            row("2", "বাংলা সংবাদ", "b", Category.SPORTS, "bn", now - 40L * 86_400_000),
        ))
    }
    @After fun tearDown() = db.close()

    private fun ids(q: String = "", f: SearchFilters = SearchFilters()) = runBlocking { repo.search(q, f, 50).first().map { it.id } }

    @Test fun englishIgnoresCase() = assertEquals(listOf("1"), ids("eLECTION"))
    @Test fun bengaliAndCategoryNames() {
        assertEquals(listOf("2"), ids("সংবাদ"))
        assertEquals(listOf("2"), ids("খেলা"))
    }
    @Test fun emptyAndUnmatched() {
        assertEquals(listOf("1", "2"), ids())
        assertTrue(ids("%").isEmpty())
    }
    @Test fun combinedFiltersAndClearing() {
        val f = SearchFilters(setOf(Category.POLITICS), "en", setOf("a"), DatePreset.TODAY)
        assertEquals(listOf("1"), ids("election", f))
        assertTrue(ids("election", f.copy(language = "bn")).isEmpty())
        assertEquals(2, ids(f = SearchFilters()).size)
    }
    @Test fun dateRanges() {
        assertEquals(listOf("1"), ids(f = SearchFilters(date = DatePreset.MONTH)))
        val f = SearchFilters(date = DatePreset.CUSTOM, from = LocalDate.of(2026, 1, 1), to = LocalDate.of(2026, 1, 1))
        val (from, to) = f.bounds(zone = ZoneOffset.UTC)
        assertEquals(86_400_000L, to - from)
    }
    @Test fun sorting() {
        assertEquals(listOf("2", "1"), ids(f = SearchFilters(sort = SortOrder.OLDEST)))
        assertEquals(listOf("1", "2"), ids(f = SearchFilters(sort = SortOrder.PUBLISHER)))
    }
    @Test fun queryIsFastOnThousandsOfRows() {
        runBlocking { db.articles().insert((10..5009).map { row("$it", "Item $it", "a", Category.WORLD, "en", it.toLong()) }) }
        val start = System.nanoTime()
        assertEquals(listOf("4321"), ids("item 4321"))
        assertTrue((System.nanoTime() - start) / 1_000_000 < 1_000)
    }
}
