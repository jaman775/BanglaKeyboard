package com.newsflow.app

import com.newsflow.app.data.remote.findFeedLinks
import com.newsflow.app.data.remote.normalizeUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiscoveryTest {
    @Test fun normalizesAndRejectsUrls() {
        assertEquals("https://example.com/", normalizeUrl("example.com").toString())
        assertEquals("https://example.com/a", normalizeUrl("http://example.com/a").toString())
        assertNull(normalizeUrl("not a url"))
        assertNull(normalizeUrl("ftp://example.com"))
        assertNull(normalizeUrl("localhost"))
    }
    @Test fun findsRssAndAtomLinks() {
        val html = "<link href='/rss.xml' rel='alternate' type='application/rss+xml'>" +
            "<link rel=\"alternate\" type=\"application/atom+xml\" href=\"https://example.com/atom\">" +
            "<link rel='stylesheet' href='/a.css'>"
        val found = findFeedLinks(html, normalizeUrl("example.com/news")!!).map { it.toString() }
        assertEquals(listOf("https://example.com/rss.xml", "https://example.com/atom"), found)
    }
}
