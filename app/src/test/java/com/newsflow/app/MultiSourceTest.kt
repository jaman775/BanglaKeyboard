package com.newsflow.app

import com.newsflow.app.data.remote.*
import com.newsflow.app.domain.model.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A simulated web. No test here contacts a real website. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MultiSourceTest {
    private fun web(pages: (String) -> String?) = OkHttpClient.Builder().addInterceptor { chain ->
        val url = chain.request().url
        val body = pages(url.toString())
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
            .code(if (body == null) 404 else 200).message("x").body(body.orEmpty().toResponseBody()).build()
    }.build()

    private fun day(n: Int) = "2026-12-%02dT10:00:00Z".format(n)
    private fun rss(vararg items: Triple<String, String, String>) = "<?xml version=\"1.0\"?><rss><channel>" +
        items.joinToString("") { "<item><title>${it.first}</title><link>${it.second}</link><pubDate>${it.third}</pubDate></item>" } +
        "</channel></rss>"
    private fun story(title: String, date: String, lang: String) =
        "<html lang='$lang'><head><script type='application/ld+json'>{\"@type\":\"NewsArticle\",\"headline\":\"$title\"," +
            "\"datePublished\":\"$date\",\"image\":\"https://img.example/a.jpg\"}</script></head></html>"

    // Modelled on a publisher with an English root and a /bangla edition. The real site was not reachable.
    private val tbs = "https://www.paper.example"
    private val bn = "বাংলা খবরের শিরোনাম"
    private fun paper(url: String): String? = when (url) {
        "$tbs/" -> "<html lang='en'><head><link rel='alternate' type='application/rss+xml' href='/rss.xml'></head></html>"
        // The Bangla page advertises the English feed, a trap the edition filter must avoid.
        "$tbs/bangla" -> "<html lang='en'><head><link rel='alternate' type='application/rss+xml' href='/rss.xml'></head></html>"
        "$tbs/rss.xml" -> rss(Triple("English story", "$tbs/economy/english-story-1001", day(3)),
            Triple(bn, "$tbs/bangla/news-1002", day(4)))
        "$tbs/robots.txt" -> "User-agent: *\nSitemap: $tbs/news-sitemap.xml"
        "$tbs/news-sitemap.xml" -> "<urlset>" + listOf("$tbs/bangla/news-1002" to bn, "$tbs/economy/english-story-1001" to "English story")
            .joinToString("") { "<url><loc>${it.first}</loc><news:title>${it.second}</news:title>" +
                "<news:publication_date>${day(5)}</news:publication_date><image:loc>https://img.example/s.jpg</image:loc></url>" } + "</urlset>"
        else -> null
    }

    @Test fun editionsStaySeparate() {
        val client = web(::paper)
        fun items(site: String): Pair<Discovered, List<FeedItem>> {
            val url = site.toHttpUrl()
            val found = FeedDiscovery(client).discover(url, true, url)
            return found to SiteFetcher(client).fetch(found.feedUrl.toHttpUrl(), "P", website = url, lang = found.lang)
        }
        val (english, en) = items("$tbs/")
        val (bangla, bangli) = items("$tbs/bangla")
        assertEquals("en", english.lang)
        assertEquals("bn", bangla.lang)
        assertEquals(listOf("English story"), en.map { it.title })
        assertEquals(listOf(bn), bangli.map { it.title })
        assertEquals("$tbs/bangla/news-1002", bangli.single().url)
        assertTrue(en.single().publishedAt > 0 && bangli.single().publishedAt > 0)
    }

    @Test fun editionLabelsOnlyWhereNeeded() {
        val a = Publisher("a", "Paper", "en", custom = true, websiteUrl = "https://www.paper.example/")
        val b = a.copy(id = "b", lang = "bn", websiteUrl = "https://paper.example/bangla")
        val c = a.copy(id = "c", name = "Other", websiteUrl = "https://other.example/")
        assertEquals(listOf("Paper (English)", "Paper (বাংলা)", "Other"), labelEditions(listOf(a, b, c)).map { it.name })
        assertEquals("Paper", labelEditions(listOf(a, b)).first().baseName)
    }

    @Test fun banglaSiteLabelledEnglishIsNotEmptied() {
        val items = (1..5).map { FeedItem("$it", bn, "", "https://e.com/$it", null, "P", 1, "") }
        assertEquals(5, Edition("https://e.com/".toHttpUrl(), "en").filter(items, "https://e.com/feed".toHttpUrl()).size)
        assertEquals("bn", detectLang(items.map { it.title }))
    }

    /** 8 RSS, 4 Atom, 4 news sitemaps, 4 JSON-LD pages and 4 Open Graph pages, with no feed for the last twelve. */
    private fun many(url: String): String? {
        val u = url.toHttpUrl()
        val n = u.host.removePrefix("s").substringBefore('.').toInt()
        val host = "https://${u.host}"
        val link = "$host/news/a-long-story-slug-$n"
        val path = u.encodedPath
        return when {
            path == "/robots.txt" -> ""
            n < 8 -> if (path == "/feed") rss(Triple("T$n", link, day(n + 1))) else if (path == "/") "<html lang='en'></html>" else null
            n < 12 -> if (path == "/atom.xml") "<feed><entry><title>T$n</title><link href='$link'/><published>${day(n + 1)}</published></entry></feed>"
                else if (path == "/") "<html></html>" else null
            n < 16 -> when (path) {
                "/news-sitemap.xml" -> "<urlset><url><loc>$link</loc><news:title>T$n</news:title><news:publication_date>${day(n + 1)}</news:publication_date></url></urlset>"
                "/" -> "<html></html>"
                else -> null
            }
            else -> when (path) {
                "/" -> "<html><a href='$link'>x</a></html>"
                "/news/a-long-story-slug-$n" -> if (n < 20) story("T$n", day(n + 1), "en") else
                    "<html><meta property='og:type' content='article'><meta property='og:title' content='T$n'>" +
                        "<meta property='article:published_time' content='${day(n + 1)}'></html>"
                else -> null
            }
        }
    }

    @Test fun twentyFourSourcesWithAndWithoutFeeds() {
        val client = web(::many)
        val items = (0 until 24).flatMap { n ->
            val site = "https://s$n.example/".toHttpUrl()
            val found = FeedDiscovery(client).discover(site, true, site)
            SiteFetcher(client).fetch(found.feedUrl.toHttpUrl(), "P$n", website = site, lang = found.lang)
        }
        assertEquals(24, items.size)
        assertEquals((23 downTo 0).map { "T$it" }, items.sortedByDescending { it.publishedAt }.map { it.title })
    }

    @Test fun datesAreReadCarefully() {
        val expected = 1767225600000L
        listOf("2026-01-01T00:00:00Z", "2026-01-01T06:00:00+06:00", "2026-01-01T06:00:00+0600",
            "Thu, 01 Jan 2026 06:00:00 +0600", "2026-01-01").forEach { assertEquals(it, expected, parseDate(it)) }
        assertEquals(0L, parseDate("yesterday"))
        val now = 1_000_000_000L
        assertEquals(500L, publicationTime(0, 500, now)) // a known date is not erased
        assertEquals(now, publicationTime(now + 86_400_000, null, now)) // future dates are clamped once
        assertEquals(now, publicationTime(now + 86_400_000, now, now + 60_000))
    }

    @Test fun trackingParametersDoNotMakeDuplicates() {
        assertEquals("https://e.com/a?id=2", cleanUrl("https://e.com/a?utm_source=x&id=2#top"))
        assertEquals("https://e.com/a", cleanUrl("https://e.com/a?utm_source=x&utm_medium=y"))
    }
}
