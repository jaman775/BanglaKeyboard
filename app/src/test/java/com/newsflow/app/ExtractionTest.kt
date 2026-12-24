package com.newsflow.app

import com.newsflow.app.data.remote.*
import org.junit.Assert.*
import org.junit.Test

class ExtractionTest {
    @Test fun followsRobotsRules() {
        val robots = "User-agent: *\nDisallow: /private\nAllow: /private/news"
        assertFalse(robotsAllows(robots, "/private/a"))
        assertTrue(robotsAllows(robots, "/private/news/1"))
        assertTrue(robotsAllows(robots, "/public"))
    }
    @Test fun readsNewsSitemap() {
        val xml = "<urlset><url><loc>https://e.com/a</loc><news:title>A</news:title>" +
            "<news:publication_date>2026-01-01T00:00:00Z</news:publication_date></url></urlset>"
        val entry = parseSitemap(xml).single()
        assertEquals("A", entry.title)
        assertEquals(1767225600000L, entry.date)
    }
    @Test fun picksStoryLinksOnTheSameSite() {
        val html = "<a href='/news/123456'>x</a><a href='/sports'>y</a><a href='https://other.com/news/123456'>z</a>"
        assertEquals(listOf("https://e.com/news/123456"), articleLinks(html, normalizeUrl("e.com")!!))
    }
    @Test fun readsOpenGraph() =
        assertEquals("T", metaTags("<meta property=\"og:title\" content=\"T\">")["og:title"])
}
