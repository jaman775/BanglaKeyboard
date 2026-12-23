package com.newsflow.app.data.remote

import com.newsflow.app.domain.model.SourceError
import java.io.IOException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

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

data class Discovered(val feedUrl: String, val lang: String)
class DiscoveryException(val error: SourceError) : Exception(error.name)

class FeedDiscovery(private val client: OkHttpClient) {
    private fun download(url: HttpUrl): Pair<ByteArray, HttpUrl> {
        val request = Request.Builder().url(url).header("User-Agent", "NewsFlow/1.0").build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val source = response.body!!.source()
            if (source.request(5L * 1024 * 1024 + 1)) throw IOException("Too large")
            source.readByteArray() to response.request.url
        }
    }

    private fun asFeed(bytes: ByteArray, url: HttpUrl): Discovered? = try {
        FeedParser.parse(bytes.inputStream(), url.host).firstOrNull()?.let { Discovered(url.toString(), it.lang) }
    } catch (e: Exception) {
        null
    }

    /** Blocking. A given feed URL must be a feed; otherwise the website is searched. */
    fun discover(start: HttpUrl, searchPage: Boolean): Discovered {
        val (bytes, finalUrl) = try {
            download(start)
        } catch (e: IOException) {
            throw DiscoveryException(SourceError.UNREACHABLE)
        }
        asFeed(bytes, finalUrl)?.let { return it }
        if (searchPage) {
            val common = listOf("/feed", "/rss", "/rss.xml", "/feed.xml", "/atom.xml").mapNotNull { finalUrl.resolve(it) }
            for (candidate in (findFeedLinks(bytes.decodeToString(), finalUrl).take(5) + common).distinct()) {
                try {
                    val (data, url) = download(candidate)
                    asFeed(data, url)?.let { return it }
                } catch (e: IOException) {
                    continue
                }
            }
        }
        throw DiscoveryException(SourceError.NO_FEED)
    }
}
