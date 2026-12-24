package com.newsflow.app.data.remote

import java.util.concurrent.Executors
import java.util.concurrent.Callable
import com.newsflow.app.core.utils.ContentCleaner
import com.newsflow.app.domain.model.SourceError
import java.io.IOException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

class HttpException(val code: Int) : Exception("HTTP $code")
class DiscoveryException(val error: SourceError) : Exception(error.name)
class Page(val bytes: ByteArray, val text: String, val url: HttpUrl)

/** Reads public content only: no script execution, logins, cookies or challenge solving. */
class SiteFetcher(private val client: OkHttpClient) {
    fun download(url: HttpUrl): Page {
        val request = Request.Builder().url(url).header("User-Agent", "NewsFlow/1.0").build()
        return client.newCall(request).execute().use { response ->
            val body = response.body!!
            val source = body.source()
            if (source.request(5L * 1024 * 1024 + 1)) throw IOException("Page is larger than 5 MB")
            val bytes = source.readByteArray()
            val text = String(bytes, body.contentType()?.charset() ?: Charsets.UTF_8)
            val challenge = "cf-chl" in text || "<title>Just a moment" in text
            if (response.code in listOf(401, 403, 451) || (challenge && !response.isSuccessful)) {
                throw DiscoveryException(SourceError.BLOCKED)
            }
            if (!response.isSuccessful) throw HttpException(response.code)
            Page(bytes, text, response.request.url)
        }
    }

    /** Missing robots.txt allows access; a server error does not. */
    fun robots(site: HttpUrl): String = try {
        download(site.resolve("/robots.txt")!!).text
    } catch (e: HttpException) {
        if (e.code >= 500) throw e else ""
    } catch (e: DiscoveryException) {
        ""
    }

    /** Works for a feed, sitemap, WordPress posts endpoint or ordinary page. */
    fun fetch(url: HttpUrl, publisher: String, known: Set<String> = emptySet()): List<FeedItem> {
        val wordpress = "/wp-json/" in url.encodedPath
        val rules by lazy { robots(url) }
        if (wordpress && !robotsAllows(rules, url.encodedPath)) throw DiscoveryException(SourceError.ROBOTS)
        val page = download(url)
        val head = page.text.trimStart().take(2000)
        if (wordpress) return wordpress(page.text, publisher)
        val sitemap = "<urlset" in head || "<sitemapindex" in head
        if (!sitemap && (head.startsWith("<?xml") || head.startsWith("<rss") || head.startsWith("<feed")) && "<html" !in head) {
            return FeedParser.parse(page.bytes.inputStream(), publisher)
        }
        if (!robotsAllows(rules, url.encodedPath)) throw DiscoveryException(SourceError.ROBOTS)
        if (!sitemap) return articles(articleLinks(page.text, page.url), publisher, known, rules)

        var entries = parseSitemap(page.text)
        if ("<sitemapindex" in head) {
            val child = entries.firstOrNull { "news" in it.url.lowercase() } ?: entries.firstOrNull() ?: return emptyList()
            val next = child.url.toHttpUrlOrNull()?.takeIf { it.isHttps && it.host == url.host } ?: return emptyList()
            entries = parseSitemap(download(next).text)
        }
        val titled = entries.filter { it.title != null && it.url.startsWith("https://") }.take(30)
        if (titled.isNotEmpty()) {
            return titled.map {
                val link = cleanUrl(it.url)
                FeedItem(articleId(link), ContentCleaner.clean(it.title!!), "", link, ContentCleaner.imageUrl(it.image),
                    publisher, it.date, "", it.lang.take(2).lowercase())
            }
        }
        val links = entries.map { cleanUrl(it.url) }.filter { it.toHttpUrlOrNull()?.host == url.host }
        return articles(links, publisher, known, rules)
    }

