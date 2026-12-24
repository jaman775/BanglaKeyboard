package com.newsflow.app.data.repository

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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

class RssFeedRepository(private val db: NewsFlowDatabase, private val client: OkHttpClient,
    private val onNewArticles: suspend (List<NewsArticleEntity>) -> Unit = {}) : FeedRepository, SyncRepository {
    private val fresh = ConcurrentLinkedQueue<NewsArticleEntity>()
    private val locks = ConcurrentHashMap<String, Mutex>()
    private val lastStarted = ConcurrentHashMap<String, Pair<Long, Boolean>>()
    private val lanes = Semaphore(6)
    private val pictureLanes = Semaphore(3)
    private val fetcher = SiteFetcher(client)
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

    override val statuses = db.sync().statuses()

    override suspend fun refresh(id: String?, force: Boolean): Set<String> {
        if (active.getAndIncrement() == 0) syncing.value = true
        try {
            val run = System.currentTimeMillis()
            db.sync().prune(run - 30L * 86_400_000)
            // Longest-waiting first, so a run cut short by the system does not starve the same sites again.
            val due = db.sources().observeAll().first()
                .filter { if (id == null) it.enabled else it.id == id }
                .map { it to (db.sync().lastSuccess(it.id) ?: 0L) }
                .sortedBy { it.second }
                .map { it.first }
            // Pictures are filled in beside the headlines and never hold a headline lane.
            return coroutineScope {
                val pictures = this
                inLanes(due, lanes, PATIENCE_MS, { locks[it.id]?.isLocked != true }) { source ->
                    // One lock per source, so the same site is never fetched twice at once.
                    locks.getOrPut(source.id) { Mutex() }.withLock {
                        val other = lastStarted[source.id]
                        // Another refresh fetched this site after this one was asked for.
                        val ok = if (other != null && other.first > run) other.second else {
                            val started = System.currentTimeMillis()
                            fetch(source, force, run, pictures).also { lastStarted[source.id] = started to it }
                        }
                        source.id.takeUnless { ok }
                    }
                }.filterNotNull().toSet()
            }
        } finally {
            if (active.decrementAndGet() == 0) syncing.value = false
        }
    }

    /** Each attempt has a time budget; a temporary failure is tried once more. */
    private suspend fun download(source: NewsSourceEntity, known: Set<String>): List<FeedItem> {
        suspend fun once() = withTimeoutOrNull(SOURCE_BUDGET_MS) {
            runInterruptible(Dispatchers.IO) {
                fetcher.fetch(source.feedUrl.toHttpUrl(), source.name, known,
                    source.websiteUrl.toHttpUrlOrNull(), source.lang)
            }
        } ?: throw IOException("Timed out")
        return try {
            once()
        } catch (e: Exception) {
            if (e is CancellationException || !temporary(e)) throw e
            delay(1_500)
            once()
        }
    }

    private fun temporary(e: Exception) =
        e is IOException || (e is HttpException && (e.code >= 500 || e.code == 408 || e.code == 429))

    private suspend fun fetch(source: NewsSourceEntity, force: Boolean, now: Long, pictures: CoroutineScope): Boolean {
        if (!force && now - (db.sync().lastSuccess(source.id) ?: 0) < 10 * 60_000) return true
        return try {
            val known = db.articles().urls(source.id).toSet()
            val illustrated = db.articles().illustrated(source.id).toSet()
            val items = download(source, known)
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
                val seen = System.currentTimeMillis()
                val merged = rows.map {
                    val before = old[it.id]
                    it.copy(imageUrl = it.imageUrl ?: before?.imageUrl,
                        publishedAt = publicationTime(it.publishedAt, before?.publishedAt, seen))
                }
                val changed = merged.filter { row ->
                    val before = old[row.id]
                    before == null || before.sourceId in retired || (before.sourceId == row.sourceId && before != row)
                }
                db.articles().upsert(changed)
                val arrived = changed.filter { it.id !in old }
                if (!initial) added += arrived.filter { it.publishedAt > now - 86_400_000 }
                db.sync().insert(SyncHistoryEntity(startedAt = now, success = true, message = null, sourceId = source.id, newCount = arrived.size))
            }
            fresh.addAll(added) // only after the transaction commits
            pictures.launch(Dispatchers.IO) {
                pictureLanes.withPermit {
                    try {
                        ArticleReader(client).images(items, illustrated).forEach { item ->
                            item.imageUrl?.let { db.articles().fillImage(item.id, it) }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // The headlines are already stored. A missing picture is not a failed sync.
                    }
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // If the database itself is failing, recording the failure may fail too.
            runCatching { db.sync().insert(SyncHistoryEntity(startedAt = now, success = false,
                message = e.message ?: e.javaClass.simpleName, sourceId = source.id, transientError = temporary(e))) }
            false
        }
    }

    private companion object {
        const val PATIENCE_MS = 5_000L
        const val SOURCE_BUDGET_MS = 90_000L
    }
}
