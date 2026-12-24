package com.newsflow.app.core.common

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.newsflow.app.MainActivity
import com.newsflow.app.R
import com.newsflow.app.data.local.*
import com.newsflow.app.domain.model.*
import java.time.LocalTime
import kotlinx.coroutines.flow.first

private val ARTICLE_LINK = Regex("newsflow://article/([0-9a-f]{64})")

/** Any app can start the launcher activity, so accept only the ids this app generates. */
fun articleIdFrom(data: String?): String? = data?.let { ARTICLE_LINK.matchEntire(it)?.groupValues?.get(1) }

fun articleIntent(context: Context, id: String) = Intent(context, MainActivity::class.java)
    .setData(Uri.parse("newsflow://article/$id"))
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

class Notifier(private val context: Context, private val db: NewsFlowDatabase) {
    private fun createChannels() {
        val manager = context.getSystemService(NotificationManager::class.java)
        listOf(
            Triple("breaking", R.string.ch_breaking, NotificationManager.IMPORTANCE_HIGH),
            Triple("general", R.string.ch_general, NotificationManager.IMPORTANCE_DEFAULT),
            Triple("followed", R.string.ch_followed, NotificationManager.IMPORTANCE_DEFAULT),
        ).forEach { (id, name, level) -> manager.createNotificationChannel(NotificationChannel(id, context.getString(name), level)) }
    }

    init { createChannels() }

    /** Call only with newly inserted articles. Posts at most three per run. */
    @SuppressLint("MissingPermission") // areNotificationsEnabled() is false without the permission.
    suspend fun notify(articles: List<NewsArticleEntity>, hour: Int = LocalTime.now().hour) {
        val settings = NotificationSettings.from(db.preferences().observeAll().first().associate { it.key to it.value })
        val manager = NotificationManagerCompat.from(context)
        if (!settings.enabled || settings.isQuiet(hour) || !manager.areNotificationsEnabled()) return
        val followed = db.following().observeIds().first().toSet()
        val names = db.sources().observeAll().first().associate { it.id to it.name }
        var sent = 0
        articles.mapNotNull { a -> settings.typeFor(a.title, a.feedCategory, a.categoryId, a.sourceId, followed)?.let { a to it } }
            .sortedWith(compareBy<Pair<NewsArticleEntity, AlertType>> { it.second }.thenByDescending { it.first.publishedAt })
            .forEach { (a, type) ->
                if (sent == 3) return
                val publisher = names[a.sourceId].orEmpty()
                val row = NotificationEntity(a.id, a.title, publisher, type.name, System.currentTimeMillis())
                if (db.notifications().insert(row) == -1L) return@forEach
                val channel = when (type) { AlertType.BREAKING -> "breaking"; AlertType.FOLLOWED -> "followed"; else -> "general" }
                val tap = PendingIntent.getActivity(context, 0, articleIntent(context, a.id),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val notification = NotificationCompat.Builder(context, channel)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(publisher).setContentText(a.title)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(a.title))
                    .setContentIntent(tap).setAutoCancel(true).setSilent(!settings.sound)
                    .build()
                manager.notify(a.id, 0, notification)
                sent++
            }
    }
}
