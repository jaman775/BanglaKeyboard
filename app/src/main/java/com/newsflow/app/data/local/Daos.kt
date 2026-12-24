package com.newsflow.app.data.local

import com.newsflow.app.domain.model.SourceStatus
import com.newsflow.app.domain.model.SyncRun
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface NewsArticleDao {
    @Query("""SELECT * FROM articles WHERE id IN (SELECT id FROM articles ORDER BY publishedAt DESC LIMIT 200)
        OR id IN (SELECT articleId FROM bookmarks)
        OR id IN (SELECT articleId FROM reading_history ORDER BY readAt DESC LIMIT 50)
        ORDER BY publishedAt DESC, id""")
    fun observeAll(): Flow<List<NewsArticleEntity>>
    // IGNORE keeps the existing row, so bookmarks and history are never cascaded away.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(items: List<NewsArticleEntity>)
    // Substring LIKE cannot use an index; the filter columns are indexed.
    @Query("""SELECT a.* FROM articles a JOIN sources s ON s.id = a.sourceId
        WHERE (:pattern = '' OR a.searchText LIKE :pattern ESCAPE '!')
        AND (:categoryCount = 0 OR a.categoryId IN (:categories))
        AND (:lang = '' OR a.lang = :lang)
        AND (:sourceCount = 0 OR a.sourceId IN (:sources))
        AND a.publishedAt >= :from AND a.publishedAt < :to
        ORDER BY CASE WHEN :sort = 'PUBLISHER' THEN s.name END COLLATE NOCASE,
        CASE WHEN :sort = 'OLDEST' THEN (CASE a.publishedAt WHEN 0 THEN 9223372036854775807 ELSE a.publishedAt END) END,
        a.publishedAt DESC, a.id LIMIT :limit""")
    fun search(pattern: String, categories: List<String>, categoryCount: Int, lang: String, sources: List<String>,
        sourceCount: Int, from: Long, to: Long, sort: String, limit: Int): Flow<List<NewsArticleEntity>>
    @Query("SELECT * FROM articles WHERE id IN (:ids)")
    suspend fun byIds(ids: List<String>): List<NewsArticleEntity>
    @Query("SELECT url FROM articles WHERE sourceId = :sourceId AND url IS NOT NULL")
    suspend fun urls(sourceId: String): List<String>
    @Query("SELECT url FROM articles WHERE sourceId = :sourceId AND url IS NOT NULL AND imageUrl IS NOT NULL")
    suspend fun illustrated(sourceId: String): List<String>
    @Query("""UPDATE articles SET searchText = :search || char(10) || searchText, title = :title,
        imageUrl = COALESCE(:image, imageUrl) WHERE id = :id AND title != :title""")
    suspend fun correct(id: String, title: String, image: String?, search: String)
    @Query("SELECT * FROM articles WHERE id = :id")
    fun observeById(id: String): Flow<List<NewsArticleEntity>>
    @Query("SELECT sourceId, COUNT(*) AS total FROM articles GROUP BY sourceId")
    fun counts(): Flow<List<SourceCount>>
    @Query("UPDATE articles SET imageUrl = :image WHERE id = :id AND imageUrl IS NULL")
    suspend fun fillImage(id: String, image: String)
    // The filters apply before the limit, so a page is full even when other languages are newer.
    @Query("""SELECT * FROM articles WHERE id IN (SELECT a.id FROM articles a JOIN sources s ON s.id = a.sourceId
        WHERE s.enabled = 1 AND (:lang = '' OR a.lang = :lang) AND (:category = '' OR a.categoryId = :category)
        ORDER BY a.publishedAt DESC, a.id LIMIT :limit)
        OR id IN (SELECT articleId FROM bookmarks)
        OR id IN (SELECT articleId FROM reading_history ORDER BY readAt DESC LIMIT 50)
        ORDER BY publishedAt DESC, id""")
    fun observeLatest(limit: Int, lang: String = "", category: String = ""): Flow<List<NewsArticleEntity>>
    @Upsert suspend fun upsert(items: List<NewsArticleEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategories(items: List<CategoryEntity>)
}

@Dao
interface NewsSourceDao {
    @Query("SELECT * FROM sources ORDER BY id")
    fun observeAll(): Flow<List<NewsSourceEntity>>
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(items: List<NewsSourceEntity>)
    @Query("UPDATE sources SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)
    @Update suspend fun update(item: NewsSourceEntity)
    @Query("DELETE FROM articles WHERE sourceId IN (SELECT id FROM sources WHERE id = :id AND custom = 1)")
    suspend fun deleteCustomArticles(id: String)
    @Query("DELETE FROM sources WHERE id = :id AND custom = 1")
    suspend fun deleteCustom(id: String)
}

@Dao
interface BookmarkDao {
    @Query("SELECT articleId FROM bookmarks ORDER BY savedAt DESC")
    fun observeIds(): Flow<List<String>>
    @Insert suspend fun insert(item: BookmarkEntity)
    @Query("DELETE FROM bookmarks WHERE articleId = :id")
    suspend fun delete(id: String): Int
    @Transaction
    suspend fun toggle(id: String, now: Long) { if (delete(id) == 0) insert(BookmarkEntity(id, now)) }
}

@Dao
interface FollowedSourceDao {
    @Query("SELECT sourceId FROM followed_sources ORDER BY followedAt DESC")
    fun observeIds(): Flow<List<String>>
    @Insert suspend fun insert(item: FollowedSourceEntity)
    @Query("DELETE FROM followed_sources WHERE sourceId = :id")
    suspend fun delete(id: String): Int
    @Transaction
    suspend fun toggle(id: String, now: Long) { if (delete(id) == 0) insert(FollowedSourceEntity(id, now)) }
}

@Dao
interface ReadingHistoryDao {
    @Query("SELECT articleId FROM reading_history ORDER BY readAt DESC")
    fun observeIds(): Flow<List<String>>
    @Upsert suspend fun record(item: ReadingHistoryEntity)
}

@Dao
interface UserPreferenceDao {
    @Query("SELECT * FROM preferences")
    fun observeAll(): Flow<List<UserPreferenceEntity>>
    @Upsert suspend fun put(item: UserPreferenceEntity)
}

@Dao
interface SyncHistoryDao {
    @Insert suspend fun insert(item: SyncHistoryEntity)
    @Query("SELECT MAX(startedAt) FROM sync_history WHERE sourceId = :id AND success = 1")
    suspend fun lastSuccess(id: String): Long?
    @Query("""SELECT startedAt, COUNT(*) AS total, SUM(success = 0) AS failed, SUM(newCount) AS updated,
        GROUP_CONCAT(CASE WHEN success = 0 THEN sourceId || ': ' || IFNULL(message, '?') END, char(10)) AS errors
        FROM sync_history GROUP BY startedAt ORDER BY startedAt DESC LIMIT 50""")
    fun runs(): Flow<List<SyncRun>>
    @Query("""SELECT COUNT(*) FROM sync_history h WHERE sourceId IN (:ids) AND transientError = 1
        AND startedAt = (SELECT MAX(startedAt) FROM sync_history WHERE sourceId = h.sourceId)""")
    suspend fun transientCount(ids: List<String>): Int
    @Query("""SELECT sourceId, MAX(startedAt) AS lastTry, MAX(CASE WHEN success = 1 THEN startedAt END) AS lastSuccess
        FROM sync_history GROUP BY sourceId""")
    fun statuses(): Flow<List<SourceStatus>>
    @Query("DELETE FROM sync_history WHERE startedAt < :before")
    suspend fun prune(before: Long)
}

@Dao
interface NotificationDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(item: NotificationEntity): Long
    @Query("SELECT * FROM notifications WHERE cleared = 0 ORDER BY postedAt DESC")
    fun observe(): Flow<List<NotificationEntity>>
    @Query("UPDATE notifications SET read = 1 WHERE articleId = :id") suspend fun markRead(id: String)
    // Rows stay as the record of what was already sent.
    @Query("UPDATE notifications SET cleared = 1") suspend fun clear()
    @Query("SELECT EXISTS(SELECT 1 FROM articles WHERE id = :id)") suspend fun articleExists(id: String): Boolean
}
