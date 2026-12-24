package com.newsflow.app.data.repository

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.HttpUrl.Companion.toHttpUrl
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

class RssFeedRepository(private val db: NewsFlowDatabase, private val client: OkHttpClient,
    private val onNewArticles: suspend (List<NewsArticleEntity>) -> Unit = {}) : FeedRepository, SyncRepository {
    private val fresh = ConcurrentLinkedQueue<NewsArticleEntity>()
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val slots = Semaphore(4)
    private val active = AtomicInteger()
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
        db.articles().insertCategories(Category.entries.drop(1).map { CategoryEntity(it.name) })
    }

    override suspend fun setEnabled(id: String, enabled: Boolean) = db.sources().setEnabled(id, enabled)

    override suspend fun refresh(id: String?, force: Boolean): Set<String> {
        if (active.getAndIncrement() == 0) syncing.value = true
        try {
            val run = System.currentTimeMillis()
            db.sync().prune(run - 30L * 86_400_000)
            return coroutineScope {
                db.sources().observeAll().first()
                    .filter { if (id == null) it.enabled else it.id == id }
                    .map { source ->
                        async(Dispatchers.IO) {
                            // One lock per source: a slow site never blocks refreshing another.
                            locks.getOrPut(source.id) { Mutex() }.withLock {
                                slots.withPermit { source.id.takeUnless { fetch(source, force, run) } }
                            }
                        }
                    }
                    .awaitAll().filterNotNull().toSet()
            }
        } finally {
            if (active.decrementAndGet() == 0) syncing.value = false
        }
    }

    private suspend fun fetch(source: NewsSourceEntity, force: Boolean, now: Long): Boolean {
        if (!force && now - (db.sync().lastSuccess(source.id) ?: 0) < 10 * 60_000) return true
        return try {
            val known = db.articles().urls(source.id).toSet()
            val illustrated = db.articles().illustrated(source.id).toSet()
            val items = SiteFetcher(client).fetch(source.feedUrl.toHttpUrl(), source.name, known)
            // Sources hidden by the upgrade must not keep a new source from owning an article.
            val retired = db.sources().observeAll().first().filter { !it.custom && !it.enabled }.map { it.id }.toSet()
            val added = mutableListOf<NewsArticleEntity>()
            db.withTransaction {
                // The first successful fetch of a source is history, not news.
                val initial = db.sync().lastSuccess(source.id) == null
                val rows = items.map {
                    val category = categoryOf(it.category)
                    NewsArticleEntity(it.id, source.id, category.name, it.title, source.lang.ifEmpty { it.lang }, it.url,
                        it.publishedAt, "", it.description, it.imageUrl, it.category,
                        searchText(it.title, it.description, source.name, category))
                }
                val old = db.articles().byIds(rows.map { it.id }).associateBy { it.id }
                val merged = rows.map { it.copy(imageUrl = it.imageUrl ?: old[it.id]?.imageUrl) }
                val changed = merged.filter { row ->
                    val before = old[row.id]
                    before == null || before.sourceId in retired || (before.sourceId == row.sourceId && before != row)
                }
                db.articles().upsert(changed)
                if (!initial) added += changed.filter { it.id !in old && it.publishedAt > now - 86_400_000 }
                db.sync().insert(SyncHistoryEntity(startedAt = now, success = true, message = null, sourceId = source.id, newCount = changed.size))
            }
            fresh.addAll(added) // only after the transaction commits
            try {
                ArticleReader(client).images(items, illustrated).forEach { item ->
                    item.imageUrl?.let { db.articles().fillImage(item.id, it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The headlines are already stored. A missing picture is not a failed sync.
            }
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
