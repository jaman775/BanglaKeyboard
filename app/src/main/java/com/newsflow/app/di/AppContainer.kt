package com.newsflow.app.di

import com.newsflow.app.data.local.MIGRATION_7_8
import com.newsflow.app.core.utils.normalizeSearch
import com.newsflow.app.data.local.MIGRATION_6_7
import com.newsflow.app.data.remote.ArticleReader
import com.newsflow.app.data.local.MIGRATION_5_6
import com.newsflow.app.data.local.MIGRATION_4_5
import com.newsflow.app.core.common.Notifier
import com.newsflow.app.data.local.MIGRATION_3_4
import com.newsflow.app.core.utils.NetworkMonitor
import com.newsflow.app.data.local.MIGRATION_2_3
import com.newsflow.app.data.local.MIGRATION_1_2
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.Cache
import okhttp3.OkHttpClient
import android.content.Context
import androidx.room.Room
import com.newsflow.app.data.local.NewsFlowDatabase
import com.newsflow.app.data.repository.*
import com.newsflow.app.domain.repository.*

class AppContainer(context: Context) {
    private val app = context.applicationContext
    private val db = Room.databaseBuilder(app, NewsFlowDatabase::class.java, "newsflow.db")
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8).build()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS)
        .cache(Cache(File(app.cacheDir, "feeds"), 30L * 1024 * 1024)).build()
    val notifications = db.notifications()
    private val notifier = Notifier(app, db)
    private val rss = RssFeedRepository(db, client) { notifier.notify(it) }
    val feeds: FeedRepository = rss
    val sync: SyncRepository = rss
    val customSources: CustomSourceRepository = RoomCustomSourceRepository(db, client)
    val reader = ArticleReader(client)
    suspend fun correctArticle(id: String, title: String, image: String?) =
        db.articles().correct(id, title, image, normalizeSearch(title))
    val network = NetworkMonitor(app)

    val settings: SettingsRepository = DataStoreSettingsRepository(app)
    val articles: ArticleRepository = RoomArticleRepository(db)
    val search: SearchRepository = RoomSearchRepository(db)
    val sources: SourceRepository = RoomSourceRepository(db)
    val bookmarks: BookmarkRepository = RoomBookmarkRepository(db.bookmarks())
    val following: FollowingRepository = RoomFollowingRepository(db.following())
    val history: HistoryRepository = RoomHistoryRepository(db.history())
    val preferences: PreferencesRepository = RoomPreferencesRepository(db.preferences())
}
