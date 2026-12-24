package com.newsflow.app.data.local

import com.newsflow.app.core.utils.categoryOf
import com.newsflow.app.core.utils.searchText
import com.newsflow.app.domain.model.Category
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.*

@Database(
    entities = [NewsArticleEntity::class, NewsSourceEntity::class, CategoryEntity::class, BookmarkEntity::class,
        FollowedSourceEntity::class, ReadingHistoryEntity::class, UserPreferenceEntity::class, SyncHistoryEntity::class, NotificationEntity::class],
    version = 8,
    exportSchema = true,
)
abstract class NewsFlowDatabase : RoomDatabase() {
    abstract fun sync(): SyncHistoryDao
    abstract fun notifications(): NotificationDao
    abstract fun articles(): NewsArticleDao
    abstract fun sources(): NewsSourceDao
    abstract fun bookmarks(): BookmarkDao
    abstract fun following(): FollowedSourceDao
    abstract fun history(): ReadingHistoryDao
    abstract fun preferences(): UserPreferenceDao
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        listOf(
            "ALTER TABLE sources ADD COLUMN feedUrl TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE sources ADD COLUMN enabled INTEGER NOT NULL DEFAULT 1",
            "ALTER TABLE articles ADD COLUMN description TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE articles ADD COLUMN imageUrl TEXT",
            "ALTER TABLE articles ADD COLUMN feedCategory TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE sync_history ADD COLUMN sourceId TEXT NOT NULL DEFAULT ''",
            // Remove Phase 3 sample rows. Cascades are off during migrations.
            "DELETE FROM bookmarks WHERE articleId IN (SELECT id FROM articles WHERE url IS NULL)",
            "DELETE FROM reading_history WHERE articleId IN (SELECT id FROM articles WHERE url IS NULL)",
            "DELETE FROM articles WHERE url IS NULL",
            "DELETE FROM followed_sources WHERE sourceId IN ('a', 'b', 'c')",
            "DELETE FROM sources WHERE id IN ('a', 'b', 'c')",
        ).forEach(db::execSQL)
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE articles ADD COLUMN searchText TEXT NOT NULL DEFAULT ''")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_articles_lang ON articles (lang)")
        Category.entries.drop(1).forEach { db.execSQL("INSERT OR IGNORE INTO categories (id) VALUES (?)", arrayOf<Any>(it.name)) }
        db.query("SELECT a.id, a.title, a.description, s.name, a.feedCategory FROM articles a JOIN sources s ON s.id = a.sourceId").use {
            while (it.moveToNext()) {
                val category = categoryOf(it.getString(4))
                db.execSQL("UPDATE articles SET categoryId = ?, searchText = ? WHERE id = ?",
                    arrayOf<Any>(category.name, searchText(it.getString(1), it.getString(2), it.getString(3), category), it.getString(0)))
            }
        }
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sync_history ADD COLUMN newCount INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE sync_history ADD COLUMN transientError INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `notifications` (`articleId` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                "`publisher` TEXT NOT NULL, `type` TEXT NOT NULL, `postedAt` INTEGER NOT NULL, " +
                "`read` INTEGER NOT NULL, `cleared` INTEGER NOT NULL, PRIMARY KEY(`articleId`))",
        )
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sources ADD COLUMN websiteUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE sources ADD COLUMN custom INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sources ADD COLUMN logoUrl TEXT NOT NULL DEFAULT ''")
    }
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val builtIn = "SELECT id FROM sources WHERE custom = 0"
        val doomed = "SELECT id FROM articles WHERE sourceId IN ($builtIn) AND id NOT IN (SELECT articleId FROM bookmarks)"
        // Cascades are off during migrations, so dependents are removed explicitly.
        db.execSQL("DELETE FROM reading_history WHERE articleId IN ($doomed)")
        db.execSQL("DELETE FROM articles WHERE id IN ($doomed)")
        db.execSQL("DELETE FROM followed_sources WHERE sourceId IN ($builtIn)")
        db.execSQL("DELETE FROM sources WHERE custom = 0 AND id NOT IN (SELECT sourceId FROM articles)")
        db.execSQL("UPDATE sources SET enabled = 0 WHERE custom = 0")
    }
}
