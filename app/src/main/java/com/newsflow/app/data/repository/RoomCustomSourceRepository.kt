package com.newsflow.app.data.repository

import androidx.room.withTransaction
import com.newsflow.app.data.local.NewsFlowDatabase
import com.newsflow.app.data.local.NewsSourceEntity
import com.newsflow.app.data.remote.*
import com.newsflow.app.domain.model.*
import com.newsflow.app.domain.repository.CustomSourceRepository
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

class RoomCustomSourceRepository(private val db: NewsFlowDatabase, client: OkHttpClient) : CustomSourceRepository {
    private val discovery = FeedDiscovery(client)

    override suspend fun save(id: String?, name: String, website: String, feed: String, lang: String): SaveResult {
        val site = if (website.isBlank()) null else normalizeUrl(website) ?: return SaveResult.Failed(SourceError.INVALID_URL)
        val given = if (feed.isBlank()) null else normalizeUrl(feed) ?: return SaveResult.Failed(SourceError.INVALID_URL)
        val start = given ?: site ?: return SaveResult.Failed(SourceError.INVALID_URL)
        val all = db.sources().observeAll().first()
        val current = all.firstOrNull { it.id == id && it.custom }
        val found = if (current != null && given?.toString() == current.feedUrl) {
            Discovered(current.feedUrl, current.lang) // renaming works offline
        } else {
            try {
                withContext(Dispatchers.IO) { discovery.discover(start, searchPage = given == null, site = site, lang = lang) }
            } catch (e: DiscoveryException) {
                return SaveResult.Failed(e.error)
            }
        }
        fun key(url: String) = url.trimEnd('/').lowercase().replaceFirst("://www.", "://")
        val website = site?.toString().orEmpty()
        val duplicate = all.filter { it.id != current?.id && it.custom }.any {
            val sameSite = website.isNotEmpty() && key(it.websiteUrl) == key(website)
            // Two language editions may share one feed or sitemap; each keeps only its own items.
            val otherEdition = website.isNotEmpty() && it.websiteUrl.isNotEmpty() &&
                editionLang(it.websiteUrl.toHttpUrlOrNull()) != editionLang(site)
            sameSite || (key(it.feedUrl) == key(found.feedUrl) && !otherEdition)
        }
        if (duplicate) return SaveResult.Failed(SourceError.DUPLICATE)
        val newId = current?.id ?: ("custom-" + MessageDigest.getInstance("SHA-256")
            .digest("${found.feedUrl} $website".toByteArray()).take(8).joinToString("") { "%02x".format(it) })
        val row = NewsSourceEntity(newId, name.trim().ifEmpty { found.siteName.ifBlank { start.host.removePrefix("www.") } }, lang.ifEmpty { found.lang }, found.feedUrl, current?.enabled ?: true,
            site?.toString().orEmpty(), custom = true, logoUrl = found.logo.ifEmpty { current?.logoUrl.orEmpty() })
        // Update in place: replacing the row would cascade away the follow.
        if (current == null) db.sources().insert(listOf(row)) else db.sources().update(row)
        return SaveResult.Saved(newId)
    }

    override suspend fun delete(id: String) = db.withTransaction {
        db.sources().deleteCustomArticles(id) // bookmarks and history cascade
        db.sources().deleteCustom(id)
    }
}
