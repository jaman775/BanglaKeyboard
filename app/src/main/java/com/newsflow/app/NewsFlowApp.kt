package com.newsflow.app

import okhttp3.OkHttpClient
import com.newsflow.app.core.common.SyncScheduler
import com.newsflow.app.domain.model.SyncSettings
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import com.newsflow.app.di.AppContainer

class NewsFlowApp : Application(), ImageLoaderFactory {
    // Coil sizes images to their layout; this adds a bounded disk cache.
    override fun newImageLoader() = ImageLoader.Builder(this)
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes(50L * 1024 * 1024).build() }
        .respectCacheHeaders(false)
        .okHttpClient {
            OkHttpClient.Builder().addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", "NewsFlow/1.0 (Android)")
                    .header("Accept", "image/*").build())
            }.build()
        }
        .crossfade(true)
        .build()

    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            container.preferences.values.map { SyncSettings.from(it) }.distinctUntilChanged()
                .collect { SyncScheduler.apply(this@NewsFlowApp, it) }
        }
    }
}
