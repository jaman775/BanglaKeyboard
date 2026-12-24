package com.newsflow.app

import com.newsflow.app.data.remote.*
import org.junit.Assert.*
import org.junit.Test

class ReaderTest {
    @Test fun takesArticleParagraphsOnly() =
        assertEquals(listOf("Body"), articleParagraphs("<nav><p>Menu</p></nav><article><p>Body</p></article><p>Ad</p>"))
    @Test fun detectsDeclaredPaywall() {
        assertTrue(declaresPaywall("{\"isAccessibleForFree\": false}"))
        assertFalse(declaresPaywall("{\"isAccessibleForFree\": true}"))
    }
    @Test fun findsTouchIcon() = assertEquals("https://e.com/i.png",
        siteIcon("<link rel='apple-touch-icon' href='/i.png'>", normalizeUrl("e.com")!!))
}
