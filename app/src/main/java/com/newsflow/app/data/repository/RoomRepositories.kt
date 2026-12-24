package com.newsflow.app.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import com.newsflow.app.core.utils.normalizeSearch
import kotlinx.coroutines.flow.Flow
import java.text.DateFormat
import java.util.Date
import androidx.room.withTransaction
import com.newsflow.app.data.local.*
import com.newsflow.app.domain.model.*
import com.newsflow.app.domain.repository.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

private fun NewsSourceEntity.toModel() = Publisher(id, name, lang, enabled, custom, websiteUrl, feedUrl, logoUrl)

private fun toArticles(rows: List<NewsArticleEntity>, sources: List<NewsSourceEntity>): List<Article> {
    val byId = labelEditions(sources.map { it.toModel() }).associateBy { it.id }
    val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    return rows.mapNotNull { row ->
        val source = byId[row.sourceId] ?: return@mapNotNull null
        val category = Category.entries.firstOrNull { it.name == row.categoryId } ?: Category.UNCATEGORIZED
        val date = when {
            row.url == null -> row.dateLabel
            row.publishedAt == 0L -> ""
            else -> format.format(Date(row.publishedAt))
        }
        Article(row.id, row.title, source, category, row.lang, date, row.description, row.url, row.imageUrl)
    }
}

class RoomSearchRepository(private val db: NewsFlowDatabase) : SearchRepository {
    override fun article(id: String) = combine(db.articles().observeById(id), db.sources().observeAll()) { rows, sources ->
        toArticles(rows, sources).firstOrNull()
    }
    override fun counts() = db.articles().counts().map { list -> list.associate { it.sourceId to it.total } }
    override fun search(query: String, filters: SearchFilters, limit: Int): Flow<List<Article>> {
        val q = normalizeSearch(query).replace("!", "!!").replace("%", "!%").replace("_", "!_")
        val (from, to) = filters.bounds()
        val rows = db.articles().search(if (q.isEmpty()) "" else "%$q%", filters.categories.map { it.name }, filters.categories.size,
            filters.language, filters.publishers.toList(), filters.publishers.size, from, to, filters.sort.name, limit)
        return combine(rows, db.sources().observeAll()) { found, sources -> toArticles(found, sources) }.flowOn(Dispatchers.Default)
    }
}

class RoomArticleRepository(private val db: NewsFlowDatabase) : ArticleRepository {
    override val articles = combine(db.articles().observeAll(), db.sources().observeAll()) { rows, sources ->
        toArticles(rows, sources)
    }.flowOn(Dispatchers.Default)

    override fun latest(limit: Int, lang: String, category: String) = combine(
        db.articles().observeLatest(limit, lang, category), db.sources().observeAll()) { rows, sources ->
        toArticles(rows, sources)
    }.flowOn(Dispatchers.Default)

    override suspend fun seedSamples() = db.withTransaction {
        db.sources().insert(SampleNewsRepository.publishers.map { NewsSourceEntity(it.id, it.name, it.lang) })
        db.articles().insertCategories(Category.entries.drop(1).map { CategoryEntity(it.name) })
        db.articles().insert(SampleNewsRepository.articles.mapIndexed { i, a ->
            NewsArticleEntity(a.id, a.publisher.id, a.category.name, a.title, a.lang, null, 100L - i, a.date)
        })
    }
}

class RoomSourceRepository(db: NewsFlowDatabase) : SourceRepository {
    override val sources = db.sources().observeAll().map { list -> labelEditions(list.map { it.toModel() }) }
}
class RoomBookmarkRepository(private val dao: BookmarkDao) : BookmarkRepository {
    override val ids = dao.observeIds().map { it.toSet() }
    override suspend fun toggle(id: String) = dao.toggle(id, System.currentTimeMillis())
}
class RoomFollowingRepository(private val dao: FollowedSourceDao) : FollowingRepository {
    override val ids = dao.observeIds().map { it.toSet() }
    override suspend fun toggle(id: String) = dao.toggle(id, System.currentTimeMillis())
}
class RoomHistoryRepository(private val dao: ReadingHistoryDao) : HistoryRepository {
    override val ids = dao.observeIds()
    override suspend fun record(id: String) = dao.record(ReadingHistoryEntity(id, System.currentTimeMillis()))
}
class RoomPreferencesRepository(private val dao: UserPreferenceDao) : PreferencesRepository {
    override val values = dao.observeAll().map { list -> list.associate { it.key to it.value } }
    override suspend fun put(key: String, value: String) = dao.put(UserPreferenceEntity(key, value))
}
