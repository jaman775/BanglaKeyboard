package com.newsflow.app.data.remote

import com.newsflow.app.core.utils.ContentCleaner
import com.newsflow.app.domain.model.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException

/** Text is shown but never stored. Publisher restrictions are honoured. */
class ArticleReader(client: OkHttpClient) {
    private val fetcher = SiteFetcher(client)

    /** Blocking. */
    fun read(link: String): ReaderState {
        fun no(p: ReaderProblem) = ReaderState.Unavailable(p)
        val url = link.toHttpUrlOrNull()?.takeIf { it.isHttps } ?: return no(ReaderProblem.NO_TEXT)
        return try {
            if (!robotsAllows(fetcher.robots(url), url.encodedPath)) return no(ReaderProblem.ROBOTS)
            val html = fetcher.download(url).text
            if (declaresPaywall(html)) return no(ReaderProblem.PAYWALL)
            val structured = Regex("<script[^>]*application/ld\\+json[^>]*>(.*?)</script>", RegexOption.DOT_MATCHES_ALL)
                .findAll(html).mapNotNull { runCatching { JSONTokener(it.groupValues[1].trim()).nextValue() as? JSONObject }.getOrNull() }
                .firstOrNull { it.has("articleBody") }
            val whole = structured?.optString("articleBody").orEmpty().split("\n")
            val raw = if (whole.sumOf { it.length } >= 400) whole else articleParagraphs(html)
            val text = raw.map { ContentCleaner.clean(it) }.filter { it.length > 30 }
            if (text.sumOf { it.length } < 400) return no(ReaderProblem.NO_TEXT)
            val author = structured?.optJSONObject("author")?.optString("name")
                ?: structured?.optJSONArray("author")?.optJSONObject(0)?.optString("name")
                ?: metaTags(html)["author"].orEmpty()
            ReaderState.Ready(text, author)
        } catch (e: DiscoveryException) {
            no(ReaderProblem.BLOCKED)
        } catch (e: HttpException) {
            no(ReaderProblem.BLOCKED)
        } catch (e: IOException) {
            no(ReaderProblem.OFFLINE)
        }
    }

    /** Fills a few missing images from each article page's own Open Graph tag. */
    fun images(items: List<FeedItem>, have: Set<String>): List<FeedItem> {
        var tries = 0
        return items.map { item ->
            if (item.imageUrl != null || item.url in have || tries >= 5) return@map item
            tries++
            val image = runCatching {
                val url = item.url.toHttpUrlOrNull()!!
                check(url.isHttps && robotsAllows(fetcher.robots(url), url.encodedPath))
                ContentCleaner.imageUrl(metaTags(fetcher.download(url).text)["og:image"])
            }.getOrNull()
            item.copy(imageUrl = image)
        }
    }
}
