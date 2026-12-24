package com.newsflow.app

import com.newsflow.app.core.common.articleIdFrom
import com.newsflow.app.core.utils.categoryOf
import com.newsflow.app.core.utils.searchText
import com.newsflow.app.domain.model.*
import com.newsflow.app.feature.settings.formatTime
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class LogicTest {
    private val day = LocalDate.of(2026, 3, 10)

    @Test fun datePresetsCoverWholeDays() {
        val (from, to) = SearchFilters(date = DatePreset.WEEK).bounds(day, ZoneOffset.UTC)
        assertEquals(7 * 86_400_000L, to - from)
    }
    @Test fun syncSettingsRejectUnknownInterval() {
        assertEquals(60L, SyncSettings.from(mapOf("interval" to "1")).minutes)
        assertEquals(15L, SyncSettings.from(mapOf("interval" to "15")).minutes)
    }
    @Test fun categoriesAreNotInvented() {
        assertEquals(Category.UNCATEGORIZED, categoryOf("Gaza"))
        assertEquals(Category.POLITICS, categoryOf("World politics"))
    }
    @Test fun searchTextIncludesBengaliCategory() =
        assertTrue("খেলা" in searchText("Final", "", "P", Category.SPORTS))
    @Test fun notificationsAreOffByDefault() = assertFalse(NotificationSettings.from(emptyMap()).enabled)
    @Test fun onlyOwnArticleLinksAreAccepted() {
        val id = "a".repeat(64)
        assertEquals(id, articleIdFrom("newsflow://article/$id"))
        assertNull(articleIdFrom("newsflow://article/x%2Fy"))
        assertNull(articleIdFrom("https://article/$id"))
    }
    @Test fun formatsDates() {
        Locale.setDefault(Locale.US)
        assertTrue("2026" in formatTime(1_780_000_000_000L))
    }
}
