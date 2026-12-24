package com.newsflow.app.data.remote

import com.newsflow.app.domain.model.SourceError
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

/** HTTPS only. Returns null for anything that is not a web address. */
fun normalizeUrl(input: String): HttpUrl? {
    val text = input.trim()
    if (text.isEmpty() || text.any { it.isWhitespace() }) return null
    val full = when {
        text.startsWith("https://", true) -> text
        text.startsWith("http://", true) -> "https://" + text.substring(7)
        "://" in text -> return null
        else -> "https://$text"
    }
    return full.toHttpUrlOrNull()?.takeIf { '.' in it.host }
}

private val linkTag = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
private val attribute = Regex("([a-zA-Z-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))")

/** RSS and Atom links a page advertises in its metadata. */
fun findFeedLinks(html: String, base: HttpUrl): List<HttpUrl> = linkTag.findAll(html).mapNotNull { tag ->
    val a = attribute.findAll(tag.value).associate { m ->
        m.groupValues[1].lowercase() to m.groupValues.drop(2).firstOrNull { it.isNotEmpty() }.orEmpty()
    }
    val isFeed = "alternate" in a["rel"].orEmpty().lowercase() &&
        a["type"].orEmpty().lowercase() in listOf("application/rss+xml", "application/atom+xml")
    if (!isFeed) return@mapNotNull null
    a["href"]?.replace("&amp;", "&")?.let { base.resolve(it) }?.let { normalizeUrl(it.toString()) }
}.distinct().toList()

data class Discovered(val feedUrl: String, val lang: String, val siteName: String = "", val logo: String = "")

class FeedDiscovery(client: OkHttpClient) {
    private val fetcher = SiteFetcher(client)

    /** Blocking. Order: feed, public WordPress API, sitemap, page metadata. */
    fun discover(start: HttpUrl, searchPage: Boolean): Discovered {
        var reason = SourceError.NO_FEED
        var logo = ""
        var pageLang = ""
        fun attempt(url: HttpUrl, name: String): Discovered? = try {
            fetcher.fetch(url, url.host).firstOrNull()?.let { Discovered(url.toString(), it.lang, name, logo) }
        } catch (e: DiscoveryException) {
            reason = e.error
            null
        } catch (e: Exception) {
            null
        }

        val home = try {
            fetcher.download(start)
        } catch (e: DiscoveryException) {
            throw e
        } catch (e: Exception) {
            throw DiscoveryException(SourceError.UNREACHABLE)
        }
        val name = metaTags(home.text)["og:site_name"].orEmpty()
        logo = siteIcon(home.text, home.url)
        pageLang = Regex("<html[^>]*\\slang=[\"']([a-zA-Z]{2})").find(home.text)?.groupValues?.get(1)?.lowercase().orEmpty()
        if (!searchPage) return attempt(home.url, name) ?: throw DiscoveryException(reason)

        val advertised = findFeedLinks(home.text, home.url).take(5)
        // An edition such as /bengali must not fall back to the whole publisher's root feed.
        val edition = home.url.encodedPath.trimEnd('/')
        val guesses = listOf("/feed", "/rss", "/rss.xml", "/feed.xml", "/atom.xml") +
            if (edition.isEmpty()) listOf("/wp-json/wp/v2/posts?per_page=20&_embed=1") else emptyList()
        val common = guesses.mapNotNull { home.url.resolve(edition + it) }
        val declared = runCatching { fetcher.robots(home.url) }.getOrDefault("").lineSequence()
            .filter { it.startsWith("sitemap:", true) }
            .mapNotNull { normalizeUrl(it.substringAfter(':').trim()) }.toList()
            .sortedByDescending { "news" in it.toString() }.take(3)
        val sitemaps = if (edition.isNotEmpty()) emptyList()
            else declared + listOf("/news-sitemap.xml", "/sitemap.xml").mapNotNull { home.url.resolve(it) }
        for (candidate in (listOf(home.url).filter { it.encodedPath != "/" } + advertised + common + sitemaps + home.url).distinct()) {
            attempt(candidate, name)?.let { return it.copy(lang = it.lang.ifEmpty { pageLang }) }
        }
        val scripted = Regex("<script", RegexOption.IGNORE_CASE).findAll(home.text).count() > 3 &&
            articleLinks(home.text, home.url).isEmpty()
        throw DiscoveryException(if (reason == SourceError.NO_FEED && scripted) SourceError.JS_ONLY else reason)
    }
}
