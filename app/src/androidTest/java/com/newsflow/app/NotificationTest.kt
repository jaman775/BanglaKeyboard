package com.newsflow.app

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.newsflow.app.core.common.*
import com.newsflow.app.data.local.*
import com.newsflow.app.domain.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val on = NotificationSettings.from(mapOf("notifications" to "true"))
    private fun type(s: NotificationSettings, title: String = "News", followed: Set<String> = emptySet()) =
        s.typeFor(title, "", "SPORTS", "a", followed)

    @Test fun rulesForPublisherCategoryAndBreaking() {
        assertNull(type(on))
        assertNull(type(on, "Breaking: not a publisher tag"))
        assertEquals(AlertType.FOLLOWED, type(on, followed = setOf("a")))
        assertEquals(AlertType.CATEGORY, type(on.copy(byCategory = true, categories = setOf("SPORTS"))))
        assertEquals(AlertType.BREAKING, type(on.copy(keywords = "flood"), "Flood warning"))
        assertNull(type(on.copy(enabled = false, allNews = true)))
    }
    @Test fun quietHoursCrossMidnight() {
        val quiet = on.copy(quiet = true, from = 22, to = 7)
        assertTrue(quiet.isQuiet(23) && quiet.isQuiet(3))
        assertFalse(quiet.isQuiet(7) || quiet.isQuiet(12))
    }
    @Test fun postsOnceCreatesChannelsAndKeepsRecordAfterClear() = runBlocking {
        if (Build.VERSION.SDK_INT >= 33) InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        val db = Room.inMemoryDatabaseBuilder(context, NewsFlowDatabase::class.java).build()
        db.preferences().put(UserPreferenceEntity("notifications", "true"))
        db.preferences().put(UserPreferenceEntity("n.all", "true"))
        val notifier = Notifier(context, db)
        val article = NewsArticleEntity("x", "a", "WORLD", "T", "en", "https://e.com", 1, "")
        notifier.notify(listOf(article), 12)
        assertEquals("x", db.notifications().observe().first().single().articleId)
        db.notifications().clear()
        notifier.notify(listOf(article), 12)
        assertTrue(db.notifications().observe().first().isEmpty())
        val channels = context.getSystemService(NotificationManager::class.java).notificationChannels.map { it.id }
        assertTrue(channels.containsAll(listOf("breaking", "general", "followed")))
        db.close()
    }
    @Test fun tapIntentCarriesArticleId() = assertEquals("abc", articleIntent(context, "abc").data?.lastPathSegment)
}
