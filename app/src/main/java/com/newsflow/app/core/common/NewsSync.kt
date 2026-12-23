package com.newsflow.app.core.common

import android.content.Context
import androidx.work.*
import com.newsflow.app.NewsFlowApp
import com.newsflow.app.domain.model.SyncSettings
import com.newsflow.app.domain.repository.SyncRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

class NewsSyncWorker(context: Context, params: WorkerParameters, private val repo: SyncRepository) : CoroutineWorker(context, params) {
    constructor(context: Context, params: WorkerParameters) :
        this(context, params, (context.applicationContext as NewsFlowApp).container.sync)

    override suspend fun doWork(): Result = try {
        val failed = repo.sync()
        // A retry only refetches sources without a recent success.
        if (failed.isNotEmpty() && runAttemptCount < 3 && repo.canRetry(failed)) Result.retry() else Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
}

object SyncScheduler {
    fun apply(context: Context, s: SyncSettings, name: String = "news-sync") {
        val work = WorkManager.getInstance(context)
        if (!s.auto) { work.cancelUniqueWork(name); return }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (s.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build()
        val request = PeriodicWorkRequestBuilder<NewsSyncWorker>(s.minutes, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        work.enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
