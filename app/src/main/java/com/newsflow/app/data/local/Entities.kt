package com.newsflow.app.data.local

import androidx.room.*

@Entity(tableName = "sources")
data class NewsSourceEntity(@PrimaryKey val id: String, val name: String, val lang: String, val feedUrl: String = "", val enabled: Boolean = true,
    val websiteUrl: String = "", val custom: Boolean = false, val logoUrl: String = "")

@Entity(tableName = "categories")
data class CategoryEntity(@PrimaryKey val id: String)

@Entity(
    tableName = "articles",
    foreignKeys = [
        ForeignKey(NewsSourceEntity::class, ["id"], ["sourceId"]),
        ForeignKey(CategoryEntity::class, ["id"], ["categoryId"]),
    ],
    indices = [Index("sourceId"), Index("categoryId"), Index("publishedAt"), Index("lang"), Index("url", unique = true)],
)
data class NewsArticleEntity(
    @PrimaryKey val id: String, val sourceId: String, val categoryId: String,
    val title: String, val lang: String, val url: String?, val publishedAt: Long, val dateLabel: String,
    val description: String = "", val imageUrl: String? = null, val feedCategory: String = "", val searchText: String = "",
)

@Entity(tableName = "bookmarks", foreignKeys = [ForeignKey(NewsArticleEntity::class, ["id"], ["articleId"], onDelete = ForeignKey.CASCADE)])
data class BookmarkEntity(@PrimaryKey val articleId: String, val savedAt: Long)

@Entity(tableName = "followed_sources", foreignKeys = [ForeignKey(NewsSourceEntity::class, ["id"], ["sourceId"], onDelete = ForeignKey.CASCADE)])
data class FollowedSourceEntity(@PrimaryKey val sourceId: String, val followedAt: Long)

@Entity(tableName = "reading_history", foreignKeys = [ForeignKey(NewsArticleEntity::class, ["id"], ["articleId"], onDelete = ForeignKey.CASCADE)], indices = [Index("readAt")])
data class ReadingHistoryEntity(@PrimaryKey val articleId: String, val readAt: Long)

@Entity(tableName = "preferences")
data class UserPreferenceEntity(@PrimaryKey val key: String, val value: String)

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val articleId: String, val title: String, val publisher: String, val type: String,
    val postedAt: Long, val read: Boolean = false, val cleared: Boolean = false,
)

/** Written by the sync engine in a later phase. */
@Entity(tableName = "sync_history")
data class SyncHistoryEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val startedAt: Long, val success: Boolean, val message: String?, val sourceId: String = "",
    val newCount: Int = 0, val transientError: Boolean = false)

data class SourceCount(val sourceId: String, val total: Int)
