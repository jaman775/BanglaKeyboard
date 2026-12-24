package com.newsflow.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.*
import androidx.work.testing.*
import com.newsflow.app.core.common.*
import com.newsflow.app.data.local.*
import com.newsflow.app.data.repository.RssFeedRepository
import com.newsflow.app.domain.model.*
import com.newsflow.app.domain.repository.SyncRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun run(failed: Set<String>, retry: Boolean, attempt: Int = 0): ListenableWorker.Result = runBlocking {
        val repo = object : SyncRepository {
            override val syncing = flowOf(false)
            override val runs = flowOf(emptyList<SyncRun>())
            override suspend fun sync() = failed
            override suspend fun canRetry(failed: Set<String>) = retry
        }
        TestListenableWorkerBuilder<NewsSyncWorker>(context).setRunAttemptCount(attempt)
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters) =
                    NewsSyncWorker(appContext, workerParameters, repo)
            }).build().doWork()
    }
    @Test fun workerSucceedsAndRetries() {
        assertEquals(ListenableWorker.Result.success(), run(emptySet(), false))
        assertEquals(ListenableWorker.Result.retry(), run(setOf("a"), true))
        assertEquals(ListenableWorker.Result.success(), run(setOf("a"), true, 3))
    }
    @Test fun schedulingIsUniqueWithWifiConstraint() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        val work = WorkManager.getInstance(context)
        fun queued() = work.getWorkInfosForUniqueWork("t").get().filter { !it.state.isFinished }
        SyncScheduler.apply(context, SyncSettings(), "t")
        SyncScheduler.apply(context, SyncSettings(wifiOnly = true), "t")
        assertEquals(NetworkType.UNMETERED, queued().single().constraints.requiredNetworkType)
        SyncScheduler.apply(context, SyncSettings(auto = false), "t")
        assertTrue(queued().isEmpty())
    }
    @Test fun manualRefreshRecordsPartialFailure() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, NewsFlowDatabase::class.java).build()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val bad = chain.request().url.host.contains("npr")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(if (bad) 503 else 200).message("x")
                .body("<rss><channel><item><title>T</title><link>https://e.com/1</link></item></channel></rss>".toResponseBody())
                .build()
        }.build()
        val repo = RssFeedRepository(db, client)
        repo.ensureSources()
        db.sources().insert(listOf("bbc", "npr").map { com.newsflow.app.data.local.NewsSourceEntity(it, it, "en", "https://$it.example/feed") })
        assertEquals(setOf("npr"), repo.refresh(null, true))
        assertTrue(repo.canRetry(setOf("npr")))
        val result = repo.runs.first().single()
        assertEquals(2, result.total)
        assertEquals(1, result.failed)
        assertEquals(1, db.articles().observeAll().first().size)
        db.close()
    }
}
