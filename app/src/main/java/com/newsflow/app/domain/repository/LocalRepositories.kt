package com.newsflow.app.domain.repository

import com.newsflow.app.domain.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

interface ArticleRepository {
    /** Empty [lang] or [category] means no filter. */
    fun latest(limit: Int, lang: String = "", category: String = ""): Flow<List<Article>>
    val articles: Flow<List<Article>>
    suspend fun seedSamples()
}
interface FeedRepository {
    suspend fun ensureSources()
    suspend fun setEnabled(id: String, enabled: Boolean)
    /** Returns the ids of sources that failed. A null id means all enabled sources. */
    suspend fun refresh(id: String? = null, force: Boolean = false): Set<String>
}
interface SearchRepository {
    fun article(id: String): Flow<Article?>
    fun counts(): Flow<Map<String, Int>>
    fun search(query: String, filters: SearchFilters, limit: Int): Flow<List<Article>>
}
interface SyncRepository {
    val syncing: Flow<Boolean>
    val runs: Flow<List<SyncRun>>
    val statuses: Flow<List<SourceStatus>> get() = emptyFlow()
    /** Syncs enabled sources and returns the ids that failed. */
    suspend fun sync(): Set<String>
    suspend fun canRetry(failed: Set<String>): Boolean
}
interface CustomSourceRepository {
    /** A null id adds a source; otherwise it edits that custom source. */
    suspend fun save(id: String?, name: String, website: String, feed: String, lang: String = ""): SaveResult
    suspend fun delete(id: String)
}
interface SourceRepository { val sources: Flow<List<Publisher>> }
interface BookmarkRepository { val ids: Flow<Set<String>>; suspend fun toggle(id: String) }
interface FollowingRepository { val ids: Flow<Set<String>>; suspend fun toggle(id: String) }
interface HistoryRepository { val ids: Flow<List<String>>; suspend fun record(id: String) }
interface PreferencesRepository { val values: Flow<Map<String, String>>; suspend fun put(key: String, value: String) }