    /** At most ten new pages per run, three at a time. */
    private fun articles(links: List<String>, publisher: String, known: Set<String>, robots: String): List<FeedItem> {
        val pool = Executors.newFixedThreadPool(3)
        try {
            val jobs = links.filter { it !in known }.take(10).map { link ->
                Callable<FeedItem?> {
                    val url = link.toHttpUrlOrNull()?.takeIf { it.isHttps && robotsAllows(robots, it.encodedPath) }
                    try {
                        url?.let { article(download(it).text, link, publisher) }
                    } catch (e: Exception) {
                        null // one bad page does not stop the others
                    }
                }
            }
            return pool.invokeAll(jobs).mapNotNull { it.get() }
        } finally {
            pool.shutdown()
        }
    }

    /** JSON-LD first, then Open Graph. Pages that do not declare an article are skipped. */
    fun article(html: String, link: String, publisher: String): FeedItem? {
        val meta = metaTags(html)
        val data = structuredArticle(html)
        if (data == null && meta["og:type"] != "article") return null
        val title = headline(html)
        if (title.isEmpty()) return null
        val description = data?.optString("description").orEmpty().ifEmpty { meta["og:description"] ?: meta["description"].orEmpty() }
        val date = data?.optString("datePublished").orEmpty().ifEmpty { meta["article:published_time"].orEmpty() }
        val lang = Regex("<html[^>]*\\slang=[\"']([a-zA-Z]{2})").find(html)?.groupValues?.get(1)?.lowercase().orEmpty()
        return FeedItem(articleId(link), title, ContentCleaner.clean(description, 500), link,
            mainImage(html, link), publisher, parseDate(date),
            meta["article:section"].orEmpty(), lang)
    }

    fun structuredArticle(html: String): JSONObject? =
        Regex("<script[^>]*application/ld\\+json[^>]*>(.*?)</script>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(html).flatMap { nodes(runCatching { JSONTokener(it.groupValues[1].trim()).nextValue() }.getOrNull()) }
            .firstOrNull { node -> node.opt("@type").toString().let { "Article" in it || "BlogPosting" in it } }

    /** JSON-LD headline, then Open Graph, Twitter and the H1. Captions and categories are never used. */
    fun headline(html: String): String {
        val meta = metaTags(html)
        return sequenceOf(structuredArticle(html)?.optString("headline"), meta["og:title"], meta["twitter:title"], firstH1(html))
            .map { ContentCleaner.clean(it.orEmpty()) }.firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    fun mainImage(html: String, link: String): String? {
        val meta = metaTags(html)
        val declared = when (val value = structuredArticle(html)?.opt("image")) {
            is String -> value
            is JSONObject -> value.optString("url")
            is JSONArray -> value.opt(0).let { if (it is JSONObject) it.optString("url") else it?.toString() }
            else -> null
        }
        return pickImage(link, listOf(declared, meta["og:image"], meta["twitter:image"], articleImage(html)))
            ?.let { ContentCleaner.imageUrl(it) }
    }

    private fun nodes(value: Any?): Sequence<JSONObject> = when (value) {
        is JSONObject -> sequenceOf(value) + nodes(value.opt("@graph"))
        is JSONArray -> (0 until value.length()).asSequence().flatMap { nodes(value.opt(it)) }
        else -> emptySequence()
    }

    private fun wordpress(json: String, publisher: String): List<FeedItem> {
        val posts = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        return (0 until posts.length()).mapNotNull { i ->
            val post = posts.optJSONObject(i) ?: return@mapNotNull null
            val link = cleanUrl(post.optString("link"))
            val title = ContentCleaner.clean(post.optJSONObject("title")?.optString("rendered").orEmpty())
            if (title.isEmpty() || !link.startsWith("https://")) return@mapNotNull null
            val excerpt = post.optJSONObject("excerpt")?.optString("rendered").orEmpty()
            val image = post.optJSONObject("_embedded")?.optJSONArray("wp:featuredmedia")?.optJSONObject(0)?.optString("source_url")
            FeedItem(articleId(link), title, ContentCleaner.clean(excerpt, 500), link, ContentCleaner.imageUrl(image),
                publisher, parseDate(post.optString("date_gmt") + "Z"), "")
        }
    }
}
