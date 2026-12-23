package com.newsflow.app.data.repository

import java.util.concurrent.ConcurrentLinkedQueue
import com.newsflow.app.domain.repository.SyncRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.newsflow.app.core.utils.categoryOf
import com.newsflow.app.core.utils.searchText
import androidx.room.withTransaction
import com.newsflow.app.data.local.*
import com.newsflow.app.data.remote.*
import com.newsflow.app.domain.model.Category
import com.newsflow.app.domain.repository.FeedRepository
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import okhttp3.Request

val DEFAULT_FEEDS = listOf(
    Triple("bbc", "BBC World", "https://feeds.bbci.co.uk/news/world/rss.xml"),
    Triple("aljazeera", "Al Jazeera", "https://www.aljazeera.com/xml/rss/all.xml"),
    Triple("dw", "DW English", "https://rss.dw.com/xml/rss-en-all"),
    Triple("npr", "NPR", "https://feeds.npr.org/1001/rss.xml"),
    Triple("guardian", "The Guardian", "https://www.theguardian.com/world/rss"),
    Triple("nyt", "New York Times World", "https://rss.nytimes.com/services/xml/rss/nyt/World.xml"),
    Triple("euronews", "Euronews", "https://www.euronews.com/rss"),
    Triple("france24", "France 24", "https://www.france24.com/en/rss"),
).map { NewsSourceEntity(it.first, it.second, "en", it.third) }

class HttpException(val code: Int) : Exception("HTTP $code")

class RssFeedRepository(private val db: NewsFlowDatabase, private val client: OkHttpClient,
    private val onNewArticles: suspend (List<NewsArticleEntity>) -> Unit = {}) : FeedRepository, SyncRepository {
    private val fresh = ConcurrentLinkedQueue<NewsArticleEntity>()
    private val mutex = Mutex()
    override val syncing = MutableStateFlow(false)
    override val runs = db.sync().runs()
    override suspend fun sync(): Set<String> {
        fresh.clear() // Articles found by in-app refreshes are not alerted.
        val failed = refresh(null, false)
        // A notification problem must not turn a good sync into a failed one.
        runCatching { onNewArticles(fresh.toList()) }.onFailure { if (it is CancellationException) throw it }
        fresh.clear()
        return failed
    }
    override suspend fun canRetry(failed: Set<String>) = db.sync().transientCount(failed.toList()) > 0

    override suspend fun ensureSources() = db.withTransaction {
        db.sources().insert(DEFAULT_FEEDS)
        db.articles().insertCategories(Category.entries.drop(1).map { CategoryEntity(it.name) })
    }

    override suspend fun setEnabled(id: String, enabled: Boolean) = db.sources().setEnabled(id, enabled)

    override suspend fun refresh(id: String?, force: Boolean): Set<String> = mutex.withLock {
        syncing.value = true
        try {
        val run = System.currentTimeMillis()
        db.sync().prune(run - 30L * 86_400_000)
        coroutineScope {
        db.sources().observeAll().first()
            .filter { if (id == null) it.enabled else it.id == id }
            .map { source -> async(Dispatchers.IO) { source.id.takeUnless { fetch(source, force, run) } } }
            .awaitAll().filterNotNull().toSet()
        }
        } finally {
            syncing.value = false
        }
    }

    private suspend fun fetch(source: NewsSourceEntity, force: Boolean, now: Long): Boolean {
        if (!force && now - (db.sync().lastSuccess(source.id) ?: 0) < 10 * 60_000) return true
        return try {
            val request = Request.Builder().url(source.feedUrl).header("User-Agent", "NewsFlow/1.0").build()
            val items = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw HttpException(response.code)
                val body = response.body!!
                if (body.source().request(5L * 1024 * 1024 + 1)) throw IllegalStateException("Feed is larger than 5 MB")
                FeedParser.parse(body.byteStream(), source.name)
            }
            val added = mutableListOf<NewsArticleEntity>()
            db.withTransaction {
                // The first successful fetch of a source is history, not news.
                val initial = db.sync().lastSuccess(source.id) == null
                val rows = items.map {
                    val category = categoryOf(it.category)
                    NewsArticleEntity(it.id, source.id, category.name, it.title, it.lang.ifEmpty { source.lang }, it.url,
                        it.publishedAt, "", it.description, it.imageUrl, it.category,
                        searchText(it.title, it.description, source.name, category))
                }
                val old = db.articles().byIds(rows.map { it.id }).associateBy { it.id }
                val changed = rows.filter { row ->
                    val before = old[row.id]
                    before == null || (before.sourceId == row.sourceId && before != row)
                }
                db.articles().upsert(changed)
                if (!initial) added += changed.filter { it.id !in old && it.publishedAt > now - 86_400_000 }
                db.sync().insert(SyncHistoryEntity(startedAt = now, success = true, message = null, sourceId = source.id, newCount = changed.size))
            }
            fresh.addAll(added) // only after the transaction commits
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val temporary = e is IOException || (e is HttpException && (e.code >= 500 || e.code == 408 || e.code == 429))
            // If the database itself is failing, recording the failure may fail too.
            runCatching { db.sync().insert(SyncHistoryEntity(startedAt = now, success = false,
                message = e.message ?: e.javaClass.simpleName, sourceId = source.id, transientError = temporary)) }
            false
        }
    }
}
